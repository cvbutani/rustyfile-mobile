package app.rustyfile.android.ui.browse

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.rustyfile.shared.core.AppResult
import app.rustyfile.shared.core.message
import app.rustyfile.shared.core.AppError
import app.rustyfile.shared.data.FileRepository
import app.rustyfile.shared.domain.FileKinds
import app.rustyfile.shared.network.dto.FileEntryDto
import app.rustyfile.shared.presentation.browse.BrowseStateHolder
import app.rustyfile.shared.presentation.browse.BrowseUiState
import app.rustyfile.shared.transfers.UploadManager
import app.rustyfile.shared.data.UploadTask
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Full-screen viewer shown above the browser. */
sealed interface ViewerScreen {
    data class Editor(
        val path: String,
        val content: String,
        val etag: String? = null,
        val loading: Boolean = false,
        val saving: Boolean = false,
        val error: String? = null,
    ) : ViewerScreen

    data class Image(
        val path: String,
        val bytes: ByteArray?,
        val loading: Boolean = false,
        val error: String? = null,
    ) : ViewerScreen

    data class Media(
        val path: String,
        val url: String?,
        val isVideo: Boolean,
        val loading: Boolean = false,
        val error: String? = null,
    ) : ViewerScreen
}

/** Wraps the shared browse state holder and adds Android-only file viewing. */
class BrowseViewModel(
    private val stateHolder: BrowseStateHolder,
    private val repository: FileRepository,
    private val uploadManager: UploadManager,
    private val downloadDir: String,
    private val onUploadQueued: () -> Unit,
) : ViewModel() {
    val state: StateFlow<BrowseUiState> = stateHolder.state

    /** Upload queue exposed to the transfers UI. */
    val uploads: StateFlow<List<UploadTask>> = uploadManager.uploads

    private val _viewer = MutableStateFlow<ViewerScreen?>(null)
    val viewer: StateFlow<ViewerScreen?> = _viewer.asStateFlow()

    private val _notice = MutableStateFlow<String?>(null)
    val notice: StateFlow<String?> = _notice.asStateFlow()

    fun open(path: String) = stateHolder.open(path)

    fun up() = stateHolder.up()

    fun refresh() = stateHolder.refresh()

    fun loadMore() = stateHolder.loadMore()

    fun onSearchQueryChange(query: String) = stateHolder.onSearchQueryChange(query)

    fun clearSearch() = stateHolder.clearSearch()

    fun createDirectory(name: String) = stateHolder.createDirectory(name)

    fun rename(path: String, destination: String) = stateHolder.rename(path, destination)

    fun delete(path: String) = stateHolder.delete(path)

    fun onEntryClick(entry: FileEntryDto) {
        when {
            entry.isDir -> stateHolder.open(entry.path)
            FileKinds.isText(entry) -> openEditor(entry.path)
            FileKinds.isImage(entry) -> openImage(entry.path)
            FileKinds.isVideo(entry) || FileKinds.isAudio(entry) -> openMedia(entry)
            else -> download(entry.path)
        }
    }

    fun closeViewer() {
        _viewer.value = null
    }

    fun updateEditorContent(content: String) {
        val current = _viewer.value as? ViewerScreen.Editor ?: return
        _viewer.value = current.copy(content = content)
    }

    fun saveEditor() {
        val current = _viewer.value as? ViewerScreen.Editor ?: return
        _viewer.value = current.copy(saving = true, error = null)

        viewModelScope.launch {
            when (val result = repository.saveText(current.path, current.content, current.etag)) {
                is AppResult.Success -> {
                    _viewer.value = current.copy(saving = false, etag = result.value)
                    _notice.value = "Saved ${current.path}"
                    stateHolder.refresh()
                }
                is AppResult.Failure -> {
                    val message = (result.error as? AppError.Http)
                        ?.takeIf { it.status == 412 }
                        ?.let { "File changed on the server. Reopen it to load the latest version." }
                        ?: result.error.message()
                    _viewer.value = current.copy(saving = false, error = message)
                }
            }
        }
    }

    fun clearNotice() {
        _notice.value = null
    }

    /** Queues a copied document for upload into the current directory. */
    fun enqueueUpload(localPath: String) {
        val destination = stateHolder.state.value.path
        viewModelScope.launch {
            when (val result = uploadManager.enqueue(localPath, destination)) {
                is AppResult.Success -> {
                    _notice.value = "Queued ${result.value.filename}"
                    uploadManager.start()
                    onUploadQueued()
                }
                is AppResult.Failure ->
                    _notice.value = "Upload failed: ${result.error.message()}"
            }
        }
    }

    private fun openEditor(path: String) {
        _viewer.value = ViewerScreen.Editor(path = path, content = "", loading = true)
        viewModelScope.launch {
            when (val result = repository.readText(path)) {
                is AppResult.Success ->
                    _viewer.value = ViewerScreen.Editor(
                        path = path,
                        content = result.value.content,
                        etag = result.value.etag,
                    )
                is AppResult.Failure ->
                    _viewer.value = ViewerScreen.Editor(
                        path = path,
                        content = "",
                        error = result.error.message(),
                    )
            }
        }
    }

    private fun openImage(path: String) {
        _viewer.value = ViewerScreen.Image(path = path, bytes = null, loading = true)
        viewModelScope.launch {
            when (val result = repository.readBytes(path)) {
                is AppResult.Success ->
                    _viewer.value = ViewerScreen.Image(path = path, bytes = result.value)
                is AppResult.Failure ->
                    _viewer.value = ViewerScreen.Image(
                        path = path,
                        bytes = null,
                        error = result.error.message(),
                    )
            }
        }
    }

    private fun openMedia(entry: FileEntryDto) {
        val isVideo = FileKinds.isVideo(entry)
        _viewer.value = ViewerScreen.Media(
            path = entry.path,
            url = null,
            isVideo = isVideo,
            loading = true,
        )

        viewModelScope.launch {
            val result = if (isVideo) repository.hlsUrl(entry.path) else repository.mediaUrl(entry.path)
            when (result) {
                is AppResult.Success ->
                    _viewer.value = ViewerScreen.Media(entry.path, result.value, isVideo)
                is AppResult.Failure ->
                    _viewer.value = ViewerScreen.Media(
                        path = entry.path,
                        url = null,
                        isVideo = isVideo,
                        error = result.error.message(),
                    )
            }
        }
    }

    fun download(entry: FileEntryDto) {
        download(entry.path)
    }

    private fun download(path: String) {
        val name = path.substringAfterLast('/')
        val target = "$downloadDir/$name"
        _notice.value = "Downloading $name…"

        viewModelScope.launch {
            when (val result = repository.download(path, target)) {
                is AppResult.Success -> _notice.value = "Downloaded to $target"
                is AppResult.Failure ->
                    _notice.value = "Download failed: ${result.error.message()}"
            }
        }
    }

    fun downloadArchive(entry: FileEntryDto) {
        val target = "$downloadDir/${entry.name}.zip"
        _notice.value = "Downloading ${entry.name}.zip…"

        viewModelScope.launch {
            when (val result = repository.downloadArchive(entry.path, target)) {
                is AppResult.Success -> _notice.value = "Saved to $target"
                is AppResult.Failure ->
                    _notice.value = "Archive download failed: ${result.error.message()}"
            }
        }
    }

    fun extractArchive(entry: FileEntryDto) {
        stateHolder.extractArchive(entry.path)
    }

    companion object {
        fun factory(
            stateHolder: BrowseStateHolder,
            repository: FileRepository,
            uploadManager: UploadManager,
            downloadDir: String,
            onUploadQueued: () -> Unit,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                BrowseViewModel(
                    stateHolder,
                    repository,
                    uploadManager,
                    downloadDir,
                    onUploadQueued,
                )
            }
        }
    }
}
