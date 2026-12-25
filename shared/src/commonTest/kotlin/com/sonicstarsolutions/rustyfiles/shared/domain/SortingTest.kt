package com.sonicstarsolutions.rustyfiles.shared.domain

import com.sonicstarsolutions.rustyfiles.shared.network.dto.FileEntryDto
import com.sonicstarsolutions.rustyfiles.shared.network.dto.SearchHitDto
import kotlin.test.Test
import kotlin.test.assertEquals

class SortingTest {
    private fun entry(
        name: String,
        isDir: Boolean = false,
        size: Long = 1,
        modified: String = "2026-01-01T00:00:00Z",
    ) = FileEntryDto(
        name = name,
        path = name,
        isDir = isDir,
        size = size,
        modified = modified,
        extension = if (isDir) null else name.substringAfterLast('.', "").ifEmpty { null },
    )

    private val entries = listOf(
        entry("b.txt", size = 1, modified = "2026-01-01T00:00:00.500Z"),
        entry("zoo", isDir = true),
        entry("A.zip", size = 3, modified = "2026-01-01T00:00:00Z"),
        entry("art", isDir = true),
        entry("c.md", size = 2, modified = "2026-01-02T00:00:00Z"),
    )

    private fun names(sort: FileSort) = sortEntries(entries, sort).map { it.name }

    @Test
    fun foldersStayFirstInBothDirections() {
        assertEquals(listOf("art", "zoo", "A.zip", "b.txt", "c.md"), names(FileSort()))
        assertEquals(
            listOf("zoo", "art", "c.md", "b.txt", "A.zip"),
            names(FileSort(SortField.NAME, SortDirection.DESCENDING)),
        )
    }

    @Test
    fun sortsBySizeModifiedAndType() {
        assertEquals(listOf("b.txt", "c.md", "A.zip"), names(FileSort(SortField.SIZE)).drop(2))
        // A fractional second is later than the whole second, though it sorts first as text.
        assertEquals(listOf("A.zip", "b.txt", "c.md"), names(FileSort(SortField.MODIFIED)).drop(2))
        assertEquals(listOf("c.md", "b.txt", "A.zip"), names(FileSort(SortField.TYPE)).drop(2))
    }

    @Test
    fun snippetMarkersBecomeHighlightedSegments() {
        val hit = SearchHitDto(
            name = "a.txt",
            path = "a.txt",
            isDir = false,
            size = 1,
            modified = "",
            snippet = "say \uE000hello\uE001 there",
        )

        assertEquals(
            listOf(
                SnippetSegment("say ", false),
                SnippetSegment("hello", true),
                SnippetSegment(" there", false),
            ),
            hit.snippetSegments,
        )
        assertEquals(emptyList(), hit.copy(snippet = null).snippetSegments)
    }
}
