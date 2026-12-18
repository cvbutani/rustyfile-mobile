package com.sonicstarsolutions.rustyfiles.shared

import com.sonicstarsolutions.rustyfiles.shared.auth.AuthRepository
import com.sonicstarsolutions.rustyfiles.shared.auth.StoredAuthRepository
import com.sonicstarsolutions.rustyfiles.shared.auth.TokenStore
import com.sonicstarsolutions.rustyfiles.shared.auth.TokenValidator
import com.sonicstarsolutions.rustyfiles.shared.core.DefaultDispatcherProvider
import com.sonicstarsolutions.rustyfiles.shared.core.DispatcherProvider
import com.sonicstarsolutions.rustyfiles.shared.data.FileRepository
import com.sonicstarsolutions.rustyfiles.shared.data.LibraryRepository
import com.sonicstarsolutions.rustyfiles.shared.data.RemoteFileRepository
import com.sonicstarsolutions.rustyfiles.shared.data.RemoteLibraryRepository
import com.sonicstarsolutions.rustyfiles.shared.db.DatabaseDriverFactory
import com.sonicstarsolutions.rustyfiles.shared.db.RustyFileDatabase
import com.sonicstarsolutions.rustyfiles.shared.db.SqlDelightCache
import com.sonicstarsolutions.rustyfiles.shared.db.SqlDelightDownloadQueue
import com.sonicstarsolutions.rustyfiles.shared.db.SqlDelightUploadQueue
import com.sonicstarsolutions.rustyfiles.shared.data.DownloadQueue
import com.sonicstarsolutions.rustyfiles.shared.data.UploadQueue
import com.sonicstarsolutions.rustyfiles.shared.network.ApiClient
import com.sonicstarsolutions.rustyfiles.shared.network.HttpClientFactory
import com.sonicstarsolutions.rustyfiles.shared.presentation.browse.BrowseStateHolder
import com.sonicstarsolutions.rustyfiles.shared.presentation.library.LibraryStateHolder
import com.sonicstarsolutions.rustyfiles.shared.presentation.login.LoginStateHolder
import com.sonicstarsolutions.rustyfiles.shared.settings.SettingsStore
import com.sonicstarsolutions.rustyfiles.shared.sync.SyncEngine
import com.sonicstarsolutions.rustyfiles.shared.transfers.DownloadManager
import com.sonicstarsolutions.rustyfiles.shared.transfers.UploadManager
import io.ktor.client.HttpClient

/**
 * Manual dependency container for the shared module. One instance lives for the lifetime of the
 * app process: `RustyFileApplication` on Android, the app-level view model on iOS.
 *
 * Platform-specific dependencies ([TokenStore], [SettingsStore]) are passed in; the HTTP client
 * is created lazily so constructing the container never touches the network or secure storage.
 */
class AppContainer(
    tokenStore: TokenStore,
    settingsStore: SettingsStore,
    databaseDriverFactory: DatabaseDriverFactory,
    defaultServerUrl: String = DEFAULT_BASE_URL,
    dispatchers: DispatcherProvider = DefaultDispatcherProvider,
) {
    private val database = RustyFileDatabase(databaseDriverFactory.createDriver())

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

    val syncEngine: SyncEngine =
        SyncEngine(apiClientLazy.value, authRepository, fileCache, fileCache)

    val uploadQueue: UploadQueue = SqlDelightUploadQueue(database)

    val uploadManager: UploadManager =
        UploadManager(apiClientLazy.value, authRepository, uploadQueue, dispatchers = dispatchers)

    val downloadQueue: DownloadQueue = SqlDelightDownloadQueue(database)

    val downloadManager: DownloadManager =
        DownloadManager.fromRepository(fileRepository, downloadQueue, dispatchers = dispatchers)

    val libraryRepository: LibraryRepository =
        RemoteLibraryRepository(apiClientLazy.value, authRepository)

    val libraryStateHolder: LibraryStateHolder =
        LibraryStateHolder(libraryRepository, dispatchers)

    val browseStateHolder: BrowseStateHolder = BrowseStateHolder(fileRepository, dispatchers)

    /** Releases the HTTP client and cancels state-holder coroutines. */
    fun close() {
        loginStateHolder.clear()
        browseStateHolder.clear()
        libraryStateHolder.clear()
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
