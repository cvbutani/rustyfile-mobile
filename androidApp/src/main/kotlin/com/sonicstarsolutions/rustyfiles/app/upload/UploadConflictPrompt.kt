package com.sonicstarsolutions.rustyfiles.app.upload

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sonicstarsolutions.rustyfiles.app.ui.components.FoundryNameConflictDialog
import com.sonicstarsolutions.rustyfiles.shared.data.UploadConflict
import com.sonicstarsolutions.rustyfiles.shared.data.UploadTask

/** Asks Replace / Keep both / Skip for one taken name at a time. */
@Composable
fun UploadConflictPrompt(intake: UploadIntake, uploads: List<UploadTask>) {
    val staged by intake.stagedConflicts.collectAsStateWithLifecycle()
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
