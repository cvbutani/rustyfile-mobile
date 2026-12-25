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
                if (gridView) {
                    BrowseGrid(
                        state = state,
                        favourites = favourites,
                        horizontal = horizontal,
                        bottomClearance = if (hasMore) 0.dp else fabListClearance,
                        onEntryClick = onEntryClick,
                        onLoadMore = onLoadMore,
                        onOpenSheet = onOpenSheet,
                    )
                } else if (isTablet) {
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
                                    trailing = "BY ${sortFieldLabel(state.sort.field).uppercase()}",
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
                trailing = "BY ${sortFieldLabel(state.sort.field).uppercase()}",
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
        leading = {
            Thumbnail(entry, Modifier.size(36.dp).clip(TileShape)) { TypeTile(tileKindFor(entry)) }
        },
    )
}
