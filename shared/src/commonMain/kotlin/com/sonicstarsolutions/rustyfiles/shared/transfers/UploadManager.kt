package com.sonicstarsolutions.rustyfiles.shared.transfers

import com.sonicstarsolutions.rustyfiles.shared.auth.AuthRepository
import com.sonicstarsolutions.rustyfiles.shared.core.AppError
import com.sonicstarsolutions.rustyfiles.shared.core.AppResult
import com.sonicstarsolutions.rustyfiles.shared.core.DefaultDispatcherProvider
import com.sonicstarsolutions.rustyfiles.shared.core.DispatcherProvider
import com.sonicstarsolutions.rustyfiles.shared.core.isRateLimited
import com.sonicstarsolutions.rustyfiles.shared.core.isUnauthorized
import com.sonicstarsolutions.rustyfiles.shared.core.message
import com.sonicstarsolutions.rustyfiles.shared.data.UploadQueue
import com.sonicstarsolutions.rustyfiles.shared.data.UploadState
import com.sonicstarsolutions.rustyfiles.shared.data.UploadTask
import com.sonicstarsolutions.rustyfiles.shared.network.ApiClient
import com.sonicstarsolutions.rustyfiles.shared.network.cancelUpload
import com.sonicstarsolutions.rustyfiles.shared.network.createUpload
import com.sonicstarsolutions.rustyfiles.shared.network.uploadChunk
import com.sonicstarsolutions.rustyfiles.shared.network.uploadOffset
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import okio.FileSystem
import okio.Path.Companion.toPath
import okio.buffer

/**
 * Runs the persisted TUS upload queue.
 *
 * Every upload is resumable: the server offset is queried with HEAD before
 * sending chunks, progress is persisted after each chunk, and the TUS id is
 * reused after a process restart. Chunks are sent with a sha256 checksum.
 */
class UploadManager(
    private val api: ApiClient,
    private val authRepository: AuthRepository,
    private val queue: UploadQueue,
    private val fileSystem: FileSystem = FileSystem.SYSTEM,
    dispatchers: DispatcherProvider = DefaultDispatcherProvider,
) {
    private val scope = CoroutineScope(SupervisorJob() + dispatchers.io)
    private val mutex = Mutex()

    private val _uploads = MutableStateFlow<List<UploadTask>>(emptyList())
    val uploads: StateFlow<List<UploadTask>> = _uploads.asStateFlow()

    /** Filenames that finished uploading, for one-shot UI confirmation notices. */
    private val _completed = MutableSharedFlow<String>(extraBufferCapacity = 32)
    val completed: SharedFlow<String> = _completed.asSharedFlow()

    init {
        scope.launch {
            // Restore the persisted queue, including finished rows; history survives restarts
            // until the user dismisses it or clears cache.
            refresh()
        }
    }

    /** Queues a local file for upload into [destination]. */
    suspend fun enqueue(localPath: String, destination: String): AppResult<UploadTask> {
        val path = localPath.toPath()
        val size = runCatching { fileSystem.metadata(path).size }.getOrNull()
            ?: return AppResult.Failure(AppError.Validation("File not readable: $localPath"))

        // Re-uploading the same file while it is still pending reuses the task.
        queue.pending()
            .firstOrNull {
                it.destination == destination &&
                    it.filename == path.name &&
                    it.totalBytes == size
            }
            ?.let { return AppResult.Success(it) }

        val task = UploadTask(
            id = newId(),
            localPath = localPath,
            destination = destination,
            filename = path.name,
            totalBytes = size,
        )
        queue.upsert(task)
        refresh()
        return AppResult.Success(task)
    }

    /** Starts draining the queue in the background (app process). */
    fun start() {
        scope.launch { processQueue() }
    }

    /** Drains the queue once. Safe to call from a WorkManager worker. */
    suspend fun processQueue(): AppResult<Unit> = mutex.withLock {
        val connection = connection()
            ?: return AppResult.Failure(AppError.Validation("Not connected"))
        val (serverUrl, token) = connection

        for (task in queue.pending()) {
            val result = upload(serverUrl, token, task)
            if (result is AppResult.Failure &&
                (result.error.isRateLimited || result.error.isUnauthorized)
            ) {
                // Stop the pass instead of hammering the server or using a revoked token.
                // The task stays QUEUED so the next backoff run resumes it.
                refresh()
                return result
            }
        }

        refresh()
        AppResult.Success(Unit)
    }

    /** Re-queues a failed upload; the caller (UI or worker) triggers processing. */
    suspend fun retry(id: String) {
        queue.setState(id, UploadState.QUEUED, null)
        refresh()
    }

    /** Re-reads the persisted queue so a freshly opened Transfers screen is never stale. */
    suspend fun reload() {
        refresh()
    }

    /** Drops a task locally and cancels its server-side upload when possible. */
    suspend fun remove(id: String) {
        val task = queue.byId(id)
        if (task?.tusId != null) {
            connection()?.let { (serverUrl, token) ->
                api.cancelUpload(serverUrl, token, task.tusId)
            }
        }
        queue.delete(id)
        refresh()
    }

    /** Drops finished tasks from the persisted queue (Settings → Clear cache). */
    suspend fun clearCompleted() = mutex.withLock {
        pruneCompleted()
        refresh()
    }

    /**
     * Empties the persisted queue; used by the explicit disconnect wipe. Server-side TUS
     * uploads are best-effort cancelled in the background with [cancelWith] (or the current
     * session) so sign-out and local cleanup are never blocked by the network.
     */
    suspend fun clearAll(cancelWith: Pair<String, String>? = null) = mutex.withLock {
        val tasks = queue.all()
        val credentials = cancelWith ?: connection()
        val tusIds = tasks.mapNotNull { it.tusId }
        queue.deleteAll()
        refresh()
        if (credentials != null && tusIds.isNotEmpty()) {
            val (serverUrl, token) = credentials
            scope.launch {
                for (tusId in tusIds) {
                    withTimeoutOrNull(CANCEL_TIMEOUT_MS) {
                        api.cancelUpload(serverUrl, token, tusId)
                    }
                }
            }
        }
    }

    fun clear() {
        scope.cancel()
    }

    private suspend fun upload(serverUrl: String, token: String, task: UploadTask): AppResult<Unit> {
        queue.setState(task.id, UploadState.UPLOADING, null)
        refresh()

        var resumeId: String? = task.tusId
        var offset = 0L
        if (resumeId != null) {
            // The server offset is authoritative (another device or a previous run
            // may have sent more chunks).
            when (val current = api.uploadOffset(serverUrl, token, resumeId)) {
                is AppResult.Failure -> {
                    val stale = (current.error as? AppError.Http)?.status == 404
                    if (!stale) return fail(task, current.error)
                    // The server expired or discarded the TUS upload. Retry from scratch.
                    resumeId = null
                }
                is AppResult.Success -> offset = current.value
            }
        }

        if (resumeId == null) {
            when (
                val created = api.createUpload(
                    serverUrl,
                    token,
                    task.filename,
                    task.destination,
                    task.totalBytes,
                )
            ) {
                is AppResult.Failure -> return fail(task, created.error)
                is AppResult.Success -> {
                    resumeId = created.value
                    offset = 0L
                    queue.setProgress(task.id, offset, resumeId)
                }
            }
        } else {
            queue.setProgress(task.id, offset, resumeId)
        }
        val tusId: String = resumeId
        refresh()

        val source = try {
            fileSystem.source(task.localPath.toPath()).buffer()
        } catch (e: Exception) {
            // The local copy can disappear (container move after an update, cleared data).
            // Mark the task failed instead of crashing the process from this coroutine.
            return fail(task, AppError.Unexpected("The local file for this upload is no longer on this device."))
        }
        try {
            var toSkip = offset
            val discard = ByteArray(DISCARD_BUFFER_BYTES)
            while (toSkip > 0) {
                val read = source.read(discard, 0, minOf(discard.size.toLong(), toSkip).toInt())
                if (read <= 0) break
                toSkip -= read
            }

            while (offset < task.totalBytes) {
                val chunkOffset = offset
                val remaining = task.totalBytes - offset
                val chunk = source.readByteArray(minOf(CHUNK_SIZE, remaining))
                if (chunk.isEmpty()) break

                var lastReportedBytes = chunkOffset
                offset = when (
                    val sent = api.uploadChunk(
                        serverUrl,
                        token,
                        tusId,
                        chunkOffset,
                        chunk,
                        onProgress = { bytesSent ->
                            val uploaded = (chunkOffset + bytesSent).coerceAtMost(task.totalBytes)
                            if (uploaded - lastReportedBytes >= PROGRESS_STEP_BYTES ||
                                uploaded >= task.totalBytes
                            ) {
                                lastReportedBytes = uploaded
                                reportTransientProgress(task.id, uploaded)
                            }
                        },
                    )
                ) {
                    is AppResult.Failure -> return fail(task, sent.error)
                    is AppResult.Success -> sent.value
                }

                queue.setProgress(task.id, offset, tusId)
                refresh()
            }
        } finally {
            source.close()
        }

        queue.setState(task.id, UploadState.COMPLETED, null)
        refresh()
        _completed.tryEmit(task.filename)
        return AppResult.Success(Unit)
    }

    private suspend fun fail(task: UploadTask, error: AppError): AppResult<Unit> {
        val retryable = error.isRateLimited || error.isUnauthorized
        queue.setState(
            task.id,
            if (retryable) UploadState.QUEUED else UploadState.FAILED,
            error.message(),
        )
        refresh()
        return AppResult.Failure(error)
    }

    /**
     * Emits smooth in-chunk progress to the UI without writing the database for every network
     * event. Chunk boundaries still persist the authoritative offset via [refresh].
     */
    private fun reportTransientProgress(taskId: String, uploadedBytes: Long) {
        val current = _uploads.value
        if (current.none { it.id == taskId }) return
        _uploads.value = current.map { task ->
            if (task.id == taskId) {
                task.copy(uploadedBytes = maxOf(task.uploadedBytes, uploadedBytes))
            } else {
                task
            }
        }
    }

    private suspend fun refresh() {
        _uploads.value = queue.all()
    }

    /** Drops finished rows (Dismiss all / Settings → Clear cache). */
    private suspend fun pruneCompleted() {
        queue.all()
            .filter { it.state == UploadState.COMPLETED }
            .forEach { queue.delete(it.id) }
    }

    private suspend fun connection(): Pair<String, String>? {
        val serverUrl = authRepository.session.value?.serverUrl ?: return null
        val token = authRepository.currentToken() ?: return null
        return serverUrl to token
    }

    private fun newId(): String {
        val chars = "0123456789abcdef"
        return buildString {
            repeat(24) { append(chars[Random.nextInt(chars.length)]) }
        }
    }

    private companion object {
        /** 8 MiB balances per-request overhead against resume granularity. */
        const val CHUNK_SIZE = 8L * 1024 * 1024
        const val DISCARD_BUFFER_BYTES = 64 * 1024
        const val CANCEL_TIMEOUT_MS = 5_000L
        const val PROGRESS_STEP_BYTES = 64L * 1024
    }
}
