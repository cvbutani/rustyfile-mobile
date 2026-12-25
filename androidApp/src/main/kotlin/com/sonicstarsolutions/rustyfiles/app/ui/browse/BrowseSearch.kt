package com.sonicstarsolutions.rustyfiles.app.ui.browse

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import com.sonicstarsolutions.rustyfiles.app.ui.components.TypeTile
import com.sonicstarsolutions.rustyfiles.app.ui.theme.TileShape
import com.sonicstarsolutions.rustyfiles.shared.domain.SearchScope
import com.sonicstarsolutions.rustyfiles.shared.domain.SnippetSegment
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sonicstarsolutions.rustyfiles.app.ui.components.Banner
import com.sonicstarsolutions.rustyfiles.app.ui.components.BannerKind
import com.sonicstarsolutions.rustyfiles.app.ui.components.FoundryEmptyState
import com.sonicstarsolutions.rustyfiles.app.ui.components.LedgerRow
import com.sonicstarsolutions.rustyfiles.app.ui.components.PourSpinner
import com.sonicstarsolutions.rustyfiles.app.ui.components.SectionLabel
import com.sonicstarsolutions.rustyfiles.app.ui.components.SkeletonLedger
import com.sonicstarsolutions.rustyfiles.app.ui.components.highlightMatch
import com.sonicstarsolutions.rustyfiles.app.ui.components.searchMeta
import com.sonicstarsolutions.rustyfiles.app.ui.components.tileKindFor
import com.sonicstarsolutions.rustyfiles.app.ui.theme.FoundryIcons
import com.sonicstarsolutions.rustyfiles.app.ui.theme.FoundryTheme
import com.sonicstarsolutions.rustyfiles.shared.network.dto.FileEntryDto
import com.sonicstarsolutions.rustyfiles.shared.network.dto.SearchHitDto
import com.sonicstarsolutions.rustyfiles.shared.presentation.browse.BrowseUiState

@Composable
internal fun SearchBody(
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
            body = if (state.searchScope == SearchScope.NAMES) {
                "Try a different name, turn on Search inside files, or clear the search."
            } else {
                "Try different words, or clear the search to browse this folder."
            },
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
    val colors = FoundryTheme.colors
    val segments = flattenSnippet(hit.snippetSegments)
    val snippet = if (segments.isEmpty()) {
        null
    } else {
        buildAnnotatedString {
            segments.forEach { segment ->
                if (segment.highlighted) {
                    withStyle(SpanStyle(color = colors.accent, background = colors.accentTint)) {
                        append(segment.text)
                    }
                } else {
                    append(segment.text)
                }
            }
        }
    }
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
        secondMetaAnnotated = snippet,
        leading = {
            Thumbnail(entry, Modifier.size(36.dp).clip(TileShape)) { TypeTile(tileKindFor(entry)) }
        },
    )
}

/** A snippet is a slice of a file; its line breaks and indentation would waste the two lines. */
internal fun flattenSnippet(segments: List<SnippetSegment>): List<SnippetSegment> =
    segments.map { it.copy(text = it.text.replace(Regex("\\s+"), " ")) }

private fun SearchHitDto.toEntry(): FileEntryDto = FileEntryDto(
    name = name,
    path = path,
    isDir = isDir,
    size = size,
    modified = modified,
    mimeType = mimeType,
    extension = extension,
)
