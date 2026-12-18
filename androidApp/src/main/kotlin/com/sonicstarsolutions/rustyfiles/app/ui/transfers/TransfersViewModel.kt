package com.sonicstarsolutions.rustyfiles.app.ui.transfers

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.sonicstarsolutions.rustyfiles.shared.data.DownloadState
import com.sonicstarsolutions.rustyfiles.shared.data.DownloadTask
import com.sonicstarsolutions.rustyfiles.shared.data.UploadState
import com.sonicstarsolutions.rustyfiles.shared.data.UploadTask
import com.sonicstarsolutions.rustyfiles.shared.transfers.DownloadManager
import com.sonicstarsolutions.rustyfiles.shared.transfers.UploadManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * UI state for the Transfers destination. Wraps the shared upload and download managers:
 * Retry re-queues, Remove drops the task, and Dismiss all clears completed rows.
 */
class TransfersViewModel(
    private val uploadManager: UploadManager,
    private val downloadManager: DownloadManager,
    private val onUploadQueued: () -> Unit,
) : ViewModel() {
    val uploads: StateFlow<List<UploadTask>> = uploadManager.uploads
    val downloads: StateFlow<List<DownloadTask>> = downloadManager.downloads

    fun reload() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                uploadManager.reload()
                downloadManager.reload()
            }
            // Reconcile transfers interrupted by backgrounding/process death.
            uploadManager.start()
            downloadManager.start()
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

    fun retryDownload(id: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { downloadManager.retry(id) }
            downloadManager.start()
        }
    }

    fun removeDownload(id: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { downloadManager.remove(id) }
        }
    }

    fun dismissCompletedAll() {
        val finishedUploads = uploads.value
            .filter { it.state == UploadState.COMPLETED }
            .map { it.id }
        val finishedDownloads = downloads.value
            .filter { it.state == DownloadState.COMPLETED }
            .map { it.id }
        if (finishedUploads.isEmpty() && finishedDownloads.isEmpty()) return
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                finishedUploads.forEach { id -> uploadManager.remove(id) }
                finishedDownloads.forEach { id -> downloadManager.remove(id) }
            }
        }
    }

    companion object {
        fun factory(
            uploadManager: UploadManager,
            downloadManager: DownloadManager,
            onUploadQueued: () -> Unit,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                TransfersViewModel(uploadManager, downloadManager, onUploadQueued)
            }
        }
    }
}
