package com.sonicstarsolutions.rustyfiles.app.bulk

import com.sonicstarsolutions.rustyfiles.shared.data.BulkConflict
import com.sonicstarsolutions.rustyfiles.shared.data.BulkOutcome
import com.sonicstarsolutions.rustyfiles.shared.data.PathBulkResult
import com.sonicstarsolutions.rustyfiles.shared.network.dto.FileEntryDto
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class FileBulkKind(val running: String, val done: String) {
    MOVE("Moving", "Moved"),
    COPY("Copying", "Copied"),
    DUPLICATE("Duplicating", "Duplicated"),
    TRASH("Moving to trash", "Moved to trash"),
}

/** Items refused because their name is taken, waiting for Replace / Keep both / Skip. */
data class FileBulkConflict(
    val kind: FileBulkKind,
    val entries: List<FileEntryDto>,
    val destination: String,
    val canReplace: Boolean,
)

data class FileBulkState(
    /** Label of the operation in flight. */
    val running: String? = null,
    val conflict: FileBulkConflict? = null,
    val report: BulkReport? = null,
)

/** Copy, move and trash of several items, one operation at a time. */
class FileBulkController(
    private val scope: CoroutineScope,
    private val copy: suspend (List<String>, String, BulkConflict) -> PathBulkResult,
    private val move: suspend (List<String>, String, BulkConflict) -> PathBulkResult,
    private val trash: suspend (List<String>) -> PathBulkResult,
    private val onChanged: () -> Unit,
    private val onNotice: (String) -> Unit,
) {
    private val _state = MutableStateFlow(FileBulkState())
    val state: StateFlow<FileBulkState> = _state.asStateFlow()

    /** Changes on [reset], so a late answer is not shown after signing out. */
    private var session = 0

    /** False when another operation is still running or waiting for an answer. */
    fun run(
        kind: FileBulkKind,
        entries: List<FileEntryDto>,
        destination: String = "",
        conflict: BulkConflict = BulkConflict.FAIL,
    ): Boolean {
        val current = _state.value
        if (entries.isEmpty()) return false
        if (current.running != null || current.conflict != null) {
            onNotice("Wait for the current operation to finish")
            return false
        }
        _state.value = FileBulkState(
            running = "${kind.running} ${count(entries.size)}…",
            // A conflict retry must not drop what the first round reported.
            report = if (conflict == BulkConflict.FAIL) null else current.report,
        )
        val startedIn = session
        scope.launch {
            val paths = entries.map { it.path }
            val result = when (kind) {
                FileBulkKind.MOVE -> move(paths, destination, conflict)
                FileBulkKind.COPY -> copy(paths, destination, conflict)
                FileBulkKind.DUPLICATE -> copy(paths, destination, BulkConflict.RENAME)
                FileBulkKind.TRASH -> trash(paths)
            }
            if (startedIn != session) return@launch
            finish(kind, entries, destination, conflict, result)
        }
        return true
    }

    private fun finish(
        kind: FileBulkKind,
        entries: List<FileEntryDto>,
        destination: String,
        conflict: BulkConflict,
        result: PathBulkResult,
    ) {
        val askable = conflict == BulkConflict.FAIL && (kind == FileBulkKind.MOVE || kind == FileBulkKind.COPY)
        val takenPaths = result.items
            .filter { askable && it.outcome == BulkOutcome.FAILED && it.status == 409 }
            .mapTo(mutableSetOf()) { it.path }
        val taken = entries.filter { it.path in takenPaths }
        val problems = result.items.filter { it.outcome != BulkOutcome.DONE && it.path !in takenPaths }
        val done = result.items.count { it.outcome == BulkOutcome.DONE }

        val earlier = _state.value.report
        _state.value = FileBulkState(
            conflict = if (taken.isEmpty()) {
                null
            } else {
                FileBulkConflict(
                    kind,
                    taken,
                    destination,
                    // Only a file can replace, and an item cannot replace itself.
                    canReplace = taken.none { it.isDir || it.path.substringBeforeLast('/', "") == destination },
                )
            },
            report = if (problems.isEmpty()) {
                earlier
            } else {
                BulkReport(
                    title = "${kind.done} $done of ${result.items.size}",
                    lines = earlier?.lines.orEmpty() + problems.map { it.line() },
                    outcomeUnknown = result.outcomeUnknown || earlier?.outcomeUnknown == true,
                    error = result.error,
                )
            },
        )
        onChanged()
        if (problems.isEmpty() && done > 0) onNotice("${kind.done}: ${count(done)}")
    }

    /** A null [choice] is Skip. */
    fun resolve(choice: BulkConflict?) {
        val conflict = _state.value.conflict ?: return
        if (choice == BulkConflict.REPLACE && !conflict.canReplace) return
        _state.update { it.copy(conflict = null) }
        if (choice != null) run(conflict.kind, conflict.entries, conflict.destination, choice)
    }

    fun dismissReport() {
        _state.update { it.copy(report = null) }
    }

    fun reset() {
        session += 1
        _state.value = FileBulkState()
    }
}
