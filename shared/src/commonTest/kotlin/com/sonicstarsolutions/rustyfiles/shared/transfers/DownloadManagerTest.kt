package com.sonicstarsolutions.rustyfiles.shared.transfers

import com.sonicstarsolutions.rustyfiles.shared.TestDispatchers
import com.sonicstarsolutions.rustyfiles.shared.core.AppError
import com.sonicstarsolutions.rustyfiles.shared.core.AppResult
import com.sonicstarsolutions.rustyfiles.shared.data.DownloadQueue
import com.sonicstarsolutions.rustyfiles.shared.data.DownloadState
import com.sonicstarsolutions.rustyfiles.shared.data.DownloadTask
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

private class InMemoryDownloadQueue : DownloadQueue {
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
class DownloadManagerTest {
    @Test
    fun streamsProgressAndCompletesFileDownload() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val fs = FakeFileSystem()
        val payload = ByteArray(200 * 1024) { (it % 251).toByte() }
        val queue = InMemoryDownloadQueue()
        val manager = DownloadManager(
            queue = queue,
            downloadFile = { _, targetPath, onProgress ->
                val target = targetPath.toPath()
                fs.createDirectories(target.parent!!)
                for (sent in listOf(64 * 1024, 128 * 1024, payload.size)) {
                    onProgress(sent.toLong(), payload.size.toLong())
                }
                fs.write(target) { write(payload) }
                AppResult.Success(Unit)
            },
            downloadArchive = { _, _, _ -> AppResult.Failure(AppError.Unexpected("archive not expected")) },
            fileSystem = fs,
            dispatchers = TestDispatchers(dispatcher),
        )
        val observed = mutableListOf<Long>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            manager.downloads.collect { tasks ->
                tasks.firstOrNull()?.let { if (it.state == DownloadState.DOWNLOADING) observed += it.downloadedBytes }
            }
        }
        val completed = mutableListOf<DownloadTask>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            manager.completed.collect { completed += it }
        }
        advanceUntilIdle()

        val task = manager.enqueue(
            serverPath = "docs/report.pdf",
            targetPath = "/downloads/report.pdf",
            filename = "report.pdf",
            destinationLabel = "Downloads",
            totalBytes = payload.size.toLong(),
        )
        manager.start()
        advanceUntilIdle()

        assertTrue(observed.any { it > 0L && it < payload.size }, "observed=$observed")
        val stored = queue.byId(task.id)!!
        assertEquals(DownloadState.COMPLETED, stored.state)
        assertEquals(payload.size.toLong(), stored.downloadedBytes)
        assertEquals(listOf("report.pdf"), completed.map { it.filename })
        assertTrue(fs.exists("/downloads/report.pdf".toPath()))
        manager.clear()
    }

    @Test
    fun failedDownloadCanBeRetriedAndArchiveUsesArchiveEndpoint() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val fs = FakeFileSystem()
        val queue = InMemoryDownloadQueue()
        var fail = true
        var archiveCalls = 0
        val manager = DownloadManager(
            queue = queue,
            downloadFile = { _, _, _ -> AppResult.Failure(AppError.Unexpected("file endpoint not expected")) },
            downloadArchive = { _, targetPath, _ ->
                archiveCalls += 1
                if (fail) {
                    AppResult.Failure(AppError.Network("offline"))
                } else {
                    val target = targetPath.toPath()
                    fs.createDirectories(target.parent!!)
                    fs.write(target) { write(ByteArray(10)) }
                    AppResult.Success(Unit)
                }
            },
            fileSystem = fs,
            dispatchers = TestDispatchers(dispatcher),
        )
        advanceUntilIdle()
        val task = manager.enqueue(
            serverPath = "Photography",
            targetPath = "/downloads/Photography.zip",
            filename = "Photography.zip",
            destinationLabel = "Downloads",
            archive = true,
        )
        manager.start()
        advanceUntilIdle()
        assertEquals(DownloadState.FAILED, queue.byId(task.id)!!.state)
        assertTrue(queue.byId(task.id)!!.error!!.contains("offline"))

        fail = false
        manager.retry(task.id)
        manager.start()
        advanceUntilIdle()
        assertEquals(DownloadState.COMPLETED, queue.byId(task.id)!!.state)
        assertNull(queue.byId(task.id)!!.error)
        assertEquals(2, archiveCalls)
        manager.clear()
    }

    @Test
    fun ephemeralDownloadIsMarkedInCompletedEvent() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val fs = FakeFileSystem()
        val queue = InMemoryDownloadQueue()
        val manager = DownloadManager(
            queue = queue,
            downloadFile = { _, targetPath, _ ->
                val target = targetPath.toPath()
                fs.createDirectories(target.parent!!)
                fs.write(target) { write(ByteArray(4)) }
                AppResult.Success(Unit)
            },
            downloadArchive = { _, _, _ -> AppResult.Success(Unit) },
            fileSystem = fs,
            dispatchers = TestDispatchers(dispatcher),
        )
        val completed = mutableListOf<DownloadTask>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            manager.completed.collect { completed += it }
        }
        advanceUntilIdle()
        val task = manager.enqueue(
            serverPath = "docs/report.docx",
            targetPath = "/cache/open/report.docx",
            filename = "report.docx",
            destinationLabel = "Quick Look",
            ephemeral = true,
            preview = true,
        )
        manager.start()
        advanceUntilIdle()

        val event = completed.single()
        assertEquals(task.id, event.id)
        assertTrue(event.ephemeral)
        assertTrue(event.preview)
        assertEquals(DownloadState.COMPLETED, event.state)
        manager.clear()
    }

    @Test
    fun clearAllRemovesPartialTargetsButKeepsCompletedFiles() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val fs = FakeFileSystem()
        val queue = InMemoryDownloadQueue()
        val manager = DownloadManager(
            queue = queue,
            downloadFile = { _, _, _ -> AppResult.Success(Unit) },
            downloadArchive = { _, _, _ -> AppResult.Success(Unit) },
            fileSystem = fs,
            dispatchers = TestDispatchers(dispatcher),
        )
        advanceUntilIdle()

        fs.createDirectories("/downloads".toPath())
        fs.write("/downloads/done.pdf".toPath()) { write(ByteArray(4)) }
        fs.write("/downloads/partial.bin".toPath()) { write(ByteArray(2)) }
        queue.upsert(
            DownloadTask(
                id = "done",
                serverPath = "docs/done.pdf",
                targetPath = "/downloads/done.pdf",
                filename = "done.pdf",
                destinationLabel = "Downloads",
                state = DownloadState.COMPLETED,
            ),
        )
        queue.upsert(
            DownloadTask(
                id = "partial",
                serverPath = "docs/partial.bin",
                targetPath = "/downloads/partial.bin",
                filename = "partial.bin",
                destinationLabel = "Downloads",
                state = DownloadState.FAILED,
            ),
        )

        manager.clearAll()

        assertTrue(queue.tasks.isEmpty())
        assertTrue(fs.exists("/downloads/done.pdf".toPath()))
        assertTrue(!fs.exists("/downloads/partial.bin".toPath()))
        manager.clear()
    }

    @Test
    fun clearCompletedDropsFinishedRowsButKeepsFilesAndPendingTasks() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val fs = FakeFileSystem()
        val queue = InMemoryDownloadQueue()
        val manager = DownloadManager(
            queue = queue,
            downloadFile = { _, _, _ -> AppResult.Success(Unit) },
            downloadArchive = { _, _, _ -> AppResult.Success(Unit) },
            fileSystem = fs,
            dispatchers = TestDispatchers(dispatcher),
        )
        advanceUntilIdle()

        fs.createDirectories("/downloads".toPath())
        fs.write("/downloads/done.pdf".toPath()) { write(ByteArray(4)) }
        queue.upsert(
            DownloadTask(
                id = "done",
                serverPath = "docs/done.pdf",
                targetPath = "/downloads/done.pdf",
                filename = "done.pdf",
                destinationLabel = "Downloads",
                state = DownloadState.COMPLETED,
            ),
        )
        queue.upsert(
            DownloadTask(
                id = "pending",
                serverPath = "docs/pending.pdf",
                targetPath = "/downloads/pending.pdf",
                filename = "pending.pdf",
                destinationLabel = "Downloads",
                state = DownloadState.QUEUED,
            ),
        )
        manager.reload()

        manager.clearCompleted()

        assertEquals(setOf("pending"), queue.tasks.keys)
        assertTrue(fs.exists("/downloads/done.pdf".toPath()))
        manager.clear()
    }

    @Test
    fun completedDownloadsSurviveManagerRestart() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val fs = FakeFileSystem()
        val queue = InMemoryDownloadQueue().apply {
            tasks["done"] = DownloadTask(
                id = "done",
                serverPath = "docs/done.pdf",
                targetPath = "/downloads/done.pdf",
                filename = "done.pdf",
                destinationLabel = "Downloads",
                totalBytes = 4,
                downloadedBytes = 4,
                state = DownloadState.COMPLETED,
            )
        }
        val manager = DownloadManager(
            queue = queue,
            downloadFile = { _, _, _ -> AppResult.Success(Unit) },
            downloadArchive = { _, _, _ -> AppResult.Success(Unit) },
            fileSystem = fs,
            dispatchers = TestDispatchers(dispatcher),
        )
        advanceUntilIdle()

        assertEquals("done", queue.byId("done")?.id)
        assertEquals(listOf("done"), manager.downloads.value.map { it.id })
        assertEquals(DownloadState.COMPLETED, manager.downloads.value.single().state)
        manager.clear()
    }
}
