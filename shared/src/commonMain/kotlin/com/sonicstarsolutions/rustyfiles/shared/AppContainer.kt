package com.sonicstarsolutions.rustyfiles.shared

import com.sonicstarsolutions.rustyfiles.shared.auth.AuthRepository
import com.sonicstarsolutions.rustyfiles.shared.auth.StoredAuthRepository
import com.sonicstarsolutions.rustyfiles.shared.auth.TokenStore
import com.sonicstarsolutions.rustyfiles.shared.auth.TokenValidator
import com.sonicstarsolutions.rustyfiles.shared.core.AppError
import com.sonicstarsolutions.rustyfiles.shared.core.AppResult
import com.sonicstarsolutions.rustyfiles.shared.core.DefaultDispatcherProvider
import com.sonicstarsolutions.rustyfiles.shared.core.DispatcherProvider
import com.sonicstarsolutions.rustyfiles.shared.domain.ServerUpdate
import com.sonicstarsolutions.rustyfiles.shared.domain.ServerVersion
import com.sonicstarsolutions.rustyfiles.shared.data.BulkOperations
import com.sonicstarsolutions.rustyfiles.shared.data.DownloadQueue
import com.sonicstarsolutions.rustyfiles.shared.data.FileMover
import com.sonicstarsolutions.rustyfiles.shared.data.FileRepository
import com.sonicstarsolutions.rustyfiles.shared.data.LibraryRepository
import com.sonicstarsolutions.rustyfiles.shared.data.RemoteFileRepository
import com.sonicstarsolutions.rustyfiles.shared.data.RemoteLibraryRepository
import com.sonicstarsolutions.rustyfiles.shared.data.ThumbnailLoader
import com.sonicstarsolutions.rustyfiles.shared.data.UploadQueue
import com.sonicstarsolutions.rustyfiles.shared.db.DatabaseDriverFactory
import com.sonicstarsolutions.rustyfiles.shared.db.RustyFileDatabase
import com.sonicstarsolutions.rustyfiles.shared.db.SqlDelightCache
import com.sonicstarsolutions.rustyfiles.shared.db.SqlDelightDownloadQueue
import com.sonicstarsolutions.rustyfiles.shared.db.SqlDelightUploadQueue
import com.sonicstarsolutions.rustyfiles.shared.network.ApiClient
import com.sonicstarsolutions.rustyfiles.shared.network.HttpClientFactory
import com.sonicstarsolutions.rustyfiles.shared.network.activity
import com.sonicstarsolutions.rustyfiles.shared.network.createShare
import com.sonicstarsolutions.rustyfiles.shared.network.dto.HealthDto
import com.sonicstarsolutions.rustyfiles.shared.network.health
import com.sonicstarsolutions.rustyfiles.shared.network.latestServerRelease
import com.sonicstarsolutions.rustyfiles.shared.network.listShares
import com.sonicstarsolutions.rustyfiles.shared.network.revokeShare
import com.sonicstarsolutions.rustyfiles.shared.presentation.activity.ActivityStateHolder
import com.sonicstarsolutions.rustyfiles.shared.presentation.annotations.AnnotationsStateHolder
import com.sonicstarsolutions.rustyfiles.shared.presentation.share.ShareStateHolder
import com.sonicstarsolutions.rustyfiles.shared.presentation.browse.BrowseStateHolder
import com.sonicstarsolutions.rustyfiles.shared.presentation.library.LibraryStateHolder
import com.sonicstarsolutions.rustyfiles.shared.presentation.login.LoginStateHolder
import com.sonicstarsolutions.rustyfiles.shared.settings.CacheClearResult
import com.sonicstarsolutions.rustyfiles.shared.settings.CacheMaintenance
import com.sonicstarsolutions.rustyfiles.shared.settings.CachePaths
import com.sonicstarsolutions.rustyfiles.shared.settings.CacheUsage
import com.sonicstarsolutions.rustyfiles.shared.settings.SettingsStore
import com.sonicstarsolutions.rustyfiles.shared.settings.ThemeSettings
import com.sonicstarsolutions.rustyfiles.shared.sync.SyncEngine
import com.sonicstarsolutions.rustyfiles.shared.transfers.DownloadManager
import com.sonicstarsolutions.rustyfiles.shared.transfers.FolderUploader
import com.sonicstarsolutions.rustyfiles.shared.transfers.UploadManager
import io.ktor.client.HttpClient
import kotlinx.coroutines.withContext

/**
 * Manual dependency container for the shared module. One instance lives for the lifetime of the
 * app process: `RustyFileApplication` on Android, the app-level view model on iOS.
 *
 * Platform-specific dependencies ([TokenStore], [SettingsStore]) are passed in; the HTTP client
 * is created lazily so constructing the container never touches the network or secure storage.
 */
class AppContainer(
    tokenStore: TokenStore,
    val settingsStore: SettingsStore,
    databaseDriverFactory: DatabaseDriverFactory,
    defaultServerUrl: String = DEFAULT_BASE_URL,
    private val dispatchers: DispatcherProvider = DefaultDispatcherProvider,
    cachePaths: CachePaths = CachePaths(),
) {
    private val database = RustyFileDatabase(databaseDriverFactory.createDriver())

    /** Lets the platform drop what it holds itself, before the shared data goes. */
    var beforeWipe: suspend () -> Unit = {}

    /** Reactive appearance preference (device-local, kept across disconnect). */
    val themeSettings: ThemeSettings = ThemeSettings(settingsStore)

    /** Local tree mirror + sync cursor (also implements SyncStateStore). */
    val fileCache: SqlDelightCache = SqlDelightCache(database)

    private val httpClientLazy = lazy { HttpClientFactory().create() }
    val httpClient: HttpClient by httpClientLazy

    val authRepository: AuthRepository = StoredAuthRepository(
        tokenStore = tokenStore,
        settingsStore = settingsStore,
        validator = TokenValidator { serverUrl, token ->
            apiClientLazy.value.validateToken(serverUrl, token)
        },
        dispatchers = dispatchers,
        onDataOwnerChanged = { wipeLocalData() },
    )

    private val apiClientLazy = lazy {
        ApiClient(
            httpClient = httpClient,
            onUnauthorized = { rejectedToken ->
                authRepository.invalidate(expiredToken = rejectedToken)
            },
        )
    }

    val loginStateHolder: LoginStateHolder =
        LoginStateHolder(authRepository, defaultServerUrl, dispatchers)

    val fileRepository: FileRepository =
        RemoteFileRepository(apiClientLazy.value, authRepository, fileCache)

    /** Row thumbnails, cached in memory. */
    val thumbnailLoader: ThumbnailLoader =
        ThumbnailLoader(fetch = { path, size -> fileRepository.thumbnail(path, size) })

    /** Move-to-folder picker and move operation. */
    val fileMover: FileMover = FileMover(fileRepository)

    val syncEngine: SyncEngine =
        SyncEngine(apiClientLazy.value, authRepository, fileCache, fileCache)

    val uploadQueue: UploadQueue = SqlDelightUploadQueue(database)

    val uploadManager: UploadManager =
        UploadManager(apiClientLazy.value, authRepository, uploadQueue, dispatchers = dispatchers)

    /** Recursive folder upload into [uploadQueue]. */
    val folderUploader: FolderUploader =
        FolderUploader(apiClientLazy.value, authRepository, uploadManager)

    /** Copy, bulk move/delete/restore and empty trash. */
    val bulkOperations: BulkOperations =
        BulkOperations(apiClientLazy.value, authRepository, fileCache)

    val downloadQueue: DownloadQueue = SqlDelightDownloadQueue(database)

    val downloadManager: DownloadManager =
        DownloadManager.fromRepository(fileRepository, downloadQueue, dispatchers = dispatchers)

    private val cacheMaintenance: CacheMaintenance = CacheMaintenance(
        fileCache = fileCache,
        syncStateStore = fileCache,
        uploadManager = uploadManager,
        downloadManager = downloadManager,
        paths = cachePaths,
    )

    val libraryRepository: LibraryRepository =
        RemoteLibraryRepository(apiClientLazy.value, authRepository)

    val libraryStateHolder: LibraryStateHolder =
        LibraryStateHolder(libraryRepository, dispatchers)

    val browseStateHolder: BrowseStateHolder = BrowseStateHolder(fileRepository, dispatchers)

    val activityStateHolder: ActivityStateHolder = ActivityStateHolder(
        fetch = { before ->
            val serverUrl = authRepository.session.value?.serverUrl
            val token = authRepository.currentToken()
            if (serverUrl == null || token == null) {
                AppResult.Failure(AppError.Validation("Not connected"))
            } else {
                apiClientLazy.value.activity(serverUrl, token, before)
            }
        },
        dispatchers = dispatchers,
    )

    val annotationsStateHolder: AnnotationsStateHolder = AnnotationsStateHolder(
        api = { apiClientLazy.value },
        connection = {
            val serverUrl = authRepository.session.value?.serverUrl
            val token = authRepository.currentToken()
            if (serverUrl == null || token == null) null else serverUrl to token
        },
        dispatchers = dispatchers,
    )

    val shareStateHolder: ShareStateHolder = ShareStateHolder(
        list = { signedIn { serverUrl, token -> apiClientLazy.value.listShares(serverUrl, token) } },
        add = { body -> signedIn { serverUrl, token -> apiClientLazy.value.createShare(serverUrl, token, body) } },
        remove = { id -> signedIn { serverUrl, token -> apiClientLazy.value.revokeShare(serverUrl, token, id) } },
        dispatchers = dispatchers,
    )

    private suspend fun <T> signedIn(
        call: suspend (serverUrl: String, token: String) -> AppResult<T>,
    ): AppResult<T> {
        val serverUrl = authRepository.session.value?.serverUrl
        val token = authRepository.currentToken()
        return if (serverUrl == null || token == null) {
            AppResult.Failure(AppError.Validation("Not connected"))
        } else {
            call(serverUrl, token)
        }
    }

    /**
     * Explicit disconnect: ends the session and drops every server-derived artifact on this
     * device (cached listings, transfer queues, staged files). Pending TUS uploads are
     * best-effort cancelled while the token is still available. The user's appearance choice
     * and downloaded files (Downloads/Documents) are kept.
     */
    suspend fun disconnectAndWipe() {
        // Capture credentials before clearing the session so pending TUS uploads can still be
        // cancelled best-effort without holding up the sign-out transition.
        val connection = authRepository.session.value?.serverUrl?.let { serverUrl ->
            authRepository.currentToken()?.let { token -> serverUrl to token }
        }
        authRepository.clear()
        wipeLocalData(cancelUploadsWith = connection)
    }

    /** Drops cached listings, screen state, transfer queues and staged files. */
    private suspend fun wipeLocalData(cancelUploadsWith: Pair<String, String>? = null) {
        beforeWipe()
        uploadManager.clearAll(cancelWith = cancelUploadsWith)
        withContext(dispatchers.main) {
            browseStateHolder.reset()
            libraryStateHolder.reset()
            activityStateHolder.reset()
            annotationsStateHolder.reset()
            shareStateHolder.reset()
        }
        syncEngine.reset { fileCache.reset() }
        thumbnailLoader.clear()
        downloadManager.clearAll()
        cacheMaintenance.wipeAll()
    }

    /** Server health and version for Settings; uses the active server URL. */
    suspend fun serverHealth(): AppResult<HealthDto> {
        val serverUrl = authRepository.session.value?.serverUrl
            ?: return AppResult.Failure(AppError.Validation("Not connected"))
        return apiClientLazy.value.health(serverUrl)
    }

    /** Compares the connected server's version with the latest published server release. */
    suspend fun checkServerUpdate(currentVersion: String): AppResult<ServerUpdate> {
        val current = ServerVersion.normalize(currentVersion)
        if (current.isEmpty()) {
            return AppResult.Failure(AppError.Validation("Unknown server version"))
        }
        return when (val result = apiClientLazy.value.latestServerRelease()) {
            is AppResult.Failure -> result
            is AppResult.Success -> {
                val release = result.value
                val latest = ServerVersion.normalize(release.tagName)
                if (latest.isEmpty()) {
                    AppResult.Failure(AppError.Unexpected("Update check returned no version"))
                } else {
                    val releaseUrl = release.releaseUrl.ifBlank {
                        "https://github.com/cvbutani/RustyDrive/releases/tag/${release.tagName}"
                    }
                    AppResult.Success(ServerUpdate(current, latest, releaseUrl))
                }
            }
        }
    }

    /** Current removable cache size/count for Settings. */
    suspend fun cacheUsage(): CacheUsage = cacheMaintenance.usage()

    /**
     * Settings → Clear cache: drops cached listings, finished transfer rows and temporary
     * files. Pending transfers and their staged files are kept.
     */
    suspend fun clearCache(): CacheClearResult = cacheMaintenance.clear()

    /** Releases the HTTP client and cancels state-holder coroutines. */
    fun close() {
        loginStateHolder.clear()
        browseStateHolder.clear()
        libraryStateHolder.clear()
        activityStateHolder.clear()
        annotationsStateHolder.clear()
        shareStateHolder.clear()
        uploadManager.clear()
        downloadManager.clear()
        if (httpClientLazy.isInitialized()) {
            httpClient.close()
        }
    }

    companion object {
        const val DEFAULT_BASE_URL: String = "http://localhost:8080"
    }
}
