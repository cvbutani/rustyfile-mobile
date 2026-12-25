package com.sonicstarsolutions.rustyfiles.shared.db

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.sonicstarsolutions.rustyfiles.shared.network.dto.FileEntryDto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SqlDelightCacheTest {
    private fun cache(): SqlDelightCache {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        RustyFileDatabase.Schema.create(driver)
        return SqlDelightCache(RustyFileDatabase(driver), Dispatchers.Unconfined)
    }

    private fun entry(path: String, isDir: Boolean = !path.substringAfterLast('/').contains('.')) =
        FileEntryDto(
            name = path.substringAfterLast('/'),
            path = path,
            isDir = isDir,
            size = if (isDir) 0 else 7,
            modified = "2026-01-01T00:00:00Z",
            mimeType = if (isDir) null else "text/plain",
            extension = if (isDir) null else "txt",
        )

    @Test
    fun upsertAndQueryChildren() = runTest {
        val cache = cache()
        cache.upsert(listOf(entry("a.txt"), entry("dir", isDir = true), entry("dir/b.txt")))

        assertEquals(3, cache.count())
        assertEquals(setOf("dir", "a.txt"), cache.children("").map { it.name }.toSet())
        assertEquals(listOf("dir/b.txt"), cache.children("dir").map { it.path })
        assertEquals("dir/b.txt", cache.get("dir/b.txt")?.path)
    }

    @Test
    fun removeDeletesTheSubtree() = runTest {
        val cache = cache()
        cache.upsert(listOf(entry("keep.txt"), entry("dir", isDir = true), entry("dir/deep/c.txt")))

        cache.remove("dir")

        assertNull(cache.get("dir"))
        assertNull(cache.get("dir/deep/c.txt"))
        assertNotNull(cache.get("keep.txt"))
    }

    @Test
    fun renameUpdatesTheMovedEntrysName() = runTest {
        val cache = cache()
        cache.upsert(listOf(entry("old", isDir = true), entry("old/a.txt")))

        cache.rename("old", "moved/new")

        assertEquals("new", cache.get("moved/new")?.name)
        assertEquals("a.txt", cache.get("moved/new/a.txt")?.name)
    }

    @Test
    fun renameMovesTheSubtree() = runTest {
        val cache = cache()
        cache.upsert(listOf(entry("old", isDir = true), entry("old/a.txt")))

        cache.rename("old", "new")

        assertNull(cache.get("old/a.txt"))
        assertEquals("new/a.txt", cache.children("new").single().path)
    }

    @Test
    fun removeAndRenameMatchCaseExactly() = runTest {
        val cache = cache()
        cache.upsert(listOf(entry("Docs", isDir = true), entry("Docs/a.txt"), entry("docs/b.txt")))

        cache.rename("Docs", "Moved")

        assertNotNull(cache.get("docs/b.txt"))
        assertNull(cache.get("Moved/b.txt"))
        assertNotNull(cache.get("Moved/a.txt"))

        cache.upsert(entry("DOCS/c.txt"))
        cache.remove("docs")

        assertNull(cache.get("docs/b.txt"))
        assertNotNull(cache.get("DOCS/c.txt"))
    }

    @Test
    fun wildcardCharactersInAPathAreLiteral() = runTest {
        val cache = cache()
        cache.upsert(listOf(entry("a_%/x.txt"), entry("ab/y.txt"), entry("a_%0.txt")))

        cache.remove("a_%")

        assertNull(cache.get("a_%/x.txt"))
        assertNotNull(cache.get("ab/y.txt"))
        assertNotNull(cache.get("a_%0.txt"))
    }

    @Test
    fun cursorRoundTrip() = runTest {
        val cache = cache()
        assertEquals(0, cache.cursor())

        cache.setCursor(99)
        assertEquals(99, cache.cursor())

        cache.clearState()
        assertEquals(0, cache.cursor())
    }

    @Test
    fun clearWipesTheTree() = runTest {
        val cache = cache()
        cache.upsert(listOf(entry("a.txt"), entry("b.txt")))

        cache.clear()

        assertEquals(0, cache.count())
        assertTrue(cache.children("").isEmpty())
    }
}
