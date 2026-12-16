package com.sonicstarsolutions.rustyfiles.app

import android.app.Application
import com.sonicstarsolutions.rustyfiles.shared.AppContainer
import com.sonicstarsolutions.rustyfiles.shared.auth.AndroidTokenStore
import com.sonicstarsolutions.rustyfiles.shared.db.AndroidDatabaseDriverFactory
import com.sonicstarsolutions.rustyfiles.shared.settings.SharedPreferencesSettingsStore
import com.sonicstarsolutions.rustyfiles.app.work.SyncWorker
import com.sonicstarsolutions.rustyfiles.app.work.UploadNotifications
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
            databaseDriverFactory = AndroidDatabaseDriverFactory(applicationContext),
            defaultServerUrl = DEFAULT_BASE_URL,
        )
    }

    override fun onCreate() {
        super.onCreate()
        UploadNotifications.ensureChannel(this)
        SyncWorker.schedule(this)
        // Restore the persisted session before the first frame settles, then
        // kick off a background sync when already signed in.
        appScope.launch {
            container.authRepository.restore()
            if (container.authRepository.session.value != null) {
                SyncWorker.syncNow(applicationContext)
            }
        }
    }

    companion object {
        /** Android emulator loopback to a RustyFile server on the host machine. */
        const val DEFAULT_BASE_URL: String = "http://10.0.2.2:8080"
    }
}
