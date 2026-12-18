package com.sonicstarsolutions.rustyfiles.app.ui.transfers

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.sonicstarsolutions.rustyfiles.shared.data.UploadTask
import com.sonicstarsolutions.rustyfiles.shared.transfers.UploadManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * UI state for the Transfers destination. Wraps the shared [UploadManager]:
 * Retry re-queues and starts the queue, Remove/Dismiss drops the task.
 */
class TransfersViewModel(
    private val uploadManager: UploadManager,
    private val onUploadQueued: () -> Unit,
) : ViewModel() {
    val uploads: StateFlow<List<UploadTask>> = uploadManager.uploads

    fun reload() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { uploadManager.reload() }
        }
    }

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
        remove(id)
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
