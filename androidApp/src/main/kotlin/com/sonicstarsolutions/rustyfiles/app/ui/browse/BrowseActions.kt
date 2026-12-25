package com.sonicstarsolutions.rustyfiles.app.ui.browse

import com.sonicstarsolutions.rustyfiles.app.ui.components.ActionSheetAction
import com.sonicstarsolutions.rustyfiles.app.ui.theme.FoundryIcons
import com.sonicstarsolutions.rustyfiles.shared.domain.FileKinds
import com.sonicstarsolutions.rustyfiles.shared.network.dto.FileEntryDto

internal fun buildActionSheetActions(
    entry: FileEntryDto,
    isFavourite: Boolean,
    onOpen: () -> Unit,
    onDownload: () -> Unit,
    onDownloadArchive: () -> Unit,
    onExtract: () -> Unit,
    onOpenExternally: () -> Unit,
    onRename: () -> Unit,
    onMove: () -> Unit,
    onToggleFavourite: () -> Unit,
    onOpenVersions: () -> Unit,
    onOpenDetails: () -> Unit,
    onMoveToTrash: () -> Unit,
    onCopy: () -> Unit,
    onDuplicate: () -> Unit,
    onShare: () -> Unit,
    /** Null where there is no selection mode, as in search results. */
    onSelect: (() -> Unit)?,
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
    actions += ActionSheetAction(
        label = "Move",
        icon = FoundryIcons.FolderOpen,
        sublabel = "Choose another folder",
        onClick = onMove,
    )
    actions += ActionSheetAction(
        label = "Copy",
        icon = FoundryIcons.Copy,
        sublabel = "Copy to another folder",
        onClick = onCopy,
    )
    actions += ActionSheetAction(
        label = "Duplicate",
        icon = FoundryIcons.Copy,
        sublabel = "Copy beside the original under a new name",
        onClick = onDuplicate,
    )
    if (onSelect != null) {
        actions += ActionSheetAction(
            label = "Select",
            icon = FoundryIcons.CheckCircle,
            sublabel = "Act on several items",
            onClick = onSelect,
        )
    }
    actions += ActionSheetAction(
        label = "Share link",
        icon = FoundryIcons.Copy,
        sublabel = "Anyone with the link can view and download",
        onClick = onShare,
    )
    // 4. Library
    actions += ActionSheetAction(
        label = if (isFavourite) "Remove from favourites" else "Add to favourites",
        icon = if (isFavourite) FoundryIcons.StarFill else FoundryIcons.Star,
        sublabel = if (isFavourite) "Remove from Library → Favourites" else "Pin to Library → Favourites",
        onClick = onToggleFavourite,
    )
    actions += ActionSheetAction(
        label = "Tags and comments",
        icon = FoundryIcons.Description,
        sublabel = "Label it, or leave a note",
        onClick = onOpenDetails,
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
