package com.sonicstarsolutions.rustyfiles.shared.transfers

import com.sonicstarsolutions.rustyfiles.shared.FakeAuthRepository
import com.sonicstarsolutions.rustyfiles.shared.TestDispatchers
import com.sonicstarsolutions.rustyfiles.shared.core.AppError
import com.sonicstarsolutions.rustyfiles.shared.core.AppResult
import com.sonicstarsolutions.rustyfiles.shared.core.isRateLimited
import com.sonicstarsolutions.rustyfiles.shared.core.isUnauthorized
import com.sonicstarsolutions.rustyfiles.shared.data.UploadConflict
import com.sonicstarsolutions.rustyfiles.shared.data.UploadQueue
import com.sonicstarsolutions.rustyfiles.shared.data.UploadState
import com.sonicstarsolutions.rustyfiles.shared.data.UploadTask
import com.sonicstarsolutions.rustyfiles.shared.network.ApiClient
import com.sonicstarsolutions.rustyfiles.shared.network.HttpClientFactory
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.MockRequestHandler
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.headersOf
import io.ktor.utils.io.toByteArray
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.io.encoding.Base64
import okio.ByteString.Companion.toByteString
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem

private suspend fun HttpRequestData.bodyBytes(): ByteArray = when (val content = body) {
    is OutgoingContent.ByteArrayContent -> content.bytes()
    is OutgoingContent.ReadChannelContent -> content.readFrom().toByteArray()
    else -> ByteArray(0)
}

private class InMemoryUploadQueue : UploadQueue {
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

@OptIn(ExperimentalCoroutinesApi::class)
class UploadManagerTest {
    private fun manager(
        fs: FakeFileSystem,
        dispatcher: TestDispatcher,
        auth: FakeAuthRepository = FakeAuthRepository(),
        queue: InMemoryUploadQueue = InMemoryUploadQueue(),
        // Set to run requests on the test scheduler, so advanceUntilIdle() waits for them.
        engineDispatcher: TestDispatcher? = null,
        handler: MockRequestHandler,
    ): Pair<UploadManager, InMemoryUploadQueue> {
        val engine = MockEngineConfig().apply {
            engineDispatcher?.let { this.dispatcher = it }
            addHandler(handler)
        }
        val api = ApiClient(
            HttpClientFactory().create(MockEngine(engine)),
            fs,
            onUnauthorized = { token -> auth.invalidate(expiredToken = token) },
        )
        val manager = UploadManager(
            api,
            auth,
            queue,
            fs,
            TestDispatchers(dispatcher),
        )
        return manager to queue
    }

    @Test
    fun uploadsAFileInChunksWithChecksumAndCompletes() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val fs = FakeFileSystem()
        fs.createDirectories("/data".toPath())
        val payload = ByteArray(20) { it.toByte() }
        fs.write("/data/big.bin".toPath()) { write(payload) }

        var patchOffset: Long? = null
        val (manager, queue) = manager(fs, dispatcher) { request ->
            when {
                request.method == HttpMethod.Post && request.url.encodedPath == "/api/tus" ->
                    respond("", HttpStatusCode.Created, headersOf(HttpHeaders.Location, "/api/tus/up1"))
                request.method == HttpMethod.Head ->
                    respond("", HttpStatusCode.OK, headersOf("Upload-Offset", "0"))
                request.method == HttpMethod.Patch -> {
                    patchOffset = request.headers["Upload-Offset"]?.toLong()
                    val body = request.bodyBytes()
                    val expected = "sha256 " + Base64.Default.encode(body.toByteString().sha256().toByteArray())
                    assertEquals(expected, request.headers["Upload-Checksum"])
                    respond(
                        "",
                        HttpStatusCode.NoContent,
                        headersOf("Upload-Offset", ((patchOffset ?: 0) + body.size).toString()),
                    )
                }
                else -> respond("", HttpStatusCode.NotFound)
            }
        }

        val task = assertIs<AppResult.Success<UploadTask>>(
            manager.enqueue("/data/big.bin", "docs"),
        ).value
        val result = manager.processQueue()
        advanceUntilIdle()

        assertIs<AppResult.Success<Unit>>(result)
        val stored = queue.byId(task.id)
        assertEquals(UploadState.COMPLETED, stored?.state, "completed uploads stay visible until dismissed")
        assertEquals(20L, stored?.uploadedBytes)
        assertEquals(0, patchOffset)
        manager.clear()
    }

    @Test
    fun emitsCompletionEventWhenUploadFinishes() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val fs = FakeFileSystem()
        fs.createDirectories("/data".toPath())
        fs.write("/data/done.bin".toPath()) { write(ByteArray(4)) }

        val (manager, _) = manager(fs, dispatcher) { request ->
            when (request.method) {
                HttpMethod.Post ->
                    respond("", HttpStatusCode.Created, headersOf(HttpHeaders.Location, "/api/tus/up3"))
                HttpMethod.Head ->
                    respond("", HttpStatusCode.OK, headersOf("Upload-Offset", "0"))
                HttpMethod.Patch ->
                    respond("", HttpStatusCode.NoContent, headersOf("Upload-Offset", "4"))
                else -> respond("", HttpStatusCode.NotFound)
            }
        }
        val completed = mutableListOf<String>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            manager.completed.collect { completed += it }
        }

        manager.enqueue("/data/done.bin", "")
        manager.processQueue()
        advanceUntilIdle()

        assertEquals(listOf("done.bin"), completed)
        manager.clear()
    }

    @Test
    fun resumesFromTheServerOffset() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val fs = FakeFileSystem()
        fs.createDirectories("/data".toPath())
        val payload = ByteArray(20) { it.toByte() }
        fs.write("/data/resume.bin".toPath()) { write(payload) }

        var patchedBytes: ByteArray? = null
        var patchOffset: Long? = null
        val (manager, queue) = manager(fs, dispatcher) { request ->
            when (request.method) {
                HttpMethod.Head ->
                    respond("", HttpStatusCode.OK, headersOf("Upload-Offset", "5"))
                HttpMethod.Patch -> {
                    patchOffset = request.headers["Upload-Offset"]?.toLong()
                    patchedBytes = request.bodyBytes()
                    respond(
                        "",
                        HttpStatusCode.NoContent,
                        headersOf("Upload-Offset", (5 + (patchedBytes?.size ?: 0)).toString()),
                    )
                }
                else -> respond("", HttpStatusCode.NotFound)
            }
        }

        queue.upsert(
            UploadTask(
                id = "t1",
                localPath = "/data/resume.bin",
                destination = "",
                filename = "resume.bin",
                totalBytes = 20,
                tusId = "up1",
                state = UploadState.PAUSED,
            ),
        )

        val result = manager.processQueue()
        advanceUntilIdle()

        assertIs<AppResult.Success<Unit>>(result)
        assertEquals(5, patchOffset, "chunk must start at the server offset")
        assertEquals(payload.copyOfRange(5, 20).toList(), patchedBytes?.toList())
        assertEquals(UploadState.COMPLETED, queue.byId("t1")?.state)
        manager.clear()
    }

    @Test
    fun anUploadOverTheQuotaFailsWithTheServersMessage() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val fs = FakeFileSystem()
        fs.createDirectories("/data".toPath())
        fs.write("/data/big.bin".toPath()) { write(ByteArray(4)) }
        var creates = 0
        val (manager, queue) = manager(fs, dispatcher) {
            creates++
            respond("""{"error":"Storage quota exceeded"}""", HttpStatusCode(507, "Insufficient Storage"))
        }

        val task = assertIs<AppResult.Success<UploadTask>>(manager.enqueue("/data/big.bin", "")).value
        // A successful pass, so the worker does not schedule a retry.
        assertIs<AppResult.Success<Unit>>(manager.processQueue())
        manager.processQueue()
        advanceUntilIdle()

        assertEquals(UploadState.FAILED, queue.byId(task.id)!!.state)
        assertEquals("Storage quota exceeded", queue.byId(task.id)!!.error)
        assertEquals(1, creates)
    }

    @Test
    fun failedUploadIsMarkedAndCanBeRetried() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val fs = FakeFileSystem()
        fs.createDirectories("/data".toPath())
        fs.write("/data/fail.bin".toPath()) { write(ByteArray(4)) }

        var fail = true
        val (manager, queue) = manager(fs, dispatcher) { request ->
            when {
                fail && request.method == HttpMethod.Post ->
                    respond("""{"error":"disk full"}""", HttpStatusCode.InternalServerError)
                request.method == HttpMethod.Post ->
                    respond("", HttpStatusCode.Created, headersOf(HttpHeaders.Location, "/api/tus/up2"))
                request.method == HttpMethod.Head ->
                    respond("", HttpStatusCode.OK, headersOf("Upload-Offset", "0"))
                request.method == HttpMethod.Patch ->
                    respond("", HttpStatusCode.NoContent, headersOf("Upload-Offset", "4"))
                else -> respond("", HttpStatusCode.NotFound)
            }
        }

        val task = assertIs<AppResult.Success<UploadTask>>(manager.enqueue("/data/fail.bin", "")).value
        manager.processQueue()
        advanceUntilIdle()

        assertEquals(UploadState.FAILED, queue.byId(task.id)!!.state)
        assertTrue(queue.byId(task.id)!!.error!!.contains("disk full"))

        fail = false
        manager.retry(task.id)
        manager.processQueue()
        advanceUntilIdle()

        val stored = queue.byId(task.id)
        assertEquals(UploadState.COMPLETED, stored?.state)
        assertNull(stored?.error)
        manager.clear()
    }

    @Test
    fun retryAfterServerLostUploadCreatesFreshTusUpload() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val fs = FakeFileSystem()
        fs.createDirectories("/data".toPath())
        fs.write("/data/stale.bin".toPath()) { write(ByteArray(8)) }

        var postCount = 0
        var patchOffset: Long? = null
        val (manager, queue) = manager(fs, dispatcher) { request ->
            when {
                request.method == HttpMethod.Head && request.url.encodedPath == "/api/tus/gone" ->
                    respond("""{"error":"Upload not found"}""", HttpStatusCode.NotFound)
                request.method == HttpMethod.Post && request.url.encodedPath == "/api/tus" -> {
                    postCount++
                    respond("", HttpStatusCode.Created, headersOf(HttpHeaders.Location, "/api/tus/fresh"))
                }
                request.method == HttpMethod.Patch -> {
                    patchOffset = request.headers["Upload-Offset"]?.toLong()
                    val body = request.bodyBytes()
                    respond(
                        "",
                        HttpStatusCode.NoContent,
                        headersOf("Upload-Offset", ((patchOffset ?: 0) + body.size).toString()),
                    )
                }
                else -> respond("", HttpStatusCode.NotFound)
            }
        }

        queue.upsert(
            UploadTask(
                id = "t-stale",
                localPath = "/data/stale.bin",
                destination = "",
                filename = "stale.bin",
                totalBytes = 8,
                uploadedBytes = 4,
                tusId = "gone",
                state = UploadState.FAILED,
                error = "Upload not found",
            ),
        )

        manager.retry("t-stale")
        advanceUntilIdle()
        val result = manager.processQueue()
        advanceUntilIdle()

        assertIs<AppResult.Success<Unit>>(result)
        assertEquals(1, postCount, "a missing server upload must be recreated")
        assertEquals(0L, patchOffset, "fresh upload starts from byte zero")
        val stored = queue.byId("t-stale")
        assertEquals(UploadState.COMPLETED, stored?.state)
        assertEquals("fresh", stored?.tusId)
        manager.clear()
    }

    @Test
    fun interruptedUploadAlreadyOnServerIsReconciledAndCompleted() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val fs = FakeFileSystem()
        fs.createDirectories("/data".toPath())
        fs.write("/data/already.bin".toPath()) { write(ByteArray(4)) }

        var patchCount = 0
        val (manager, queue) = manager(fs, dispatcher) { request ->
            when (request.method) {
                HttpMethod.Head ->
                    respond("", HttpStatusCode.OK, headersOf("Upload-Offset", "4"))
                HttpMethod.Patch -> {
                    patchCount++
                    respond("", HttpStatusCode.InternalServerError)
                }
                else -> respond("", HttpStatusCode.NotFound)
            }
        }
        val completed = mutableListOf<String>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            manager.completed.collect { completed += it }
        }
        queue.upsert(
            UploadTask(
                id = "t-already",
                localPath = "/data/already.bin",
                destination = "",
                filename = "already.bin",
                totalBytes = 4,
                tusId = "up-existing",
                state = UploadState.UPLOADING,
            ),
        )

        val result = manager.processQueue()
        advanceUntilIdle()

        assertIs<AppResult.Success<Unit>>(result)
        assertEquals(0, patchCount, "no chunk should be sent when the server already has all bytes")
        assertEquals(UploadState.COMPLETED, queue.byId("t-already")?.state)
        assertEquals(listOf("already.bin"), completed)
        manager.clear()
    }

    @Test
    fun reportsInChunkProgressBeforeCompletion() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val fs = FakeFileSystem()
        fs.createDirectories("/data".toPath())
        val payload = ByteArray(256 * 1024) { (it % 251).toByte() }
        fs.write("/data/stream.bin".toPath()) { write(payload) }

        val (manager, _) = manager(fs, dispatcher) { request ->
            when (request.method) {
                HttpMethod.Post ->
                    respond("", HttpStatusCode.Created, headersOf(HttpHeaders.Location, "/api/tus/upstream"))
                HttpMethod.Head -> respond("", HttpStatusCode.OK, headersOf("Upload-Offset", "0"))
                HttpMethod.Patch -> {
                    val body = request.bodyBytes()
                    respond(
                        "",
                        HttpStatusCode.NoContent,
                        headersOf("Upload-Offset", body.size.toString()),
                    )
                }
                else -> respond("", HttpStatusCode.NotFound)
            }
        }
        val observed = mutableListOf<Long>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            manager.uploads.collect { tasks ->
                val task = tasks.firstOrNull { it.filename == "stream.bin" }
                if (task != null && task.state == UploadState.UPLOADING) {
                    observed += task.uploadedBytes
                }
            }
        }

        manager.enqueue("/data/stream.bin", "")
        val result = manager.processQueue()
        advanceUntilIdle()

        assertIs<AppResult.Success<Unit>>(result)
        assertTrue(
            observed.any { it > 0L && it < payload.size.toLong() },
            "expected intermediate upload progress, observed=$observed",
        )
        manager.clear()
    }

    @Test
    fun severalQueuedUploadsAllReachCompleted() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val fs = FakeFileSystem()
        fs.createDirectories("/data".toPath())
        for (i in 1..4) {
            fs.write("/data/file$i.bin".toPath()) { write(ByteArray(4) { i.toByte() }) }
        }

        var postCount = 0
        val (manager, queue) = manager(fs, dispatcher) { request ->
            when (request.method) {
                HttpMethod.Post -> {
                    postCount++
                    respond(
                        "",
                        HttpStatusCode.Created,
                        headersOf(HttpHeaders.Location, "/api/tus/up$postCount"),
                    )
                }
                HttpMethod.Head -> respond("", HttpStatusCode.OK, headersOf("Upload-Offset", "0"))
                HttpMethod.Patch -> {
                    val body = request.bodyBytes()
                    respond(
                        "",
                        HttpStatusCode.NoContent,
                        headersOf("Upload-Offset", body.size.toString()),
                    )
                }
                else -> respond("", HttpStatusCode.NotFound)
            }
        }

        val ids = (1..4).map { i ->
            assertIs<AppResult.Success<UploadTask>>(
                manager.enqueue("/data/file$i.bin", ""),
            ).value.id
        }
        val result = manager.processQueue()
        advanceUntilIdle()

        assertIs<AppResult.Success<Unit>>(result)
        assertEquals(4, postCount)
        for (id in ids) {
            assertEquals(UploadState.COMPLETED, queue.byId(id)?.state)
        }
        manager.clear()
    }

    @Test
    fun enqueueDeduplicatesPendingUploads() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val fs = FakeFileSystem()
        fs.createDirectories("/data".toPath())
        fs.write("/data/dup.bin".toPath()) { write(ByteArray(4)) }

        val (manager, queue) = manager(fs, dispatcher) {
            respond("", HttpStatusCode.NotFound)
        }

        val first = assertIs<AppResult.Success<UploadTask>>(manager.enqueue("/data/dup.bin", "")).value
        val second = assertIs<AppResult.Success<UploadTask>>(manager.enqueue("/data/dup.bin", "")).value

        assertEquals(first.id, second.id)
        assertEquals(1, queue.tasks.size)
        manager.clear()
    }

    @Test
    fun differentFilesWithTheSameNameAndSizeAreBothQueued() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val fs = FakeFileSystem()
        for (dir in listOf("/data/1", "/data/2")) {
            fs.createDirectories(dir.toPath())
            fs.write("$dir/same.bin".toPath()) { write(ByteArray(4)) }
        }
        val (manager, queue) = manager(fs, dispatcher) {
            respond("", HttpStatusCode.NotFound)
        }

        for (mode in UploadConflict.entries) {
            manager.enqueue("/data/1/same.bin", "", mode)
            manager.enqueue("/data/2/same.bin", "", mode)
        }

        assertEquals(UploadConflict.entries.size * 2, queue.tasks.size)
        manager.clear()
    }

    @Test
    fun enqueueRejectsUnreadableFiles() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val (manager, _) = manager(FakeFileSystem(), dispatcher) {
            respond("", HttpStatusCode.NotFound)
        }

        val result = manager.enqueue("/missing/file.bin", "")
        assertIs<AppResult.Failure>(result)
        manager.clear()
    }

    @Test
    fun rateLimitedUploadStaysQueuedForBackoffRetry() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val fs = FakeFileSystem()
        fs.createDirectories("/data".toPath())
        fs.write("/data/limited.bin".toPath()) { write(ByteArray(4)) }

        val (manager, queue) = manager(fs, dispatcher) { request ->
            if (request.method == HttpMethod.Post) {
                respond(
                    """{"error":"Rate limit exceeded. Please slow down."}""",
                    HttpStatusCode.TooManyRequests,
                )
            } else {
                respond("", HttpStatusCode.NotFound)
            }
        }

        val task = assertIs<AppResult.Success<UploadTask>>(
            manager.enqueue("/data/limited.bin", ""),
        ).value
        val result = manager.processQueue()
        advanceUntilIdle()

        val failure = assertIs<AppResult.Failure>(result)
        val error = assertIs<AppError.Http>(failure.error)
        assertTrue(error.isRateLimited)
        val stored = queue.byId(task.id)!!
        assertEquals(UploadState.QUEUED, stored.state)
        assertTrue(stored.error!!.contains("Try again", ignoreCase = true))
        manager.clear()
    }

    @Test
    fun revokedTokenInvalidatesSessionAndKeepsUploadQueued() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val fs = FakeFileSystem()
        fs.createDirectories("/data".toPath())
        fs.write("/data/revoked.bin".toPath()) { write(ByteArray(4)) }
        val auth = FakeAuthRepository(token = "rf_old")

        val (manager, queue) = manager(fs, dispatcher, auth) { request ->
            if (request.method == HttpMethod.Post) {
                respond("""{"error":"Invalid or expired API token"}""", HttpStatusCode.Unauthorized)
            } else {
                respond("", HttpStatusCode.NotFound)
            }
        }

        val task = assertIs<AppResult.Success<UploadTask>>(
            manager.enqueue("/data/revoked.bin", ""),
        ).value
        val result = manager.processQueue()
        advanceUntilIdle()

        val failure = assertIs<AppResult.Failure>(result)
        assertTrue(failure.error.isUnauthorized)
        assertEquals(1, auth.invalidateCount)
        assertEquals("rf_old", auth.lastInvalidatedToken)
        assertNull(auth.session.value)
        assertEquals(UploadState.QUEUED, queue.byId(task.id)!!.state)
        manager.clear()
    }

    @Test
    fun clearAllEmptiesThePersistedQueue() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val fs = FakeFileSystem()
        fs.createDirectories("/data".toPath())
        fs.write("/data/keep.bin".toPath()) { write(ByteArray(4)) }
        val (manager, queue) = manager(fs, dispatcher) {
            respond("", HttpStatusCode.NotFound)
        }

        manager.enqueue("/data/keep.bin", "")
        assertEquals(1, queue.tasks.size)

        manager.clearAll()

        assertTrue(queue.tasks.isEmpty())
        assertTrue(manager.uploads.value.isEmpty())
        manager.clear()
    }

    @Test
    fun clearAllCancelsPendingServerUploads() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val fs = FakeFileSystem()
        fs.createDirectories("/data".toPath())
        fs.write("/data/keep.bin".toPath()) { write(ByteArray(4)) }
        val cancelled = mutableListOf<String>()
        // The cancel runs in the background: on the engine's default real-thread dispatcher
        // it can still be in flight at the assertion (failed on iOS).
        val (manager, queue) = manager(fs, dispatcher, engineDispatcher = dispatcher) { request ->
            if (request.method == HttpMethod.Delete) {
                cancelled += request.url.encodedPath
                respond("", HttpStatusCode.NoContent)
            } else {
                respond("", HttpStatusCode.NotFound)
            }
        }

        val task = assertIs<AppResult.Success<UploadTask>>(manager.enqueue("/data/keep.bin", "")).value
        queue.tasks[task.id] = queue.tasks.getValue(task.id).copy(
            state = UploadState.UPLOADING,
            tusId = "tus-123",
        )

        manager.clearAll()
        advanceUntilIdle()

        assertEquals(listOf("/api/tus/tus-123"), cancelled)
        assertTrue(queue.tasks.isEmpty())
        manager.clear()
    }

    @Test
    fun uploadsAnEmptyFileWithoutSendingChunks() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val fs = FakeFileSystem()
        fs.createDirectories("/data".toPath())
        fs.write("/data/empty.txt".toPath()) { }

        var length: String? = null
        var patchCount = 0
        val (manager, queue) = manager(fs, dispatcher) { request ->
            when (request.method) {
                HttpMethod.Post -> {
                    length = request.headers["Upload-Length"]
                    respond("", HttpStatusCode.Created, headersOf(HttpHeaders.Location, "/api/tus/empty"))
                }
                else -> {
                    patchCount++
                    respond("", HttpStatusCode.NotFound)
                }
            }
        }

        val task = assertIs<AppResult.Success<UploadTask>>(manager.enqueue("/data/empty.txt", "")).value
        assertIs<AppResult.Success<Unit>>(manager.processQueue())
        advanceUntilIdle()

        assertEquals("0", length)
        assertEquals(0, patchCount)
        val stored = queue.byId(task.id)!!
        assertEquals(UploadState.COMPLETED, stored.state)
        assertEquals(1f, stored.progress)
        manager.clear()
    }

    private fun conflictFileSystem(): FakeFileSystem = FakeFileSystem().apply {
        createDirectories("/data".toPath())
        write("/data/a.txt".toPath()) { write(ByteArray(4)) }
    }

    private fun HttpRequestData.conflictMode(): String? = headers["Upload-Metadata"]
        ?.split(',')
        ?.firstOrNull { it.startsWith("conflict ") }
        ?.let { Base64.Default.decode(it.removePrefix("conflict ")).decodeToString() }

    @Test
    fun uploadSendsTheChosenConflictMode() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val modes = mutableListOf<String?>()
        val (manager, _) = manager(conflictFileSystem(), dispatcher) { request ->
            if (request.method == HttpMethod.Post) {
                modes += request.conflictMode()
                respond("", HttpStatusCode.Created, headersOf(HttpHeaders.Location, "/api/tus/u"))
            } else {
                respond("", HttpStatusCode.NoContent, headersOf("Upload-Offset", "4"))
            }
        }

        manager.enqueue("/data/a.txt", "one")
        manager.enqueue("/data/a.txt", "two", UploadConflict.RENAME)
        manager.enqueue("/data/a.txt", "three", UploadConflict.FAIL)
        manager.processQueue()
        advanceUntilIdle()

        assertEquals(listOf<String?>("replace", "rename", "fail"), modes)
        manager.clear()
    }

    @Test
    fun refusedNameIsFlaggedAndCanBeResolved() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val (manager, queue) = manager(conflictFileSystem(), dispatcher) { request ->
            when {
                request.method == HttpMethod.Post && request.conflictMode() == "fail" -> respond(
                    """{"error":"A file with that name already exists"}""",
                    HttpStatusCode.Conflict,
                )
                request.method == HttpMethod.Post ->
                    respond("", HttpStatusCode.Created, headersOf(HttpHeaders.Location, "/api/tus/u"))
                else -> respond("", HttpStatusCode.NoContent, headersOf("Upload-Offset", "4"))
            }
        }

        val id = assertIs<AppResult.Success<UploadTask>>(
            manager.enqueue("/data/a.txt", "", UploadConflict.FAIL),
        ).value.id
        manager.processQueue()
        advanceUntilIdle()

        assertEquals(UploadState.FAILED, queue.byId(id)!!.state)
        assertTrue(queue.byId(id)!!.isNameConflict)

        manager.resolveConflict(id, UploadConflict.RENAME)
        assertEquals(UploadConflict.RENAME, queue.byId(id)!!.conflict)
        manager.processQueue()
        advanceUntilIdle()

        assertEquals(UploadState.COMPLETED, queue.byId(id)!!.state)
        manager.clear()
    }

    @Test
    fun nameTakenWhileUploadingIsFlaggedAndTheStagedUploadDiscarded() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val cancelled = mutableListOf<String>()
        val (manager, queue) = manager(conflictFileSystem(), dispatcher) { request ->
            when (request.method) {
                HttpMethod.Post ->
                    respond("", HttpStatusCode.Created, headersOf(HttpHeaders.Location, "/api/tus/u.fail"))
                HttpMethod.Delete -> {
                    cancelled += request.url.encodedPath
                    respond("", HttpStatusCode.NoContent)
                }
                else -> respond(
                    """{"error":"A file with that name already exists"}""",
                    HttpStatusCode.Conflict,
                )
            }
        }

        val id = assertIs<AppResult.Success<UploadTask>>(
            manager.enqueue("/data/a.txt", "", UploadConflict.FAIL),
        ).value.id
        manager.processQueue()
        advanceUntilIdle()
        assertTrue(queue.byId(id)!!.isNameConflict)

        manager.resolveConflict(id, UploadConflict.REPLACE)

        val stored = queue.byId(id)!!
        assertEquals(listOf("/api/tus/u.fail"), cancelled)
        assertNull(stored.tusId)
        assertEquals(0L, stored.uploadedBytes)
        assertEquals(UploadState.QUEUED, stored.state)
        manager.clear()
    }

    @Test
    fun offsetMismatchIsNotANameConflict() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val (manager, queue) = manager(conflictFileSystem(), dispatcher) { request ->
            if (request.method == HttpMethod.Post) {
                respond("", HttpStatusCode.Created, headersOf(HttpHeaders.Location, "/api/tus/u"))
            } else {
                respond("""{"error":"Upload offset mismatch"}""", HttpStatusCode.Conflict)
            }
        }

        val id = assertIs<AppResult.Success<UploadTask>>(manager.enqueue("/data/a.txt", "")).value.id
        manager.processQueue()
        advanceUntilIdle()

        assertEquals(UploadState.FAILED, queue.byId(id)!!.state)
        assertFalse(queue.byId(id)!!.isNameConflict)
        manager.clear()
    }

    @Test
    fun existingNamesChecksEveryPageAndTheQueue() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        fun page(name: String, next: String) =
            """{"path":"docs","items":[{"name":"$name","path":"docs/$name","is_dir":false,"size":1,"modified":"x"}],"next_cursor":$next}"""
        val (manager, _) = manager(conflictFileSystem(), dispatcher) { request ->
            val body = if (request.url.parameters["cursor"] == null) page("one.txt", "\"c\"") else page("two.txt", "null")
            respond(body, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        }
        manager.enqueue("/data/a.txt", "docs")

        val result = manager.existingNames("docs", listOf("one.txt", "two.txt", "a.txt", "free.txt"))

        assertEquals(
            setOf("one.txt", "two.txt", "a.txt"),
            assertIs<AppResult.Success<Set<String>>>(result).value,
        )
        manager.clear()
    }

    @Test
    fun nothingExistsInAFolderThatIsNotThereYet() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val (manager, _) = manager(conflictFileSystem(), dispatcher) {
            respond("""{"error":"Path not found"}""", HttpStatusCode.NotFound)
        }

        val result = manager.existingNames("nope", listOf("a.txt"))

        assertEquals(emptySet(), assertIs<AppResult.Success<Set<String>>>(result).value)
        manager.clear()
    }

    @Test
    fun completedUploadsSurviveManagerRestart() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val fs = FakeFileSystem()
        fs.createDirectories("/data".toPath())
        fs.write("/data/done.bin".toPath()) { write(ByteArray(4)) }
        val queue = InMemoryUploadQueue().apply {
            tasks["done"] = UploadTask(
                id = "done",
                localPath = "/data/done.bin",
                destination = "docs",
                filename = "done.bin",
                totalBytes = 4,
                uploadedBytes = 4,
                state = UploadState.COMPLETED,
            )
        }
        val (restarted, _) = manager(fs, dispatcher, queue = queue) {
            respond("", HttpStatusCode.NotFound)
        }
        advanceUntilIdle()

        assertEquals("done", queue.byId("done")?.id)
        assertEquals(listOf("done"), restarted.uploads.value.map { it.id })
        assertEquals(UploadState.COMPLETED, restarted.uploads.value.single().state)
        restarted.clear()
    }
}
