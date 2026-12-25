package com.sonicstarsolutions.rustyfiles.shared.data

import com.sonicstarsolutions.rustyfiles.shared.FakeAuthRepository
import com.sonicstarsolutions.rustyfiles.shared.FakeCache
import com.sonicstarsolutions.rustyfiles.shared.core.AppError
import com.sonicstarsolutions.rustyfiles.shared.core.AppResult
import com.sonicstarsolutions.rustyfiles.shared.network.ApiClient
import com.sonicstarsolutions.rustyfiles.shared.network.HttpClientFactory
import com.sonicstarsolutions.rustyfiles.shared.network.dto.FileEntryDto
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class FileMoverTest {
    private val patches = mutableListOf<String>()

    /** Destination "dst" holds the file `a.txt`, `a (1).txt` and the folder `sub`. */
    private fun mover(): FileMover {
        val engine = MockEngine { request ->
            val json = headersOf(HttpHeaders.ContentType, "application/json")
            if (request.method == HttpMethod.Patch) {
                val body = request.body.toByteArray().decodeToString()
                patches += body
                val taken = """"dst/a.txt"""" in body || """"dst/sub"""" in body
                if (taken && """"overwrite":true""" !in body) {
                    respond("""{"error":"Destination already exists"}""", HttpStatusCode.Conflict, json)
                } else {
                    respond("""{"message":"ok"}""", HttpStatusCode.OK, json)
                }
            } else {
                respond(
                    """{"path":"dst","items":[${node("sub", true)},${node("a.txt", false)},${node("a (1).txt", false)}]}""",
                    HttpStatusCode.OK,
                    json,
                )
            }
        }
        val api = ApiClient(HttpClientFactory().create(engine))
        return FileMover(RemoteFileRepository(api, FakeAuthRepository(), FakeCache()))
    }

    private fun node(name: String, isDir: Boolean) =
        """{"name":"$name","path":"dst/$name","is_dir":$isDir,"size":1,"modified":"m"}"""

    private fun source(name: String, isDir: Boolean = false) =
        FileEntryDto(name, "src/$name", isDir, 1, "m")

    @Test
    fun pickerListsOnlyFolders() = runTest {
        val folders = assertIs<AppResult.Success<List<FileEntryDto>>>(mover().folders("dst"))
        assertEquals(listOf("sub"), folders.value.map { it.name })
    }

    @Test
    fun freeNameMovesWithoutOverwrite() = runTest {
        val result = mover().move(source("b.txt"), "dst")

        assertEquals(MoveResult.Moved("dst/b.txt"), result)
        assertEquals(listOf("""{"destination":"dst/b.txt"}"""), patches)
    }

    @Test
    fun takenNameReportsAConflictThatCanBeReplaced() = runTest {
        val conflict = assertIs<MoveResult.Conflict>(mover().move(source("a.txt"), "dst"))

        assertEquals("dst/a.txt", conflict.destination)
        assertTrue(conflict.canReplace)
    }

    @Test
    fun foldersAreNeverReplaced() = runTest {
        val mover = mover()
        assertFalse(assertIs<MoveResult.Conflict>(mover.move(source("sub", isDir = true), "dst")).canReplace)
        patches.clear()

        val result = mover.move(source("sub", isDir = true), "dst", MoveConflict.REPLACE_PERMANENTLY)

        assertIs<MoveResult.Failed>(result)
        assertEquals(emptyList(), patches)
    }

    @Test
    fun replaceSendsOverwrite() = runTest {
        val result = mover().move(source("a.txt"), "dst", MoveConflict.REPLACE_PERMANENTLY)

        assertEquals(MoveResult.Moved("dst/a.txt"), result)
        assertEquals(listOf("""{"destination":"dst/a.txt","overwrite":true}"""), patches)
    }

    @Test
    fun keepBothPicksTheFirstFreeNumberedName() = runTest {
        val result = mover().move(source("a.txt"), "dst", MoveConflict.KEEP_BOTH)

        assertEquals(MoveResult.Moved("dst/a (2).txt"), result)
    }

    @Test
    fun movingIntoItselfOrTheSameFolderIsRefused() = runTest {
        val mover = mover()
        val folder = source("sub", isDir = true)

        for (target in listOf("src", "src/sub", "src/sub/deeper")) {
            assertFalse(mover.canMoveInto(folder, target))
            val failed = assertIs<MoveResult.Failed>(mover.move(folder, target))
            assertIs<AppError.Validation>(failed.error)
        }
        assertTrue(mover.canMoveInto(folder, ""))
        assertEquals(emptyList(), patches)
    }
}
