package com.sonicstarsolutions.rustyfiles.shared.data

/** Lifecycle of one upload. */
enum class UploadState {
    QUEUED,
    UPLOADING,
    PAUSED,
    COMPLETED,
    FAILED,
    CANCELED,
}

/** A resumable upload persisted across app restarts. */
data class UploadTask(
    val id: String,
    val localPath: String,
    val destination: String,
    val filename: String,
    val totalBytes: Long,
    val uploadedBytes: Long = 0,
    val tusId: String? = null,
    val state: UploadState = UploadState.QUEUED,
    val error: String? = null,
) {
    val progress: Float
        get() = if (totalBytes <= 0) 0f else (uploadedBytes.toFloat() / totalBytes).coerceIn(0f, 1f)
}

/** Persisted upload queue. Implementations: `SqlDelightUploadQueue` (production), in-memory fakes in tests. */
interface UploadQueue {
    suspend fun upsert(task: UploadTask)

    suspend fun all(): List<UploadTask>

    suspend fun pending(): List<UploadTask>

    suspend fun byId(id: String): UploadTask?

    suspend fun setProgress(id: String, uploadedBytes: Long, tusId: String?)

    suspend fun setState(id: String, state: UploadState, error: String?)

    suspend fun delete(id: String)

    /** Removes every persisted task; used by the explicit disconnect wipe. */
    suspend fun deleteAll()
}
