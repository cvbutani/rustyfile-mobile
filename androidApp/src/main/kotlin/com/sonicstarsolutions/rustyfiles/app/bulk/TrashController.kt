package com.sonicstarsolutions.rustyfiles.app.bulk

import com.sonicstarsolutions.rustyfiles.shared.data.BulkOutcome
import com.sonicstarsolutions.rustyfiles.shared.data.TrashBulkResult
import com.sonicstarsolutions.rustyfiles.shared.network.dto.TrashEntryDto
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class TrashActionState(
    /** `null` when not selecting. */
    val selection: Set<Long>? = null,
    val running: String? = null,
    /** Entries whose original name is taken, waiting for Keep both or Skip. */
    val conflict: List<TrashEntryDto> = emptyList(),
    val report: BulkReport? = null,
)

/** Restoring several trash entries and emptying the trash. */
class TrashController(
    private val scope: CoroutineScope,
    private val restore: suspend (List<Long>, Boolean) -> TrashBulkResult,
    private val empty: suspend () -> TrashBulkResult,
    private val onChanged: () -> Unit,
    private val onNotice: (String) -> Unit,
) {
    private val _state = MutableStateFlow(TrashActionState())
    val state: StateFlow<TrashActionState> = _state.asStateFlow()

    private var session = 0

    fun startSelecting() {
        _state.update { it.copy(selection = emptySet()) }
    }

    fun stopSelecting() {
        _state.update { it.copy(selection = null) }
    }

    fun toggle(id: Long) {
        _state.update {
            val selection = it.selection ?: return@update it
            it.copy(selection = if (id in selection) selection - id else selection + id)
        }
    }

    fun selectAll(entries: List<TrashEntryDto>) {
        _state.update { it.copy(selection = entries.mapTo(mutableSetOf()) { entry -> entry.id }) }
    }

    /** Drops selected ids that a reload no longer lists. */
    fun prune(entries: List<TrashEntryDto>) {
        _state.update {
            val selection = it.selection ?: return@update it
            val listed = entries.mapTo(mutableSetOf()) { entry -> entry.id }
            it.copy(selection = selection.filterTo(mutableSetOf()) { id -> id in listed })
        }
    }

    fun restore(entries: List<TrashEntryDto>, rename: Boolean = false) {
        if (entries.isEmpty() || busy()) return
        val earlier = if (rename) _state.value.report else null
        _state.value = TrashActionState(running = "Restoring ${count(entries.size)}…")
        val startedIn = session
        scope.launch {
            val result = restore(entries.map { it.id }, rename)
            if (startedIn != session) return@launch
            val names = entries.associate { it.id to it.originalPath.substringAfterLast('/') }
            val taken = result.items
                .filter { !rename && it.outcome == BulkOutcome.FAILED && it.status == 409 }
                .mapTo(mutableSetOf()) { it.id }
            val problems = result.items.filter { it.outcome != BulkOutcome.DONE && it.id !in taken }
            val done = result.items.count { it.outcome == BulkOutcome.DONE }
            _state.value = TrashActionState(
                conflict = entries.filter { it.id in taken },
                report = if (problems.isEmpty()) {
                    earlier
                } else {
                    BulkReport(
                        title = "Restored $done of ${result.items.size}",
                        lines = earlier?.lines.orEmpty() + problems.map { it.line(names[it.id] ?: "Item ${it.id}") },
                        outcomeUnknown = result.outcomeUnknown || earlier?.outcomeUnknown == true,
                        error = result.error,
                    )
                },
            )
            onChanged()
            if (problems.isEmpty() && done > 0) {
                onNotice("Restored ${names.values.singleOrNull() ?: count(done)}")
            }
        }
    }

    fun keepBoth() {
        val taken = _state.value.conflict
        _state.update { it.copy(conflict = emptyList()) }
        restore(taken, rename = true)
    }

    fun skip() {
        _state.update { it.copy(conflict = emptyList()) }
    }

    fun emptyTrash() {
        if (busy()) return
        _state.value = TrashActionState(running = "Emptying trash…")
        val startedIn = session
        scope.launch {
            val result = empty()
            if (startedIn != session) return@launch
            val problems = result.items.filter { it.outcome != BulkOutcome.DONE }
            val failed = problems.isNotEmpty() || result.error != null
            _state.value = TrashActionState(
                report = if (!failed) {
                    null
                } else {
                    BulkReport(
                        title = "Couldn't empty the trash completely",
                        lines = problems.map { it.line(it.path?.substringAfterLast('/') ?: "Item ${it.id}") },
                        outcomeUnknown = result.outcomeUnknown,
                        error = result.error,
                    )
                },
            )
            onChanged()
            if (!failed) onNotice("Trash emptied")
        }
    }

    fun dismissReport() {
        _state.update { it.copy(report = null) }
    }

    fun reset() {
        session += 1
        _state.value = TrashActionState()
    }

    private fun busy() = _state.value.running != null || _state.value.conflict.isNotEmpty()
}
