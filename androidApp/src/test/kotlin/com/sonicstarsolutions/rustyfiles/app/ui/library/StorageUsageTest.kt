package com.sonicstarsolutions.rustyfiles.app.ui.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StorageUsageTest {
    @Test
    fun noMeterWithoutATotal() {
        assertNull(storageUsage(null, 10))
        assertNull(storageUsage(0, 0))
    }

    @Test
    fun usedFractionNeedsFreeSpaceAndStaysInRange() {
        assertNull(storageUsage(100, null)?.usedFraction)
        assertEquals(0.75f, storageUsage(100, 25)?.usedFraction)
        assertEquals(0f, storageUsage(100, 500)?.usedFraction)
    }
}
