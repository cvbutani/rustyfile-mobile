package com.sonicstarsolutions.rustyfiles.shared.data

/** Lifecycle of one queued server-to-device download. */
enum class DownloadState {
    QUEUED,
    DOWNLOADING,
    FAILED,
    COMPLETED,
}

/** A resumable/re-runnable file download persisted for the Transfers screen. */
data class DownloadTask(
    val id: String,
    val serverPath: String,
    val targetPath: String,
    val filename: String,
    val destinationLabel: String,
    val totalBytes: Long = 0L,
    val downloadedBytes: Long = 0L,
    val state: DownloadState = DownloadState.QUEUED,
    val error: String? = null,
    /** Temporary download used for an external app or preview, not a saved Downloads file. */
    val ephemeral: Boolean = false,
    /** Ephemeral download that should open in Quick Look instead of the share sheet. */
    val preview: Boolean = false,
    /** Folder/ZIP archive download instead of a single file. */
    val archive: Boolean = false,
) {
    val progress: Float
        get() = if (totalBytes <= 0L) 0f else (downloadedBytes.toFloat() / totalBytes).coerceIn(0f, 1f)
}

/** Persisted download queue. Implementations: SQLDelight and in-memory test fakes. */
interface DownloadQueue {
    suspend fun upsert(task: DownloadTask)

    suspend fun all(): List<DownloadTask>

    suspend fun pending(): List<DownloadTask>

    suspend fun byId(id: String): DownloadTask?

    suspend fun setProgress(id: String, downloadedBytes: Long, totalBytes: Long)

    suspend fun setState(id: String, state: DownloadState, error: String?)

    suspend fun delete(id: String)

    /** Removes every persisted task; used by the explicit disconnect wipe. */
    suspend fun deleteAll()
}
