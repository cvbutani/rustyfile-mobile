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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.sonicstarsolutions.rustyfiles.app.ui.components.FilesTopBar
import com.sonicstarsolutions.rustyfiles.app.ui.components.FoundryIconButton
import com.sonicstarsolutions.rustyfiles.app.ui.components.FoundryTextField
import com.sonicstarsolutions.rustyfiles.app.ui.components.PourState
import com.sonicstarsolutions.rustyfiles.app.ui.components.UploadTicker
import com.sonicstarsolutions.rustyfiles.app.ui.theme.FoundryIcons
import com.sonicstarsolutions.rustyfiles.app.ui.theme.FoundryTheme
import com.sonicstarsolutions.rustyfiles.app.util.copyToUploadCache
import com.sonicstarsolutions.rustyfiles.shared.data.UploadState
import com.sonicstarsolutions.rustyfiles.shared.data.UploadTask
import com.sonicstarsolutions.rustyfiles.shared.domain.FileKinds
import com.sonicstarsolutions.rustyfiles.shared.network.dto.FileEntryDto
import com.sonicstarsolutions.rustyfiles.shared.presentation.browse.BrowseUiState
import kotlinx.coroutines.launch

@Composable
fun BrowseRoute(
    viewModel: BrowseViewModel,
    isTablet: Boolean,
    onOpenSettings: () -> Unit,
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
    modifier: Modifier = Modifier,
) {
    val colors = FoundryTheme.colors
    val horizontal = if (isTablet) 28.dp else 16.dp
    val favouriteSet = remember(favorites) { favorites.toSet() }

    val dialogs = remember { BrowseDialogState() }

    val query = state.searchQuery.trim()
    val inSearch = query.isNotEmpty()
    val handleEntryClick: (FileEntryDto) -> Unit = { entry ->
        if (FileKinds.isDocument(entry)) {
            dialogs.externalOpenTarget = entry
        } else {
            onEntryClick(entry)
        }
    }
    val overlayOpen = dialogs.showNewFolder || dialogs.renameTarget != null || dialogs.deleteTarget != null ||
        dialogs.sheetTarget != null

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
                            state = state,
                            isTablet = isTablet,
                            favourites = favouriteSet,
                            onEntryClick = handleEntryClick,
                            onLoadMore = onLoadMore,
                            onRefresh = onRefresh,
                            onPickUpload = onPickUpload,
                            onOpenSheet = { dialogs.sheetTarget = it },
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

    BrowseDialogs(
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
    )
}
