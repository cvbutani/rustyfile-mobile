package app.rustyfile.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.rustyfile.android.ui.browse.BrowseRoute
import app.rustyfile.android.ui.browse.BrowseViewModel
import app.rustyfile.android.ui.login.LoginRoute
import app.rustyfile.android.ui.login.LoginViewModel
import app.rustyfile.android.ui.theme.RustyFileTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import app.rustyfile.android.ui.library.LibraryRoute
import app.rustyfile.android.ui.library.LibraryViewModel
import app.rustyfile.android.work.SyncWorker
import app.rustyfile.android.work.UploadWorker
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val container = (application as RustyFileApplication).container
        val downloadDir = ((getExternalFilesDir(null) ?: filesDir).absolutePath) + "/downloads"

        setContent {
            RustyFileTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    val session by container.authRepository.session.collectAsStateWithLifecycle()
                    val scope = rememberCoroutineScope()

                    LaunchedEffect(session) {
                        if (session != null) {
                            SyncWorker.syncNow(this@MainActivity)
                        }
                    }

                    if (session == null) {
                        LoginRoute(
                            viewModel = viewModel(
                                factory = LoginViewModel.factory(container.loginStateHolder),
                            ),
                        )
                    } else {
                        val browseViewModel: BrowseViewModel = viewModel(
                            factory = BrowseViewModel.factory(
                                container.browseStateHolder,
                                container.fileRepository,
                                container.uploadManager,
                                downloadDir,
                                onUploadQueued = { UploadWorker.enqueue(this@MainActivity) },
                            ),
                        )
                        var showLibrary by remember { mutableStateOf(false) }

                        if (showLibrary) {
                            LibraryRoute(
                                viewModel = viewModel(
                                    factory = LibraryViewModel.factory(container.libraryStateHolder),
                                ),
                                onBack = { showLibrary = false },
                                onOpenPath = { path ->
                                    browseViewModel.open(path)
                                    showLibrary = false
                                },
                            )
                        } else {
                            BrowseRoute(
                                viewModel = browseViewModel,
                                onDisconnect = {
                                    scope.launch { container.authRepository.clear() }
                                },
                                onOpenLibrary = { showLibrary = true },
                            )
                        }
                    }
                }
            }
        }
    }
}
