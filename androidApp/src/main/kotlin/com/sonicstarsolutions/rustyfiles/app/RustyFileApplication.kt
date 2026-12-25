package com.sonicstarsolutions.rustyfiles.app

import android.app.Application
import com.sonicstarsolutions.rustyfiles.shared.AppContainer
import com.sonicstarsolutions.rustyfiles.shared.auth.AndroidTokenStore
import com.sonicstarsolutions.rustyfiles.shared.db.AndroidDatabaseDriverFactory
import com.sonicstarsolutions.rustyfiles.shared.settings.CachePaths
import com.sonicstarsolutions.rustyfiles.shared.settings.SharedPreferencesSettingsStore
import java.io.File
import com.sonicstarsolutions.rustyfiles.app.upload.StagedUploadStore
import com.sonicstarsolutions.rustyfiles.app.upload.StagingLedger
import com.sonicstarsolutions.rustyfiles.app.upload.UploadIntake
import com.sonicstarsolutions.rustyfiles.app.work.SyncWorker
import com.sonicstarsolutions.rustyfiles.app.work.UploadNotifications
import com.sonicstarsolutions.rustyfiles.app.work.UploadWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class RustyFileApplication : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val stagingRoot by lazy { File(cacheDir, "uploads") }
    private val stagingLedger by lazy { StagingLedger(StagedUploadStore(applicationContext)) }

    /** Process-wide shared container. Nothing is created eagerly beyond the state holders. */
    val container: AppContainer by lazy {
        AppContainer(
            tokenStore = AndroidTokenStore(applicationContext),
            settingsStore = SharedPreferencesSettingsStore(applicationContext),
            databaseDriverFactory = AndroidDatabaseDriverFactory(applicationContext),
            defaultServerUrl = DEFAULT_BASE_URL,
            cachePaths = CachePaths(
                tempRoots = listOf(File(applicationContext.cacheDir, "open").absolutePath),
                uploadStagingRoot = stagingRoot.absolutePath,
            ).also { it.stagedDirectories = stagingLedger::protectedDirectories },
        ).also {
            // Disconnect or another user: no staged file may be queued after the wipe.
            it.beforeWipe = { uploadIntake.clear() }
        }
    }

    val uploadIntake: UploadIntake by lazy {
        UploadIntake(
            uploadManager = container.uploadManager,
            ledger = stagingLedger,
            stagingRoot = stagingRoot,
            scope = appScope,
            serverUrl = { container.authRepository.session.value?.serverUrl },
            onQueued = { UploadWorker.enqueue(applicationContext) },
            folderUploader = container.folderUploader,
            onFoldersCreated = {
                // The holder is main-thread only.
                appScope.launch(Dispatchers.Main) { container.browseStateHolder.onFilesChanged() }
            },
        )
    }

    /** In the application scope, so rotation cannot cancel the wipe halfway. */
    fun disconnectAndWipe() {
        appScope.launch { container.disconnectAndWipe() }
    }

    /** In the application scope, so rotation cannot cancel a wipe halfway. */
    fun refreshAccount() {
        appScope.launch { container.authRepository.refreshAccount() }
    }

    /** True once the persisted session has been restored at cold start. */
    private val _startupComplete = MutableStateFlow(false)
    val startupComplete: StateFlow<Boolean> = _startupComplete.asStateFlow()

    override fun onCreate() {
        super.onCreate()
        UploadNotifications.ensureChannel(this)
        SyncWorker.schedule(this)
        // Restore the persisted session before the first frame settles, then
        // kick off a background sync when already signed in.
        appScope.launch {
            try {
                container.authRepository.restore()
                if (container.authRepository.session.value != null) {
                    SyncWorker.syncNow(applicationContext)
                }
            } finally {
                _startupComplete.value = true
            }
        }
    }

    companion object {
        /** Android emulator loopback to a RustyFile server on the host machine. */
        const val DEFAULT_BASE_URL: String = "http://10.0.2.2:8080"
    }
}
