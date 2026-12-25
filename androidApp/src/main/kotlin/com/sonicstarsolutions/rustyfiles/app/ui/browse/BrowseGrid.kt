package com.sonicstarsolutions.rustyfiles.app.ui.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sonicstarsolutions.rustyfiles.app.ui.components.FoundryIconButton
import com.sonicstarsolutions.rustyfiles.app.ui.components.LoadMoreFooter
import com.sonicstarsolutions.rustyfiles.app.ui.components.TypeTile
import com.sonicstarsolutions.rustyfiles.app.ui.components.entryMeta
import com.sonicstarsolutions.rustyfiles.app.ui.components.tileKindFor
import com.sonicstarsolutions.rustyfiles.app.ui.theme.FoundryIcons
import com.sonicstarsolutions.rustyfiles.app.ui.theme.FoundryTheme
import com.sonicstarsolutions.rustyfiles.shared.network.dto.FileEntryDto
import com.sonicstarsolutions.rustyfiles.shared.presentation.browse.BrowseUiState

/** The same listing as cells: server order, so folders come first. */
@Composable
internal fun BrowseGrid(
    state: BrowseUiState,
    favourites: Set<String>,
    horizontal: Dp,
    bottomClearance: Dp,
    onEntryClick: (FileEntryDto) -> Unit,
    onLoadMore: () -> Unit,
    onOpenSheet: (FileEntryDto) -> Unit,
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 140.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = horizontal, end = horizontal, top = 8.dp, bottom = bottomClearance),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(state.items, key = { it.path }) { entry ->
            GridCell(
                entry = entry,
                isFavourite = entry.path in favourites,
                onClick = { onEntryClick(entry) },
                onMenuClick = { onOpenSheet(entry) },
            )
        }
        if (state.nextCursor != null) {
            item(key = "load-more", span = { GridItemSpan(maxLineSpan) }) {
                LoadMoreFooter(loading = state.loadingMore, onClick = onLoadMore)
            }
        }
    }
}

@Composable
private fun GridCell(
    entry: FileEntryDto,
    isFavourite: Boolean,
    onClick: () -> Unit,
    onMenuClick: () -> Unit,
) {
    val colors = FoundryTheme.colors
    val type = FoundryTheme.type
    val shape = RoundedCornerShape(10.dp)
    Column(
        modifier = Modifier
            .clip(shape)
            .border(1.dp, colors.rule, shape)
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        Box(
            modifier = Modifier.fillMaxWidth().aspectRatio(1f).background(colors.surface),
            contentAlignment = Alignment.Center,
        ) {
            Thumbnail(entry, Modifier.fillMaxSize()) { TypeTile(tileKindFor(entry), size = 56.dp, iconSize = 30.dp) }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                Text(
                    text = entry.name,
                    style = type.rowName.copy(color = colors.ink),
                    maxLines = 1,
                    overflow = TextOverflow.MiddleEllipsis,
                )
                Text(
                    text = entryMeta(entry),
                    style = type.rowMeta.copy(color = colors.inkSecondary),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (isFavourite) {
                Icon(FoundryIcons.StarFill, "Favourite", tint = colors.accent, modifier = Modifier.size(13.dp))
            }
            FoundryIconButton(
                icon = FoundryIcons.MoreVert,
                contentDescription = "Actions for ${entry.name}",
                onClick = onMenuClick,
                tint = colors.inkSecondary,
            )
        }
    }
}
