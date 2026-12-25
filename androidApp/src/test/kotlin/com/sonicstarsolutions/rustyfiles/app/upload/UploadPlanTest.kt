package com.sonicstarsolutions.rustyfiles.app.upload

import org.junit.Assert.assertEquals
import org.junit.Test

class UploadPlanTest {
    private fun staged(path: String) = StagedUpload(path, "docs")

    @Test
    fun takenNamesAreAskedAbout() {
        val (free, taken) = splitByName(listOf(staged("/1/a.txt"), staged("/2/b.txt")), setOf("a.txt"))

        assertEquals(listOf(staged("/2/b.txt")), free)
        assertEquals(listOf(staged("/1/a.txt")), taken)
    }

    @Test
    fun laterDuplicatesInOneBatchAreAskedAbout() {
        val (free, taken) = splitByName(listOf(staged("/1/a.txt"), staged("/2/a.txt")), emptySet())

        assertEquals(listOf(staged("/1/a.txt")), free)
        assertEquals(listOf(staged("/2/a.txt")), taken)
    }

    @Test
    fun numbersGoBeforeTheExtension() {
        assertEquals("report (2).pdf", numberedName("report.pdf", 2))
        assertEquals("a.tar (3).gz", numberedName("a.tar.gz", 3))
        assertEquals("notes (2)", numberedName("notes", 2))
        assertEquals(".env (2)", numberedName(".env", 2))
    }
}
