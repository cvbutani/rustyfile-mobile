package com.sonicstarsolutions.rustyfiles.shared.domain

import kotlin.test.Test
import kotlin.test.assertEquals

class SafeFileNameTest {
    @Test
    fun keepsOrdinaryNames() {
        assertEquals("report v2.pdf", safeFileName("report v2.pdf"))
        assertEquals(".env", safeFileName(".env"))
    }

    @Test
    fun stripsDirectoryComponents() {
        assertEquals("x.xml", safeFileName("../../shared_prefs/x.xml"))
        assertEquals("x.db", safeFileName("..\\..\\x.db"))
        assertEquals("passwd", safeFileName("/etc/passwd"))
    }

    @Test
    fun replacesNamesThatAreNotFiles() {
        listOf("", ".", "..", "a/..", "dir/", "  ").forEach {
            assertEquals("file", safeFileName(it), "input: '$it'")
        }
    }
}
