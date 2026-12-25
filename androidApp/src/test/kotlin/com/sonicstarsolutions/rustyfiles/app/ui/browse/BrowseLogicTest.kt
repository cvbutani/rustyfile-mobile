package com.sonicstarsolutions.rustyfiles.app.ui.browse

import com.sonicstarsolutions.rustyfiles.shared.domain.FileSort
import com.sonicstarsolutions.rustyfiles.shared.domain.SnippetSegment
import com.sonicstarsolutions.rustyfiles.shared.domain.SortDirection
import com.sonicstarsolutions.rustyfiles.shared.domain.SortField
import org.junit.Assert.assertEquals
import org.junit.Test

class BrowseLogicTest {
    @Test
    fun storedSortRoundTripsAndBadValuesFallBack() {
        assertEquals(FileSort(SortField.SIZE, SortDirection.DESCENDING), decodeSort("SIZE", "DESCENDING"))
        assertEquals(FileSort(), decodeSort(null, null))
        assertEquals(FileSort(), decodeSort("COLOUR", "SIDEWAYS"))
    }

    @Test
    fun choosingTheCurrentFieldReversesIt() {
        val reversed = nextSort(FileSort(), SortField.NAME)
        assertEquals(SortDirection.DESCENDING, reversed.order)
        assertEquals(FileSort(), nextSort(reversed, SortField.NAME))
    }

    @Test
    fun aNewFieldStartsInItsNaturalDirection() {
        assertEquals(SortDirection.DESCENDING, nextSort(FileSort(), SortField.MODIFIED).order)
        assertEquals(SortDirection.DESCENDING, nextSort(FileSort(), SortField.SIZE).order)
        assertEquals(SortDirection.ASCENDING, nextSort(FileSort(), SortField.TYPE).order)
    }

    @Test
    fun snippetWhitespaceCollapsesButHighlightsStay() {
        assertEquals(
            listOf(SnippetSegment("a b ", false), SnippetSegment("hit", true)),
            flattenSnippet(listOf(SnippetSegment("a\n\n  b\t", false), SnippetSegment("hit", true))),
        )
    }
}
