package com.sonicstarsolutions.rustyfiles.shared.settings

import com.sonicstarsolutions.rustyfiles.shared.data.DownloadState
import com.sonicstarsolutions.rustyfiles.shared.data.FileCache
import com.sonicstarsolutions.rustyfiles.shared.data.SyncStateStore
import com.sonicstarsolutions.rustyfiles.shared.data.UploadState
import com.sonicstarsolutions.rustyfiles.shared.transfers.DownloadManager
import com.sonicstarsolutions.rustyfiles.shared.transfers.UploadManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath

/** App-owned cache directories. Paths are supplied by the platform layer. */
data class CachePaths(
    /** Temporary directories whose contents are rebuildable cache (Quick Look/external-open copies). */
    val tempRoots: List<String> = emptyList(),
    /** Directory holding per-pick upload sandbox folders (only orphaned folders are cleared). */
    val uploadStagingRoot: String? = null,
) {
    /**
     * Sandbox folders under [uploadStagingRoot] holding files that are being copied or are
     * not queued yet. Asked during every measure and clear. A property rather than a
     * constructor parameter so that Swift callers need not pass it.
     */
    var stagedDirectories: () -> Set<String> = { emptySet() }
}

/** Removable cache contents shown on Settings. */
data class CacheUsage(
    /** Bytes Clear cache will actually remove; pending upload staging and active downloads are excluded. */
    val bytes: Long = 0L,
    /** Rows in the offline file index (files and folders). */
    val cachedItems: Long = 0L,
    /** Finished transfer rows shown in Transfers. */
    val finishedTransfers: Int = 0,
) {
    val isEmpty: Boolean
        get() = bytes == 0L && cachedItems == 0L && finishedTransfers == 0
}

/** Outcome of Clear cache, returning fresh usage so the screen never keeps stale numbers. */
data class CacheClearResult(
    val success: Boolean,
    val usage: CacheUsage,
    val errorMessage: String? = null,
)

/**
 * Shared cache accounting and cleanup for Settings and explicit disconnect.
 *
 * Only rebuildable files under [CachePaths.tempRoots] and orphaned upload staging folders are
 * removed. Targets of queued/in-progress downloads and files of live uploads are protected, so
 * clearing cache cannot pull a file out from under the transfer queue. Saved downloads live
 * outside these roots and are never touched.
 */
class CacheMaintenance(
    private val fileCache: FileCache,
    private val syncStateStore: SyncStateStore,
    private val uploadManager: UploadManager,
    private val downloadManager: DownloadManager,
    private val paths: CachePaths = CachePaths(),
    private val fileSystem: FileSystem = FileSystem.SYSTEM,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    private val cacheRoots: List<Path> = paths.tempRoots
        .filter { it.isNotBlank() }
        .map { it.toPath().normalized() }
    private val uploadStagingRoot: Path? = paths.uploadStagingRoot
        ?.takeIf { it.isNotBlank() }
        ?.toPath()
        ?.normalized()
    private val clearMutex = Mutex()

    /** Current removable cache size/count for Settings; safe to call while transfers run. */
    suspend fun usage(): CacheUsage = withContext(io) { measureUsage() }

    /**
     * Clears cached listings, finished transfer rows and temporary files while keeping pending
     * transfers and their staged files. Returns fresh usage and a user-facing error on failure.
     */
    suspend fun clear(): CacheClearResult = clearMutex.withLock {
        withContext(io) {
            try {
                fileCache.clear()
                syncStateStore.clearState()
                uploadManager.clearCompleted()
                downloadManager.clearCompleted()

                val protectedDownloads = downloadTargetPaths()
                var allDeleted = true
                for (root in cacheRoots) {
                    if (!clearTree(root, protectedDownloads, keepRoot = true)) allDeleted = false
                }
                uploadStagingRoot?.let { root ->
                    if (!clearStaging(root)) allDeleted = false
                }

                val usage = measureUsage()
                if (allDeleted) {
                    CacheClearResult(success = true, usage = usage)
                } else {
                    CacheClearResult(
                        success = false,
                        usage = usage,
                        errorMessage = "Some temporary files couldn't be removed.",
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                CacheClearResult(
                    success = false,
                    usage = measureUsageQuietly(),
                    errorMessage = "Couldn't clear cache: ${e.message ?: "unknown error"}",
                )
            }
        }
    }

    /**
     * Removes every cache/temp copy and upload sandbox during explicit disconnect. Saved
     * downloads outside these roots stay on disk. Best-effort: sign-out must still complete.
     */
    suspend fun wipeAll() = clearMutex.withLock {
        withContext(io) {
            for (root in cacheRoots) {
                runCatching { clearTree(root, emptySet(), keepRoot = false) }
            }
            uploadStagingRoot?.let { root ->
                runCatching { clearTree(root, emptySet(), keepRoot = false) }
            }
        }
    }

    private suspend fun measureUsage(): CacheUsage {
        val protectedDownloads = downloadTargetPaths()
        val liveUploads = stagedPaths() + liveUploadPaths()
        var bytes = 0L
        for (root in cacheRoots) bytes += sumClearableBytes(root, protectedDownloads)
        uploadStagingRoot?.let { root ->
            bytes += sumClearableBytes(root, liveUploads)
        }
        val cachedItems = try {
            fileCache.count()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            0L
        }
        val finishedTransfers =
            uploadManager.uploads.value.count { it.state == UploadState.COMPLETED } +
                downloadManager.downloads.value.count { it.state == DownloadState.COMPLETED }
        return CacheUsage(bytes = bytes, cachedItems = cachedItems, finishedTransfers = finishedTransfers)
    }

    private suspend fun measureUsageQuietly(): CacheUsage = try {
        measureUsage()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        CacheUsage()
    }

    private fun liveUploadPaths(): Set<Path> = uploadManager.uploads.value
        .filter { it.state != UploadState.COMPLETED }
        .map { it.localPath.toPath().normalized() }
        .toSet()

    private fun stagedPaths(): Set<Path> =
        paths.stagedDirectories().map { it.toPath().normalized() }.toSet()

    /**
     * Clears orphaned upload sandboxes. Protection is asked per folder, staged first: a file
     * can be staged or queued while this runs, and is listed as live before it stops being staged.
     */
    private fun clearStaging(root: Path): Boolean {
        val children = try {
            fileSystem.listOrNull(root) ?: return true
        } catch (e: Exception) {
            return false
        }
        var allDeleted = true
        for (child in children) {
            val normalized = child.normalized()
            if (normalized in stagedPaths()) continue
            if (!clearTree(normalized, liveUploadPaths(), keepRoot = false)) allDeleted = false
        }
        return allDeleted
    }

    /**
     * Targets of non-completed downloads, including ephemeral hand-offs still queued or
     * downloading. Completed rows are cleared by Clear cache, so their temporary files are
     * removable; saved completed downloads live outside the cache roots anyway.
     */
    private fun downloadTargetPaths(): Set<Path> = downloadManager.downloads.value
        .filter { it.state != DownloadState.COMPLETED }
        .map { it.targetPath.toPath().normalized() }
        .toSet()

    private fun sumClearableBytes(root: Path, protectedPaths: Set<Path>): Long {
        val meta = runCatching { fileSystem.metadataOrNull(root) }.getOrNull() ?: return 0L
        if (!meta.isDirectory) {
            return if (meta.isRegularFile && root !in protectedPaths) meta.size ?: 0L else 0L
        }
        val children = runCatching { fileSystem.list(root) }.getOrNull() ?: return 0L
        var total = 0L
        for (child in children) {
            val normalized = child.normalized()
            if (normalized in protectedPaths) continue
            val childMeta = runCatching { fileSystem.metadataOrNull(normalized) }.getOrNull() ?: continue
            if (childMeta.isDirectory) {
                total += sumClearableBytes(normalized, protectedPaths)
            } else if (childMeta.isRegularFile) {
                total += childMeta.size ?: 0L
            }
        }
        return total
    }

    /**
     * Deletes files under [root] except [protectedPaths], then removes emptied directories.
     * Directories containing a protected file are kept. Returns true when every removable entry
     * was deleted.
     */
    private fun clearTree(root: Path, protectedPaths: Set<Path>, keepRoot: Boolean): Boolean {
        val meta = try {
            fileSystem.metadataOrNull(root)
        } catch (e: Exception) {
            return false
        } ?: return true

        if (!meta.isDirectory) {
            if (root in protectedPaths) return true
            return try {
                fileSystem.delete(root, mustExist = false)
                true
            } catch (e: Exception) {
                false
            }
        }

        var allDeleted = true
        val children = try {
            fileSystem.list(root)
        } catch (e: Exception) {
            return false
        }
        for (child in children) {
            val normalized = child.normalized()
            val childMeta = try {
                fileSystem.metadataOrNull(normalized)
            } catch (e: Exception) {
                allDeleted = false
                null
            } ?: continue
            if (childMeta.isDirectory) {
                if (!clearTree(normalized, protectedPaths, keepRoot = false)) allDeleted = false
            } else if (normalized !in protectedPaths) {
                try {
                    fileSystem.delete(normalized, mustExist = false)
                } catch (e: Exception) {
                    allDeleted = false
                }
            }
        }
        if (!keepRoot) {
            val remaining = try {
                fileSystem.list(root)
            } catch (e: Exception) {
                null
            }
            if (remaining != null && remaining.isEmpty()) {
                try {
                    fileSystem.delete(root, mustExist = false)
                } catch (e: Exception) {
                    allDeleted = false
                }
            }
        }
        return allDeleted
    }
}
