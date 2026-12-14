package app.rustyfile.shared

import app.rustyfile.shared.auth.AuthRepository
import app.rustyfile.shared.auth.StoredAuthRepository
import app.rustyfile.shared.auth.TokenStore
import app.rustyfile.shared.core.DefaultDispatcherProvider
import app.rustyfile.shared.core.DispatcherProvider
import app.rustyfile.shared.network.HttpClientFactory
import app.rustyfile.shared.presentation.BrowseStateHolder
import io.ktor.client.HttpClient

/**
 * Manual dependency container for the shared module. One instance lives for the lifetime of the
 * app process: `RustyFileApplication` on Android, `BrowseViewModel` on iOS.
 *
 * The HTTP client is created lazily so constructing the container never touches the network or
 * the platform token store.
 */
class AppContainer(
    tokenStore: TokenStore,
    baseUrl: String = DEFAULT_BASE_URL,
    dispatchers: DispatcherProvider = DefaultDispatcherProvider,
) {
    val authRepository: AuthRepository = StoredAuthRepository(tokenStore, baseUrl)
    val httpClientFactory: HttpClientFactory = HttpClientFactory(authRepository)
    val browseStateHolder: BrowseStateHolder = BrowseStateHolder(dispatchers)

    private val httpClientLazy = lazy { httpClientFactory.create() }
    val httpClient: HttpClient by httpClientLazy

    /** Releases the HTTP client and cancels state-holder coroutines. */
    fun close() {
        if (httpClientLazy.isInitialized()) {
            httpClient.close()
        }
        browseStateHolder.clear()
    }

    companion object {
        /** Overridden per platform; the real value becomes user-configurable in Phase 1. */
        const val DEFAULT_BASE_URL: String = "http://localhost:8080"
    }
}
