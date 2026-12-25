package com.sonicstarsolutions.rustyfiles.app.bulk

import com.sonicstarsolutions.rustyfiles.shared.data.BulkConflict
import com.sonicstarsolutions.rustyfiles.shared.data.BulkOutcome
import com.sonicstarsolutions.rustyfiles.shared.data.PathBulkResult
import com.sonicstarsolutions.rustyfiles.shared.data.PathResult
import com.sonicstarsolutions.rustyfiles.shared.data.TrashBulkResult
import com.sonicstarsolutions.rustyfiles.shared.data.TrashResult
import com.sonicstarsolutions.rustyfiles.shared.network.dto.FileEntryDto
import com.sonicstarsolutions.rustyfiles.shared.network.dto.TrashEntryDto
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BulkControllerTest {
    private val sent = mutableListOf<Pair<List<String>, BulkConflict>>()

    private fun entry(path: String) = FileEntryDto(
        name = path.substringAfterLast('/'),
        path = path,
        isDir = false,
        size = 1,
        modified = "2026-01-01T00:00:00Z",
    )

    private val files = FileBulkController(
        scope = CoroutineScope(Dispatchers.Unconfined),
        copy = { paths, _, conflict ->
            sent += paths to conflict
            PathBulkResult(
                paths.map {
                    when {
                        it == "a/taken" && conflict == BulkConflict.FAIL ->
                            PathResult(it, BulkOutcome.FAILED, 409)
                        it == "a/lost" -> PathResult(it, BulkOutcome.UNKNOWN)
                        else -> PathResult(it, BulkOutcome.DONE)
                    }
                },
                outcomeUnknown = "a/lost" in paths,
            )
        },
        move = { _, _, _ -> error("unused") },
        trash = { error("unused") },
        onChanged = {},
        onNotice = {},
    )

    @Test
    fun onlyTakenNamesAreRetriedAndTheFirstFailuresStay() {
        files.run(FileBulkKind.COPY, listOf(entry("a/ok"), entry("a/taken"), entry("a/lost")), "b")
        assertEquals(listOf("a/taken"), files.state.value.conflict?.entries?.map { it.path })
        files.resolve(BulkConflict.RENAME)
        assertEquals(listOf("a/taken") to BulkConflict.RENAME, sent.last())
        assertEquals(2, sent.size)
        assertNull(files.state.value.conflict)
        assertTrue(files.state.value.report!!.outcomeUnknown)
        assertEquals(1, files.state.value.report!!.lines.size)
    }

    @Test
    fun restoreAsksOnlyForTakenNames() {
        val renamed = mutableListOf<Pair<List<Long>, Boolean>>()
        val trash = TrashController(
            scope = CoroutineScope(Dispatchers.Unconfined),
            restore = { ids, rename ->
                renamed += ids to rename
                TrashBulkResult(
                    ids.map {
                        if (it == 2L && !rename) {
                            TrashResult(it, BulkOutcome.FAILED, 409)
                        } else {
                            TrashResult(it, BulkOutcome.DONE)
                        }
                    },
                )
            },
            empty = { TrashBulkResult(emptyList()) },
            onChanged = {},
            onNotice = {},
        )
        trash.restore(listOf(1L, 2L).map { TrashEntryDto(it, "f$it", false, 1, 0) })
        trash.keepBoth()
        assertEquals(listOf(listOf(1L, 2L) to false, listOf(2L) to true), renamed)
        assertNull(trash.state.value.report)
    }

    @Test
    fun pruneDropsSelectedIdsNoLongerListed() {
        val trash = TrashController(
            scope = CoroutineScope(Dispatchers.Unconfined),
            restore = { _, _ -> TrashBulkResult(emptyList()) },
            empty = { TrashBulkResult(emptyList()) },
            onChanged = {},
            onNotice = {},
        )
        val entries = listOf(1L, 2L).map { TrashEntryDto(it, "f$it", false, 1, 0) }
        trash.startSelecting()
        trash.selectAll(entries)
        trash.prune(entries.drop(1))
        assertEquals(setOf(2L), trash.state.value.selection)
    }
}
