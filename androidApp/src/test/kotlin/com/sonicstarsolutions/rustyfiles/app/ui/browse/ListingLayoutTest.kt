package com.sonicstarsolutions.rustyfiles.app.ui.browse

import org.junit.Assert.assertEquals
import org.junit.Test

class ListingLayoutTest {
    @Test
    fun listRowsRoundTripAroundHeaders() {
        for (layout in listOf(ListingLayout(2, 3), ListingLayout(0, 3), ListingLayout(3, 0))) {
            for (item in 1 until layout.folders + layout.files) {
                assertEquals(item, layout.itemAtList(layout.listIndexOf(item)))
            }
        }
        assertEquals(2, ListingLayout(2, 3).itemAtList(3))
    }
}
