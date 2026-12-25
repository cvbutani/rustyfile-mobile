package com.sonicstarsolutions.rustyfiles.app.ui.browse

import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.sonicstarsolutions.rustyfiles.app.ui.components.FoundryActionSheet
import com.sonicstarsolutions.rustyfiles.app.ui.components.FoundryConfirmDialog
import com.sonicstarsolutions.rustyfiles.app.ui.components.FoundryFormDialog
import com.sonicstarsolutions.rustyfiles.app.ui.components.parentDirectory
import com.sonicstarsolutions.rustyfiles.shared.network.dto.FileEntryDto
import com.sonicstarsolutions.rustyfiles.shared.presentation.browse.BrowseUiState

/** Which dialog or sheet the browser currently shows. */
internal class BrowseDialogState {
    var showNewFolder by mutableStateOf(false)
    var renameTarget by mutableStateOf<FileEntryDto?>(null)
    var deleteTarget by mutableStateOf<FileEntryDto?>(null)
    var sheetTarget by mutableStateOf<FileEntryDto?>(null)
    var externalOpenTarget by mutableStateOf<FileEntryDto?>(null)
}

@Composable
internal fun BrowseDialogs(
    dialogs: BrowseDialogState,
    state: BrowseUiState,
    favouriteSet: Set<String>,
    isTablet: Boolean,
    onEntryClick: (FileEntryDto) -> Unit,
    onOpenExternally: (FileEntryDto) -> Unit,
    onCreateDirectory: (String) -> Unit,
    onRename: (String, String) -> Unit,
    onMove: (FileEntryDto) -> Unit,
    onDelete: (String) -> Unit,
    onDownload: (FileEntryDto) -> Unit,
    onDownloadArchive: (FileEntryDto) -> Unit,
    onExtract: (FileEntryDto) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onOpenVersions: (String) -> Unit,
    onOpenDetails: (String) -> Unit,
    onCopy: (FileEntryDto) -> Unit,
    onDuplicate: (FileEntryDto) -> Unit,
    onShare: (FileEntryDto) -> Unit,
    onSelect: ((FileEntryDto) -> Unit)?,
) {
    // External viewer confirmation
    dialogs.externalOpenTarget?.let { target ->
        FoundryConfirmDialog(
            title = "Open in another app?",
            body = "${target.name} will be downloaded to this device and opened in an app outside RustyFiles. That app may access the file.",
            confirmLabel = "Open externally",
            onConfirm = {
                dialogs.externalOpenTarget = null
                onOpenExternally(target)
            },
            onDismiss = { dialogs.externalOpenTarget = null },
        )
    }

    // New folder dialog
    if (dialogs.showNewFolder) {
        val location = if (state.path.isBlank()) "Root" else "/${state.path.trimStart('/')}"
        FoundryFormDialog(
            title = "New folder",
            description = "Creates a folder inside $location.",
            initialValue = "",
            placeholder = "Folder name",
            confirmLabel = "Create folder",
            onDismiss = { dialogs.showNewFolder = false },
            onConfirm = { name ->
                dialogs.showNewFolder = false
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
    dialogs.renameTarget?.let { target ->
        FoundryFormDialog(
            title = "Rename",
            description = "Currently at /${target.path.trimStart('/')}.",
            initialValue = target.name,
            placeholder = "New name",
            confirmLabel = "Rename",
            onDismiss = { dialogs.renameTarget = null },
            onConfirm = { name ->
                dialogs.renameTarget = null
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
    dialogs.deleteTarget?.let { target ->
        FoundryConfirmDialog(
            title = "Move to trash?",
            body = "/${target.path.trimStart('/')} can be restored from Library → Trash.",
            confirmLabel = "Move to trash",
            danger = true,
            onConfirm = {
                dialogs.deleteTarget = null
                onDelete(target.path)
            },
            onDismiss = { dialogs.deleteTarget = null },
        )
    }

    // Capability-driven action sheet
    dialogs.sheetTarget?.let { entry ->
        val isFav = entry.path in favouriteSet
        val actions = buildActionSheetActions(
            entry = entry,
            isFavourite = isFav,
            onOpen = { onEntryClick(entry) },
            onDownload = { onDownload(entry) },
            onDownloadArchive = { onDownloadArchive(entry) },
            onExtract = { onExtract(entry) },
            onOpenExternally = { dialogs.externalOpenTarget = entry },
            onRename = { dialogs.renameTarget = entry },
            onMove = { onMove(entry) },
            onToggleFavourite = { onToggleFavorite(entry.path) },
            onOpenVersions = { onOpenVersions(entry.path) },
            onOpenDetails = { onOpenDetails(entry.path) },
            onMoveToTrash = { dialogs.deleteTarget = entry },
            onCopy = { onCopy(entry) },
            onDuplicate = { onDuplicate(entry) },
            onShare = { onShare(entry) },
            onSelect = onSelect?.let { select -> { select(entry) } },
        )
        FoundryActionSheet(
            entry = entry,
            isFavourite = isFav,
            actions = actions,
            isTablet = isTablet,
            onDismiss = { dialogs.sheetTarget = null },
        )
    }
}
