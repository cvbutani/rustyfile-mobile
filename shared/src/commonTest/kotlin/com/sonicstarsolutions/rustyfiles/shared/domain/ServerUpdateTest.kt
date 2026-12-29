package com.sonicstarsolutions.rustyfiles.shared.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ServerUpdateTest {
    @Test
    fun onlyNewerReleaseCountsAsUpdate() {
        assertTrue(ServerUpdate("1.0.0", "1.1.0", "https://example.test/release").isAvailable)
        assertFalse(ServerUpdate("1.0.0", "1.0.0", "https://example.test/release").isAvailable)
        assertFalse(ServerUpdate("1.1.0", "1.0.0", "https://example.test/release").isAvailable)
    }

    @Test
    fun labelNormalizesLeadingV() {
        val update = ServerUpdate("v1.0.0", "v1.1.0", "https://example.test/release")
        assertEquals("v1.0.0 → v1.1.0", update.label)
    }

    @Test
    fun versionsCompareNumericallyAndHandlePrereleases() {
        assertEquals(0, ServerVersion.compare("1.0.0", "v1.0"))
        assertTrue(ServerVersion.compare("1.10.0", "1.9.9") > 0)
        assertTrue(ServerVersion.compare("1.0.0", "1.0.0-rc.1") > 0)
        assertTrue(ServerVersion.compare("1.0.0-rc.1", "1.0.0-beta.2") > 0)
        assertTrue(ServerVersion.compare("1.0.0", "1.0.0+build.5") == 0)
    }
}
