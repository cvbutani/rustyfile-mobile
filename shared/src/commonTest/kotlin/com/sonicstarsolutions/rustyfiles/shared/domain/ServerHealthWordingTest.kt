package com.sonicstarsolutions.rustyfiles.shared.domain

import kotlin.test.Test
import kotlin.test.assertEquals

class ServerHealthWordingTest {
    @Test
    fun healthyAndDegradedSummariesNameTheDatabase() {
        assertEquals("Healthy · Database connected", ServerHealthWording.summary("ok", "connected"))
        assertEquals("Degraded · Database unreachable", ServerHealthWording.summary("degraded", "unreachable"))
    }

    @Test
    fun unknownValuesPassThrough() {
        assertEquals("Maintenance · Database checking", ServerHealthWording.summary("Maintenance", "checking"))
        assertEquals("Unknown", ServerHealthWording.summary("", ""))
    }

    @Test
    fun versionIsPrefixedOrReportedMissing() {
        assertEquals("v1.2.3", ServerHealthWording.version("1.2.3"))
        assertEquals("Not reported", ServerHealthWording.version(null))
        assertEquals("Not reported", ServerHealthWording.version("  "))
    }
}
