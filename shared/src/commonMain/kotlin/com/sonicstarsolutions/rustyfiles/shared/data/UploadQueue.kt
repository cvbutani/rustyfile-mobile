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

/** What the server does when the target name is already taken. */
enum class UploadConflict {
    /** Overwrite; the server keeps the old content as a version. */
    REPLACE,

    /** Keep both: store under the first free `name (n).ext`. */
    RENAME,

    /** Refuse the upload; the task fails with [UploadTask.isNameConflict]. */
    FAIL,
}

/** [UploadTask.error] of an upload refused because the name is taken. */
internal const val NAME_TAKEN_MESSAGE = "A file with that name already exists"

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
    val conflict: UploadConflict = UploadConflict.REPLACE,
) {
    val progress: Float
        get() = when {
            totalBytes > 0 -> (uploadedBytes.toFloat() / totalBytes).coerceIn(0f, 1f)
            // An empty file has no bytes to count.
            state == UploadState.COMPLETED -> 1f
            else -> 0f
        }

    /** True when the UI should ask Replace / Keep both / Skip. */
    val isNameConflict: Boolean
        get() = state == UploadState.FAILED && error == NAME_TAKEN_MESSAGE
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
