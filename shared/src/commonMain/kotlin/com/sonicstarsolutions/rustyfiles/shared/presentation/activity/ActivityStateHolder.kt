package com.sonicstarsolutions.rustyfiles.shared.presentation.activity

import com.sonicstarsolutions.rustyfiles.shared.core.AppError
import com.sonicstarsolutions.rustyfiles.shared.core.AppResult
import com.sonicstarsolutions.rustyfiles.shared.core.DefaultDispatcherProvider
import com.sonicstarsolutions.rustyfiles.shared.core.DispatcherProvider
import com.sonicstarsolutions.rustyfiles.shared.core.message
import com.sonicstarsolutions.rustyfiles.shared.network.dto.ActivityEntryDto
import com.sonicstarsolutions.rustyfiles.shared.network.dto.ActivityPageDto
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ActivityUiState(
    val entries: List<ActivityEntryDto> = emptyList(),
    val loading: Boolean = false,
    val loadingOlder: Boolean = false,
    /** `null` when there are no older entries. */
    val nextBefore: Long? = null,
    val error: String? = null,
    val unsupported: Boolean = false,
)

/** State for the Activity screen. */
class ActivityStateHolder(
    private val fetch: suspend (before: Long?) -> AppResult<ActivityPageDto>,
    dispatchers: DispatcherProvider = DefaultDispatcherProvider,
) {
    private val scope = CoroutineScope(SupervisorJob() + dispatchers.main)
    private var job: Job? = null

    private val _state = MutableStateFlow(ActivityUiState())
    val state: StateFlow<ActivityUiState> = _state.asStateFlow()

    /** Loads the newest page, replacing what is shown. */
    fun refresh() {
        job?.cancel()
        _state.update { it.copy(loading = true, loadingOlder = false, error = null) }
        job = scope.launch {
            when (val result = fetch(null)) {
                is AppResult.Success ->
                    _state.value = ActivityUiState(result.value.entries, nextBefore = result.value.nextBefore)
                is AppResult.Failure -> fail(result.error)
            }
        }
    }

    fun loadOlder() {
        val current = _state.value
        val before = current.nextBefore ?: return
        if (current.loading || current.loadingOlder) return
        _state.update { it.copy(loadingOlder = true, error = null) }
        job = scope.launch {
            when (val result = fetch(before)) {
                is AppResult.Success -> _state.update {
                    it.copy(
                        entries = it.entries + result.value.entries,
                        loadingOlder = false,
                        nextBefore = result.value.nextBefore,
                    )
                }
                is AppResult.Failure -> fail(result.error)
            }
        }
    }

    /** Forgets everything loaded (sign-out, another user). */
    fun reset() {
        job?.cancel()
        _state.value = ActivityUiState()
    }

    fun clear() {
        scope.cancel()
    }

    private fun fail(error: AppError) {
        _state.update {
            if (error is AppError.Http && error.status == 404) {
                ActivityUiState(unsupported = true)
            } else {
                it.copy(loading = false, loadingOlder = false, error = error.message())
            }
        }
    }
}
