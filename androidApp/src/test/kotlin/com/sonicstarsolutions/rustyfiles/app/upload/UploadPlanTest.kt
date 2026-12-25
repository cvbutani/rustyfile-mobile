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
}
