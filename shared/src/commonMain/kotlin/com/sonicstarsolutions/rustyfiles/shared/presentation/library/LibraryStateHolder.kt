package com.sonicstarsolutions.rustyfiles.shared.presentation.library

import com.sonicstarsolutions.rustyfiles.shared.core.AppResult
import com.sonicstarsolutions.rustyfiles.shared.core.DefaultDispatcherProvider
import com.sonicstarsolutions.rustyfiles.shared.core.DispatcherProvider
import com.sonicstarsolutions.rustyfiles.shared.core.message
import com.sonicstarsolutions.rustyfiles.shared.data.LibraryRepository
import com.sonicstarsolutions.rustyfiles.shared.network.dto.RecentEntryDto
import com.sonicstarsolutions.rustyfiles.shared.network.dto.SystemStatsDto
import com.sonicstarsolutions.rustyfiles.shared.network.dto.TrashEntryDto
import com.sonicstarsolutions.rustyfiles.shared.network.dto.VersionDto
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LibraryUiState(
    val favorites: List<String> = emptyList(),
    val recent: List<RecentEntryDto> = emptyList(),
    val trash: List<TrashEntryDto> = emptyList(),
    val versions: List<VersionDto> = emptyList(),
    val versionsPath: String? = null,
    val stats: SystemStatsDto? = null,
    val loading: Boolean = false,
    val error: String? = null,
)

/**
 * State for the Library screen: favorites, recent files, trash and version
 * history. UIs observe [state] and call the mutating intents.
 */
class LibraryStateHolder(
    private val repository: LibraryRepository,
    dispatchers: DispatcherProvider = DefaultDispatcherProvider,
) {
    private val scope = CoroutineScope(SupervisorJob() + dispatchers.main)

    private val _state = MutableStateFlow(LibraryUiState())
    val state: StateFlow<LibraryUiState> = _state.asStateFlow()

    fun refresh() {
        scope.launch {
            _state.update { it.copy(loading = true, error = null) }

            val favorites = repository.favorites().orFail() ?: return@launch
            val recent = repository.recent().orFail() ?: return@launch
            val trash = repository.trash().orFail() ?: return@launch
            val stats = repository.systemStats().orFail() ?: return@launch

            _state.update {
                it.copy(
                    loading = false,
                    favorites = favorites,
                    recent = recent,
                    trash = trash,
                    stats = stats,
                )
            }
        }
    }

    fun loadVersions(path: String) {
        // The server keys history by root-relative path; "/a.txt" would match nothing.
        val relative = path.trimStart('/')
        scope.launch {
            _state.update { it.copy(loading = true, error = null, versionsPath = relative) }
            when (val result = repository.versions(relative)) {
                is AppResult.Failure -> fail(result)
                is AppResult.Success ->
                    _state.update { it.copy(loading = false, versions = result.value) }
            }
        }
    }

    fun toggleFavorite(path: String) {
        scope.launch {
            val current = _state.value.favorites
            if (path in current) {
                when (val result = repository.removeFavorite(path)) {
                    is AppResult.Failure -> fail(result)
                    is AppResult.Success ->
                        _state.update { it.copy(favorites = it.favorites - path) }
                }
            } else {
                when (val result = repository.addFavorite(path)) {
                    is AppResult.Failure -> fail(result)
                    is AppResult.Success ->
                        _state.update { it.copy(favorites = it.favorites + path) }
                }
            }
        }
    }

    fun restoreTrash(id: Long, rename: Boolean = false) {
        scope.launch {
            when (val result = repository.restoreTrash(id, rename)) {
                is AppResult.Failure -> fail(result)
                is AppResult.Success -> refreshTrash()
            }
        }
    }

    fun purgeTrash(id: Long) {
        scope.launch {
            when (val result = repository.purgeTrash(id)) {
                is AppResult.Failure -> fail(result)
                is AppResult.Success ->
                    _state.update { it.copy(trash = it.trash.filter { entry -> entry.id != id }) }
            }
        }
    }

    fun restoreVersion(id: Long) {
        scope.launch {
            when (val result = repository.restoreVersion(id)) {
                is AppResult.Failure -> fail(result)
                is AppResult.Success -> {
                    val path = _state.value.versionsPath
                    if (path != null) loadVersions(path)
                    refreshStats()
                }
            }
        }
    }

    /** Forgets everything loaded (sign-out, another user). */
    fun reset() {
        scope.coroutineContext.cancelChildren()
        _state.value = LibraryUiState()
    }

    fun clear() {
        scope.cancel()
    }

    /** A restore adds a version; on failure the old numbers stay until the next refresh. */
    private suspend fun refreshStats() {
        val result = repository.systemStats()
        if (result is AppResult.Success) _state.update { it.copy(stats = result.value) }
    }

    private suspend fun refreshTrash() {
        when (val result = repository.trash()) {
            is AppResult.Failure -> fail(result)
            is AppResult.Success -> _state.update { it.copy(trash = result.value) }
        }
    }

    private fun fail(result: AppResult.Failure) {
        _state.update { it.copy(loading = false, error = result.error.message()) }
    }

    private suspend fun <T> AppResult<T>.orFail(): T? = when (this) {
        is AppResult.Failure -> {
            fail(this)
            null
        }
        is AppResult.Success -> value
    }
}
