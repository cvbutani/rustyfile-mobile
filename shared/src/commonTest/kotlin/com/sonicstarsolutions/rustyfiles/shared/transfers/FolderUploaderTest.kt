package com.sonicstarsolutions.rustyfiles.shared.transfers

import com.sonicstarsolutions.rustyfiles.shared.FakeAuthRepository
import com.sonicstarsolutions.rustyfiles.shared.TestDispatchers
import com.sonicstarsolutions.rustyfiles.shared.core.AppResult
import com.sonicstarsolutions.rustyfiles.shared.data.BulkOutcome
import com.sonicstarsolutions.rustyfiles.shared.data.UploadConflict
import com.sonicstarsolutions.rustyfiles.shared.data.UploadQueue
import com.sonicstarsolutions.rustyfiles.shared.data.UploadState
import com.sonicstarsolutions.rustyfiles.shared.data.UploadTask
import com.sonicstarsolutions.rustyfiles.shared.network.ApiClient
import com.sonicstarsolutions.rustyfiles.shared.network.HttpClientFactory
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull

private class MemoryQueue : UploadQueue {
    val tasks = linkedMapOf<String, UploadTask>()
    override suspend fun upsert(task: UploadTask) { tasks[task.id] = task }
    override suspend fun all() = tasks.values.toList()
    override suspend fun pending() = tasks.values.filter { it.state == UploadState.QUEUED }
    override suspend fun byId(id: String) = tasks[id]
    override suspend fun setProgress(id: String, uploadedBytes: Long, tusId: String?) = Unit
    override suspend fun setState(id: String, state: UploadState, error: String?) = Unit
    override suspend fun delete(id: String) { tasks.remove(id) }
    override suspend fun deleteAll() = tasks.clear()
}

class FolderUploaderTest {
    private val queue = MemoryQueue()
    private val created = mutableListOf<String>()
    private val files = FakeFileSystem().apply {
        createDirectories("/staged".toPath())
        listOf("1", "2", "3").forEach { write("/staged/$it".toPath()) { writeUtf8("data") } }
    }

    private fun TestScope.uploader(
        dropCreates: Boolean = false,
        existingDirs: Set<String> = emptySet(),
        existingFiles: Set<String> = emptySet(),
    ): FolderUploader {
        val json = headersOf(HttpHeaders.ContentType, "application/json")
        val engine = MockEngine { request ->
            val path = request.url.encodedPath.removePrefix("/api/fs/")
            when {
                request.method == HttpMethod.Post -> {
                    if (dropCreates) throw IllegalStateException("connection reset")
                    // Like the server: one level per request.
                    val parent = path.substringBeforeLast('/', "")
                    if (existingFiles.any { path.startsWith("$it/") }) {
                        respond("""{"error":"Not a directory"}""", HttpStatusCode.InternalServerError, json)
                    } else if (path in existingDirs || path in existingFiles) {
                        respond("""{"error":"Directory already exists"}""", HttpStatusCode.Conflict, json)
                    } else if (parent != "dst" && parent.isNotEmpty() && parent !in created + existingDirs) {
                        respond("""{"error":"Parent directory does not exist"}""", HttpStatusCode.NotFound, json)
                    } else {
                    created += path
                    respond("""{"message":"ok"}""", HttpStatusCode.Created, json)
                    }
                }
                path in existingFiles -> respond(
                    """{"name":"f","path":"$path","is_dir":false,"size":1,"modified":"m"}""",
                    HttpStatusCode.OK,
                    json,
                )
                path in existingDirs && request.url.encodedPath.startsWith("/api/fs/") -> respond(
                    """{"path":"$path","items":[]}""",
                    HttpStatusCode.OK,
                    json,
                )
                path == "dst/trip" -> respond(
                    """{"path":"dst/trip","items":[{"name":"a.jpg","path":"dst/trip/a.jpg","is_dir":false,"size":1,"modified":"m"}]}""",
                    HttpStatusCode.OK,
                    json,
                )
                else -> respond("""{"error":"Not found"}""", HttpStatusCode.NotFound, json)
            }
        }
        val api = ApiClient(HttpClientFactory().create(engine))
        val auth = FakeAuthRepository()
        val manager = UploadManager(api, auth, queue, files, TestDispatchers(StandardTestDispatcher(testScheduler)))
        return FolderUploader(api, auth, manager)
    }

    private val selection = listOf(
        LocalUpload("/staged/1", "trip/a.jpg"),
        LocalUpload("/staged/2", "trip/day 1/b.jpg"),
    )

    @Test
    fun findsTakenNamesInEachFolder() = runTest {
        val result = uploader().existing("dst", selection)

        assertEquals(setOf("trip/a.jpg"), assertIs<AppResult.Success<Set<String>>>(result).value)
    }

    @Test
    fun createsFoldersAndQueuesEveryFileWithTheChoice() = runTest {
        val result = uploader().enqueue("dst", selection, listOf("trip/empty/deeper"), UploadConflict.RENAME)

        assertEquals(
            listOf("dst/trip", "dst/trip/day%201", "dst/trip/empty", "dst/trip/empty/deeper"),
            created,
        )
        assertEquals(
            listOf("dst/trip" to "a.jpg", "dst/trip/day 1" to "b.jpg"),
            queue.tasks.values.map { it.destination to it.filename },
        )
        assertEquals(listOf(UploadConflict.RENAME, UploadConflict.RENAME), queue.tasks.values.map { it.conflict })
        assertEquals(listOf("trip/a.jpg", "trip/day 1/b.jpg"), result.files.map { it.relativePath })
        assertEquals(List(4) { BulkOutcome.DONE }, result.folders.map { it.outcome })
    }

    @Test
    fun createsEveryAncestorOfNestedAndEmptyFoldersParentsFirst() = runTest {
        val result = uploader(existingDirs = setOf("dst/a")).enqueue(
            "dst",
            listOf(LocalUpload("/staged/1", "a/sub/deeper/c.txt")),
            listOf("a/x/emptyleaf"),
            UploadConflict.FAIL,
        )

        assertEquals(listOf("dst/a/sub", "dst/a/x", "dst/a/sub/deeper", "dst/a/x/emptyleaf"), created)
        // "a" was already there, which is not an error.
        assertEquals(List(5) { BulkOutcome.DONE }, result.folders.map { it.outcome })
    }

    @Test
    fun aFileHoldingTheTargetNameFailsThatFolderOnly() = runTest {
        val result = uploader(existingFiles = setOf("dst/a"))
            .enqueue("dst", emptyList(), listOf("a", "b/c"), UploadConflict.FAIL)

        assertEquals(listOf("dst/b", "dst/b/c"), created)
        assertEquals(
            listOf("dst/a" to BulkOutcome.FAILED, "dst/b" to BulkOutcome.DONE, "dst/b/c" to BulkOutcome.DONE),
            result.folders.map { it.path to it.outcome },
        )
    }

    @Test
    fun aFileHoldingAnAncestorNameFailsItsDescendantsWithoutSendingThem() = runTest {
        val result = uploader(existingFiles = setOf("dst/a"))
            .enqueue("dst", emptyList(), listOf("a/x/y", "b/c"), UploadConflict.FAIL)

        assertEquals(listOf("dst/b", "dst/b/c"), created)
        assertEquals(
            mapOf(
                "dst/a" to BulkOutcome.FAILED,
                "dst/b" to BulkOutcome.DONE,
                "dst/a/x" to BulkOutcome.FAILED,
                "dst/b/c" to BulkOutcome.DONE,
                "dst/a/x/y" to BulkOutcome.FAILED,
            ),
            result.folders.associate { it.path to it.outcome },
        )
    }

    @Test
    fun replaceWithoutAKnownTakenSetAppliesToEveryFile() = runTest {
        uploader().enqueue("dst", selection, emptyList(), UploadConflict.REPLACE, taken = null)

        assertEquals(List(2) { UploadConflict.REPLACE }, queue.tasks.values.map { it.conflict })
    }

    @Test
    fun replaceAppliesToTakenFilesOnly() = runTest {
        uploader().enqueue("dst", selection, emptyList(), UploadConflict.REPLACE, taken = setOf("trip/a.jpg"))

        assertEquals(
            listOf(UploadConflict.REPLACE, UploadConflict.FAIL),
            queue.tasks.values.map { it.conflict },
        )
    }

    @Test
    fun unsafeAndUnreadableFilesAreReportedAndTheRestQueued() = runTest {
        val result = uploader().enqueue(
            "",
            listOf(
                LocalUpload("/staged/1", "../evil"),
                LocalUpload("/staged/missing", "gone.txt"),
                LocalUpload("/staged/3", "ok.txt"),
            ),
            emptyList(),
            UploadConflict.FAIL,
        )

        assertNotNull(result.files[0].error)
        assertNotNull(result.files[1].error)
        assertNull(result.files[2].error)
        assertEquals(listOf("ok.txt"), queue.tasks.values.map { it.filename })
        assertEquals(emptyList(), created)
    }

    @Test
    fun aDroppedFolderRequestStopsFolderCreationButStillQueuesFiles() = runTest {
        val result = uploader(dropCreates = true)
            .enqueue("dst", selection, listOf("x", "y"), UploadConflict.FAIL)

        assertEquals(
            listOf(BulkOutcome.UNKNOWN) + List(3) { BulkOutcome.NOT_SENT },
            result.folders.map { it.outcome },
        )
        assertEquals(2, queue.tasks.size)
    }
}
