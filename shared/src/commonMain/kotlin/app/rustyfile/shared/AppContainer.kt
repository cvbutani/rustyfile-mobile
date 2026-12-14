package app.rustyfile.shared

import app.rustyfile.shared.auth.AuthRepository
import app.rustyfile.shared.auth.StoredAuthRepository
import app.rustyfile.shared.auth.TokenStore
import app.rustyfile.shared.auth.TokenValidator
import app.rustyfile.shared.core.DefaultDispatcherProvider
import app.rustyfile.shared.core.DispatcherProvider
import app.rustyfile.shared.data.FileRepository
import app.rustyfile.shared.data.LibraryRepository
import app.rustyfile.shared.data.RemoteFileRepository
import app.rustyfile.shared.data.RemoteLibraryRepository
import app.rustyfile.shared.db.DatabaseDriverFactory
import app.rustyfile.shared.db.RustyFileDatabase
import app.rustyfile.shared.db.SqlDelightCache
import app.rustyfile.shared.db.SqlDelightUploadQueue
import app.rustyfile.shared.data.UploadQueue
import app.rustyfile.shared.network.ApiClient
import app.rustyfile.shared.network.HttpClientFactory
import app.rustyfile.shared.presentation.browse.BrowseStateHolder
import app.rustyfile.shared.presentation.library.LibraryStateHolder
import app.rustyfile.shared.presentation.login.LoginStateHolder
import app.rustyfile.shared.settings.SettingsStore
import app.rustyfile.shared.sync.SyncEngine
import app.rustyfile.shared.transfers.UploadManager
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

    private val apiClientLazy = lazy { ApiClient(httpClient) }

    val authRepository: AuthRepository = StoredAuthRepository(
        tokenStore = tokenStore,
        settingsStore = settingsStore,
        validator = TokenValidator { serverUrl, token ->
            apiClientLazy.value.validateToken(serverUrl, token)
        },
        dispatchers = dispatchers,
    )

    val loginStateHolder: LoginStateHolder =
        LoginStateHolder(authRepository, defaultServerUrl, dispatchers)

    val fileRepository: FileRepository =
        RemoteFileRepository(apiClientLazy.value, authRepository, fileCache)

    val syncEngine: SyncEngine =
        SyncEngine(apiClientLazy.value, authRepository, fileCache, fileCache)

    val uploadQueue: UploadQueue = SqlDelightUploadQueue(database)

    val uploadManager: UploadManager =
        UploadManager(apiClientLazy.value, authRepository, uploadQueue, dispatchers = dispatchers)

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
        if (httpClientLazy.isInitialized()) {
            httpClient.close()
        }
    }

    companion object {
        const val DEFAULT_BASE_URL: String = "http://localhost:8080"
    }
}
