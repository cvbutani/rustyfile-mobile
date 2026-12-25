package com.sonicstarsolutions.rustyfiles.app.ui.browse

import androidx.lifecycle.viewModelScope
import com.sonicstarsolutions.rustyfiles.shared.core.AppError
import com.sonicstarsolutions.rustyfiles.shared.core.AppResult
import com.sonicstarsolutions.rustyfiles.shared.core.message
import com.sonicstarsolutions.rustyfiles.shared.domain.FileKinds
import com.sonicstarsolutions.rustyfiles.shared.network.dto.FileEntryDto
import kotlinx.coroutines.launch

private const val MAX_AUTO_MEDIA_REAUTH = 2

// ── Editor ──────────────────────────────────────────────────────────────────────────

internal fun BrowseViewModel.openEditor(path: String) {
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

fun BrowseViewModel.updateEditorContent(content: String) {
    val current = _viewer.value as? ViewerScreen.Editor ?: return
    _viewer.value = current.copy(content = content)
}

fun BrowseViewModel.saveEditor() {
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
fun BrowseViewModel.reloadEditor() {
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

internal fun BrowseViewModel.openImage(entry: FileEntryDto) {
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

fun BrowseViewModel.retryImage() {
    val current = _viewer.value as? ViewerScreen.Image ?: return
    _viewer.value = current.copy(bytes = null, loading = true, error = null)
    loadImageBytes(current.path)
}

private fun BrowseViewModel.loadImageBytes(path: String) {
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

internal fun BrowseViewModel.openMedia(entry: FileEntryDto) {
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

fun BrowseViewModel.retryMedia() {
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
fun BrowseViewModel.refreshMediaUrl(positionMs: Long, playWhenReady: Boolean) {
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
fun BrowseViewModel.onMediaPlaybackReady() {
    val current = _viewer.value as? ViewerScreen.Media ?: return
    if (current.authRefreshCount != 0) {
        _viewer.value = current.copy(authRefreshCount = 0)
    }
}

private fun BrowseViewModel.loadMediaUrl(path: String, isVideo: Boolean) {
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
