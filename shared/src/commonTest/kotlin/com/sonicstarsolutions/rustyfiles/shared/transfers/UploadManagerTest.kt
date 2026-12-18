package com.sonicstarsolutions.rustyfiles.shared.transfers

import com.sonicstarsolutions.rustyfiles.shared.FakeAuthRepository
import com.sonicstarsolutions.rustyfiles.shared.TestDispatchers
import com.sonicstarsolutions.rustyfiles.shared.core.AppError
import com.sonicstarsolutions.rustyfiles.shared.core.AppResult
import com.sonicstarsolutions.rustyfiles.shared.core.isRateLimited
import com.sonicstarsolutions.rustyfiles.shared.core.isUnauthorized
import com.sonicstarsolutions.rustyfiles.shared.data.UploadQueue
import com.sonicstarsolutions.rustyfiles.shared.data.UploadState
import com.sonicstarsolutions.rustyfiles.shared.data.UploadTask
import com.sonicstarsolutions.rustyfiles.shared.network.ApiClient
import com.sonicstarsolutions.rustyfiles.shared.network.HttpClientFactory
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandler
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.headersOf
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
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.io.encoding.Base64
import okio.ByteString.Companion.toByteString
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem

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
}

@OptIn(ExperimentalCoroutinesApi::class)
class UploadManagerTest {
    private fun manager(
        fs: FakeFileSystem,
        dispatcher: TestDispatcher,
        auth: FakeAuthRepository = FakeAuthRepository(),
        handler: MockRequestHandler,
    ): Pair<UploadManager, InMemoryUploadQueue> {
        val queue = InMemoryUploadQueue()
        val api = ApiClient(
            HttpClientFactory().create(MockEngine(handler)),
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
                    val body = (request.body as OutgoingContent.ByteArrayContent).bytes()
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
                    patchedBytes = (request.body as OutgoingContent.ByteArrayContent).bytes()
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
                    val body = (request.body as OutgoingContent.ByteArrayContent).bytes()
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
}
