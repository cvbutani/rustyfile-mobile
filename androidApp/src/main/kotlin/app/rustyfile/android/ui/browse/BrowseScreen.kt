package app.rustyfile.android.ui.browse

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.rustyfile.android.ui.theme.RustyFileTheme
import app.rustyfile.shared.presentation.BrowseStateHolder

@Composable
fun BrowseRoute(
    viewModel: BrowseViewModel,
    onDisconnect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val message by viewModel.state.collectAsStateWithLifecycle()
    BrowseScreen(message = message, onDisconnect = onDisconnect, modifier = modifier)
}

/** Placeholder Browse screen showing the shared `StateFlow<String>` from [BrowseStateHolder]. */
@Composable
fun BrowseScreen(
    message: String,
    onDisconnect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(modifier = modifier.fillMaxSize()) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 24.dp, vertical = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = "RustyFile",
                style = MaterialTheme.typography.headlineMedium,
            )
            Text(
                text = "Browse",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Card(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(16.dp),
                )
            }
            TextButton(onClick = onDisconnect) {
                Text("DISCONNECT")
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun BrowseScreenPreview() {
    RustyFileTheme {
        BrowseScreen(message = BrowseStateHolder.INITIAL_MESSAGE, onDisconnect = {})
    }
}
