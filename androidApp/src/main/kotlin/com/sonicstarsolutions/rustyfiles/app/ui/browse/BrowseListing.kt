package com.sonicstarsolutions.rustyfiles.app.ui.browse

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import com.sonicstarsolutions.rustyfiles.app.ui.components.TypeTile
import com.sonicstarsolutions.rustyfiles.app.ui.theme.TileShape
import androidx.compose.ui.unit.dp
import com.sonicstarsolutions.rustyfiles.app.ui.components.Banner
import com.sonicstarsolutions.rustyfiles.app.ui.components.BannerKind
import com.sonicstarsolutions.rustyfiles.app.ui.components.FoundryEmptyState
import com.sonicstarsolutions.rustyfiles.app.ui.components.LedgerGroupHeader
import com.sonicstarsolutions.rustyfiles.app.ui.components.LedgerRow
import com.sonicstarsolutions.rustyfiles.app.ui.components.LoadMoreFooter
import com.sonicstarsolutions.rustyfiles.app.ui.components.SkeletonLedger
import com.sonicstarsolutions.rustyfiles.app.ui.components.entryMeta
import com.sonicstarsolutions.rustyfiles.app.ui.components.tileKindFor
import com.sonicstarsolutions.rustyfiles.app.ui.theme.FoundryIcons
import com.sonicstarsolutions.rustyfiles.app.ui.theme.FoundryTheme
import com.sonicstarsolutions.rustyfiles.shared.network.dto.FileEntryDto
import com.sonicstarsolutions.rustyfiles.shared.presentation.browse.BrowseUiState

/** Bottom clearance so the Android Upload FAB never covers the final ledger row's actions. */
private val fabListClearance = 88.dp

@Composable
internal fun BrowseBody(
    state: BrowseUiState,
    isTablet: Boolean,
    favourites: Set<String>,
    onEntryClick: (FileEntryDto) -> Unit,
    onLoadMore: () -> Unit,
    onRefresh: () -> Unit,
    onPickUpload: () -> Unit,
    onOpenSheet: (FileEntryDto) -> Unit,
    gridView: Boolean,
    selection: Set<String>,
    onSelect: (FileEntryDto) -> Unit,
) {
    // Hoisted so the list/grid toggle can hand the first visible item over.
    val listState = remember(state.path, state.sort) { LazyListState() }
    val folderState = remember(state.path, state.sort) { LazyListState() }
    val gridState = remember(state.path, state.sort) { LazyGridState() }
    var shownAsGrid by remember { mutableStateOf(gridView) }
    LaunchedEffect(gridView) {
        if (shownAsGrid == gridView) return@LaunchedEffect
        shownAsGrid = gridView
        val folders = state.items.count { it.isDir }
        val layout = ListingLayout(folders, state.items.size - folders)
        if (gridView) {
            val item = if (isTablet) {
                layout.itemAtFilesPane(listState.firstVisibleItemIndex)
            } else {
                layout.itemAtList(listState.firstVisibleItemIndex)
            }
            gridState.scrollToItem(item)
        } else {
            val item = gridState.firstVisibleItemIndex
            if (isTablet) {
                listState.scrollToItem(layout.filesPaneIndexOf(item))
                folderState.scrollToItem(layout.folderPaneIndexOf(item))
            } else {
                listState.scrollToItem(layout.listIndexOf(item))
            }
        }
    }
    val selecting = selection.isNotEmpty()
    val row: @Composable (FileEntryDto) -> Unit = { entry ->
        BrowseRow(
            entry = entry,
            isFavourite = entry.path in favourites,
            rowMinHeight = if (isTablet) 72.dp else 68.dp,
            onClick = { if (selecting) onSelect(entry) else onEntryClick(entry) },
            onMenuClick = if (selecting) null else ({ onOpenSheet(entry) }),
            onLongClick = { onSelect(entry) },
            selected = if (selecting) entry.path in selection else null,
        )
    }

    val colors = FoundryTheme.colors
    val horizontal = if (isTablet) 28.dp else 16.dp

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
        state.items.isEmpty() && state.onlyPaths != null && state.nextCursor == null -> {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                FoundryEmptyState(
                    icon = FoundryIcons.FolderOpen,
                    title = "Nothing here has this tag",
                    body = "Choose another tag, or Any tag, to see the folder.",
                    modifier = Modifier.padding(top = 24.dp),
                )
            }
        }
        state.items.isEmpty() && state.onlyPaths == null -> {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                FoundryEmptyState(
                    icon = FoundryIcons.FolderOpen,
                    title = "This folder is empty",
                    body = "Upload files or a whole folder here and they will show up in this list.",
                    actionLabel = "Upload",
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
                if (gridView) {
                    BrowseGrid(
                        state = state,
                        favourites = favourites,
                        horizontal = horizontal,
                        bottomClearance = if (hasMore) 0.dp else fabListClearance,
                        onEntryClick = onEntryClick,
                        onLoadMore = onLoadMore,
                        onOpenSheet = onOpenSheet,
                        gridState = gridState,
                        selection = selection,
                        onSelect = onSelect,
                    )
                } else if (isTablet) {
                    Box(Modifier.fillMaxWidth().weight(1f)) {
                        if (dirs.isEmpty()) {
                            FilesPane(files, state, listState, row, Modifier.fillMaxSize())
                        } else {
                            Row(
                                modifier = Modifier.fillMaxSize().padding(horizontal = 28.dp),
                                horizontalArrangement = Arrangement.spacedBy(26.dp),
                            ) {
                                LazyColumn(Modifier.weight(1f), state = folderState) {
                                    item {
                                        LedgerGroupHeader(
                                            label = "FOLDERS · ${dirs.size}",
                                            trailing = "TAP TO OPEN",
                                            modifier = Modifier.padding(horizontal = 0.dp, vertical = 0.dp),
                                        )
                                    }
                                    items(dirs, key = { it.path }) { row(it) }
                                }
                                FilesPane(files, state, listState, row, Modifier.weight(1f))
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
                        state = listState,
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
                            items(dirs, key = { it.path }) { row(it) }
                        }
                        if (files.isNotEmpty()) {
                            item(key = "hdr-files") {
                                LedgerGroupHeader(
                                    label = "FILES · ${files.size}",
                                    trailing = "BY ${sortFieldLabel(state.sort.field).uppercase()}",
                                )
                            }
                            items(files, key = { it.path }) { row(it) }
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
    listState: LazyListState,
    row: @Composable (FileEntryDto) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier,
        state = listState,
        contentPadding = PaddingValues(
            bottom = if (state.nextCursor == null) fabListClearance else 0.dp,
        ),
    ) {
        item(key = "hdr-files") {
            LedgerGroupHeader(
                label = "FILES · ${files.size}",
                trailing = "BY ${sortFieldLabel(state.sort.field).uppercase()}",
                modifier = Modifier.padding(horizontal = 0.dp, vertical = 0.dp),
            )
        }
        items(files, key = { it.path }) { row(it) }
    }
}

@Composable
private fun BrowseRow(
    entry: FileEntryDto,
    isFavourite: Boolean,
    rowMinHeight: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit,
    onMenuClick: (() -> Unit)?,
    onLongClick: () -> Unit,
    selected: Boolean?,
) {
    LedgerRow(
        kind = tileKindFor(entry),
        title = entry.name,
        meta = entryMeta(entry),
        isFavourite = isFavourite,
        showChevron = entry.isDir && selected == null,
        onClick = onClick,
        onMenuClick = onMenuClick,
        onLongClick = onLongClick,
        selected = selected,
        menuDescription = "Actions for ${entry.name}",
        minHeight = rowMinHeight,
        leading = {
            Thumbnail(entry, Modifier.size(36.dp).clip(TileShape)) { TypeTile(tileKindFor(entry)) }
        },
    )
}
