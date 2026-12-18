package com.sonicstarsolutions.rustyfiles.shared.transfers

import com.sonicstarsolutions.rustyfiles.shared.core.AppResult
import com.sonicstarsolutions.rustyfiles.shared.core.DefaultDispatcherProvider
import com.sonicstarsolutions.rustyfiles.shared.core.DispatcherProvider
import com.sonicstarsolutions.rustyfiles.shared.core.isRateLimited
import com.sonicstarsolutions.rustyfiles.shared.core.isUnauthorized
import com.sonicstarsolutions.rustyfiles.shared.core.message
import com.sonicstarsolutions.rustyfiles.shared.data.DownloadQueue
import com.sonicstarsolutions.rustyfiles.shared.data.DownloadState
import com.sonicstarsolutions.rustyfiles.shared.data.DownloadTask
import com.sonicstarsolutions.rustyfiles.shared.data.FileRepository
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
import okio.FileSystem
import okio.Path.Companion.toPath
import kotlin.random.Random

/**
 * Runs the persisted download queue. Unlike uploads, downloads stream from the server to a local
 * target file; progress is reported live and persisted at completion or failure.
 */
typealias DownloadProgressCallback = suspend (receivedBytes: Long, totalBytes: Long?) -> Unit

class DownloadManager(
    private val queue: DownloadQueue,
    private val downloadFile: suspend (
        serverPath: String,
        targetPath: String,
        onProgress: DownloadProgressCallback,
    ) -> AppResult<Unit>,
    private val downloadArchive: suspend (
        serverPath: String,
        targetPath: String,
        onProgress: DownloadProgressCallback,
    ) -> AppResult<Unit>,
    private val fileSystem: FileSystem = FileSystem.SYSTEM,
    dispatchers: DispatcherProvider = DefaultDispatcherProvider,
) {
    private val scope = CoroutineScope(SupervisorJob() + dispatchers.io)
    private val mutex = Mutex()

    private val _downloads = MutableStateFlow<List<DownloadTask>>(emptyList())
    val downloads: StateFlow<List<DownloadTask>> = _downloads.asStateFlow()

    /** Emitted whenever a download reaches COMPLETED, including ephemeral hand-offs. */
    private val _completed = MutableSharedFlow<DownloadTask>(extraBufferCapacity = 32)
    val completed: SharedFlow<DownloadTask> = _completed.asSharedFlow()

    init {
        scope.launch {
            // Restore the persisted queue, including finished rows; history survives restarts
            // until the user dismisses it or clears cache.
            refresh()
        }
    }

    suspend fun enqueue(
        serverPath: String,
        targetPath: String,
        filename: String,
        destinationLabel: String,
        totalBytes: Long = 0L,
        archive: Boolean = false,
        ephemeral: Boolean = false,
        preview: Boolean = false,
    ): DownloadTask {
        queue.pending()
            .firstOrNull {
                it.serverPath == serverPath &&
                    it.targetPath == targetPath &&
                    it.archive == archive &&
                    it.ephemeral == ephemeral
            }
            ?.let { return it }

        val task = DownloadTask(
            id = newId(),
            serverPath = serverPath,
            targetPath = targetPath,
            filename = filename,
            destinationLabel = destinationLabel,
            totalBytes = totalBytes.coerceAtLeast(0L),
            archive = archive,
            ephemeral = ephemeral,
            preview = preview,
        )
        queue.upsert(task)
        refresh()
        return task
    }

    /** Starts draining the queue in the background (app process). */
    fun start() {
        scope.launch { processQueue() }
    }

    suspend fun processQueue(): AppResult<Unit> = mutex.withLock {
        for (task in queue.pending()) {
            val result = download(task)
            if (result is AppResult.Failure &&
                (result.error.isRateLimited || result.error.isUnauthorized)
            ) {
                refresh()
                return result
            }
        }
        refresh()
        AppResult.Success(Unit)
    }

    suspend fun retry(id: String) {
        queue.setState(id, DownloadState.QUEUED, null)
        refresh()
    }

    /** Removes a queue row; partial/failed targets are cleaned, completed files are kept. */
    suspend fun remove(id: String) {
        val task = queue.byId(id)
        queue.delete(id)
        if (task != null && task.state != DownloadState.COMPLETED) {
            runCatching { fileSystem.delete(task.targetPath.toPath(), mustExist = false) }
        }
        refresh()
    }

    /** Re-reads the persisted queue so the Transfers screen is never stale. */
    suspend fun reload() {
        refresh()
    }

    /** Drops finished tasks from the persisted queue (Settings → Clear cache). */
    suspend fun clearCompleted() = mutex.withLock {
        pruneCompleted()
        refresh()
    }

    /**
     * Empties the persisted queue; used by the explicit disconnect wipe. Completed files are
     * kept on disk; partial targets are removed like [remove].
     */
    suspend fun clearAll() = mutex.withLock {
        queue.all()
            .filter { it.state != DownloadState.COMPLETED }
            .forEach { task ->
                runCatching { fileSystem.delete(task.targetPath.toPath(), mustExist = false) }
            }
        queue.deleteAll()
        refresh()
    }

    fun clear() {
        scope.cancel()
    }

    private suspend fun download(task: DownloadTask): AppResult<Unit> {
        queue.setState(task.id, DownloadState.DOWNLOADING, null)
        refresh()
        runCatching { fileSystem.delete(task.targetPath.toPath(), mustExist = false) }

        var downloaded = 0L
        var total = task.totalBytes
        var lastReported = 0L
        val onProgress: suspend (Long, Long?) -> Unit = { received, contentLength ->
            downloaded = received.coerceAtLeast(0L)
            if (contentLength != null && contentLength > 0L) total = contentLength
            if (downloaded - lastReported >= PROGRESS_STEP_BYTES ||
                (total > 0L && downloaded >= total)
            ) {
                lastReported = downloaded
                reportTransientProgress(task.id, downloaded, total)
            }
        }

        val result = if (task.archive) {
            downloadArchive(task.serverPath, task.targetPath, onProgress)
        } else {
            downloadFile(task.serverPath, task.targetPath, onProgress)
        }

        return when (result) {
            is AppResult.Failure -> {
                val retryable = result.error.isRateLimited || result.error.isUnauthorized
                queue.setProgress(task.id, downloaded, total)
                queue.setState(
                    task.id,
                    if (retryable) DownloadState.QUEUED else DownloadState.FAILED,
                    result.error.message(),
                )
                refresh()
                result
            }
            is AppResult.Success -> {
                val finalBytes = runCatching {
                    fileSystem.metadata(task.targetPath.toPath()).size
                }.getOrNull()?.takeIf { it > 0L } ?: downloaded
                val finalTotal = if (total > 0L) maxOf(total, finalBytes) else finalBytes
                queue.setProgress(task.id, finalBytes, finalTotal)
                queue.setState(task.id, DownloadState.COMPLETED, null)
                refresh()
                _completed.tryEmit(
                    task.copy(
                        downloadedBytes = finalBytes,
                        totalBytes = finalTotal,
                        state = DownloadState.COMPLETED,
                    ),
                )
                AppResult.Success(Unit)
            }
        }
    }

    private fun reportTransientProgress(taskId: String, downloadedBytes: Long, totalBytes: Long) {
        val current = _downloads.value
        if (current.none { it.id == taskId }) return
        _downloads.value = current.map { task ->
            if (task.id == taskId) {
                task.copy(
                    downloadedBytes = maxOf(task.downloadedBytes, downloadedBytes),
                    totalBytes = if (totalBytes > 0L) totalBytes else task.totalBytes,
                )
            } else {
                task
            }
        }
    }

    private suspend fun refresh() {
        _downloads.value = queue.all()
    }

    /** Drops finished rows (Dismiss / Settings → Clear cache). */
    private suspend fun pruneCompleted() {
        queue.all()
            .filter { it.state == DownloadState.COMPLETED }
            .forEach { queue.delete(it.id) }
    }

    private fun newId(): String {
        val chars = "0123456789abcdef"
        return buildString {
            repeat(24) { append(chars[Random.nextInt(chars.length)]) }
        }
    }

    companion object {
        private const val PROGRESS_STEP_BYTES = 64L * 1024

        fun fromRepository(
            repository: FileRepository,
            queue: DownloadQueue,
            fileSystem: FileSystem = FileSystem.SYSTEM,
            dispatchers: DispatcherProvider = DefaultDispatcherProvider,
        ): DownloadManager = DownloadManager(
            queue = queue,
            downloadFile = { serverPath, targetPath, onProgress ->
                repository.downloadWithProgress(serverPath, targetPath, onProgress)
            },
            downloadArchive = { serverPath, targetPath, onProgress ->
                repository.downloadArchiveWithProgress(serverPath, targetPath, onProgress)
            },
            fileSystem = fileSystem,
            dispatchers = dispatchers,
        )
    }
}
