package com.sonicstarsolutions.rustyfiles.shared.db

import com.sonicstarsolutions.rustyfiles.shared.data.UploadConflict
import com.sonicstarsolutions.rustyfiles.shared.data.UploadQueue
import com.sonicstarsolutions.rustyfiles.shared.data.UploadState
import com.sonicstarsolutions.rustyfiles.shared.data.UploadTask
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext

/** SQLDelight-backed [UploadQueue]. */
class SqlDelightUploadQueue(
    database: RustyFileDatabase,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : UploadQueue {
    private val queries = database.upload_taskQueries

    override suspend fun upsert(task: UploadTask) = withContext(io) {
        queries.upsert(
            id = task.id,
            local_path = task.localPath,
            destination = task.destination,
            filename = task.filename,
            total_bytes = task.totalBytes,
            uploaded_bytes = task.uploadedBytes,
            tus_id = task.tusId,
            state = task.state.name,
            error = task.error,
            conflict = task.conflict.name,
        )
        Unit
    }

    override suspend fun all(): List<UploadTask> = withContext(io) {
        queries.all().executeAsList().map { it.toTask() }
    }

    override suspend fun pending(): List<UploadTask> = withContext(io) {
        queries.pending().executeAsList().map { it.toTask() }
    }

    override suspend fun byId(id: String): UploadTask? = withContext(io) {
        queries.byId(id).executeAsOneOrNull()?.toTask()
    }

    override suspend fun setProgress(id: String, uploadedBytes: Long, tusId: String?) = withContext(io) {
        queries.setProgress(uploadedBytes, tusId, id)
        Unit
    }

    override suspend fun setState(id: String, state: UploadState, error: String?) = withContext(io) {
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

    private fun Upload_task.toTask() = UploadTask(
        id = id,
        localPath = local_path,
        destination = destination,
        filename = filename,
        totalBytes = total_bytes,
        uploadedBytes = uploaded_bytes,
        tusId = tus_id,
        state = runCatching { UploadState.valueOf(state) }.getOrDefault(UploadState.QUEUED),
        error = error,
        conflict = runCatching { UploadConflict.valueOf(conflict) }.getOrDefault(UploadConflict.REPLACE),
    )
}
