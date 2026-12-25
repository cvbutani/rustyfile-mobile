package com.sonicstarsolutions.rustyfiles.app.upload

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sonicstarsolutions.rustyfiles.app.bulk.count
import com.sonicstarsolutions.rustyfiles.app.ui.components.FoundryNameConflictDialog
import com.sonicstarsolutions.rustyfiles.app.ui.components.FoundryReportDialog
import com.sonicstarsolutions.rustyfiles.shared.data.UploadConflict
import com.sonicstarsolutions.rustyfiles.shared.data.UploadTask

/** Asks Replace / Keep both / Skip for one taken name at a time. */
@Composable
fun UploadConflictPrompt(intake: UploadIntake, uploads: List<UploadTask>) {
    val staged by intake.stagedConflicts.collectAsStateWithLifecycle()
    val folders by intake.folderConflicts.collectAsStateWithLifecycle()
    val report by intake.report.collectAsStateWithLifecycle()
    report?.let {
        FoundryReportDialog(title = it.title, body = it.body, onDismiss = intake::dismissReport)
        return
    }
    folders.firstOrNull()?.let { folder ->
        val names = folder.taken.sorted()
        key(folder.folder.id) {
            FoundryNameConflictDialog(
                filename = names.first().substringAfterLast('/'),
                folder = "/${folder.folder.destination.trimStart('/')}",
                othersWaiting = 0,
                message = "${count(names.size, "file")} in ${folder.folder.name} already there, " +
                    "for example ${names.first()}. Your choice applies to all of them.",
                onReplace = { intake.resolveFolder(folder, UploadConflict.REPLACE) },
                onKeepBoth = { intake.resolveFolder(folder, UploadConflict.RENAME) },
                onSkip = { intake.resolveFolder(folder, null) },
            )
        }
        return
    }
    val conflicts: List<NameConflict> = staged +
        uploads.filter { it.isNameConflict }
            .map { NameConflict.Queued(it.id, it.filename, it.destination) }
    val current = conflicts.firstOrNull() ?: return

    fun resolve(choice: ConflictChoice, applyToAll: Boolean) {
        intake.resolve(if (applyToAll) conflicts else listOf(current), choice)
    }

    key(current) {
        FoundryNameConflictDialog(
            filename = current.filename,
            folder = "/${current.destination.trimStart('/')}",
            othersWaiting = conflicts.size - 1,
            onReplace = { resolve(UploadConflict.REPLACE, it) },
            onKeepBoth = { resolve(UploadConflict.RENAME, it) },
            onSkip = { resolve(null, it) },
        )
    }
}
