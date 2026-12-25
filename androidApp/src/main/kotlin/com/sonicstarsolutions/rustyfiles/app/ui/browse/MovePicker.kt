package com.sonicstarsolutions.rustyfiles.app.ui.browse

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sonicstarsolutions.rustyfiles.app.bulk.count
import com.sonicstarsolutions.rustyfiles.app.ui.components.Banner
import com.sonicstarsolutions.rustyfiles.app.ui.components.BannerKind
import com.sonicstarsolutions.rustyfiles.app.ui.components.FileTileKind
import com.sonicstarsolutions.rustyfiles.app.ui.components.FoundryBottomSheet
import com.sonicstarsolutions.rustyfiles.app.ui.components.FoundryButton
import com.sonicstarsolutions.rustyfiles.app.ui.components.FoundryButtonStyle
import com.sonicstarsolutions.rustyfiles.app.ui.components.FoundryIconButton
import com.sonicstarsolutions.rustyfiles.app.ui.components.FoundryMoveConflictDialog
import com.sonicstarsolutions.rustyfiles.app.ui.components.LedgerRow
import com.sonicstarsolutions.rustyfiles.app.ui.components.PourSpinner
import com.sonicstarsolutions.rustyfiles.app.ui.components.parentDirectory
import com.sonicstarsolutions.rustyfiles.app.ui.theme.FoundryIcons
import com.sonicstarsolutions.rustyfiles.app.ui.theme.FoundryTheme
import com.sonicstarsolutions.rustyfiles.shared.data.MoveConflict
import com.sonicstarsolutions.rustyfiles.shared.network.dto.FileEntryDto

private fun canPick(state: MoveUiState, canMoveInto: (FileEntryDto, String) -> Boolean): Boolean = when {
    state.bulk.isEmpty() -> canMoveInto(state.entry, state.folder)
    // A copy may land beside its source, but never inside itself.
    state.copy -> state.bulk.none {
        it.isDir && (state.folder == it.path || state.folder.startsWith("${it.path}/"))
    }
    else -> state.bulk.all { canMoveInto(it, state.folder) }
}

@Composable
internal fun MovePicker(
    state: MoveUiState,
    canMoveInto: (FileEntryDto, String) -> Boolean,
    onBrowse: (String) -> Unit,
    onMove: (MoveConflict) -> Unit,
    onCancelConflict: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = FoundryTheme.colors
    val type = FoundryTheme.type

    val conflict = state.conflict
    if (conflict != null) {
        FoundryMoveConflictDialog(
            destination = "/${conflict.destination}",
            canReplace = conflict.canReplace,
            onReplace = { onMove(MoveConflict.REPLACE_PERMANENTLY) },
            onKeepBoth = { onMove(MoveConflict.KEEP_BOTH) },
            onCancel = onCancelConflict,
        )
        return
    }

    FoundryBottomSheet(onDismissRequest = onDismiss) {
        Text(
            text = "${if (state.copy) "Copy" else "Move"} " +
                if (state.bulk.size > 1) count(state.bulk.size) else state.entry.name,
            style = type.sheetTitle.copy(color = colors.ink),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 20.dp),
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FoundryIconButton(
                icon = FoundryIcons.ArrowBack,
                contentDescription = "Go up one folder",
                onClick = { onBrowse(parentDirectory(state.folder)) },
                enabled = state.folder.isNotEmpty() && !state.moving,
            )
            Text(
                text = if (state.folder.isEmpty()) "Root" else "/${state.folder}",
                style = type.monoMeta.copy(color = colors.inkSecondary),
                maxLines = 1,
                overflow = TextOverflow.MiddleEllipsis,
                modifier = Modifier.weight(1f),
            )
        }
        state.error?.let { error ->
            Banner(
                kind = BannerKind.Error,
                title = "Couldn't complete that",
                body = error,
                actionLabel = "Reload",
                onAction = { onBrowse(state.folder) },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            )
        }
        Box(Modifier.fillMaxWidth().heightIn(min = 120.dp, max = 360.dp)) {
            when {
                state.loading -> Box(
                    Modifier.fillMaxWidth().padding(top = 48.dp),
                    contentAlignment = Alignment.Center,
                ) { PourSpinner(size = 22.dp) }
                state.folders.isEmpty() -> Text(
                    text = "No folders here.",
                    style = type.body.copy(color = colors.inkSecondary),
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp),
                )
                else -> LazyColumn(Modifier.fillMaxWidth()) {
                    items(state.folders, key = { it.path }) { folder ->
                        LedgerRow(
                            kind = FileTileKind.Folder,
                            title = folder.name,
                            meta = "",
                            showChevron = true,
                            minHeight = 56.dp,
                            onClick = { onBrowse(folder.path) },
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.End,
        ) {
            FoundryButton(text = "Cancel", onClick = onDismiss, style = FoundryButtonStyle.Text)
            Spacer(Modifier.width(8.dp))
            FoundryButton(
                text = if (state.copy) "Copy here" else "Move here",
                onClick = { onMove(MoveConflict.FAIL) },
                loading = state.moving,
                enabled = !state.loading && canPick(state, canMoveInto),
            )
        }
    }
}
