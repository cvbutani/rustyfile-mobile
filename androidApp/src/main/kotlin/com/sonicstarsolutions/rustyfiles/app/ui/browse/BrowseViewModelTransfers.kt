package com.sonicstarsolutions.rustyfiles.app.ui.browse

import androidx.lifecycle.viewModelScope
import com.sonicstarsolutions.rustyfiles.shared.domain.safeFileName
import com.sonicstarsolutions.rustyfiles.shared.core.AppResult
import com.sonicstarsolutions.rustyfiles.shared.core.message
import com.sonicstarsolutions.rustyfiles.shared.network.dto.FileEntryDto
import java.io.File
import kotlinx.coroutines.launch

// ── External document viewer ────────────────────────────────────────────────────────

/** Queues a temporary cache download before handing the file to an installed viewer app. */
fun BrowseViewModel.openExternally(entry: FileEntryDto) {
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

// ── Downloads ───────────────────────────────────────────────────────────────────────

fun BrowseViewModel.download(entry: FileEntryDto) {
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
fun BrowseViewModel.downloadPath(path: String) {
    val name = safeFileName(path)
    enqueueDownload(
        serverPath = path,
        targetPath = "$downloadDir/$name",
        filename = name,
        destinationLabel = "Downloads",
    )
}

fun BrowseViewModel.downloadArchive(entry: FileEntryDto) {
    val archiveName = "${safeFileName(entry.name, "archive")}.zip"
    enqueueDownload(
        serverPath = entry.path,
        targetPath = "$downloadDir/$archiveName",
        filename = archiveName,
        destinationLabel = "Downloads",
        archive = true,
    )
}

private fun BrowseViewModel.enqueueDownload(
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

/** Queues a copied document for upload into the current directory. */
fun BrowseViewModel.enqueueUpload(localPath: String) = enqueueUploads(listOf(localPath))

/** Queues a batch of copied documents into the current directory, then starts one drain. */
fun BrowseViewModel.enqueueUploads(localPaths: List<String>) {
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
