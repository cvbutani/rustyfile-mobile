package com.sonicstarsolutions.rustyfiles.app.ui.browse

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.sonicstarsolutions.rustyfiles.shared.domain.safeFileName
import com.sonicstarsolutions.rustyfiles.shared.auth.AuthRepository
import com.sonicstarsolutions.rustyfiles.shared.core.AppError
import com.sonicstarsolutions.rustyfiles.shared.core.AppResult
import com.sonicstarsolutions.rustyfiles.shared.core.message
import com.sonicstarsolutions.rustyfiles.shared.data.DownloadTask
import com.sonicstarsolutions.rustyfiles.shared.data.FileRepository
import com.sonicstarsolutions.rustyfiles.shared.data.UploadTask
import com.sonicstarsolutions.rustyfiles.shared.domain.FileKinds
import com.sonicstarsolutions.rustyfiles.shared.network.dto.FileEntryDto
import com.sonicstarsolutions.rustyfiles.shared.presentation.browse.BrowseStateHolder
import com.sonicstarsolutions.rustyfiles.shared.presentation.browse.BrowseUiState
import com.sonicstarsolutions.rustyfiles.shared.presentation.library.LibraryStateHolder
import com.sonicstarsolutions.rustyfiles.shared.transfers.DownloadManager
import com.sonicstarsolutions.rustyfiles.shared.transfers.UploadManager
import com.sonicstarsolutions.rustyfiles.app.util.resolveMimeType
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Full-screen viewer shown above the browser. */
sealed interface ViewerScreen {
    val path: String

    data class Editor(
        override val path: String,
        val content: String = "",
        val originalContent: String = "",
        val etag: String? = null,
        val loading: Boolean = false,
        val saving: Boolean = false,
        val conflict: Boolean = false,
        val saveError: String? = null,
        val reloadError: String? = null,
        val loadError: String? = null,
    ) : ViewerScreen {
        val dirty: Boolean get() = content != originalContent
        val name: String get() = path.substringAfterLast('/')
    }

    data class Image(
        override val path: String,
        val bytes: ByteArray? = null,
        val loading: Boolean = false,
        val error: String? = null,
        val name: String = path.substringAfterLast('/'),
        val sizeBytes: Long = 0L,
        val mimeType: String? = null,
        val modified: String = "",
    ) : ViewerScreen

    data class Media(
        override val path: String,
        val url: String? = null,
        val urlVersion: Int = 0,
        val isVideo: Boolean = true,
        val loading: Boolean = false,
        val error: String? = null,
        val name: String = path.substringAfterLast('/'),
        val sizeBytes: Long = 0L,
        val mimeType: String? = null,
        val modified: String = "",
        /** Playback position to resume from after a signed URL refresh. */
        val resumePositionMs: Long = 0L,
        val resumePlayWhenReady: Boolean = true,
        /** Automatic re-sign attempts since playback last became ready. */
        val authRefreshCount: Int = 0,
    ) : ViewerScreen
}

/** Wraps the shared browse state holder and adds Android-only file viewing. */
class BrowseViewModel(
    private val stateHolder: BrowseStateHolder,
    private val repository: FileRepository,
    private val uploadManager: UploadManager,
    private val downloadManager: DownloadManager,
    private val libraryStateHolder: LibraryStateHolder,
    private val authRepository: AuthRepository,
    private val downloadDir: String,
    private val openCacheDir: String,
    private val launchExternalApp: (File, String) -> String?,
    private val onUploadQueued: () -> Unit,
) : ViewModel() {
    init {
        viewModelScope.launch {
            authRepository.session.collect { session ->
                if (session == null) {
                    _viewer.value = null
                    _notice.value = null
                }
            }
        }
    }

    val state: StateFlow<BrowseUiState> = stateHolder.state

    /** Upload queue exposed to the transfers ticker. */
    val uploads: StateFlow<List<UploadTask>> = uploadManager.uploads

    /** Download queue exposed to the badge and Transfers screen. */
    val downloads: StateFlow<List<DownloadTask>> = downloadManager.downloads

    /** Favourite paths, shared with Library so the action sheet and image viewer stay in sync. */
    val favorites: StateFlow<List<String>> = libraryStateHolder.state
        .map { it.favorites }
        .stateIn(viewModelScope, SharingStarted.Eagerly, libraryStateHolder.state.value.favorites)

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

    /** Re-runs the current search after a network failure (the shared holder debounces changes). */
    fun retrySearch() {
        val query = stateHolder.state.value.searchQuery
        if (query.isBlank()) return
        stateHolder.clearSearch()
        stateHolder.onSearchQueryChange(query)
    }

    fun createDirectory(name: String) = stateHolder.createDirectory(name)

    fun rename(path: String, destination: String) = stateHolder.rename(path, destination)

    fun delete(path: String) = stateHolder.delete(path)

    fun toggleFavorite(path: String) = libraryStateHolder.toggleFavorite(path)

    fun onEntryClick(entry: FileEntryDto) {
        when {
            entry.isDir -> stateHolder.open(entry.path)
            FileKinds.isText(entry) -> openEditor(entry.path)
            FileKinds.isImage(entry) -> openImage(entry)
            FileKinds.isVideo(entry) || FileKinds.isAudio(entry) -> openMedia(entry)
            FileKinds.isDocument(entry) -> openExternally(entry)
            else -> downloadPath(entry.path)
        }
    }

    // ── External document viewer ────────────────────────────────────────────────────────

    /** Queues a temporary cache download before handing the file to an installed viewer app. */
    fun openExternally(entry: FileEntryDto) {
        val safeName = safeFileName(entry.name)
        val directory = File(openCacheDir)
        if (!directory.exists()) directory.mkdirs()
        enqueueDownload(
            serverPath = entry.path,
            targetPath = File(directory, safeName).absolutePath,
            filename = safeName,
            destinationLabel = "External app",
            ephemeral = true,
        )
    }

    fun closeViewer() {
        _viewer.value = null
    }

    // ── Editor ──────────────────────────────────────────────────────────────────────────

    private fun openEditor(path: String) {
        _viewer.value = ViewerScreen.Editor(path = path, content = "", originalContent = "", loading = true)
        viewModelScope.launch {
            when (val result = repository.readText(path)) {
                is AppResult.Success -> {
                    val latest = _viewer.value as? ViewerScreen.Editor
                    if (latest != null && latest.path != path) return@launch
                    _viewer.value = ViewerScreen.Editor(
                        path = path,
                        content = result.value.content,
                        originalContent = result.value.content,
                        etag = result.value.etag,
                    )
                }
                is AppResult.Failure -> {
                    val latest = _viewer.value as? ViewerScreen.Editor
                    if (latest != null && latest.path != path) return@launch
                    _viewer.value = ViewerScreen.Editor(
                        path = path,
                        content = "",
                        originalContent = "",
                        loading = false,
                        loadError = result.error.message(),
                    )
                }
            }
        }
    }

    fun updateEditorContent(content: String) {
        val current = _viewer.value as? ViewerScreen.Editor ?: return
        _viewer.value = current.copy(content = content)
    }

    fun saveEditor() {
        val current = _viewer.value as? ViewerScreen.Editor ?: return
        if (current.loading || current.saving || current.conflict || !current.dirty) return
        _viewer.value = current.copy(saving = true, saveError = null)

        viewModelScope.launch {
            when (val result = repository.saveText(current.path, current.content, current.etag)) {
                is AppResult.Success -> {
                    val latest = _viewer.value as? ViewerScreen.Editor ?: current
                    // Only the content that was actually sent counts as saved; edits typed while
                    // the request was in flight keep the editor dirty.
                    _viewer.value = latest.copy(
                        saving = false,
                        originalContent = current.content,
                        etag = result.value,
                        saveError = null,
                        conflict = false,
                    )
                    _notice.value = "Saved ${current.name}"
                    stateHolder.refresh()
                }
                is AppResult.Failure -> {
                    val latest = _viewer.value as? ViewerScreen.Editor ?: current
                    val isConflict = (result.error as? AppError.Http)?.status == 412
                    _viewer.value = latest.copy(
                        saving = false,
                        conflict = isConflict,
                        saveError = if (isConflict) null else result.error.message(),
                    )
                }
            }
        }
    }

    /** Reloads the file from the server; used by Retry and by the 412 conflict banner. */
    fun reloadEditor() {
        val current = _viewer.value as? ViewerScreen.Editor ?: return
        _viewer.value = current.copy(loading = true, conflict = false, saveError = null, reloadError = null, loadError = null)
        viewModelScope.launch {
            when (val result = repository.readText(current.path)) {
                is AppResult.Success -> {
                    _viewer.value = ViewerScreen.Editor(
                        path = current.path,
                        content = result.value.content,
                        originalContent = result.value.content,
                        etag = result.value.etag,
                    )
                }
                is AppResult.Failure -> {
                    val latest = _viewer.value as? ViewerScreen.Editor ?: current
                    val hadDocument = current.loadError == null
                    _viewer.value = latest.copy(
                        loading = false,
                        loadError = if (hadDocument) current.loadError else result.error.message(),
                        reloadError = if (hadDocument) result.error.message() else null,
                    )
                }
            }
        }
    }

    // ── Image ───────────────────────────────────────────────────────────────────────────

    private fun openImage(entry: FileEntryDto) {
        _viewer.value = ViewerScreen.Image(
            path = entry.path,
            loading = true,
            name = entry.name,
            sizeBytes = entry.size,
            mimeType = entry.mimeType,
            modified = entry.modified,
        )
        loadImageBytes(entry.path)
    }

    fun retryImage() {
        val current = _viewer.value as? ViewerScreen.Image ?: return
        _viewer.value = current.copy(bytes = null, loading = true, error = null)
        loadImageBytes(current.path)
    }

    private fun loadImageBytes(path: String) {
        viewModelScope.launch {
            when (val result = repository.readBytes(path)) {
                is AppResult.Success -> {
                    val latest = _viewer.value as? ViewerScreen.Image ?: return@launch
                    if (latest.path != path) return@launch
                    _viewer.value = latest.copy(bytes = result.value, loading = false, error = null)
                }
                is AppResult.Failure -> {
                    val latest = _viewer.value as? ViewerScreen.Image ?: return@launch
                    if (latest.path != path) return@launch
                    _viewer.value = latest.copy(bytes = null, loading = false, error = result.error.message())
                }
            }
        }
    }

    // ── Media ───────────────────────────────────────────────────────────────────────────

    private fun openMedia(entry: FileEntryDto) {
        val isVideo = FileKinds.isVideo(entry)
        _viewer.value = ViewerScreen.Media(
            path = entry.path,
            url = null,
            isVideo = isVideo,
            loading = true,
            name = entry.name,
            sizeBytes = entry.size,
            mimeType = entry.mimeType,
            modified = entry.modified,
        )
        loadMediaUrl(entry.path, isVideo)
    }

    fun retryMedia() {
        val current = _viewer.value as? ViewerScreen.Media ?: return
        _viewer.value = current.copy(
            url = null,
            loading = true,
            error = null,
            authRefreshCount = 0,
        )
        loadMediaUrl(current.path, current.isVideo)
    }

    /**
     * Requests a fresh signed URL after the player was rejected (expired or rotated media secret)
     * and resumes from the last playback position.
     */
    fun refreshMediaUrl(positionMs: Long, playWhenReady: Boolean) {
        val current = _viewer.value as? ViewerScreen.Media ?: return
        if (current.loading) return
        if (current.authRefreshCount >= MAX_AUTO_MEDIA_REAUTH) {
            _viewer.value = current.copy(
                url = null,
                loading = false,
                error = "Couldn't refresh the playback link. Tap Try again to request a new one.",
            )
            return
        }
        _viewer.value = current.copy(
            url = null,
            loading = true,
            error = null,
            resumePositionMs = positionMs.coerceAtLeast(0L),
            resumePlayWhenReady = playWhenReady,
            authRefreshCount = current.authRefreshCount + 1,
        )
        loadMediaUrl(current.path, current.isVideo)
    }

    /** Resets the automatic re-sign budget once playback is healthy again. */
    fun onMediaPlaybackReady() {
        val current = _viewer.value as? ViewerScreen.Media ?: return
        if (current.authRefreshCount != 0) {
            _viewer.value = current.copy(authRefreshCount = 0)
        }
    }

    private fun loadMediaUrl(path: String, isVideo: Boolean) {
        viewModelScope.launch {
            val result = if (isVideo) repository.hlsUrl(path) else repository.mediaUrl(path)
            val latest = _viewer.value as? ViewerScreen.Media ?: return@launch
            if (latest.path != path) return@launch
            when (result) {
                is AppResult.Success ->
                    _viewer.value = latest.copy(
                        url = result.value,
                        urlVersion = latest.urlVersion + 1,
                        loading = false,
                        error = null,
                    )
                is AppResult.Failure ->
                    _viewer.value = latest.copy(url = null, loading = false, error = result.error.message())
            }
        }
    }

    // ── Downloads ───────────────────────────────────────────────────────────────────────

    fun download(entry: FileEntryDto) {
        val name = safeFileName(entry.name)
        enqueueDownload(
            serverPath = entry.path,
            targetPath = "$downloadDir/$name",
            filename = name,
            destinationLabel = "Downloads",
            totalBytes = entry.size,
        )
    }

    /** Downloads any file by path into the app's Downloads directory. */
    fun downloadPath(path: String) {
        val name = safeFileName(path)
        enqueueDownload(
            serverPath = path,
            targetPath = "$downloadDir/$name",
            filename = name,
            destinationLabel = "Downloads",
        )
    }

    fun downloadArchive(entry: FileEntryDto) {
        val archiveName = "${safeFileName(entry.name, "archive")}.zip"
        enqueueDownload(
            serverPath = entry.path,
            targetPath = "$downloadDir/$archiveName",
            filename = archiveName,
            destinationLabel = "Downloads",
            archive = true,
        )
    }

    private fun enqueueDownload(
        serverPath: String,
        targetPath: String,
        filename: String,
        destinationLabel: String,
        totalBytes: Long = 0L,
        archive: Boolean = false,
        ephemeral: Boolean = false,
        preview: Boolean = false,
    ) {
        _notice.value = if (ephemeral) "Preparing $filename…" else "Downloading $filename…"
        viewModelScope.launch {
            downloadManager.enqueue(
                serverPath = serverPath,
                targetPath = targetPath,
                filename = filename,
                destinationLabel = destinationLabel,
                totalBytes = totalBytes,
                archive = archive,
                ephemeral = ephemeral,
                preview = preview,
            )
            downloadManager.start()
        }
    }

    /** Called for each completed download event from the shared download queue. */
    fun onDownloadCompleted(task: DownloadTask) {
        if (task.ephemeral) {
            val error = launchExternalApp(
                File(task.targetPath),
                resolveMimeType(task.filename, null),
            )
            _notice.value = error ?: "Opening ${task.filename}…"
            // Keep the completed row visible in Transfers (Finished → Opened externally).
        } else {
            _notice.value = "Downloaded ${task.filename} to ${task.destinationLabel}"
        }
    }

    fun extractArchive(entry: FileEntryDto) {
        stateHolder.extractArchive(entry.path)
    }

    fun clearNotice() {
        _notice.value = null
    }

    /** Queues a copied document for upload into the current directory. */
    fun enqueueUpload(localPath: String) = enqueueUploads(listOf(localPath))

    /** Queues a batch of copied documents into the current directory, then starts one drain. */
    fun enqueueUploads(localPaths: List<String>) {
        val paths = localPaths.filter { it.isNotBlank() }
        if (paths.isEmpty()) return
        val destination = stateHolder.state.value.path
        viewModelScope.launch {
            var queued = 0
            var lastFailure: String? = null
            for (localPath in paths) {
                when (val result = uploadManager.enqueue(localPath, destination)) {
                    is AppResult.Success -> queued += 1
                    is AppResult.Failure -> lastFailure = result.error.message()
                }
            }
            if (queued > 0) {
                _notice.value = when {
                    lastFailure != null -> "Queued $queued file(s); last error: $lastFailure"
                    queued == 1 -> "Queued 1 file"
                    else -> "Queued $queued files"
                }
                uploadManager.start()
                onUploadQueued()
            } else if (lastFailure != null) {
                _notice.value = "Upload failed: $lastFailure"
            }
        }
    }

    companion object {
        private const val MAX_AUTO_MEDIA_REAUTH = 2

        fun factory(
            stateHolder: BrowseStateHolder,
            repository: FileRepository,
            uploadManager: UploadManager,
            downloadManager: DownloadManager,
            libraryStateHolder: LibraryStateHolder,
            authRepository: AuthRepository,
            downloadDir: String,
            openCacheDir: String,
            launchExternalApp: (File, String) -> String?,
            onUploadQueued: () -> Unit,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                BrowseViewModel(
                    stateHolder,
                    repository,
                    uploadManager,
                    downloadManager,
                    libraryStateHolder,
                    authRepository,
                    downloadDir,
                    openCacheDir,
                    launchExternalApp,
                    onUploadQueued,
                )
            }
        }
    }
}
