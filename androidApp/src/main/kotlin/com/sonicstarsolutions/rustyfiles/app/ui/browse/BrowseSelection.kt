package com.sonicstarsolutions.rustyfiles.app.ui.browse

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.sonicstarsolutions.rustyfiles.app.bulk.FileBulkKind
import com.sonicstarsolutions.rustyfiles.app.bulk.FileBulkState
import com.sonicstarsolutions.rustyfiles.app.bulk.count
import com.sonicstarsolutions.rustyfiles.app.ui.components.FoundryBottomSheet
import com.sonicstarsolutions.rustyfiles.app.ui.components.FoundryBulkConflictDialog
import com.sonicstarsolutions.rustyfiles.app.ui.components.FoundryButton
import com.sonicstarsolutions.rustyfiles.app.ui.components.FoundryButtonStyle
import com.sonicstarsolutions.rustyfiles.app.ui.components.FoundryIconButton
import com.sonicstarsolutions.rustyfiles.app.ui.components.FoundryReportDialog
import com.sonicstarsolutions.rustyfiles.app.ui.theme.FoundryIcons
import com.sonicstarsolutions.rustyfiles.app.ui.theme.FoundryTheme
import com.sonicstarsolutions.rustyfiles.shared.data.BulkConflict

@Composable
internal fun SelectionTopBar(count: Int, onClose: () -> Unit, onSelectAll: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FoundryIconButton(icon = FoundryIcons.Close, contentDescription = "Stop selecting", onClick = onClose)
        Text(
            text = "$count selected",
            style = FoundryTheme.type.topBarTitle.copy(color = FoundryTheme.colors.ink),
            modifier = Modifier.weight(1f).padding(start = 8.dp),
        )
        FoundryButton(text = "Select all", onClick = onSelectAll, style = FoundryButtonStyle.Text)
    }
}

/** Wraps on narrow screens and at large font sizes. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SelectionActions(
    enabled: Boolean,
    onMove: () -> Unit,
    onCopy: () -> Unit,
    onDuplicate: () -> Unit,
    onTrash: () -> Unit,
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        FoundryButton("Move", onMove, style = FoundryButtonStyle.Tonal, enabled = enabled)
        FoundryButton("Copy", onCopy, style = FoundryButtonStyle.Tonal, enabled = enabled)
        FoundryButton("Duplicate", onDuplicate, style = FoundryButtonStyle.Tonal, enabled = enabled)
        FoundryButton("Trash", onTrash, style = FoundryButtonStyle.DangerText, enabled = enabled)
    }
}

@Composable
internal fun UploadSheet(onFiles: () -> Unit, onFolder: () -> Unit, onDismiss: () -> Unit) {
    FoundryBottomSheet(onDismissRequest = onDismiss) {
        FoundryButton(
            text = "Upload files",
            onClick = onFiles,
            leadingIcon = FoundryIcons.Upload,
            fillWidth = true,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
        )
        FoundryButton(
            text = "Upload a folder",
            onClick = onFolder,
            style = FoundryButtonStyle.Secondary,
            leadingIcon = FoundryIcons.Folder,
            fillWidth = true,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
        )
    }
}

@Composable
internal fun BulkDialogs(state: FileBulkState, onResolve: (BulkConflict?) -> Unit, onDismissReport: () -> Unit) {
    val conflict = state.conflict
    if (conflict != null) {
        val verb = if (conflict.kind == FileBulkKind.COPY) "copied" else "moved"
        FoundryBulkConflictDialog(
            body = "${count(conflict.entries.size)} not $verb: the name is taken in /${conflict.destination} " +
                "(for example ${conflict.entries.first().name})." +
                if (conflict.canReplace) " Replace keeps the old content as a version." else "",
            onReplace = if (conflict.canReplace) ({ onResolve(BulkConflict.REPLACE) }) else null,
            onKeepBoth = { onResolve(BulkConflict.RENAME) },
            onSkip = { onResolve(null) },
        )
    } else {
        state.report?.let { FoundryReportDialog(title = it.title, body = it.body, onDismiss = onDismissReport) }
    }
}
