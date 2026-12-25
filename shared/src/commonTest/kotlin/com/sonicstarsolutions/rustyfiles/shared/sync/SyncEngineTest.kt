package com.sonicstarsolutions.rustyfiles.shared.sync

import com.sonicstarsolutions.rustyfiles.shared.FakeAuthRepository
import com.sonicstarsolutions.rustyfiles.shared.FakeCache
import com.sonicstarsolutions.rustyfiles.shared.core.AppResult
import com.sonicstarsolutions.rustyfiles.shared.network.ApiClient
import com.sonicstarsolutions.rustyfiles.shared.network.HttpClientFactory
import com.sonicstarsolutions.rustyfiles.shared.network.dto.FileEntryDto
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandler
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

private fun entry(path: String, isDir: Boolean = false) = FileEntryDto(
    name = path.substringAfterLast('/'),
    path = path,
    isDir = isDir,
    size = if (isDir) 0 else 3,
    modified = "2026-01-01T00:00:00Z",
    mimeType = if (isDir) null else "text/plain",
    extension = if (isDir) null else "txt",
)

private fun MockRequestHandleScope.json(body: String, status: HttpStatusCode = HttpStatusCode.OK) =
    respond(body, status, headersOf(HttpHeaders.ContentType, "application/json"))

private fun listing(vararg items: FileEntryDto, nextCursor: String? = null): String {
    val itemsJson = items.joinToString(",") { e ->
        """{"name":"${e.name}","path":"${e.path}","is_dir":${e.isDir},"size":${e.size},"modified":"${e.modified}","mime_type":${e.mimeType?.let { "\"$it\"" } ?: "null"},"extension":${e.extension?.let { "\"$it\"" } ?: "null"}}"""
    }
    return """{"path":"","items":[$itemsJson],"num_dirs":0,"num_files":${items.size},"next_cursor":${nextCursor?.let { "\"$it\"" } ?: "null"}}"""
}

private fun fileInfo(path: String): String =
    """{"name":"${path.substringAfterLast('/')}","path":"$path","is_dir":false,"size":3,"modified":"2026-01-01T00:00:00Z","mime_type":"text/plain","extension":"txt","etag":"\"abc\""}"""

private fun changesPage(
    vararg changes: Pair<Long, String>,
    nextCursor: Long,
    hasMore: Boolean = false,
    reset: Boolean = false,
): String {
    val rows = changes.joinToString(",") { (id, path) ->
        """{"id":$id,"path":"$path","kind":"modified","old_path":null,"ts":1}"""
    }
    return """{"changes":[$rows],"next_cursor":$nextCursor,"has_more":$hasMore,"reset":$reset}"""
}

class SyncEngineTest {
    private fun engine(
        cache: FakeCache = FakeCache(),
        handler: MockRequestHandler,
    ): Pair<SyncEngine, FakeCache> {
        val client = ApiClient(HttpClientFactory().create(MockEngine(handler)))
        return SyncEngine(client, FakeAuthRepository(), cache, cache) to cache
    }

    @Test
    fun fullSyncWalksTheTreeAndMovesTheCursorToTheHead() = runTest {
        val (sync, cache) = engine { request ->
            val path = request.url.encodedPath
            when {
                path == "/api/changes" -> {
                    val since = request.url.parameters["since"]
                    if (since == Long.MAX_VALUE.toString()) {
                        json(changesPage(nextCursor = 42, reset = true))
                    } else {
                        json(changesPage(nextCursor = 0, reset = true))
                    }
                }
                path == "/api/fs" -> json(listing(entry("a.txt"), entry("dir", isDir = true)))
                path == "/api/fs/dir" -> json(listing(entry("dir/b.txt")))
                else -> json("""{"error":"unexpected"}""", HttpStatusCode.NotFound)
            }
        }

        val outcome = sync.sync()

        assertIs<AppResult.Success<SyncOutcome>>(outcome)
        assertEquals(SyncOutcome.FullResync, outcome.value)
        assertEquals(3, cache.nodes.size)
        assertTrue(cache.nodes.containsKey("dir/b.txt"))
        assertEquals(42, cache.cursor())
    }

    @Test
    fun incrementalChangesAreAppliedAndTheCursorAdvances() = runTest {
        val cache = FakeCache().apply { nodes["a.txt"] = entry("a.txt") }
        val (sync, _) = engine(cache) { request ->
            val path = request.url.encodedPath
            when {
                path == "/api/changes" -> json(
                    changesPage(7L to "a.txt", nextCursor = 7),
                )
                path == "/api/fs/a.txt" -> json(fileInfo("a.txt"))
                else -> json("""{"error":"unexpected"}""", HttpStatusCode.NotFound)
            }
        }

        val outcome = sync.sync()

        assertIs<AppResult.Success<SyncOutcome>>(outcome)
        assertEquals(SyncOutcome.Applied(1), outcome.value)
        assertEquals(7, cache.cursor())
    }

    @Test
    fun deletedChangesRemoveSubtrees() = runTest {
        val cache = FakeCache().apply {
            nodes["dir/a.txt"] = entry("dir/a.txt")
            nodes["dir/deep/b.txt"] = entry("dir/deep/b.txt")
            nodes["keep.txt"] = entry("keep.txt")
        }
        val (sync, _) = engine(cache) {
            json("""{"changes":[{"id":3,"path":"dir","kind":"deleted","old_path":null,"ts":1}],"next_cursor":3,"has_more":false,"reset":false}""")
        }

        val outcome = sync.sync()

        assertIs<AppResult.Success<SyncOutcome>>(outcome)
        assertEquals(setOf("keep.txt"), cache.nodes.keys)
    }

    @Test
    fun renamedChangesMoveSubtrees() = runTest {
        val cache = FakeCache().apply {
            nodes["old/a.txt"] = entry("old/a.txt")
        }
        val (sync, _) = engine(cache) {
            json("""{"changes":[{"id":4,"path":"new","kind":"renamed","old_path":"old","ts":1}],"next_cursor":4,"has_more":false,"reset":false}""")
        }

        val outcome = sync.sync()

        assertIs<AppResult.Success<SyncOutcome>>(outcome)
        assertEquals(setOf("new/a.txt"), cache.nodes.keys)
        assertEquals(4, cache.cursor())
    }

    @Test
    fun missingPathOnRefreshIsTreatedAsDeletion() = runTest {
        val cache = FakeCache().apply { nodes["gone.txt"] = entry("gone.txt") }
        val (sync, _) = engine(cache) { request ->
            if (request.url.encodedPath == "/api/changes") {
                json(changesPage(9L to "gone.txt", nextCursor = 9))
            } else {
                json("""{"error":"Not found"}""", HttpStatusCode.NotFound)
            }
        }

        val outcome = sync.sync()

        assertIs<AppResult.Success<SyncOutcome>>(outcome)
        assertFalse(cache.nodes.containsKey("gone.txt"))
    }

    @Test
    fun paginationContinuesUntilHasMoreIsFalse() = runTest {
        var calls = 0
        val cache = FakeCache()
        val (sync, _) = engine(cache) { request ->
            val since = request.url.parameters["since"]
            when (request.url.encodedPath) {
                "/api/changes" -> {
                    calls++
                    when (since) {
                        "0" -> json(changesPage(1L to "a.txt", nextCursor = 1, hasMore = true))
                        "1" -> json(changesPage(2L to "b.txt", nextCursor = 2, hasMore = false))
                        else -> json(changesPage(nextCursor = 2, reset = true))
                    }
                }
                else -> json(fileInfo(request.url.encodedPath.removePrefix("/api/fs/")))
            }
        }

        val outcome = sync.sync()

        assertIs<AppResult.Success<SyncOutcome>>(outcome)
        assertEquals(SyncOutcome.Applied(2), outcome.value)
        assertEquals(2, cache.cursor())
        assertEquals(2, calls)
    }

    /** Serves [tree] (parent path to direct children) plus one journal row. */
    private fun treeServer(
        tree: Map<String, List<FileEntryDto>>,
        path: String,
        kind: String = "modified",
        oldPath: String? = null,
    ): MockRequestHandler = { request ->
        val requested = request.url.encodedPath.removePrefix("/api/fs").removePrefix("/")
        val old = oldPath?.let { "\"$it\"" } ?: "null"
        val children = tree[requested]
        val file = tree.values.flatten().firstOrNull { it.path == requested && !it.isDir }
        when {
            request.url.encodedPath == "/api/changes" -> json(
                """{"changes":[{"id":5,"path":"$path","kind":"$kind","old_path":$old,"ts":1}],"next_cursor":5,"has_more":false,"reset":false}""",
            )
            children != null -> json(listing(*children.toTypedArray()))
            file != null -> json(fileInfo(file.path))
            else -> json("""{"error":"Not found"}""", HttpStatusCode.NotFound)
        }
    }

    @Test
    fun aNewFolderIsCachedItself() = runTest {
        val tree = mapOf("" to listOf(entry("new", isDir = true)), "new" to emptyList())
        val (sync, cache) = engine(handler = treeServer(tree, "new", kind = "created"))

        assertIs<AppResult.Success<SyncOutcome>>(sync.sync())

        assertEquals(setOf("new"), cache.nodes.keys)
    }

    @Test
    fun aTreeMovedInOutsideTheApiIsWalked() = runTest {
        // The watcher journals only the top of a moved tree.
        val tree = mapOf(
            "" to listOf(entry("top", isDir = true)),
            "top" to listOf(entry("top/a.txt"), entry("top/sub", isDir = true)),
            "top/sub" to listOf(entry("top/sub/deep", isDir = true)),
            "top/sub/deep" to listOf(entry("top/sub/deep/b.txt")),
        )
        val (sync, cache) = engine(handler = treeServer(tree, "top"))

        assertIs<AppResult.Success<SyncOutcome>>(sync.sync())

        assertEquals(
            setOf("top", "top/a.txt", "top/sub", "top/sub/deep", "top/sub/deep/b.txt"),
            cache.nodes.keys,
        )
    }

    @Test
    fun refreshingAFolderDropsVanishedSubtrees() = runTest {
        val cache = FakeCache().apply {
            listOf(entry("dir", isDir = true), entry("dir/old", isDir = true), entry("dir/old/a.txt"))
                .forEach { nodes[it.path] = it }
        }
        val tree = mapOf("" to listOf(entry("dir", isDir = true)), "dir" to emptyList())
        val (sync, _) = engine(cache, treeServer(tree, "dir"))

        assertIs<AppResult.Success<SyncOutcome>>(sync.sync())

        assertEquals(setOf("dir"), cache.nodes.keys)
    }

    @Test
    fun aFileInAnUnknownFolderCachesTheFolderToo() = runTest {
        val tree = mapOf(
            "" to listOf(entry("a", isDir = true)),
            "a" to listOf(entry("a/b", isDir = true)),
            "a/b" to listOf(entry("a/b/c.txt")),
        )
        val (sync, cache) = engine(handler = treeServer(tree, "a/b/c.txt"))

        assertIs<AppResult.Success<SyncOutcome>>(sync.sync())

        assertEquals(setOf("a", "a/b", "a/b/c.txt"), cache.nodes.keys)
    }

    @Test
    fun renamingAnUncachedFolderFetchesIt() = runTest {
        val tree = mapOf("" to listOf(entry("new", isDir = true)), "new" to listOf(entry("new/a.txt")))
        val (sync, cache) = engine(handler = treeServer(tree, "new", kind = "renamed", oldPath = "old"))

        assertIs<AppResult.Success<SyncOutcome>>(sync.sync())

        assertEquals(setOf("new", "new/a.txt"), cache.nodes.keys)
    }

    @Test
    fun renamingAFolderRenamesItsEntry() = runTest {
        val cache = FakeCache().apply { nodes["old"] = entry("old", isDir = true) }
        val (sync, _) = engine(cache, treeServer(emptyMap(), "new", kind = "renamed", oldPath = "old"))

        assertIs<AppResult.Success<SyncOutcome>>(sync.sync())

        assertEquals("new", cache.nodes.getValue("new").name)
    }

    /** [server], except that listing [path] fails with [status]. */
    private fun failingListing(
        path: String,
        status: HttpStatusCode,
        server: MockRequestHandler,
    ): MockRequestHandler = { request ->
        if (request.url.encodedPath == "/api/fs/$path") {
            json("""{"error":"nope"}""", status)
        } else {
            server(request)
        }
    }

    private val lockedTree = mapOf(
        "" to listOf(entry("top", isDir = true)),
        "top" to listOf(entry("top/locked", isDir = true), entry("top/a.txt")),
    )

    @Test
    fun anUnlistableSubfolderIsSkipped() = runTest {
        val server = failingListing("top/locked", HttpStatusCode.InternalServerError, treeServer(lockedTree, "top"))
        val (sync, cache) = engine(handler = server)

        assertIs<AppResult.Success<SyncOutcome>>(sync.sync())

        assertEquals(setOf("top", "top/a.txt"), cache.nodes.keys)
        assertEquals(5, cache.cursor())
    }

    @Test
    fun aChangeToAnUnlistableFolderDoesNotBlockTheCursor() = runTest {
        val server = failingListing(
            "top/locked",
            HttpStatusCode.InternalServerError,
            treeServer(lockedTree, "top/locked"),
        )
        val (sync, cache) = engine(handler = server)

        assertIs<AppResult.Success<SyncOutcome>>(sync.sync())

        assertFalse(cache.nodes.containsKey("top/locked"))
        assertEquals(5, cache.cursor())
    }

    @Test
    fun rateLimitsAndExpiredTokensStillStopTheSync() = runTest {
        for (status in listOf(HttpStatusCode.TooManyRequests, HttpStatusCode.Unauthorized)) {
            val server = failingListing("top/locked", status, treeServer(lockedTree, "top"))
            val (sync, cache) = engine(handler = server)

            assertIs<AppResult.Failure>(sync.sync())
            assertEquals(0, cache.cursor())
        }
    }

    @Test
    fun aFullSyncSkipsAnUnlistableFolder() = runTest {
        val server = treeServer(lockedTree, "top")
        val (sync, cache) = engine(
            handler = failingListing("top/locked", HttpStatusCode.InternalServerError) { request ->
                if (request.url.encodedPath == "/api/changes") {
                    json(changesPage(nextCursor = 42, reset = true))
                } else {
                    server(request)
                }
            },
        )

        assertIs<AppResult.Success<SyncOutcome>>(sync.sync())

        assertEquals(setOf("top", "top/a.txt"), cache.nodes.keys)
        assertEquals(42, cache.cursor())
    }

    @Test
    fun aSubfolderSeenOnlyByBrowsingIsStillWalked() = runTest {
        val tree = mapOf(
            "" to listOf(entry("top", isDir = true)),
            "top" to listOf(entry("top/sub", isDir = true)),
            "top/sub" to listOf(entry("top/sub/b.txt")),
        )
        // Browsing "top" cached the subfolder's entry, but not what is in it.
        val cache = FakeCache().apply {
            listOf(entry("top", isDir = true), entry("top/sub", isDir = true)).forEach { nodes[it.path] = it }
        }
        val (sync, _) = engine(cache, treeServer(tree, "top"))

        assertIs<AppResult.Success<SyncOutcome>>(sync.sync())

        assertTrue(cache.nodes.containsKey("top/sub/b.txt"))
    }

    @Test
    fun foldersAreListedWholeSoADeleteCannotShiftAPage() = runTest {
        val limits = mutableListOf<String?>()
        val server = treeServer(lockedTree + ("top/locked" to emptyList()), "top")
        val (sync, _) = engine { request ->
            if (request.url.encodedPath.startsWith("/api/fs")) limits += request.url.parameters["limit"]
            server(request)
        }

        assertIs<AppResult.Success<SyncOutcome>>(sync.sync())

        assertTrue(limits.isNotEmpty())
        assertTrue(limits.all { it == null }, "limits=$limits")
    }

    @Test
    fun aTruncatedListingRemovesNothing() = runTest {
        val cache = FakeCache().apply {
            listOf(entry("dir", isDir = true), entry("dir/beyond.txt")).forEach { nodes[it.path] = it }
        }
        val (sync, _) = engine(cache) { request ->
            if (request.url.encodedPath == "/api/changes") {
                json(changesPage(5L to "dir", nextCursor = 5))
            } else {
                json("""{"path":"dir","items":[],"truncated":true}""")
            }
        }

        assertIs<AppResult.Success<SyncOutcome>>(sync.sync())

        assertTrue(cache.nodes.containsKey("dir/beyond.txt"))
    }

    @Test
    fun errorStopsTheSyncWithoutAdvancingTheCursor() = runTest {
        val cache = FakeCache().apply { cursorValue = 5 }
        val (sync, _) = engine(cache) {
            json("""{"error":"boom"}""", HttpStatusCode.InternalServerError)
        }

        val outcome = sync.sync()

        assertIs<AppResult.Failure>(outcome)
        assertEquals(5, cache.cursor())
    }
}
