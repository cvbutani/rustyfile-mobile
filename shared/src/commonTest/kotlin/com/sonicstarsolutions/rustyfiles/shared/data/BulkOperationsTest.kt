package com.sonicstarsolutions.rustyfiles.shared.data

import com.sonicstarsolutions.rustyfiles.shared.FakeAuthRepository
import com.sonicstarsolutions.rustyfiles.shared.FakeCache
import com.sonicstarsolutions.rustyfiles.shared.network.ApiClient
import com.sonicstarsolutions.rustyfiles.shared.network.HttpClientFactory
import com.sonicstarsolutions.rustyfiles.shared.network.dto.FileEntryDto
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.plugins.HttpTimeoutCapability
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BulkOperationsTest {
    private val cache = FakeCache()
    private val requests = mutableListOf<String>()

    private fun MockRequestHandleScope.json(body: String, status: HttpStatusCode = HttpStatusCode.OK) =
        respond(body, status, headersOf(HttpHeaders.ContentType, "application/json"))

    private fun operations(
        handler: suspend MockRequestHandleScope.(call: Int, body: String) -> HttpResponseData,
    ): BulkOperations {
        val engine = MockEngine { request ->
            val body = request.body.toByteArray().decodeToString()
            requests += "${request.method.value} ${request.url.encodedPath} $body".trim()
            handler(requests.size, body)
        }
        return BulkOperations(ApiClient(HttpClientFactory().create(engine)), FakeAuthRepository(), cache)
    }

    /** Answers 200 for every path in the request body. */
    private fun MockRequestHandleScope.allDone(body: String): HttpResponseData {
        val paths = Regex("\"(f\\d+)\"").findAll(body).map { it.groupValues[1] }
        return json("""{"results":[${paths.joinToString(",") { """{"path":"$it","status":200}""" }}]}""")
    }

    private fun entry(path: String, isDir: Boolean = false) =
        FileEntryDto(path.substringAfterLast('/'), path, isDir, 1, "m")

    @Test
    fun bulkRequestsWaitAsLongAsTheServer() = runTest {
        val timeouts = mutableListOf<Pair<Long?, Long?>>()
        val engine = MockEngine { request ->
            val timeout = request.getCapabilityOrNull(HttpTimeoutCapability)
            timeouts += timeout?.requestTimeoutMillis to timeout?.socketTimeoutMillis
            json("""{"results":[]}""")
        }
        val operations =
            BulkOperations(ApiClient(HttpClientFactory().create(engine)), FakeAuthRepository(), cache)

        operations.copyItems(listOf("a"), "dst", BulkConflict.FAIL)
        operations.moveItems(listOf("a"), "dst", BulkConflict.FAIL)
        operations.deleteItems(listOf("a"), permanent = false)
        operations.restoreItems(listOf(1L), rename = false)
        operations.emptyTrash()

        assertEquals(5, timeouts.size)
        assertTrue(timeouts.all { (request, socket) -> (request ?: 0) >= 300_000 && (socket ?: 0) >= 300_000 })
    }

    @Test
    fun movePostsTheRequestAndReportsEachItem() = runTest {
        cache.upsert(listOf(entry("a", isDir = true), entry("a/x.txt"), entry("b.txt")))
        val operations = operations { _, _ ->
            json(
                """{"results":[{"path":"a","status":200,"target":"dst/a (1)"},
                {"path":"b.txt","status":409,"error":"Destination already exists"}]}""",
            )
        }

        val result = operations.moveItems(listOf("a", "b.txt"), "dst", BulkConflict.RENAME)

        assertEquals(
            listOf("""POST /api/ops/move {"paths":["a","b.txt"],"destination":"dst","conflict":"rename"}"""),
            requests,
        )
        assertEquals(listOf(BulkOutcome.DONE, BulkOutcome.FAILED), result.items.map { it.outcome })
        assertEquals("dst/a (1)", result.items[0].target)
        assertEquals("Destination already exists", result.items[1].error)
        assertNull(result.error)
        assertEquals(setOf("dst/a (1)", "dst/a (1)/x.txt", "b.txt"), cache.nodes.keys)
    }

    @Test
    fun copyAddsTheNewEntryToTheCacheAndKeepsTheSource() = runTest {
        cache.upsert(entry("b.txt"))
        val operations = operations { _, _ ->
            json("""{"results":[{"path":"b.txt","status":201,"target":"dst/b.txt"}]}""")
        }

        val result = operations.copyItems(listOf("b.txt"), "dst", BulkConflict.FAIL)

        assertTrue(requests.single().startsWith("POST /api/ops/copy "))
        assertEquals(BulkOutcome.DONE, result.items.single().outcome)
        assertEquals(setOf("b.txt", "dst/b.txt"), cache.nodes.keys)
    }

    @Test
    fun deleteIsSentInChunksOfAThousand() = runTest {
        val paths = (1..2001).map { "f$it" }
        cache.upsert(paths.map { entry(it) })
        val operations = operations { _, body -> allDone(body) }

        val result = operations.deleteItems(paths, permanent = true)

        assertEquals(3, requests.size)
        assertTrue(requests.all { it.startsWith("POST /api/ops/delete ") && """"permanent":true""" in it })
        assertEquals(paths, result.items.map { it.path })
        assertTrue(result.items.all { it.outcome == BulkOutcome.DONE })
        assertTrue(cache.nodes.isEmpty())
    }

    @Test
    fun longPathsAreSplitBelowTheBodyLimit() = runTest {
        val paths = (1..600).map { "d$it/" + "x".repeat(2000) }
        val operations = operations { _, _ -> json("""{"results":[]}""") }

        operations.deleteItems(paths, permanent = false)

        assertTrue(requests.size > 1)
        assertTrue(requests.all { it.length < 1024 * 1024 })
    }

    @Test
    fun aTimeoutLeavesTheChunkUnknownAndStopsSending() = runTest {
        val paths = (1..2500).map { "f$it" }
        cache.upsert(paths.map { entry(it) })
        val operations = operations { call, body ->
            if (call == 2) json("""{"error":"Request timeout"}""", HttpStatusCode.RequestTimeout) else allDone(body)
        }

        val result = operations.deleteItems(paths, permanent = false)

        assertEquals(2, requests.size)
        assertEquals(1000, result.items.count { it.outcome == BulkOutcome.DONE })
        assertEquals(1000, result.items.count { it.outcome == BulkOutcome.UNKNOWN })
        assertEquals(500, result.items.count { it.outcome == BulkOutcome.NOT_SENT })
        assertTrue(result.outcomeUnknown)
        assertNotNull(result.error)
        assertEquals(1500, cache.nodes.size)
    }

    @Test
    fun aNetworkErrorIsUnknownAndNotRetried() = runTest {
        val operations = operations { _, _ -> throw IllegalStateException("connection reset") }

        val result = operations.moveItems(listOf("a"), "dst", BulkConflict.FAIL)

        assertEquals(1, requests.size)
        assertEquals(BulkOutcome.UNKNOWN, result.items.single().outcome)
        assertTrue(result.outcomeUnknown)
    }

    @Test
    fun aRejectedRequestFailsItsItems() = runTest {
        val operations = operations { _, _ ->
            json("""{"error":"Destination not found"}""", HttpStatusCode.NotFound)
        }

        val result = operations.copyItems(listOf("a"), "gone", BulkConflict.FAIL)

        assertEquals(BulkOutcome.FAILED, result.items.single().outcome)
        assertEquals(404, result.items.single().status)
        assertEquals("Destination not found", result.error)
        assertEquals(false, result.outcomeUnknown)
    }

    @Test
    fun restoreSendsIdsAndReportsRestoredPaths() = runTest {
        val operations = operations { _, _ ->
            json("""{"results":[{"id":1,"status":200,"path":"a"},{"id":2,"status":409,"error":"taken"}]}""")
        }

        val result = operations.restoreItems(listOf(1L, 2L), rename = true)

        assertEquals(listOf("""POST /api/trash/restore {"ids":[1,2],"rename":true}"""), requests)
        assertEquals(listOf(BulkOutcome.DONE, BulkOutcome.FAILED), result.items.map { it.outcome })
        assertEquals("a", result.items[0].path)
    }

    @Test
    fun emptyTrashReportsPerEntryResults() = runTest {
        val operations = operations { _, _ ->
            json("""{"results":[{"id":1,"status":200},{"id":2,"status":500,"error":"io"}]}""")
        }

        val result = operations.emptyTrash()

        assertEquals(listOf("DELETE /api/trash"), requests)
        assertEquals(listOf(BulkOutcome.DONE, BulkOutcome.FAILED), result.items.map { it.outcome })
    }

    @Test
    fun emptyTrashThatDroppedIsUnknown() = runTest {
        val operations = operations { _, _ -> throw IllegalStateException("connection reset") }

        val result = operations.emptyTrash()

        assertTrue(result.outcomeUnknown)
        assertNotNull(result.error)
    }
}
