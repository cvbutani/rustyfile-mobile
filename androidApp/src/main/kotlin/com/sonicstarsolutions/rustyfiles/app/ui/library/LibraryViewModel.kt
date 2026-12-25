package com.sonicstarsolutions.rustyfiles.app.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.sonicstarsolutions.rustyfiles.app.bulk.TrashController
import com.sonicstarsolutions.rustyfiles.shared.auth.AuthRepository
import com.sonicstarsolutions.rustyfiles.shared.data.BulkOperations
import com.sonicstarsolutions.rustyfiles.shared.core.AppResult
import com.sonicstarsolutions.rustyfiles.shared.data.LibraryRepository
import com.sonicstarsolutions.rustyfiles.shared.presentation.activity.ActivityStateHolder
import com.sonicstarsolutions.rustyfiles.shared.presentation.activity.ActivityUiState
import com.sonicstarsolutions.rustyfiles.shared.presentation.library.LibraryStateHolder
import com.sonicstarsolutions.rustyfiles.shared.presentation.library.LibraryUiState
import com.sonicstarsolutions.rustyfiles.shared.presentation.share.ShareStateHolder
import com.sonicstarsolutions.rustyfiles.shared.presentation.share.ShareUiState
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class LibraryViewModel(
    private val stateHolder: LibraryStateHolder,
    private val repository: LibraryRepository,
    authRepository: AuthRepository,
    bulkOperations: BulkOperations,
    onFilesChanged: () -> Unit,
    private val activityStateHolder: ActivityStateHolder,
    private val shareStateHolder: ShareStateHolder,
) : ViewModel() {
    val state: StateFlow<LibraryUiState> = stateHolder.state

    private val _notice = MutableStateFlow<String?>(null)
    val notice: StateFlow<String?> = _notice.asStateFlow()

    val trash = TrashController(
        scope = viewModelScope,
        restore = bulkOperations::restoreItems,
        empty = bulkOperations::emptyTrash,
        onChanged = {
            stateHolder.refresh()
            onFilesChanged()
        },
        onNotice = { _notice.value = it },
    )

    fun clearNotice() {
        _notice.value = null
    }

    private val _storage = MutableStateFlow<StorageUsage?>(null)

    /** Null until the server reports its disk; the meter is simply absent then. */
    val storage: StateFlow<StorageUsage?> = _storage.asStateFlow()

    private var storageJob: Job? = null

    init {
        viewModelScope.launch {
            stateHolder.state.collect { trash.prune(it.trash) }
        }
        viewModelScope.launch {
            authRepository.session.collect { session ->
                // Another server's numbers must not survive a disconnect.
                if (session == null) {
                    storageJob?.cancel()
                    _storage.value = null
                    trash.reset()
                    _notice.value = null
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

    val activity: StateFlow<ActivityUiState> = activityStateHolder.state

    fun refreshActivity() = activityStateHolder.refresh()

    fun loadOlderActivity() = activityStateHolder.loadOlder()

    val shares: StateFlow<ShareUiState> = shareStateHolder.state

    fun refreshShares() = shareStateHolder.refresh()

    fun createShare(path: String, password: String, expiresInHours: Int, downloadLimit: String) =
        shareStateHolder.create(path, password, expiresInHours, downloadLimit)

    fun revokeShare(id: Long) = shareStateHolder.revoke(id)

    fun dismissShare() = shareStateHolder.dismissCreate()

    fun loadVersions(path: String) = stateHolder.loadVersions(path)

    fun toggleFavorite(path: String) = stateHolder.toggleFavorite(path)

    fun purgeTrash(id: Long) = stateHolder.purgeTrash(id)

    fun restoreVersion(id: Long) = stateHolder.restoreVersion(id)

    companion object {
        fun factory(
            stateHolder: LibraryStateHolder,
            repository: LibraryRepository,
            authRepository: AuthRepository,
            bulkOperations: BulkOperations,
            activityStateHolder: ActivityStateHolder,
            shareStateHolder: ShareStateHolder,
            onFilesChanged: () -> Unit,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                LibraryViewModel(
                    stateHolder,
                    repository,
                    authRepository,
                    bulkOperations,
                    onFilesChanged,
                    activityStateHolder,
                    shareStateHolder,
                )
            }
        }
    }
}
