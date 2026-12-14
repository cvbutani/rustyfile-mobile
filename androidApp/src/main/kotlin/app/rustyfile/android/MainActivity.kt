package app.rustyfile.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import app.rustyfile.android.ui.browse.BrowseRoute
import app.rustyfile.android.ui.browse.BrowseViewModel
import app.rustyfile.android.ui.theme.RustyFileTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val container = (application as RustyFileApplication).container

        setContent {
            RustyFileTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    BrowseRoute(
                        viewModel = viewModel(factory = BrowseViewModel.factory(container.browseStateHolder)),
                    )
                }
            }
        }
    }
}
