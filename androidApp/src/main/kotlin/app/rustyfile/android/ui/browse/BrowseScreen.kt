package app.rustyfile.android.ui.browse

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.rustyfile.android.util.copyToUploadCache
import app.rustyfile.shared.data.UploadTask
import app.rustyfile.shared.domain.FileKinds
import app.rustyfile.shared.network.dto.FileEntryDto
import app.rustyfile.shared.network.dto.SearchHitDto
import app.rustyfile.shared.presentation.browse.Breadcrumb
import app.rustyfile.shared.presentation.browse.BrowseUiState
import kotlinx.coroutines.launch

@Composable
fun BrowseRoute(
    viewModel: BrowseViewModel,
    onDisconnect: () -> Unit,
    onOpenLibrary: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val viewer by viewModel.viewer.collectAsStateWithLifecycle()
    val notice by viewModel.notice.collectAsStateWithLifecycle()
    val uploads by viewModel.uploads.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                copyToUploadCache(context, uri)?.let(viewModel::enqueueUpload)
            }
        }
    }

    BackHandler(enabled = viewer != null) { viewModel.closeViewer() }

    // The shared holder is created before login; reload once the browse screen
    // becomes visible so the pre-login "not connected" state is replaced.
    LaunchedEffect(Unit) { viewModel.refresh() }

    when (val screen = viewer) {
        is ViewerScreen.Editor -> EditorScreen(
            screen = screen,
            onContentChange = viewModel::updateEditorContent,
            onSave = viewModel::saveEditor,
            onBack = viewModel::closeViewer,
            modifier = modifier,
        )
        is ViewerScreen.Image -> ImagePreviewScreen(
            screen = screen,
            onBack = viewModel::closeViewer,
            modifier = modifier,
        )
        is ViewerScreen.Media -> MediaScreen(
            screen = screen,
            onBack = viewModel::closeViewer,
            modifier = modifier,
        )
        null -> BrowseScreen(
            state = state,
            notice = notice,
            uploads = uploads,
            onPickUpload = { picker.launch(arrayOf("*/*")) },
            onEntryClick = viewModel::onEntryClick,
            onOpen = viewModel::open,
            onUp = viewModel::up,
            onRefresh = viewModel::refresh,
            onLoadMore = viewModel::loadMore,
            onSearchQueryChange = viewModel::onSearchQueryChange,
            onClearSearch = viewModel::clearSearch,
            onDismissNotice = viewModel::clearNotice,
            onDisconnect = onDisconnect,
            onOpenLibrary = onOpenLibrary,
            onCreateDirectory = viewModel::createDirectory,
            onRename = viewModel::rename,
            onDelete = viewModel::delete,
            onDownload = viewModel::download,
            onDownloadArchive = viewModel::downloadArchive,
            onExtract = viewModel::extractArchive,
            modifier = modifier,
        )
    }
}

@Composable
fun BrowseScreen(
    state: BrowseUiState,
    notice: String?,
    uploads: List<UploadTask>,
    onPickUpload: () -> Unit,
    onEntryClick: (FileEntryDto) -> Unit,
    onOpen: (String) -> Unit,
    onUp: () -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onClearSearch: () -> Unit,
    onDismissNotice: () -> Unit,
    onDisconnect: () -> Unit,
    onOpenLibrary: () -> Unit,
    onCreateDirectory: (String) -> Unit,
    onRename: (String, String) -> Unit,
    onDelete: (String) -> Unit,
    onDownload: (FileEntryDto) -> Unit,
    onDownloadArchive: (FileEntryDto) -> Unit,
    onExtract: (FileEntryDto) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showNewDirectory by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<FileEntryDto?>(null) }
    var deleteTarget by remember { mutableStateOf<FileEntryDto?>(null) }

    Scaffold(modifier = modifier.fillMaxSize()) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onUp, enabled = state.path.isNotBlank()) { Text("UP") }
                TextButton(onClick = onRefresh) { Text("REFRESH") }
                TextButton(onClick = onPickUpload) { Text("UPLOAD") }
                TextButton(onClick = { showNewDirectory = true }) { Text("NEW DIR") }
                TextButton(onClick = onOpenLibrary) { Text("LIBRARY") }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onDisconnect) { Text("DISCONNECT") }
            }

            Breadcrumbs(state.breadcrumbs, onOpen)

            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = { Text("Search files…") },
                singleLine = true,
                trailingIcon = {
                    if (state.searchQuery.isNotEmpty()) {
                        TextButton(onClick = onClearSearch) { Text("X") }
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            )

            if (notice != null) {
                Surface(color = MaterialTheme.colorScheme.secondaryContainer) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = notice,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = onDismissNotice) { Text("OK") }
                    }
                }
            }

            if (uploads.isNotEmpty()) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
                    uploads.take(3).forEach { task ->
                        Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = task.filename,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = "${(task.progress * 100).toInt()}%",
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            }
                            LinearProgressIndicator(
                                progress = { task.progress },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            task.error?.let { error ->
                                Text(
                                    text = error,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }

            state.error?.let { error ->
                Text(
                    text = error,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }

            when {
                state.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                state.isSearching -> SearchResults(
                    results = state.searchResults.orEmpty(),
                    searching = state.searching,
                    onEntryClick = onEntryClick,
                    onRename = { renameTarget = it },
                    onDelete = { deleteTarget = it },
                    onDownload = onDownload,
                    onDownloadArchive = onDownloadArchive,
                    onExtract = onExtract,
                )
                else -> Listing(
                    items = state.items,
                    loadingMore = state.loadingMore,
                    hasMore = state.nextCursor != null,
                    onLoadMore = onLoadMore,
                    onEntryClick = onEntryClick,
                    onRename = { renameTarget = it },
                    onDelete = { deleteTarget = it },
                    onDownload = onDownload,
                    onDownloadArchive = onDownloadArchive,
                    onExtract = onExtract,
                )
            }
        }
    }

    if (showNewDirectory) {
        NameDialog(
            title = "New directory",
            label = "Directory name",
            initial = "",
            confirmLabel = "CREATE",
            onDismiss = { showNewDirectory = false },
            onConfirm = { name ->
                showNewDirectory = false
                onCreateDirectory(name)
            },
        )
    }

    renameTarget?.let { target ->
        NameDialog(
            title = "Rename",
            label = "New name",
            initial = target.name,
            confirmLabel = "RENAME",
            onDismiss = { renameTarget = null },
            onConfirm = { name ->
                renameTarget = null
                val parent = target.path.substringBeforeLast('/', "")
                val destination = if (parent.isEmpty()) name else "$parent/$name"
                if (destination != target.path) onRename(target.path, destination)
            },
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Move to trash?") },
            text = { Text("${target.path} can be restored from the Library's Trash tab.") },
            confirmButton = {
                TextButton(onClick = {
                    deleteTarget = null
                    onDelete(target.path)
                }) { Text("DELETE") }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("CANCEL") }
            },
        )
    }
}

@Composable
private fun NameDialog(
    title: String,
    label: String,
    initial: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var value by remember(initial) { mutableStateOf(initial) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                label = { Text(label) },
                singleLine = true,
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(value.trim()) },
                enabled = value.isNotBlank(),
            ) { Text(confirmLabel) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("CANCEL") }
        },
    )
}

@Composable
private fun Breadcrumbs(crumbs: List<Breadcrumb>, onOpen: (String) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        crumbs.forEachIndexed { index, crumb ->
            TextButton(onClick = { onOpen(crumb.path) }) {
                Text(crumb.name.uppercase(), maxLines = 1)
            }
            if (index != crumbs.lastIndex) {
                Text("/", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun Listing(
    items: List<FileEntryDto>,
    loadingMore: Boolean,
    hasMore: Boolean,
    onLoadMore: () -> Unit,
    onEntryClick: (FileEntryDto) -> Unit,
    onRename: (FileEntryDto) -> Unit,
    onDelete: (FileEntryDto) -> Unit,
    onDownload: (FileEntryDto) -> Unit,
    onDownloadArchive: (FileEntryDto) -> Unit,
    onExtract: (FileEntryDto) -> Unit,
) {
    if (items.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("[ EMPTY DIRECTORY ]", style = MaterialTheme.typography.bodyMedium)
        }
        return
    }

    LazyColumn(Modifier.fillMaxSize()) {
        items(items, key = { it.path }) { entry ->
            EntryRow(
                name = entry.name,
                isDir = entry.isDir,
                size = entry.size,
                subtitle = entry.mimeType,
                onClick = { onEntryClick(entry) },
                onRename = { onRename(entry) },
                onDelete = { onDelete(entry) },
                onDownload = { onDownload(entry) },
                onDownloadZip = { onDownloadArchive(entry) },
                onExtract = if (FileKinds.isExtractableArchive(entry)) {
                    { onExtract(entry) }
                } else {
                    null
                },
            )
        }
        if (hasMore) {
            item {
                TextButton(
                    onClick = onLoadMore,
                    enabled = !loadingMore,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (loadingMore) "LOADING…" else "LOAD MORE")
                }
            }
        }
    }
}

@Composable
private fun SearchResults(
    results: List<SearchHitDto>,
    searching: Boolean,
    onEntryClick: (FileEntryDto) -> Unit,
    onRename: (FileEntryDto) -> Unit,
    onDelete: (FileEntryDto) -> Unit,
    onDownload: (FileEntryDto) -> Unit,
    onDownloadArchive: (FileEntryDto) -> Unit,
    onExtract: (FileEntryDto) -> Unit,
) {
    if (searching && results.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }
    if (results.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("[ NO RESULTS ]", style = MaterialTheme.typography.bodyMedium)
        }
        return
    }

    LazyColumn(Modifier.fillMaxSize()) {
        items(results, key = { it.path }) { hit ->
            val entry = FileEntryDto(
                name = hit.name,
                path = hit.path,
                isDir = hit.isDir,
                size = hit.size,
                modified = hit.modified,
                mimeType = hit.mimeType,
                extension = hit.extension,
            )
            EntryRow(
                name = hit.name,
                isDir = hit.isDir,
                size = hit.size,
                subtitle = hit.path,
                onClick = { onEntryClick(entry) },
                onRename = { onRename(entry) },
                onDelete = { onDelete(entry) },
                onDownload = { onDownload(entry) },
                onDownloadZip = { onDownloadArchive(entry) },
                onExtract = if (FileKinds.isExtractableArchive(entry)) {
                    { onExtract(entry) }
                } else {
                    null
                },
            )
        }
    }
}

@Composable
private fun EntryRow(
    name: String,
    isDir: Boolean,
    size: Long,
    subtitle: String?,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onDownload: () -> Unit,
    onDownloadZip: () -> Unit,
    onExtract: (() -> Unit)?,
) {
    var menuOpen by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 16.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = if (isDir) "DIR" else "FILE",
            fontFamily = FontFamily.Monospace,
            style = MaterialTheme.typography.labelSmall,
            color = if (isDir) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(48.dp),
        )
        Column(Modifier.weight(1f)) {
            Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (!isDir) {
            Text(
                text = formatBytes(size),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Box {
            TextButton(onClick = { menuOpen = true }) { Text("⋮") }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                DropdownMenuItem(
                    text = { Text("Rename") },
                    onClick = { menuOpen = false; onRename() },
                )
                DropdownMenuItem(
                    text = { Text("Delete") },
                    onClick = { menuOpen = false; onDelete() },
                )
                if (!isDir) {
                    DropdownMenuItem(
                        text = { Text("Download") },
                        onClick = { menuOpen = false; onDownload() },
                    )
                }
                if (isDir) {
                    DropdownMenuItem(
                        text = { Text("Download ZIP") },
                        onClick = { menuOpen = false; onDownloadZip() },
                    )
                }
                if (onExtract != null) {
                    DropdownMenuItem(
                        text = { Text("Extract here") },
                        onClick = { menuOpen = false; onExtract() },
                    )
                }
            }
        }
    }
    HorizontalDivider()
}

private fun formatBytes(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val units = listOf("KB", "MB", "GB", "TB")
    var value = bytes.toDouble()
    var unit = -1
    do {
        value /= 1024
        unit++
    } while (value >= 1024 && unit < units.lastIndex)
    return "${if (value >= 10) value.toInt() else String.format("%.1f", value)} ${units[unit]}"
}
