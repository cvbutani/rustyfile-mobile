package com.sonicstarsolutions.rustyfiles.app.ui.transfers

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.sonicstarsolutions.rustyfiles.shared.data.UploadState
import com.sonicstarsolutions.rustyfiles.shared.data.UploadTask
import com.sonicstarsolutions.rustyfiles.shared.transfers.UploadManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * UI state for the Transfers destination. Wraps the shared [UploadManager] without changing its
 * behaviour: Retry re-queues and starts the queue, Remove drops the task, and Dismiss only hides
 * a finished row locally (the manager prunes completed tasks itself on the next queue pass).
 */
class TransfersViewModel(
    private val uploadManager: UploadManager,
    private val onUploadQueued: () -> Unit,
) : ViewModel() {
    private val dismissedCompleted = MutableStateFlow<Set<String>>(emptySet())

    val uploads: StateFlow<List<UploadTask>> =
        combine(uploadManager.uploads, dismissedCompleted) { tasks, dismissed ->
            tasks.filterNot { task -> task.state == UploadState.COMPLETED && task.id in dismissed }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, uploadManager.uploads.value)

    fun retry(id: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { uploadManager.retry(id) }
            uploadManager.start()
            onUploadQueued()
        }
    }

    fun remove(id: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { uploadManager.remove(id) }
        }
    }

    fun dismissCompleted(id: String) {
        dismissedCompleted.value = dismissedCompleted.value + id
    }

    companion object {
        fun factory(
            uploadManager: UploadManager,
            onUploadQueued: () -> Unit,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer { TransfersViewModel(uploadManager, onUploadQueued) }
        }
    }
}
