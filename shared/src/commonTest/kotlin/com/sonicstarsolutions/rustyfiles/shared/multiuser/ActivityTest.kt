package com.sonicstarsolutions.rustyfiles.shared.multiuser

import com.sonicstarsolutions.rustyfiles.shared.TestDispatchers
import com.sonicstarsolutions.rustyfiles.shared.auth.Account
import com.sonicstarsolutions.rustyfiles.shared.core.AppError
import com.sonicstarsolutions.rustyfiles.shared.core.AppResult
import com.sonicstarsolutions.rustyfiles.shared.domain.ActivityWording
import com.sonicstarsolutions.rustyfiles.shared.network.ApiClient
import com.sonicstarsolutions.rustyfiles.shared.network.HttpClientFactory
import com.sonicstarsolutions.rustyfiles.shared.network.activity
import com.sonicstarsolutions.rustyfiles.shared.network.dto.ActivityEntryDto
import com.sonicstarsolutions.rustyfiles.shared.network.dto.ActivityPageDto
import com.sonicstarsolutions.rustyfiles.shared.network.uploadOffset
import com.sonicstarsolutions.rustyfiles.shared.presentation.activity.ActivityStateHolder
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandler
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val JSON = headersOf(HttpHeaders.ContentType, "application/json")

private fun entry(id: Long, action: String = "upload", path: String? = "a.txt", dest: String? = null) =
    ActivityEntryDto(id, 1_700_000_000, "bob", action, path, dest, "web")

@OptIn(ExperimentalCoroutinesApi::class)
class ActivityTest {
    private fun client(handler: MockRequestHandler) = ApiClient(HttpClientFactory().create(MockEngine(handler)))

    @Test
    fun meNamesTheSignedInUser() = runTest {
        val api = client {
            respond(
                """{"user":{"id":2,"username":"bob","role":"user","created_at":"c","updated_at":"u",
                    "disabled":false,"quota_bytes":null},"shared_folder":"Shared"}""",
                HttpStatusCode.OK,
                JSON,
            )
        }

        val result = assertIs<AppResult.Success<Account?>>(api.validateToken("http://srv", "rf_x"))

        assertEquals(Account(2, "bob", "user", "c"), result.value)
    }

    @Test
    fun aServerWithoutMeIsCheckedWithAListing() = runTest {
        val paths = mutableListOf<String>()
        val api = client { request ->
            paths += request.url.encodedPath
            if (request.url.encodedPath == "/api/auth/me") {
                respond("", HttpStatusCode.NotFound)
            } else {
                respond("{}", HttpStatusCode.OK, JSON)
            }
        }

        val result = assertIs<AppResult.Success<Account?>>(api.validateToken("http://srv", "rf_x"))

        assertNull(result.value)
        assertEquals(listOf("/api/auth/me", "/api/fs"), paths)
    }

    @Test
    fun aPageOfActivityIsParsed() = runTest {
        var query: String? = null
        val api = client { request ->
            query = request.url.encodedQuery
            respond(
                """{"entries":[{"id":9,"ts":1700000000,"username":"bob","action":"upload",
                    "path":null,"dest_path":null,"client":"web"}],"next_before":5}""",
                HttpStatusCode.OK,
                JSON,
            )
        }

        val page = assertIs<AppResult.Success<ActivityPageDto>>(api.activity("http://srv", "rf_x", before = 10)).value

        assertEquals("limit=50&before=10", query)
        assertEquals(5L, page.nextBefore)
        assertNull(page.entries.single().path)
    }

    @Test
    fun wordingMatchesTheWebApp() {
        assertEquals("signed in", ActivityWording.describe(entry(1, "sign_in", path = null)))
        assertEquals("uploaded a.txt", ActivityWording.describe(entry(1)))
        assertEquals("permanently deleted something private", ActivityWording.describe(entry(1, "delete", path = null)))
        assertEquals("moved a.txt to b/a.txt", ActivityWording.describe(entry(1, "move", dest = "b/a.txt")))
        assertEquals("copied a.txt to a private folder", ActivityWording.describe(entry(1, "copy")))
        assertEquals("reticulate a.txt", ActivityWording.describe(entry(1, "reticulate")))
        assertEquals("App", ActivityWording.clientLabel("api_token"))
        assertEquals("cli", ActivityWording.clientLabel("cli"))
    }

    @Test
    fun olderPagesAreAppendedUntilNoneAreLeft() = runTest {
        val asked = mutableListOf<Long?>()
        val holder = ActivityStateHolder(
            fetch = { before ->
                asked += before
                AppResult.Success(
                    if (before == null) ActivityPageDto(listOf(entry(2)), 2) else ActivityPageDto(listOf(entry(1))),
                )
            },
            dispatchers = TestDispatchers(StandardTestDispatcher(testScheduler)),
        )

        holder.refresh()
        advanceUntilIdle()
        holder.loadOlder()
        advanceUntilIdle()
        holder.loadOlder()
        advanceUntilIdle()

        assertEquals(listOf(null, 2L), asked)
        assertEquals(listOf(2L, 1L), holder.state.value.entries.map { it.id })
        holder.reset()
        assertTrue(holder.state.value.entries.isEmpty())
        holder.clear()
    }

    @Test
    fun anOldServerIsReportedAsUnsupported() = runTest {
        val holder = ActivityStateHolder(
            fetch = { AppResult.Failure(AppError.Http(404, "Not Found")) },
            dispatchers = TestDispatchers(StandardTestDispatcher(testScheduler)),
        )

        holder.refresh()
        advanceUntilIdle()

        assertTrue(holder.state.value.unsupported)
        assertNull(holder.state.value.error)
        holder.clear()
    }

    @Test
    fun aQuotaRefusalWithoutABodyKeepsItsMessage() = runTest {
        val api = client { respond("", HttpStatusCode(507, "Insufficient Storage")) }

        val failure = assertIs<AppResult.Failure>(api.uploadOffset("http://srv", "rf_x", "id"))

        assertEquals(AppError.Http(507, "Storage quota exceeded"), failure.error)
    }
}
