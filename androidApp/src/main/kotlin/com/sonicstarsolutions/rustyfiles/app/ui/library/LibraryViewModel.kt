package com.sonicstarsolutions.rustyfiles.app.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.sonicstarsolutions.rustyfiles.shared.auth.AuthRepository
import com.sonicstarsolutions.rustyfiles.shared.core.AppResult
import com.sonicstarsolutions.rustyfiles.shared.data.LibraryRepository
import com.sonicstarsolutions.rustyfiles.shared.presentation.library.LibraryStateHolder
import com.sonicstarsolutions.rustyfiles.shared.presentation.library.LibraryUiState
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class LibraryViewModel(
    private val stateHolder: LibraryStateHolder,
    private val repository: LibraryRepository,
    authRepository: AuthRepository,
) : ViewModel() {
    val state: StateFlow<LibraryUiState> = stateHolder.state

    private val _storage = MutableStateFlow<StorageUsage?>(null)

    /** Null until the server reports its disk; the meter is simply absent then. */
    val storage: StateFlow<StorageUsage?> = _storage.asStateFlow()

    private var storageJob: Job? = null

    init {
        viewModelScope.launch {
            authRepository.session.collect { session ->
                // Another server's numbers must not survive a disconnect.
                if (session == null) {
                    storageJob?.cancel()
                    _storage.value = null
                }
            }
        }
    }

    fun refresh() {
        stateHolder.refresh()
        storageJob?.cancel()
        storageJob = viewModelScope.launch {
            val result = repository.diskSpace()
            _storage.value = (result as? AppResult.Success)?.value
                ?.let { storageUsage(it.diskTotalBytes, it.diskFreeBytes) }
        }
    }

    fun loadVersions(path: String) = stateHolder.loadVersions(path)

    fun toggleFavorite(path: String) = stateHolder.toggleFavorite(path)

    fun restoreTrash(id: Long, rename: Boolean = false) = stateHolder.restoreTrash(id, rename)

    fun purgeTrash(id: Long) = stateHolder.purgeTrash(id)

    fun restoreVersion(id: Long) = stateHolder.restoreVersion(id)

    companion object {
        fun factory(
            stateHolder: LibraryStateHolder,
            repository: LibraryRepository,
            authRepository: AuthRepository,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer { LibraryViewModel(stateHolder, repository, authRepository) }
        }
    }
}
