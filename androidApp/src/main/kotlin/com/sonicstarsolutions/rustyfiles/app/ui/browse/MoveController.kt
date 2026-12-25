package com.sonicstarsolutions.rustyfiles.app.ui.browse

import com.sonicstarsolutions.rustyfiles.shared.core.AppResult
import com.sonicstarsolutions.rustyfiles.shared.core.message
import com.sonicstarsolutions.rustyfiles.shared.data.MoveConflict
import com.sonicstarsolutions.rustyfiles.shared.data.MoveResult
import com.sonicstarsolutions.rustyfiles.shared.network.dto.FileEntryDto
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The open move picker: which item, which folder is showing, and what is in the way. */
data class MoveUiState(
    val entry: FileEntryDto,
    val folder: String,
    val folders: List<FileEntryDto> = emptyList(),
    val loading: Boolean = true,
    val moving: Boolean = false,
    val error: String? = null,
    val conflict: MoveResult.Conflict? = null,
    /** Several items to copy or move; empty for the single-item move of [entry]. */
    val bulk: List<FileEntryDto> = emptyList(),
    val copy: Boolean = false,
)

class MoveController(
    private val scope: CoroutineScope,
    private val loadFolders: suspend (String) -> AppResult<List<FileEntryDto>>,
    private val move: suspend (FileEntryDto, String, MoveConflict) -> MoveResult,
    private val onMoved: (entry: FileEntryDto, destination: String) -> Unit,
    private val onAbandoned: (String) -> Unit,
    private val onBulkPicked: (entries: List<FileEntryDto>, folder: String, copy: Boolean) -> Unit =
        { _, _, _ -> },
) {
    private val _state = MutableStateFlow<MoveUiState?>(null)
    val state: StateFlow<MoveUiState?> = _state.asStateFlow()

    private var listing: Job? = null

    /** Changes whenever the picker opens or closes, so a late move result cannot touch a new one. */
    private var session = 0

    fun start(entry: FileEntryDto) {
        session += 1
        show(MoveUiState(entry, entry.path.substringBeforeLast('/', "")))
    }

    /** Picks a folder for several items; the caller does the copy or move. */
    fun startBulk(entries: List<FileEntryDto>, copy: Boolean) {
        val first = entries.firstOrNull() ?: return
        session += 1
        show(MoveUiState(first, first.path.substringBeforeLast('/', ""), bulk = entries, copy = copy))
    }

    fun browse(folder: String) {
        val current = _state.value ?: return
        if (current.moving) return
        show(MoveUiState(current.entry, folder, bulk = current.bulk, copy = current.copy))
    }

    private fun show(next: MoveUiState) {
        listing?.cancel()
        _state.value = next
        listing = scope.launch {
            val result = loadFolders(next.folder)
            _state.update { current ->
                if (current == null || current.folder != next.folder) return@update current
                when (result) {
                    is AppResult.Success -> current.copy(
                        loading = false,
                        // A folder cannot be moved into itself, so it is not offered.
                        folders = result.value.filter { folder ->
                            folder.path != current.entry.path && current.bulk.none { it.path == folder.path }
                        },
                    )
                    is AppResult.Failure -> current.copy(loading = false, error = result.error.message())
                }
            }
        }
    }

    fun submit(conflict: MoveConflict = MoveConflict.FAIL) {
        val current = _state.value ?: return
        if (current.moving) return
        if (current.bulk.isNotEmpty()) {
            dismiss()
            onBulkPicked(current.bulk, current.folder, current.copy)
            return
        }
        if (conflict == MoveConflict.REPLACE_PERMANENTLY && current.conflict?.canReplace != true) return
        _state.value = current.copy(moving = true, error = null, conflict = null)
        val startedIn = session
        scope.launch {
            val result = move(current.entry, current.folder, conflict)
            val stillOpen = startedIn == session && _state.value != null
            when (result) {
                is MoveResult.Moved -> {
                    if (stillOpen) dismiss()
                    onMoved(current.entry, result.destination)
                }
                is MoveResult.Conflict -> if (stillOpen) {
                    _state.update { it?.copy(moving = false, conflict = result) }
                } else {
                    onAbandoned("${current.entry.name} was not moved: that name is taken.")
                }
                is MoveResult.Failed -> if (stillOpen) {
                    _state.update { it?.copy(moving = false, error = result.error.message()) }
                } else {
                    onAbandoned("${current.entry.name} was not moved: ${result.error.message()}")
                }
            }
        }
    }

    fun cancelConflict() {
        _state.update { it?.copy(conflict = null) }
    }

    fun dismiss() {
        session += 1
        listing?.cancel()
        _state.value = null
    }
}
