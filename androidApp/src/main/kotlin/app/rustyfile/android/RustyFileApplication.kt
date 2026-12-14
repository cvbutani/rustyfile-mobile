package app.rustyfile.android

import android.app.Application
import app.rustyfile.shared.AppContainer
import app.rustyfile.shared.auth.AndroidTokenStore
import app.rustyfile.shared.settings.SharedPreferencesSettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class RustyFileApplication : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Process-wide shared container. Nothing is created eagerly beyond the state holders. */
    val container: AppContainer by lazy {
        AppContainer(
            tokenStore = AndroidTokenStore(applicationContext),
            settingsStore = SharedPreferencesSettingsStore(applicationContext),
            defaultServerUrl = DEFAULT_BASE_URL,
        )
    }

    override fun onCreate() {
        super.onCreate()
        // Restore the persisted session before the first frame settles.
        appScope.launch { container.authRepository.restore() }
    }

    companion object {
        /** Android emulator loopback to a RustyFile server on the host machine. */
        const val DEFAULT_BASE_URL: String = "http://10.0.2.2:8080"
    }
}
