package com.sonicstarsolutions.rustyfiles.app.ui.browse

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sonicstarsolutions.rustyfiles.app.ui.components.ActionSheetAction
import com.sonicstarsolutions.rustyfiles.app.ui.components.Banner
import com.sonicstarsolutions.rustyfiles.app.ui.components.BannerKind
import com.sonicstarsolutions.rustyfiles.app.ui.components.FileTileKind
import com.sonicstarsolutions.rustyfiles.app.ui.components.FilesTopBar
import com.sonicstarsolutions.rustyfiles.app.ui.components.FoundryActionSheet
import com.sonicstarsolutions.rustyfiles.app.ui.components.FoundryButton
import com.sonicstarsolutions.rustyfiles.app.ui.components.FoundryConfirmDialog
import com.sonicstarsolutions.rustyfiles.app.ui.components.FoundryEmptyState
import com.sonicstarsolutions.rustyfiles.app.ui.components.FoundryFormDialog
import com.sonicstarsolutions.rustyfiles.app.ui.components.FoundryIconButton
import com.sonicstarsolutions.rustyfiles.app.ui.components.FoundryTextField
import com.sonicstarsolutions.rustyfiles.app.ui.components.LedgerGroupHeader
import com.sonicstarsolutions.rustyfiles.app.ui.components.LedgerRow
import com.sonicstarsolutions.rustyfiles.app.ui.components.LoadMoreFooter
import com.sonicstarsolutions.rustyfiles.app.ui.components.OverflowMenuItem
import com.sonicstarsolutions.rustyfiles.app.ui.components.PourLine
import com.sonicstarsolutions.rustyfiles.app.ui.components.PourSpinner
import com.sonicstarsolutions.rustyfiles.app.ui.components.PourState
import com.sonicstarsolutions.rustyfiles.app.ui.components.SectionLabel
import com.sonicstarsolutions.rustyfiles.app.ui.components.SkeletonLedger
import com.sonicstarsolutions.rustyfiles.app.ui.components.UploadTicker
import com.sonicstarsolutions.rustyfiles.app.ui.components.entryMeta
import com.sonicstarsolutions.rustyfiles.app.ui.components.highlightMatch
import com.sonicstarsolutions.rustyfiles.app.ui.components.parentDirectory
import com.sonicstarsolutions.rustyfiles.app.ui.components.searchMeta
import com.sonicstarsolutions.rustyfiles.app.ui.components.tileKindFor
import com.sonicstarsolutions.rustyfiles.app.ui.theme.FoundryIcons
import com.sonicstarsolutions.rustyfiles.app.ui.theme.FoundryTheme
import com.sonicstarsolutions.rustyfiles.app.ui.theme.fabCutShape
import com.sonicstarsolutions.rustyfiles.app.util.copyToUploadCache
import com.sonicstarsolutions.rustyfiles.shared.data.UploadState
import com.sonicstarsolutions.rustyfiles.shared.data.UploadTask
import com.sonicstarsolutions.rustyfiles.shared.domain.FileKinds
import com.sonicstarsolutions.rustyfiles.shared.network.dto.FileEntryDto
import com.sonicstarsolutions.rustyfiles.shared.network.dto.SearchHitDto
import com.sonicstarsolutions.rustyfiles.shared.presentation.browse.Breadcrumb
import com.sonicstarsolutions.rustyfiles.shared.presentation.browse.BrowseUiState
import kotlinx.coroutines.launch

/** Bottom clearance so the Android Upload FAB never covers the final ledger row's actions. */
private val fabListClearance = 88.dp

@Composable
fun BrowseRoute(
    viewModel: BrowseViewModel,
    isTablet: Boolean,
    onDisconnect: () -> Unit,
    onOpenTransfers: () -> Unit,
    onOpenVersions: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val viewer by viewModel.viewer.collectAsStateWithLifecycle()
    val uploads by viewModel.uploads.collectAsStateWithLifecycle()
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                val paths = uris.mapNotNull { uri -> copyToUploadCache(context, uri) }
                if (paths.isNotEmpty()) viewModel.enqueueUploads(paths)
            }
        }
    }

    // The shared holder is created before login; reload once the browse screen
    // becomes visible so the pre-login "not connected" state is replaced.
    LaunchedEffect(Unit) { viewModel.refresh() }

    when (val screen = viewer) {
        is ViewerScreen.Editor -> EditorScreen(
            screen = screen,
            onContentChange = viewModel::updateEditorContent,
            onSave = viewModel::saveEditor,
            onReload = viewModel::reloadEditor,
            onBack = viewModel::closeViewer,
            modifier = modifier,
        )
        is ViewerScreen.Image -> ImagePreviewScreen(
            screen = screen,
            isFavourite = screen.path in favorites,
            onToggleFavourite = { viewModel.toggleFavorite(screen.path) },
            onDownload = { viewModel.downloadPath(screen.path) },
            onRetry = viewModel::retryImage,
            onBack = viewModel::closeViewer,
            modifier = modifier,
        )
        is ViewerScreen.Media -> MediaScreen(
            screen = screen,
            onDownload = { viewModel.downloadPath(screen.path) },
            onRetry = viewModel::retryMedia,
            onRefreshMediaUrl = viewModel::refreshMediaUrl,
            onPlaybackReady = viewModel::onMediaPlaybackReady,
            onBack = viewModel::closeViewer,
            modifier = modifier,
            isTablet = isTablet,
        )
        null -> BrowseScreen(
            state = state,
            uploads = uploads,
            favorites = favorites,
            isTablet = isTablet,
            onPickUpload = { picker.launch(arrayOf("*/*")) },
            onEntryClick = viewModel::onEntryClick,
            onOpen = viewModel::open,
            onUp = viewModel::up,
            onRefresh = viewModel::refresh,
            onLoadMore = viewModel::loadMore,
            onSearchQueryChange = viewModel::onSearchQueryChange,
            onClearSearch = viewModel::clearSearch,
            onRetrySearch = viewModel::retrySearch,
            onOpenTransfers = onOpenTransfers,
            onDisconnect = onDisconnect,
            onCreateDirectory = viewModel::createDirectory,
            onRename = viewModel::rename,
            onDelete = viewModel::delete,
            onDownload = viewModel::download,
            onDownloadArchive = viewModel::downloadArchive,
            onExtract = viewModel::extractArchive,
            onOpenExternally = viewModel::openExternally,
            onToggleFavorite = viewModel::toggleFavorite,
            onOpenVersions = onOpenVersions,
            modifier = modifier,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowseScreen(
    state: BrowseUiState,
    uploads: List<UploadTask>,
    favorites: List<String>,
    isTablet: Boolean,
    onPickUpload: () -> Unit,
    onEntryClick: (FileEntryDto) -> Unit,
    onOpen: (String) -> Unit,
    onUp: () -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onClearSearch: () -> Unit,
    onRetrySearch: () -> Unit,
    onOpenTransfers: () -> Unit,
    onDisconnect: () -> Unit,
    onCreateDirectory: (String) -> Unit,
    onRename: (String, String) -> Unit,
    onDelete: (String) -> Unit,
    onDownload: (FileEntryDto) -> Unit,
    onDownloadArchive: (FileEntryDto) -> Unit,
    onExtract: (FileEntryDto) -> Unit,
    onOpenExternally: (FileEntryDto) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onOpenVersions: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FoundryTheme.colors
    val horizontal = if (isTablet) 28.dp else 16.dp
    val favouriteSet = remember(favorites) { favorites.toSet() }

    var overflowOpen by remember { mutableStateOf(false) }
    var showNewFolder by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<FileEntryDto?>(null) }
    var deleteTarget by remember { mutableStateOf<FileEntryDto?>(null) }
    var sheetTarget by remember { mutableStateOf<FileEntryDto?>(null) }
    var showDisconnectConfirm by remember { mutableStateOf(false) }
    var externalOpenTarget by remember { mutableStateOf<FileEntryDto?>(null) }

    val query = state.searchQuery.trim()
    val inSearch = query.isNotEmpty()
    val handleEntryClick: (FileEntryDto) -> Unit = { entry ->
        if (FileKinds.isDocument(entry)) {
            externalOpenTarget = entry
        } else {
            onEntryClick(entry)
        }
    }
    val overlayOpen = overflowOpen || showNewFolder || renameTarget != null || deleteTarget != null ||
        sheetTarget != null || showDisconnectConfirm

    val view = LocalView.current
    val keyboardController = LocalSoftwareKeyboardController.current
    BackHandler(enabled = inSearch) {
        val imeVisible = ViewCompat.getRootWindowInsets(view)
            ?.isVisible(WindowInsetsCompat.Type.ime()) == true
        if (imeVisible) {
            keyboardController?.hide()
        } else {
            onClearSearch()
        }
    }
    BackHandler(enabled = !inSearch && state.path.isNotBlank()) {
        val imeVisible = ViewCompat.getRootWindowInsets(view)
            ?.isVisible(WindowInsetsCompat.Type.ime()) == true
        if (imeVisible) {
            keyboardController?.hide()
        } else {
            onUp()
        }
    }

    // Ticker: only when there is active/failed work and the list or search has results.
    val uploadingNow = uploads.filter { it.state == UploadState.UPLOADING || it.state == UploadState.QUEUED }
    val failedNow = uploads.filter { it.state == UploadState.FAILED }
    val tickerTask = uploadingNow.firstOrNull() ?: failedNow.firstOrNull()
    val hasResults = if (inSearch) {
        !state.searching && !state.searchResults.isNullOrEmpty()
    } else {
        state.items.isNotEmpty()
    }
    val showTicker = tickerTask != null && hasResults && !state.loading && state.error == null
    val showFab = !state.loading &&
        state.error == null &&
        !inSearch &&
        state.items.isNotEmpty() &&
        state.nextCursor == null &&
        !overlayOpen

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.ground),
    ) {
        Column(Modifier.fillMaxSize()) {
            FilesTopBar(
                title = "Files",
                isTablet = isTablet,
                onNewFolder = { showNewFolder = true },
                overflowExpanded = overflowOpen,
                onOverflowClick = { overflowOpen = true },
                onOverflowDismiss = { overflowOpen = false },
                backVisible = state.path.isNotBlank(),
                onBack = {
                    if (inSearch) onClearSearch() else onUp()
                },
                backContentDescription = if (inSearch) "Clear search" else "Go up one folder",
                overflowItems = listOf(
                    OverflowMenuItem(
                        label = "Refresh folder",
                        icon = FoundryIcons.Refresh,
                        onClick = onRefresh,
                    ),
                    OverflowMenuItem(
                        label = "Disconnect server",
                        icon = FoundryIcons.LinkOff,
                        danger = true,
                        dividerBefore = true,
                        onClick = { showDisconnectConfirm = true },
                    ),
                ),
            )

            // Breadcrumb rail
            Breadcrumbs(
                crumbs = state.breadcrumbs,
                currentPath = state.path,
                onOpen = onOpen,
                modifier = Modifier.padding(horizontal = if (isTablet) 22.dp else 10.dp),
            )

            // Search field
            FoundryTextField(
                value = state.searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = "Search files and folders",
                leadingIcon = FoundryIcons.Search,
                height = 48.dp,
                radius = 10.dp,
                textStyle = FoundryTheme.type.body.copy(fontSize = 15.sp, color = colors.ink),
                contentDescription = "Search files and folders",
                imeAction = ImeAction.Search,
                trailing = if (state.searchQuery.isNotEmpty()) {
                    {
                        FoundryIconButton(
                            icon = FoundryIcons.Close,
                            contentDescription = "Clear search",
                            onClick = onClearSearch,
                            tint = colors.inkSecondary,
                            size = 48.dp,
                            iconSize = 19.dp,
                        )
                    }
                } else {
                    null
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = horizontal, vertical = 2.dp),
            )

            // Ticker slot
            if (showTicker && tickerTask != null) {
                UploadTicker(
                    filename = tickerTask.filename,
                    progress = tickerTask.progress,
                    state = if (tickerTask.state == UploadState.FAILED) PourState.Failed else PourState.Uploading,
                    onClick = onOpenTransfers,
                    modifier = Modifier.padding(horizontal = if (isTablet) 12.dp else 0.dp),
                )
            }

            // Body
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                if (inSearch) {
                    SearchBody(
                        state = state,
                        query = query,
                        isTablet = isTablet,
                        favourites = favouriteSet,
                        onEntryClick = handleEntryClick,
                        onRetrySearch = onRetrySearch,
                        onClearSearch = onClearSearch,
                        onOpenSheet = { sheetTarget = it },
                    )
                } else {
                    PullToRefreshBox(
                        isRefreshing = state.loading && state.items.isNotEmpty(),
                        onRefresh = onRefresh,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        BrowseBody(
                            state = state,
                            isTablet = isTablet,
                            favourites = favouriteSet,
                            onEntryClick = handleEntryClick,
                            onLoadMore = onLoadMore,
                            onRefresh = onRefresh,
                            onPickUpload = onPickUpload,
                            onOpenSheet = { sheetTarget = it },
                        )
                    }
                }
            }
        }

        if (showFab) {
            UploadFab(
                onClick = onPickUpload,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 20.dp, bottom = 18.dp),
            )
        }
    }

    // Overflow's Disconnect confirm
    if (showDisconnectConfirm) {
        FoundryConfirmDialog(
            title = "Disconnect server?",
            body = "The stored token will be removed from this device. Your files on the server are not changed.",
            confirmLabel = "Disconnect",
            danger = true,
            onConfirm = {
                showDisconnectConfirm = false
                onDisconnect()
            },
            onDismiss = { showDisconnectConfirm = false },
        )
    }

    // External viewer confirmation
    externalOpenTarget?.let { target ->
        FoundryConfirmDialog(
            title = "Open in another app?",
            body = "${target.name} will be downloaded to this device and opened in an app outside RustyFiles. That app may access the file.",
            confirmLabel = "Open externally",
            onConfirm = {
                externalOpenTarget = null
                onOpenExternally(target)
            },
            onDismiss = { externalOpenTarget = null },
        )
    }

    // New folder dialog
    if (showNewFolder) {
        val location = if (state.path.isBlank()) "Root" else "/${state.path.trimStart('/')}"
        FoundryFormDialog(
            title = "New folder",
            description = "Creates a folder inside $location.",
            initialValue = "",
            placeholder = "Folder name",
            confirmLabel = "Create folder",
            onDismiss = { showNewFolder = false },
            onConfirm = { name ->
                showNewFolder = false
                onCreateDirectory(name)
            },
            validate = { trimmed ->
                when {
                    trimmed.isEmpty() -> null
                    trimmed.contains('/') -> "Folder names can't contain /."
                    state.items.any { it.name.equals(trimmed, ignoreCase = true) } ->
                        "\"$trimmed\" already exists in this folder."
                    else -> null
                }
            },
        )
    }

    // Rename dialog
    renameTarget?.let { target ->
        FoundryFormDialog(
            title = "Rename",
            description = "Currently at /${target.path.trimStart('/')}.",
            initialValue = target.name,
            placeholder = "New name",
            confirmLabel = "Rename",
            onDismiss = { renameTarget = null },
            onConfirm = { name ->
                renameTarget = null
                val parent = parentDirectory(target.path)
                val destination = if (parent.isEmpty()) name else "$parent/$name"
                if (destination != target.path) onRename(target.path, destination)
            },
            validate = { trimmed ->
                when {
                    trimmed.isEmpty() -> null
                    trimmed.contains('/') -> "Names can't contain /."
                    state.items.any { it.path != target.path && it.name.equals(trimmed, ignoreCase = true) } ->
                        "\"$trimmed\" already exists in this folder."
                    else -> null
                }
            },
        )
    }

    // Move to trash confirm
    deleteTarget?.let { target ->
        FoundryConfirmDialog(
            title = "Move to trash?",
            body = "/${target.path.trimStart('/')} can be restored from Library → Trash.",
            confirmLabel = "Move to trash",
            danger = true,
            onConfirm = {
                deleteTarget = null
                onDelete(target.path)
            },
            onDismiss = { deleteTarget = null },
        )
    }

    // Capability-driven action sheet
    sheetTarget?.let { entry ->
        val isFav = entry.path in favouriteSet
        val actions = buildActionSheetActions(
            entry = entry,
            isFavourite = isFav,
            onOpen = { onEntryClick(entry) },
            onDownload = { onDownload(entry) },
            onDownloadArchive = { onDownloadArchive(entry) },
            onExtract = { onExtract(entry) },
            onOpenExternally = { externalOpenTarget = entry },
            onRename = { renameTarget = entry },
            onToggleFavourite = { onToggleFavorite(entry.path) },
            onOpenVersions = { onOpenVersions(entry.path) },
            onMoveToTrash = { deleteTarget = entry },
        )
        FoundryActionSheet(
            entry = entry,
            isFavourite = isFav,
            actions = actions,
            isTablet = isTablet,
            onDismiss = { sheetTarget = null },
        )
    }
}

private fun buildActionSheetActions(
    entry: FileEntryDto,
    isFavourite: Boolean,
    onOpen: () -> Unit,
    onDownload: () -> Unit,
    onDownloadArchive: () -> Unit,
    onExtract: () -> Unit,
    onOpenExternally: () -> Unit,
    onRename: () -> Unit,
    onToggleFavourite: () -> Unit,
    onOpenVersions: () -> Unit,
    onMoveToTrash: () -> Unit,
): List<ActionSheetAction> {
    val actions = mutableListOf<ActionSheetAction>()
    // 1. Primary open / play — capability-driven
    when {
        entry.isDir -> actions += ActionSheetAction(
            label = "Open folder",
            icon = FoundryIcons.FolderOpen,
            primary = true,
            onClick = onOpen,
        )
        FileKinds.isText(entry) -> actions += ActionSheetAction(
            label = "Open in editor",
            icon = FoundryIcons.Description,
            sublabel = "Edit text and save with conflict check",
            primary = true,
            onClick = onOpen,
        )
        FileKinds.isImage(entry) -> actions += ActionSheetAction(
            label = "Preview image",
            icon = FoundryIcons.Image,
            sublabel = "Open full-screen viewer",
            primary = true,
            onClick = onOpen,
        )
        FileKinds.isVideo(entry) -> actions += ActionSheetAction(
            label = "Play video",
            icon = FoundryIcons.Movie,
            sublabel = "Signed HLS stream in the native player",
            primary = true,
            onClick = onOpen,
        )
        FileKinds.isAudio(entry) -> actions += ActionSheetAction(
            label = "Play audio",
            icon = FoundryIcons.MusicNote,
            sublabel = "Signed media URL in the native player",
            primary = true,
            onClick = onOpen,
        )
        FileKinds.isDocument(entry) -> actions += ActionSheetAction(
            label = "Open externally",
            icon = FoundryIcons.ArrowForward,
            sublabel = "Download and open in a document app",
            primary = true,
            onClick = onOpenExternally,
        )
    }
    // 2. Transfer / archive
    if (entry.isDir) {
        actions += ActionSheetAction(
            label = "Download ZIP",
            icon = FoundryIcons.FolderZip,
            sublabel = "Stream this folder as a ZIP archive",
            onClick = onDownloadArchive,
        )
    } else {
        actions += ActionSheetAction(
            label = "Download",
            icon = FoundryIcons.Download,
            sublabel = "Save a copy to this device",
            onClick = onDownload,
        )
        if (!FileKinds.isDocument(entry)) {
            actions += ActionSheetAction(
                label = "Open externally",
                icon = FoundryIcons.ArrowForward,
                sublabel = "Download a copy and open it in another app",
                onClick = onOpenExternally,
            )
        }
        if (FileKinds.isExtractableArchive(entry)) {
            actions += ActionSheetAction(
                label = "Extract here",
                icon = FoundryIcons.Unarchive,
                sublabel = "Unpack next to this archive on the server",
                onClick = onExtract,
            )
        }
    }
    // 3. Organize
    actions += ActionSheetAction(
        label = "Rename",
        icon = FoundryIcons.Edit,
        sublabel = if (entry.isDir) "Rename this folder and its contents" else "Change this file name",
        onClick = onRename,
    )
    // 4. Library
    actions += ActionSheetAction(
        label = if (isFavourite) "Remove from favourites" else "Add to favourites",
        icon = if (isFavourite) FoundryIcons.StarFill else FoundryIcons.Star,
        sublabel = if (isFavourite) "Remove from Library → Favourites" else "Pin to Library → Favourites",
        onClick = onToggleFavourite,
    )
    if (!entry.isDir) {
        actions += ActionSheetAction(
            label = "Version history",
            icon = FoundryIcons.History,
            sublabel = "View and restore earlier copies",
            onClick = onOpenVersions,
        )
    }
    // 5. Destructive
    actions += ActionSheetAction(
        label = "Move to Trash",
        icon = FoundryIcons.Delete,
        sublabel = "Restorable from Library → Trash",
        destructive = true,
        dividerBefore = true,
        onClick = onMoveToTrash,
    )
    return actions
}

@Composable
private fun Breadcrumbs(
    crumbs: List<Breadcrumb>,
    currentPath: String,
    onOpen: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FoundryTheme.colors
    val type = FoundryTheme.type
    val scroll = rememberScrollState()
    LaunchedEffect(currentPath) { scroll.animateScrollTo(scroll.maxValue) }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(scroll),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        crumbs.forEachIndexed { index, crumb ->
            val isCurrent = index == crumbs.lastIndex
            Box(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = !isCurrent, role = Role.Button) { onOpen(crumb.path) }
                    .padding(horizontal = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = crumb.name.uppercase(),
                    style = type.monoLabel.copy(
                        color = if (isCurrent) colors.accent else colors.inkSecondary,
                        fontSize = 10.5.sp,
                        letterSpacing = 0.9.sp,
                    ),
                    maxLines = 1,
                )
            }
            if (!isCurrent) {
                Text(
                    text = "/",
                    style = type.monoMeta.copy(color = colors.inkTertiary),
                    modifier = Modifier.padding(horizontal = 1.dp),
                )
            }
        }
    }
}

@Composable
private fun UploadFab(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = FoundryTheme.colors
    val density = androidx.compose.ui.platform.LocalDensity.current
    val shape = remember(density) {
        with(density) { fabCutShape(radiusPx = 15.dp.toPx(), cutPx = 13.dp.toPx()) }
    }
    Row(
        modifier = modifier
            .height(56.dp)
            .shadow(elevation = 12.dp, shape = shape, clip = false)
            .clip(shape)
            .background(colors.accent, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = 16.dp, end = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = FoundryIcons.Upload,
            contentDescription = null,
            tint = colors.onAccent,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(9.dp))
        Text(
            text = "Upload",
            style = FoundryTheme.type.button.copy(color = colors.onAccent),
            maxLines = 1,
        )
    }
}

@Composable
private fun BrowseBody(
    state: BrowseUiState,
    isTablet: Boolean,
    favourites: Set<String>,
    onEntryClick: (FileEntryDto) -> Unit,
    onLoadMore: () -> Unit,
    onRefresh: () -> Unit,
    onPickUpload: () -> Unit,
    onOpenSheet: (FileEntryDto) -> Unit,
) {
    val colors = FoundryTheme.colors
    val horizontal = if (isTablet) 28.dp else 16.dp
    val rowMinHeight = if (isTablet) 72.dp else 68.dp

    when {
        state.loading -> {
            SkeletonLedger(
                rows = if (isTablet) 8 else 6,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        state.error != null && state.items.isEmpty() -> {
            val error = state.error
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                FoundryEmptyState(
                    icon = FoundryIcons.Error,
                    title = "Couldn't load this folder",
                    body = "$error Check your connection or server, then try again.",
                    actionLabel = "Try again",
                    onAction = onRefresh,
                    iconTint = colors.danger,
                    iconBackground = colors.danger.copy(alpha = if (colors.isDark) 0.15f else 0.10f),
                    modifier = Modifier.padding(top = 24.dp),
                )
            }
        }
        state.items.isEmpty() -> {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                FoundryEmptyState(
                    icon = FoundryIcons.FolderOpen,
                    title = "This folder is empty",
                    body = "Upload a file here and it will show up in this list. Subfolders appear after they are created on the server.",
                    actionLabel = "Upload a file",
                    onAction = onPickUpload,
                    modifier = Modifier.padding(top = 24.dp),
                )
            }
        }
        else -> {
            val dirs = state.items.filter { it.isDir }
            val files = state.items.filter { !it.isDir }
            val hasMore = state.nextCursor != null

            val offlineError = state.error
            Column(Modifier.fillMaxSize()) {
                if (offlineError != null) {
                    val detail = offlineError.removeSuffix(" (showing cached files)")
                    Banner(
                        kind = BannerKind.Warning,
                        title = "Offline — showing cached files",
                        body = "This is the cached listing from this device.",
                        detail = detail,
                        actionLabel = "Retry",
                        onAction = onRefresh,
                        modifier = Modifier.padding(horizontal = horizontal, vertical = 6.dp),
                    )
                }
                if (isTablet) {
                    Box(Modifier.fillMaxWidth().weight(1f)) {
                        if (dirs.isEmpty()) {
                            FilesPane(
                                files = files,
                                state = state,
                                favourites = favourites,
                                rowMinHeight = rowMinHeight,
                                horizontal = 0.dp,
                                hasMore = false,
                                onEntryClick = onEntryClick,
                                onLoadMore = onLoadMore,
                                onOpenSheet = onOpenSheet,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Row(
                                modifier = Modifier.fillMaxSize().padding(horizontal = 28.dp),
                                horizontalArrangement = Arrangement.spacedBy(26.dp),
                            ) {
                                LazyColumn(Modifier.weight(1f)) {
                                    item {
                                        LedgerGroupHeader(
                                            label = "FOLDERS · ${dirs.size}",
                                            trailing = "TAP TO OPEN",
                                            modifier = Modifier.padding(horizontal = 0.dp, vertical = 0.dp),
                                        )
                                    }
                                    items(dirs, key = { it.path }) { entry ->
                                        BrowseRow(
                                            entry = entry,
                                            isFavourite = entry.path in favourites,
                                            rowMinHeight = rowMinHeight,
                                            onClick = { onEntryClick(entry) },
                                            onMenuClick = { onOpenSheet(entry) },
                                        )
                                    }
                                }
                                FilesPane(
                                    files = files,
                                    state = state,
                                    favourites = favourites,
                                    rowMinHeight = rowMinHeight,
                                    horizontal = 0.dp,
                                    hasMore = false,
                                    onEntryClick = onEntryClick,
                                    onLoadMore = onLoadMore,
                                    onOpenSheet = onOpenSheet,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                    if (hasMore) {
                        LoadMoreFooter(
                            loading = state.loadingMore,
                            onClick = onLoadMore,
                            modifier = Modifier.padding(horizontal = 28.dp),
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            bottom = if (hasMore) 0.dp else fabListClearance,
                        ),
                    ) {
                        if (dirs.isNotEmpty()) {
                            item(key = "hdr-folders") {
                                LedgerGroupHeader(
                                    label = "FOLDERS · ${dirs.size}",
                                    trailing = "TAP TO OPEN",
                                )
                            }
                            items(dirs, key = { it.path }) { entry ->
                                BrowseRow(
                                    entry = entry,
                                    isFavourite = entry.path in favourites,
                                    rowMinHeight = rowMinHeight,
                                    onClick = { onEntryClick(entry) },
                                    onMenuClick = { onOpenSheet(entry) },
                                )
                            }
                        }
                        if (files.isNotEmpty()) {
                            item(key = "hdr-files") {
                                LedgerGroupHeader(
                                    label = "FILES · ${files.size}",
                                    trailing = "NAME · SIZE",
                                )
                            }
                            items(files, key = { it.path }) { entry ->
                                BrowseRow(
                                    entry = entry,
                                    isFavourite = entry.path in favourites,
                                    rowMinHeight = rowMinHeight,
                                    onClick = { onEntryClick(entry) },
                                    onMenuClick = { onOpenSheet(entry) },
                                )
                            }
                        }
                        if (hasMore) {
                            item(key = "load-more") {
                                LoadMoreFooter(
                                    loading = state.loadingMore,
                                    onClick = onLoadMore,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FilesPane(
    files: List<FileEntryDto>,
    state: BrowseUiState,
    favourites: Set<String>,
    rowMinHeight: androidx.compose.ui.unit.Dp,
    horizontal: androidx.compose.ui.unit.Dp,
    hasMore: Boolean,
    onEntryClick: (FileEntryDto) -> Unit,
    onLoadMore: () -> Unit,
    onOpenSheet: (FileEntryDto) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            bottom = if (state.nextCursor == null) fabListClearance else 0.dp,
        ),
    ) {
        item(key = "hdr-files") {
            LedgerGroupHeader(
                label = "FILES · ${files.size}",
                trailing = "NAME · SIZE",
                modifier = Modifier.padding(horizontal = horizontal, vertical = 0.dp),
            )
        }
        items(files, key = { it.path }) { entry ->
            BrowseRow(
                entry = entry,
                isFavourite = entry.path in favourites,
                rowMinHeight = rowMinHeight,
                onClick = { onEntryClick(entry) },
                onMenuClick = { onOpenSheet(entry) },
            )
        }
    }
}

@Composable
private fun BrowseRow(
    entry: FileEntryDto,
    isFavourite: Boolean,
    rowMinHeight: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit,
    onMenuClick: () -> Unit,
) {
    LedgerRow(
        kind = tileKindFor(entry),
        title = entry.name,
        meta = entryMeta(entry),
        isFavourite = isFavourite,
        showChevron = entry.isDir,
        onClick = onClick,
        onMenuClick = onMenuClick,
        menuDescription = "Actions for ${entry.name}",
        minHeight = rowMinHeight,
    )
}

@Composable
private fun SearchBody(
    state: BrowseUiState,
    query: String,
    isTablet: Boolean,
    favourites: Set<String>,
    onEntryClick: (FileEntryDto) -> Unit,
    onRetrySearch: () -> Unit,
    onClearSearch: () -> Unit,
    onOpenSheet: (FileEntryDto) -> Unit,
) {
    val colors = FoundryTheme.colors
    val type = FoundryTheme.type
    val horizontal = if (isTablet) 28.dp else 16.dp
    val rowMinHeight = if (isTablet) 72.dp else 68.dp
    val results = state.searchResults.orEmpty()

    val searchingState = state.searching || (state.searchResults == null && state.error == null)

    if (searchingState) {
        Column(Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = horizontal, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PourSpinner(size = 14.dp, strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Searching for “$query”…",
                    style = type.monoMeta.copy(color = colors.inkSecondary),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            SkeletonLedger(rows = 4, compact = true)
        }
        return
    }

    val searchError = state.error
    if (searchError != null && state.searchResults == null) {
        FoundryEmptyState(
            icon = FoundryIcons.Error,
            title = "Couldn't search right now",
            body = searchError,
            actionLabel = "Try again",
            onAction = onRetrySearch,
            secondaryActionLabel = "Clear search",
            onSecondaryAction = onClearSearch,
            iconTint = colors.danger,
            iconBackground = colors.danger.copy(alpha = if (colors.isDark) 0.15f else 0.10f),
            modifier = Modifier.padding(top = 24.dp),
        )
        return
    }

    if (results.isEmpty()) {
        FoundryEmptyState(
            icon = FoundryIcons.Search,
            title = "No matches for “$query”",
            body = "Try a different name, or clear the search to browse this folder.",
            actionLabel = "Clear search",
            onAction = onClearSearch,
            modifier = Modifier.padding(top = 24.dp),
        )
        return
    }

    val header: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = horizontal, end = horizontal, top = 12.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SectionLabel(
                text = "RESULTS · ${if (state.searchTotal > 0) state.searchTotal else results.size}",
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(12.dp))
            SectionLabel(
                text = "FOR “${query.uppercase()}”",
                color = colors.inkTertiary,
            )
        }
    }

    val errorBanner: @Composable () -> Unit = {
        if (searchError != null) {
            Banner(
                kind = BannerKind.Error,
                title = "Search failed",
                body = searchError,
                actionLabel = "Try again",
                onAction = onRetrySearch,
                modifier = Modifier.padding(horizontal = horizontal, vertical = 6.dp),
            )
        }
    }

    if (isTablet) {
        Column(Modifier.fillMaxSize()) {
            header()
            errorBanner()
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(26.dp),
                contentPadding = PaddingValues(horizontal = 28.dp, vertical = 2.dp),
            ) {
                gridItems(results, key = { it.path }) { hit ->
                    SearchResultRow(
                        hit = hit,
                        query = query,
                        favourites = favourites,
                        rowMinHeight = rowMinHeight,
                        onEntryClick = onEntryClick,
                        onOpenSheet = onOpenSheet,
                    )
                }
            }
        }
    } else {
        LazyColumn(Modifier.fillMaxSize()) {
            item(key = "results-header") { header() }
            if (searchError != null) {
                item(key = "results-error") { errorBanner() }
            }
            items(results, key = { it.path }) { hit ->
                SearchResultRow(
                    hit = hit,
                    query = query,
                    favourites = favourites,
                    rowMinHeight = rowMinHeight,
                    onEntryClick = onEntryClick,
                    onOpenSheet = onOpenSheet,
                )
            }
        }
    }
}

@Composable
private fun SearchResultRow(
    hit: SearchHitDto,
    query: String,
    favourites: Set<String>,
    rowMinHeight: androidx.compose.ui.unit.Dp,
    onEntryClick: (FileEntryDto) -> Unit,
    onOpenSheet: (FileEntryDto) -> Unit,
) {
    val entry = hit.toEntry()
    LedgerRow(
        kind = tileKindFor(entry),
        title = hit.name,
        titleAnnotated = highlightMatch(hit.name, query),
        meta = searchMeta(entry),
        metaAnnotated = highlightMatch(searchMeta(entry), query),
        isFavourite = entry.path in favourites,
        showChevron = entry.isDir,
        onClick = { onEntryClick(entry) },
        onMenuClick = { onOpenSheet(entry) },
        menuDescription = "Actions for ${hit.name}",
        minHeight = rowMinHeight,
    )
}

private fun SearchHitDto.toEntry(): FileEntryDto = FileEntryDto(
    name = name,
    path = path,
    isDir = isDir,
    size = size,
    modified = modified,
    mimeType = mimeType,
    extension = extension,
)
