package com.sonicstarsolutions.rustyfiles.shared.db

import com.sonicstarsolutions.rustyfiles.shared.data.DownloadQueue
import com.sonicstarsolutions.rustyfiles.shared.data.DownloadState
import com.sonicstarsolutions.rustyfiles.shared.data.DownloadTask
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext

/** SQLDelight-backed [DownloadQueue]. */
class SqlDelightDownloadQueue(
    database: RustyFileDatabase,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : DownloadQueue {
    private val queries = database.download_taskQueries

    override suspend fun upsert(task: DownloadTask) = withContext(io) {
        queries.upsert(
            id = task.id,
            server_path = task.serverPath,
            target_path = task.targetPath,
            filename = task.filename,
            destination_label = task.destinationLabel,
            total_bytes = task.totalBytes,
            downloaded_bytes = task.downloadedBytes,
            state = task.state.name,
            error = task.error,
            ephemeral = if (task.ephemeral) 1L else 0L,
            preview = if (task.preview) 1L else 0L,
            archive = if (task.archive) 1L else 0L,
        )
        Unit
    }

    override suspend fun all(): List<DownloadTask> = withContext(io) {
        queries.all().executeAsList().map { it.toTask() }
    }

    override suspend fun pending(): List<DownloadTask> = withContext(io) {
        queries.pending().executeAsList().map { it.toTask() }
    }

    override suspend fun byId(id: String): DownloadTask? = withContext(io) {
        queries.byId(id).executeAsOneOrNull()?.toTask()
    }

    override suspend fun setProgress(id: String, downloadedBytes: Long, totalBytes: Long) =
        withContext(io) {
            queries.setProgress(downloadedBytes, totalBytes, id)
            Unit
        }

    override suspend fun setState(id: String, state: DownloadState, error: String?) =
        withContext(io) {
            queries.setState(state.name, error, id)
            Unit
        }

    override suspend fun delete(id: String) = withContext(io) {
        queries.delete(id)
        Unit
    }

    override suspend fun deleteAll() = withContext(io) {
        queries.deleteAll()
        Unit
    }

    private fun Download_task.toTask() = DownloadTask(
        id = id,
        serverPath = server_path,
        targetPath = target_path,
        filename = filename,
        destinationLabel = destination_label,
        totalBytes = total_bytes,
        downloadedBytes = downloaded_bytes,
        state = runCatching { DownloadState.valueOf(state) }.getOrDefault(DownloadState.QUEUED),
        error = error,
        ephemeral = ephemeral != 0L,
        preview = preview != 0L,
        archive = archive != 0L,
    )
}
