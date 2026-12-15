package app.rustyfile.android.ui.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.rustyfile.shared.presentation.library.LibraryUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val TABS = listOf("FAVORITES", "RECENT", "TRASH", "VERSIONS")

private fun formatUnix(seconds: Long): String =
    SimpleDateFormat("MMM d HH:mm", Locale.getDefault()).format(Date(seconds * 1000))

private fun formatBytes(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val units = listOf("KB", "MB", "GB", "TB")
    var value = bytes.toDouble()
    var unit = -1
    do {
        value /= 1024
        unit++
    } while (value >= 1024 && unit < units.lastIndex)
    return "${if (value >= 10) value.toInt() else String.format(Locale.ROOT, "%.1f", value)} ${units[unit]}"
}

@Composable
fun LibraryRoute(
    viewModel: LibraryViewModel,
    onBack: () -> Unit,
    onOpenPath: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { viewModel.refresh() }

    LibraryScreen(
        state = state,
        onBack = onBack,
        onOpenPath = onOpenPath,
        onToggleFavorite = viewModel::toggleFavorite,
        onRestoreTrash = viewModel::restoreTrash,
        onPurgeTrash = viewModel::purgeTrash,
        onLoadVersions = viewModel::loadVersions,
        onRestoreVersion = viewModel::restoreVersion,
        modifier = modifier,
    )
}

@Composable
fun LibraryScreen(
    state: LibraryUiState,
    onBack: () -> Unit,
    onOpenPath: (String) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onRestoreTrash: (Long, Boolean) -> Unit,
    onPurgeTrash: (Long) -> Unit,
    onLoadVersions: (String) -> Unit,
    onRestoreVersion: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    var tab by remember { mutableIntStateOf(0) }
    var versionsPath by remember { mutableStateOf(state.versionsPath.orEmpty()) }

    Scaffold(modifier = modifier.fillMaxSize()) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 8.dp)) {
                TextButton(onClick = onBack) { Text("BACK") }
                Text(
                    text = "Library",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
            }

            TabRow(selectedTabIndex = tab) {
                TABS.forEachIndexed { index, title ->
                    Tab(selected = tab == index, onClick = { tab = index }, text = { Text(title) })
                }
            }

            state.stats?.let { stats ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "${stats.files} FILES · ${formatBytes(stats.totalBytes)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "TRASH ${formatBytes(stats.trashBytes)} · VERSIONS ${formatBytes(stats.versionsBytes)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                HorizontalDivider()
            }

            state.error?.let { error ->
                Text(
                    text = error,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }

            if (state.loading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                return@Column
            }

            when (tab) {
                0 -> PathList(
                    paths = state.favorites,
                    emptyLabel = "[ NO FAVORITES ]",
                    onOpen = onOpenPath,
                    actionLabel = "UNSTAR",
                    onAction = onToggleFavorite,
                )
                1 -> PathList(
                    paths = state.recent.map { it.path },
                    emptyLabel = "[ NO RECENT FILES ]",
                    onOpen = onOpenPath,
                )
                2 -> TrashList(state, onRestoreTrash, onPurgeTrash)
                3 -> VersionsTab(
                    state = state,
                    path = versionsPath,
                    onPathChange = { versionsPath = it },
                    onLoad = { onLoadVersions(versionsPath.trim()) },
                    onRestore = onRestoreVersion,
                )
            }
        }
    }
}

@Composable
private fun PathList(
    paths: List<String>,
    emptyLabel: String,
    onOpen: (String) -> Unit,
    actionLabel: String? = null,
    onAction: ((String) -> Unit)? = null,
) {
    if (paths.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(emptyLabel) }
        return
    }

    LazyColumn(Modifier.fillMaxSize()) {
        items(paths, key = { it }) { path ->
            Row(
                modifier = Modifier.fillMaxWidth().clickable { onOpen(path) }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = path,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (actionLabel != null && onAction != null) {
                    TextButton(onClick = { onAction(path) }) { Text(actionLabel) }
                }
            }
            HorizontalDivider()
        }
    }
}

@Composable
private fun TrashList(
    state: LibraryUiState,
    onRestore: (Long, Boolean) -> Unit,
    onPurge: (Long) -> Unit,
) {
    if (state.trash.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("[ TRASH IS EMPTY ]") }
        return
    }

    LazyColumn(Modifier.fillMaxSize()) {
        items(state.trash, key = { it.id }) { entry ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(entry.originalPath, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        text = (if (entry.isDir) "DIR" else "${entry.sizeBytes ?: 0} B") +
                            " · " + formatUnix(entry.trashedAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = { onRestore(entry.id, false) }) { Text("RESTORE") }
                TextButton(onClick = { onPurge(entry.id) }) { Text("DELETE") }
            }
            HorizontalDivider()
        }
    }
}

@Composable
private fun VersionsTab(
    state: LibraryUiState,
    path: String,
    onPathChange: (String) -> Unit,
    onLoad: () -> Unit,
    onRestore: (Long) -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = path,
                onValueChange = onPathChange,
                label = { Text("File path") },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onLoad) { Text("LOAD") }
        }

        if (state.versionsPath != null && state.versions.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("[ NO VERSIONS ]")
            }
            return@Column
        }

        LazyColumn(Modifier.fillMaxSize()) {
            items(state.versions, key = { it.id }) { version ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("v${version.version} · ${version.sizeBytes} B")
                        Text(
                            text = formatUnix(version.createdAt),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    TextButton(onClick = { onRestore(version.id) }) { Text("RESTORE") }
                }
                HorizontalDivider()
            }
        }
    }
}
