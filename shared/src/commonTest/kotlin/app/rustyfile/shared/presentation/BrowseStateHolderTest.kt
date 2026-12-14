package app.rustyfile.shared.presentation

import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class BrowseStateHolderTest {
    private val stateHolder = BrowseStateHolder()

    @AfterTest
    fun tearDown() {
        stateHolder.clear()
    }

    @Test
    fun initialStateExposesSmokeMessage() {
        assertEquals(BrowseStateHolder.INITIAL_MESSAGE, stateHolder.state.value)
    }

    @Test
    fun updatePublishesNewState() {
        stateHolder.update("updated")

        assertEquals("updated", stateHolder.state.value)
    }
}
