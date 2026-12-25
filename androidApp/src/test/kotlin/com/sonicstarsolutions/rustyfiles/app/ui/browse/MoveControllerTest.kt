package com.sonicstarsolutions.rustyfiles.app.ui.browse

import com.sonicstarsolutions.rustyfiles.shared.core.AppResult
import com.sonicstarsolutions.rustyfiles.shared.data.MoveConflict
import com.sonicstarsolutions.rustyfiles.shared.data.MoveResult
import com.sonicstarsolutions.rustyfiles.shared.network.dto.FileEntryDto
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MoveControllerTest {
    private val file = entry("docs/a.txt", isDir = false)
    private val moves = mutableListOf<MoveConflict>()
    private val moved = mutableListOf<String>()
    private val abandoned = mutableListOf<String>()
    private var answer = CompletableDeferred<MoveResult>()

    private val controller = MoveController(
        scope = CoroutineScope(Dispatchers.Unconfined),
        loadFolders = { AppResult.Success(listOf(entry("docs/old", true), entry("docs/new", true))) },
        move = { _, _, conflict ->
            moves += conflict
            answer.await()
        },
        onMoved = { _, destination -> moved += destination },
        onAbandoned = { abandoned += it },
    )

    private fun entry(path: String, isDir: Boolean) = FileEntryDto(
        name = path.substringAfterLast('/'),
        path = path,
        isDir = isDir,
        size = 1,
        modified = "2026-01-01T00:00:00Z",
    )

    private fun answerWith(result: MoveResult) {
        answer.complete(result)
    }

    @Test
    fun startsInTheEntrysFolderAndHidesTheEntryItself() {
        controller.start(entry("docs/old", true))
        assertEquals("docs", controller.state.value?.folder)
        assertEquals(listOf("docs/new"), controller.state.value?.folders?.map { it.path })
    }

    @Test
    fun successClosesThePickerAndReportsTheDestination() {
        controller.start(file)
        controller.submit()
        answerWith(MoveResult.Moved("a.txt"))
        assertNull(controller.state.value)
        assertEquals(listOf("a.txt"), moved)
    }

    @Test
    fun replaceIsRefusedWithoutAReplaceableConflict() {
        controller.start(file)
        controller.submit(MoveConflict.REPLACE_PERMANENTLY)
        answer = CompletableDeferred()
        controller.submit()
        answerWith(MoveResult.Conflict("a.txt", canReplace = false))
        controller.submit(MoveConflict.REPLACE_PERMANENTLY)
        assertEquals(listOf(MoveConflict.FAIL), moves)
        assertEquals("a.txt", controller.state.value?.conflict?.destination)
    }

    @Test
    fun aConflictAfterDismissalDoesNotReopenThePicker() {
        controller.start(file)
        controller.submit()
        controller.dismiss()
        answerWith(MoveResult.Conflict("a.txt", canReplace = true))
        assertNull(controller.state.value)
        assertEquals(1, abandoned.size)
    }
}
