package com.sonicstarsolutions.rustyfiles.shared.settings

import com.sonicstarsolutions.rustyfiles.shared.FakeAuthRepository
import com.sonicstarsolutions.rustyfiles.shared.FakeCache
import com.sonicstarsolutions.rustyfiles.shared.TestDispatchers
import com.sonicstarsolutions.rustyfiles.shared.core.AppResult
import com.sonicstarsolutions.rustyfiles.shared.data.DownloadQueue
import com.sonicstarsolutions.rustyfiles.shared.data.DownloadState
import com.sonicstarsolutions.rustyfiles.shared.data.DownloadTask
import com.sonicstarsolutions.rustyfiles.shared.data.UploadQueue
import com.sonicstarsolutions.rustyfiles.shared.data.UploadState
import com.sonicstarsolutions.rustyfiles.shared.data.UploadTask
import com.sonicstarsolutions.rustyfiles.shared.network.ApiClient
import com.sonicstarsolutions.rustyfiles.shared.network.HttpClientFactory
import com.sonicstarsolutions.rustyfiles.shared.network.dto.FileEntryDto
import com.sonicstarsolutions.rustyfiles.shared.transfers.DownloadManager
import com.sonicstarsolutions.rustyfiles.shared.transfers.UploadManager
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private class TestUploadQueue : UploadQueue {
    val tasks = linkedMapOf<String, UploadTask>()

    override suspend fun upsert(task: UploadTask) {
        tasks[task.id] = task
    }

    override suspend fun all(): List<UploadTask> = tasks.values.toList()

    override suspend fun pending(): List<UploadTask> = tasks.values.filter {
        it.state == UploadState.QUEUED || it.state == UploadState.UPLOADING || it.state == UploadState.PAUSED
    }

    override suspend fun byId(id: String): UploadTask? = tasks[id]

    override suspend fun setProgress(id: String, uploadedBytes: Long, tusId: String?) {
        tasks[id]?.let { tasks[id] = it.copy(uploadedBytes = uploadedBytes, tusId = tusId ?: it.tusId) }
    }

    override suspend fun setState(id: String, state: UploadState, error: String?) {
        tasks[id]?.let { tasks[id] = it.copy(state = state, error = error) }
    }

    override suspend fun delete(id: String) {
        tasks.remove(id)
    }

    override suspend fun deleteAll() {
        tasks.clear()
    }
}

private class TestDownloadQueue : DownloadQueue {
    val tasks = linkedMapOf<String, DownloadTask>()

    override suspend fun upsert(task: DownloadTask) {
        tasks[task.id] = task
    }

    override suspend fun all(): List<DownloadTask> = tasks.values.toList()

    override suspend fun pending(): List<DownloadTask> = tasks.values.filter {
        it.state == DownloadState.QUEUED || it.state == DownloadState.DOWNLOADING
    }

    override suspend fun byId(id: String): DownloadTask? = tasks[id]

    override suspend fun setProgress(id: String, downloadedBytes: Long, totalBytes: Long) {
        tasks[id]?.let { tasks[id] = it.copy(downloadedBytes = downloadedBytes, totalBytes = totalBytes) }
    }

    override suspend fun setState(id: String, state: DownloadState, error: String?) {
        tasks[id]?.let { tasks[id] = it.copy(state = state, error = error) }
    }

    override suspend fun delete(id: String) {
        tasks.remove(id)
    }

    override suspend fun deleteAll() {
        tasks.clear()
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class CacheMaintenanceTest {
    @Test
    fun usageProtectsLiveTransfersAndClearRemovesOnlyRemovableCache() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val fs = FakeFileSystem()
        val cache = FakeCache().apply {
            nodes["notes/a.txt"] = FileEntryDto(
                name = "a.txt",
                path = "notes/a.txt",
                isDir = false,
                size = 1,
                modified = "2026-01-01T00:00:00Z",
            )
            nodes["notes"] = FileEntryDto(
                name = "notes",
                path = "notes",
                isDir = true,
                size = 0,
                modified = "2026-01-01T00:00:00Z",
            )
            cursorValue = 7L
        }

        val uploadQueue = TestUploadQueue()
        val auth = FakeAuthRepository()
        val api = ApiClient(
            HttpClientFactory().create(MockEngine { respond("", HttpStatusCode.NotFound) }),
            fs,
            onUnauthorized = {},
        )
        val uploadManager = UploadManager(
            api = api,
            authRepository = auth,
            queue = uploadQueue,
            fileSystem = fs,
            dispatchers = TestDispatchers(dispatcher),
        )
        val downloadQueue = TestDownloadQueue()
        val downloadManager = DownloadManager(
            queue = downloadQueue,
            downloadFile = { _, _, _ -> AppResult.Success(Unit) },
            downloadArchive = { _, _, _ -> AppResult.Success(Unit) },
            fileSystem = fs,
            dispatchers = TestDispatchers(dispatcher),
        )
        advanceUntilIdle()

        fs.createDirectories("/cache/open".toPath())
        fs.write("/cache/open/ephemeral.tmp".toPath()) { write(ByteArray(10)) }
        fs.write("/cache/open/active.pdf".toPath()) { write(ByteArray(20)) }
        fs.write("/cache/open/finished.tmp".toPath()) { write(ByteArray(5)) }
        fs.createDirectories("/uploads/live".toPath())
        fs.write("/uploads/live/upload.bin".toPath()) { write(ByteArray(30)) }
        fs.createDirectories("/uploads/orphan".toPath())
        fs.write("/uploads/orphan/stale.bin".toPath()) { write(ByteArray(40)) }
        fs.createDirectories("/uploads/done".toPath())
        fs.write("/uploads/done/finished.bin".toPath()) { write(ByteArray(7)) }
        fs.createDirectories("/documents".toPath())
        fs.write("/documents/saved.pdf".toPath()) { write(ByteArray(50)) }

        uploadQueue.tasks["live-upload"] = UploadTask(
            id = "live-upload",
            localPath = "/uploads/live/upload.bin",
            destination = "",
            filename = "upload.bin",
            totalBytes = 30,
            state = UploadState.UPLOADING,
        )
        uploadQueue.tasks["done-upload"] = UploadTask(
            id = "done-upload",
            localPath = "/uploads/done/finished.bin",
            destination = "",
            filename = "finished.bin",
            totalBytes = 7,
            state = UploadState.COMPLETED,
        )
        uploadManager.reload()

        downloadQueue.tasks["active-download"] = DownloadTask(
            id = "active-download",
            serverPath = "docs/active.pdf",
            targetPath = "/cache/open/active.pdf",
            filename = "active.pdf",
            destinationLabel = "External app",
            totalBytes = 20,
            state = DownloadState.DOWNLOADING,
            ephemeral = true,
        )
        downloadQueue.tasks["done-download"] = DownloadTask(
            id = "done-download",
            serverPath = "docs/finished.tmp",
            targetPath = "/cache/open/finished.tmp",
            filename = "finished.tmp",
            destinationLabel = "External app",
            totalBytes = 5,
            state = DownloadState.COMPLETED,
            ephemeral = true,
        )
        downloadQueue.tasks["saved-download"] = DownloadTask(
            id = "saved-download",
            serverPath = "docs/saved.pdf",
            targetPath = "/documents/saved.pdf",
            filename = "saved.pdf",
            destinationLabel = "Documents",
            totalBytes = 50,
            state = DownloadState.COMPLETED,
        )
        downloadManager.reload()

        val maintenance = CacheMaintenance(
            fileCache = cache,
            syncStateStore = cache,
            uploadManager = uploadManager,
            downloadManager = downloadManager,
            paths = CachePaths(
                tempRoots = listOf("/cache/open"),
                uploadStagingRoot = "/uploads",
            ),
            fileSystem = fs,
            io = dispatcher,
        )

        val before = maintenance.usage()
        assertEquals(62L, before.bytes) // 10+5 temp + 40 orphan + 7 finished upload staging
        assertEquals(2L, before.cachedItems)
        assertEquals(3, before.finishedTransfers) // 1 upload + 2 downloads completed
        assertFalse(before.isEmpty)

        val result = maintenance.clear()
        assertTrue(result.success)
        assertTrue(result.usage.isEmpty)

        // Active transfer inputs are protected; everything rebuildable was removed.
        assertTrue(fs.exists("/cache/open/active.pdf".toPath()))
        assertTrue(fs.exists("/uploads/live/upload.bin".toPath()))
        assertTrue(fs.exists("/documents/saved.pdf".toPath()))
        assertFalse(fs.exists("/cache/open/ephemeral.tmp".toPath()))
        assertFalse(fs.exists("/cache/open/finished.tmp".toPath()))
        assertFalse(fs.exists("/uploads/orphan".toPath()))
        assertFalse(fs.exists("/uploads/done/finished.bin".toPath()))
        assertTrue(fs.exists("/uploads".toPath()))

        // DB/navigation state, finished rows and sync cursor are cleared; live tasks stay.
        assertTrue(cache.nodes.isEmpty())
        assertEquals(0L, cache.cursorValue)
        assertEquals(setOf("live-upload"), uploadQueue.tasks.keys)
        assertEquals(setOf("active-download"), downloadQueue.tasks.keys)

        // Explicit disconnect wipe ignores protection but still leaves saved downloads alone.
        maintenance.wipeAll()
        assertFalse(fs.exists("/cache/open/active.pdf".toPath()))
        assertFalse(fs.exists("/uploads/live/upload.bin".toPath()))
        assertTrue(fs.exists("/documents/saved.pdf".toPath()))

        uploadManager.clear()
        downloadManager.clear()
    }

    @Test
    fun usageHandlesMissingCacheRoots() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val fs = FakeFileSystem()
        val uploadQueue = TestUploadQueue()
        val auth = FakeAuthRepository()
        val api = ApiClient(
            HttpClientFactory().create(MockEngine { respond("", HttpStatusCode.NotFound) }),
            fs,
            onUnauthorized = {},
        )
        val uploadManager = UploadManager(
            api = api,
            authRepository = auth,
            queue = uploadQueue,
            fileSystem = fs,
            dispatchers = TestDispatchers(dispatcher),
        )
        val downloadManager = DownloadManager(
            queue = TestDownloadQueue(),
            downloadFile = { _, _, _ -> AppResult.Success(Unit) },
            downloadArchive = { _, _, _ -> AppResult.Success(Unit) },
            fileSystem = fs,
            dispatchers = TestDispatchers(dispatcher),
        )
        advanceUntilIdle()
        val maintenance = CacheMaintenance(
            fileCache = FakeCache(),
            syncStateStore = FakeCache(),
            uploadManager = uploadManager,
            downloadManager = downloadManager,
            paths = CachePaths(tempRoots = listOf("/missing/cache"), uploadStagingRoot = "/missing/uploads"),
            fileSystem = fs,
            io = dispatcher,
        )

        assertEquals(CacheUsage(), maintenance.usage())
        assertTrue(maintenance.clear().success)

        uploadManager.clear()
        downloadManager.clear()
    }

    @Test
    fun clearKeepsStagedFoldersThatAreNotQueuedYet() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val dispatchers = TestDispatchers(dispatcher)
        val fs = FakeFileSystem()
        listOf("copying", "orphan").forEach {
            fs.createDirectories("/uploads/$it".toPath())
            fs.write("/uploads/$it/a.txt".toPath()) { writeUtf8("abc") }
        }
        fs.createDirectories("/uploads/reserved".toPath())
        val api = ApiClient(
            HttpClientFactory().create(MockEngine { respond("", HttpStatusCode.NotFound) }),
            fs,
            onUnauthorized = {},
        )
        val auth = FakeAuthRepository()
        val paths = CachePaths(uploadStagingRoot = "/uploads")
        paths.stagedDirectories = { setOf("/uploads/copying", "/uploads/reserved") }
        val cache = FakeCache()
        val maintenance = CacheMaintenance(
            fileCache = cache,
            syncStateStore = cache,
            uploadManager = UploadManager(api, auth, TestUploadQueue(), fs, dispatchers),
            downloadManager = DownloadManager(
                queue = TestDownloadQueue(),
                downloadFile = { _, _, _ -> AppResult.Success(Unit) },
                downloadArchive = { _, _, _ -> AppResult.Success(Unit) },
                fileSystem = fs,
                dispatchers = dispatchers,
            ),
            paths = paths,
            fileSystem = fs,
            io = dispatcher,
        )

        assertEquals(3L, maintenance.usage().bytes)
        assertTrue(maintenance.clear().success)
        assertTrue(fs.exists("/uploads/copying/a.txt".toPath()))
        assertTrue(fs.exists("/uploads/reserved".toPath()))
        assertFalse(fs.exists("/uploads/orphan".toPath()))
        fs.checkNoOpenFiles()
    }
}
