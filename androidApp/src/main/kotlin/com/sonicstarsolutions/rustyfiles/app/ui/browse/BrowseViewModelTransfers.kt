package com.sonicstarsolutions.rustyfiles.app.ui.browse

import android.content.Context
import android.net.Uri
import androidx.lifecycle.viewModelScope
import com.sonicstarsolutions.rustyfiles.app.util.copyToUploadCache
import com.sonicstarsolutions.rustyfiles.app.util.scanTree
import com.sonicstarsolutions.rustyfiles.shared.domain.safeFileName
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

/** Copies a picked folder, keeping its structure, then queues it or asks about taken names. */
fun BrowseViewModel.uploadFolder(context: Context, destination: String, tree: Uri) {
    val appContext = context.applicationContext
    uploadIntake.addFolder(destination, scan = { scanTree(appContext, tree) }) { uri, directory ->
        copyToUploadCache(appContext, uri, directory)
    }
}

/** Copies the picked documents, then queues them or asks about taken names. */
fun BrowseViewModel.upload(context: Context, destination: String, uris: List<Uri>) {
    val appContext = context.applicationContext
    uploadIntake.add(destination, uris) { uri, directory ->
        copyToUploadCache(appContext, uri, directory)
    }
}
