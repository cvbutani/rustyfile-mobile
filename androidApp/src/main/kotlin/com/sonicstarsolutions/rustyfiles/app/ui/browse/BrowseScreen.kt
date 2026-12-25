package com.sonicstarsolutions.rustyfiles.app.ui.browse

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sonicstarsolutions.rustyfiles.app.bulk.count
import com.sonicstarsolutions.rustyfiles.app.ui.components.Banner
import com.sonicstarsolutions.rustyfiles.app.ui.components.BannerKind
import com.sonicstarsolutions.rustyfiles.app.ui.components.FilesTopBar
import com.sonicstarsolutions.rustyfiles.app.ui.components.FoundryConfirmDialog
import com.sonicstarsolutions.rustyfiles.app.ui.components.FoundryIconButton
import com.sonicstarsolutions.rustyfiles.app.ui.components.FoundryTextField
import com.sonicstarsolutions.rustyfiles.app.ui.components.PourState
import com.sonicstarsolutions.rustyfiles.app.ui.components.UploadTicker
import com.sonicstarsolutions.rustyfiles.app.ui.theme.FoundryIcons
import com.sonicstarsolutions.rustyfiles.app.ui.theme.FoundryTheme
import com.sonicstarsolutions.rustyfiles.shared.data.UploadState
import com.sonicstarsolutions.rustyfiles.shared.data.UploadTask
import com.sonicstarsolutions.rustyfiles.shared.domain.FileKinds
import com.sonicstarsolutions.rustyfiles.shared.domain.FileSort
import com.sonicstarsolutions.rustyfiles.shared.domain.SearchScope
import com.sonicstarsolutions.rustyfiles.shared.network.dto.FileEntryDto
import com.sonicstarsolutions.rustyfiles.shared.presentation.annotations.AnnotationsUiState
import com.sonicstarsolutions.rustyfiles.shared.presentation.browse.BrowseUiState

@Composable
fun BrowseRoute(
    viewModel: BrowseViewModel,
    isTablet: Boolean,
    onOpenSettings: () -> Unit,
    onOpenTransfers: () -> Unit,
    onOpenVersions: (String) -> Unit,
    onShare: (FileEntryDto) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val viewer by viewModel.viewer.collectAsStateWithLifecycle()
    val uploads by viewModel.uploads.collectAsStateWithLifecycle()
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val gridView by viewModel.gridView.collectAsStateWithLifecycle()
    val moveState by viewModel.mover.state.collectAsStateWithLifecycle()

    val selection by viewModel.selection.collectAsStateWithLifecycle()
    val bulk by viewModel.bulk.state.collectAsStateWithLifecycle()
    val annotations by viewModel.annotations.state.collectAsStateWithLifecycle()
    // Tags follow renames and other people's changes.
    LaunchedEffect(state.items) { viewModel.annotations.refresh() }

    val context = LocalContext.current
    // Saved: the picker can return to a recreated process, where browsing restarts at the root.
    var pickDestination by rememberSaveable { mutableStateOf("") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) viewModel.upload(context, pickDestination, uris)
    }

    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
        if (tree != null) viewModel.uploadFolder(context, pickDestination, tree)
    }
    var uploadSheetOpen by remember { mutableStateOf(false) }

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
        null -> CompositionLocalProvider(
            LocalThumbnails provides viewModel.thumbnails,
            LocalThumbnailMemory provides viewModel.thumbnailMemory,
        ) {
            BrowseScreen(
            gridView = gridView,
            onToggleGrid = viewModel::toggleGridView,
            onSort = viewModel::setSort,
            onSearchContentChange = viewModel::setContentSearch,
            onMove = viewModel.mover::start,
            moveOpen = moveState != null,
            state = state,
            uploads = uploads,
            favorites = favorites,
            isTablet = isTablet,
            onPickUpload = {
                pickDestination = state.path
                uploadSheetOpen = true
            },
            selection = selection,
            onSelect = viewModel::toggleSelection,
            onSelectAll = viewModel::selectAll,
            onClearSelection = viewModel::clearSelection,
            onMoveSelection = viewModel::moveSelection,
            onCopySelection = viewModel::copySelection,
            onDuplicateSelection = viewModel::duplicateSelection,
            onTrashSelection = viewModel::trashSelection,
            onCopy = viewModel::copyEntry,
            onDuplicate = { viewModel.duplicate(listOf(it)) },
            bulkRunning = bulk.running,
            onEntryClick = viewModel::onEntryClick,
            onOpen = viewModel::open,
            onUp = viewModel::up,
            onRefresh = viewModel::refresh,
            onLoadMore = viewModel::loadMore,
            onSearchQueryChange = viewModel::onSearchQueryChange,
            onClearSearch = viewModel::clearSearch,
            onRetrySearch = viewModel::retrySearch,
            onOpenTransfers = onOpenTransfers,
            onOpenSettings = onOpenSettings,
            onCreateDirectory = viewModel::createDirectory,
            onRename = viewModel::rename,
            onDelete = viewModel::delete,
            onDownload = viewModel::download,
            onDownloadArchive = viewModel::downloadArchive,
            onExtract = viewModel::extractArchive,
            onOpenExternally = viewModel::openExternally,
            onToggleFavorite = viewModel::toggleFavorite,
            onOpenVersions = onOpenVersions,
            annotations = annotations,
            onFilterByTag = viewModel.annotations::setFilter,
            onOpenDetails = viewModel.annotations::open,
            onShare = onShare,
            modifier = modifier,
            )
            DetailsSheet(
                state = annotations,
                onSetTagged = viewModel.annotations::setTagged,
                onCreateTag = viewModel.annotations::createTag,
                onAddComment = viewModel.annotations::addComment,
                onEditComment = viewModel.annotations::editComment,
                onDeleteComment = viewModel.annotations::deleteComment,
                onDismiss = viewModel.annotations::close,
            )
            moveState?.let { move ->
                MovePicker(
                    state = move,
                    canMoveInto = viewModel::canMoveInto,
                    onBrowse = viewModel.mover::browse,
                    onMove = viewModel.mover::submit,
                    onCancelConflict = viewModel.mover::cancelConflict,
                    onDismiss = viewModel.mover::dismiss,
                )
            }
            if (uploadSheetOpen) {
                UploadSheet(
                    onFiles = {
                        uploadSheetOpen = false
                        picker.launch(arrayOf("*/*"))
                    },
                    onFolder = {
                        uploadSheetOpen = false
                        folderPicker.launch(null)
                    },
                    onDismiss = { uploadSheetOpen = false },
                )
            }
            BulkDialogs(bulk, onResolve = viewModel.bulk::resolve, onDismissReport = viewModel.bulk::dismissReport)
        }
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
    onOpenSettings: () -> Unit,
    onCreateDirectory: (String) -> Unit,
    onRename: (String, String) -> Unit,
    onDelete: (String) -> Unit,
    onDownload: (FileEntryDto) -> Unit,
    onDownloadArchive: (FileEntryDto) -> Unit,
    onExtract: (FileEntryDto) -> Unit,
    onOpenExternally: (FileEntryDto) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onOpenVersions: (String) -> Unit,
    onShare: (FileEntryDto) -> Unit,
    gridView: Boolean,
    onToggleGrid: () -> Unit,
    onSort: (FileSort) -> Unit,
    onSearchContentChange: (Boolean) -> Unit,
    onMove: (FileEntryDto) -> Unit,
    moveOpen: Boolean,
    selection: Set<String>,
    onSelect: (FileEntryDto) -> Unit,
    onSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
    onMoveSelection: () -> Unit,
    onCopySelection: () -> Unit,
    onDuplicateSelection: () -> Unit,
    onTrashSelection: () -> Unit,
    onCopy: (FileEntryDto) -> Unit,
    onDuplicate: (FileEntryDto) -> Unit,
    bulkRunning: String?,
    annotations: AnnotationsUiState,
    onFilterByTag: (Long?) -> Unit,
    onOpenDetails: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FoundryTheme.colors
    val horizontal = if (isTablet) 28.dp else 16.dp
    val favouriteSet = remember(favorites) { favorites.toSet() }

    val dialogs = remember { BrowseDialogState() }
    var sortSheetOpen by remember { mutableStateOf(false) }
    var tagSheetOpen by remember { mutableStateOf(false) }
    // A tag filter covers the whole folder, not only the pages loaded so far.
    LaunchedEffect(state.onlyPaths, state.nextCursor, state.loadingMore) {
        if (state.onlyPaths != null && state.nextCursor != null && !state.loadingMore && state.error == null) {
            onLoadMore()
        }
    }

    val query = state.searchQuery.trim()
    val inSearch = query.isNotEmpty()
    val selectedCount = if (inSearch) 0 else state.items.count { it.path in selection }
    val selecting = selectedCount > 0
    var confirmTrash by remember { mutableStateOf(false) }
    val handleEntryClick: (FileEntryDto) -> Unit = { entry ->
        if (FileKinds.isDocument(entry)) {
            dialogs.externalOpenTarget = entry
        } else {
            onEntryClick(entry)
        }
    }
    val overlayOpen = dialogs.showNewFolder || dialogs.renameTarget != null || dialogs.deleteTarget != null ||
        dialogs.sheetTarget != null || sortSheetOpen || moveOpen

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

    BackHandler(enabled = selecting) { onClearSelection() }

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
        !selecting &&
        state.items.isNotEmpty() &&
        state.nextCursor == null &&
        !overlayOpen

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.ground),
    ) {
        Column(Modifier.fillMaxSize()) {
            if (selecting) {
                SelectionTopBar(count = selectedCount, onClose = onClearSelection, onSelectAll = onSelectAll)
            } else {
                FilesTopBar(
                    title = "Files",
                    isTablet = isTablet,
                    onNewFolder = { dialogs.showNewFolder = true },
                    onSettings = onOpenSettings,
                    backVisible = state.path.isNotBlank(),
                    onBack = {
                        if (inSearch) onClearSearch() else onUp()
                    },
                    backContentDescription = if (inSearch) "Clear search" else "Go up one folder",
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
            }

            if (inSearch) {
                ContentSearchToggle(
                    checked = state.searchScope != SearchScope.NAMES,
                    onCheckedChange = onSearchContentChange,
                    modifier = Modifier.padding(horizontal = horizontal),
                )
            } else {
                ListingBar(
                    sort = state.sort,
                    gridView = gridView,
                    onOpenSort = { sortSheetOpen = true },
                    onToggleGrid = onToggleGrid,
                    tagLabel = annotations.tags.takeIf { it.isNotEmpty() }?.let { tags ->
                        tags.firstOrNull { it.id == annotations.filter }?.name ?: "Any tag"
                    },
                    onOpenTags = { tagSheetOpen = true },
                    modifier = Modifier.padding(horizontal = if (isTablet) 16.dp else 4.dp),
                )
            }

            bulkRunning?.let {
                Banner(
                    kind = BannerKind.Info,
                    title = it,
                    body = "Keep the app open until this finishes.",
                    modifier = Modifier.padding(horizontal = horizontal, vertical = 6.dp),
                )
            }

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
                        onOpenSheet = { dialogs.sheetTarget = it },
                    )
                } else {
                    PullToRefreshBox(
                        isRefreshing = state.loading && state.items.isNotEmpty(),
                        onRefresh = onRefresh,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        BrowseBody(
                            state = state.copy(items = state.visibleItems),
                            isTablet = isTablet,
                            favourites = favouriteSet,
                            onEntryClick = handleEntryClick,
                            onLoadMore = onLoadMore,
                            onRefresh = onRefresh,
                            onPickUpload = onPickUpload,
                            onOpenSheet = { dialogs.sheetTarget = it },
                            gridView = gridView,
                            selection = if (selecting) selection else emptySet(),
                            onSelect = onSelect,
                        )
                    }
                }
            }

            if (selecting) {
                SelectionActions(
                    enabled = bulkRunning == null,
                    onMove = onMoveSelection,
                    onCopy = onCopySelection,
                    onDuplicate = onDuplicateSelection,
                    onTrash = { confirmTrash = true },
                )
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

    if (sortSheetOpen) {
        SortSheet(
            current = state.sort,
            onSelect = {
                sortSheetOpen = false
                onSort(it)
            },
            onDismiss = { sortSheetOpen = false },
        )
    }

    if (tagSheetOpen) {
        TagFilterSheet(
            state = annotations,
            onSelect = {
                tagSheetOpen = false
                onFilterByTag(it)
            },
            onDismiss = { tagSheetOpen = false },
        )
    }

    if (confirmTrash) {
        FoundryConfirmDialog(
            title = "Move to trash?",
            body = "${count(selectedCount)} can be restored from Library → Trash.",
            confirmLabel = "Move to trash",
            danger = true,
            onConfirm = {
                confirmTrash = false
                onTrashSelection()
            },
            onDismiss = { confirmTrash = false },
        )
    }

    BrowseDialogs(
        onMove = onMove,
        onCopy = onCopy,
        onDuplicate = onDuplicate,
        onSelect = if (inSearch) null else onSelect,
        dialogs = dialogs,
        state = state,
        favouriteSet = favouriteSet,
        isTablet = isTablet,
        onEntryClick = onEntryClick,
        onOpenExternally = onOpenExternally,
        onCreateDirectory = onCreateDirectory,
        onRename = onRename,
        onDelete = onDelete,
        onDownload = onDownload,
        onDownloadArchive = onDownloadArchive,
        onExtract = onExtract,
        onToggleFavorite = onToggleFavorite,
        onOpenVersions = onOpenVersions,
        onOpenDetails = onOpenDetails,
        onShare = onShare,
    )
}
