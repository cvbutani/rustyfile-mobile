package app.rustyfile.android

import android.app.Application
import app.rustyfile.shared.AppContainer
import app.rustyfile.shared.auth.AndroidTokenStore

class RustyFileApplication : Application() {
    /** Process-wide shared container. Nothing is created eagerly beyond the state holders. */
    val container: AppContainer by lazy {
        AppContainer(
            tokenStore = AndroidTokenStore(applicationContext),
            baseUrl = DEFAULT_BASE_URL,
        )
    }

    companion object {
        /** Android emulator loopback to a RustyFile server on the host machine. Configurable in Phase 1. */
        const val DEFAULT_BASE_URL: String = "http://10.0.2.2:8080"
    }
}
