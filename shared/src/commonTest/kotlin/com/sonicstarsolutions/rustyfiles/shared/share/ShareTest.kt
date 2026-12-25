package com.sonicstarsolutions.rustyfiles.shared.share

import com.sonicstarsolutions.rustyfiles.shared.TestDispatchers
import com.sonicstarsolutions.rustyfiles.shared.core.AppError
import com.sonicstarsolutions.rustyfiles.shared.core.AppResult
import com.sonicstarsolutions.rustyfiles.shared.domain.ShareWording
import com.sonicstarsolutions.rustyfiles.shared.network.ApiClient
import com.sonicstarsolutions.rustyfiles.shared.network.HttpClientFactory
import com.sonicstarsolutions.rustyfiles.shared.network.createShare
import com.sonicstarsolutions.rustyfiles.shared.network.dto.CreateShareBody
import com.sonicstarsolutions.rustyfiles.shared.network.dto.ShareDto
import com.sonicstarsolutions.rustyfiles.shared.network.dto.ShareListDto
import com.sonicstarsolutions.rustyfiles.shared.network.listShares
import com.sonicstarsolutions.rustyfiles.shared.presentation.share.ShareStateHolder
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

private fun share(active: Boolean = false, expiresAt: Long? = null, max: Long? = null, count: Long = 0) =
    ShareDto(1, "docs", true, false, expiresAt, max, count, "bob", active)

@OptIn(ExperimentalCoroutinesApi::class)
class ShareTest {
    private fun client(handler: MockRequestHandler) = ApiClient(HttpClientFactory().create(MockEngine(handler)))

    @Test
    fun aCreatedShareIsReturnedAsAnAddress() = runTest {
        val api = client {
            respond("""{"id":1,"token":"abc","path":"a.txt"}""", HttpStatusCode.Created, JSON)
        }

        val result = api.createShare("http://srv:8080/", "rf_x", CreateShareBody("a.txt"))

        assertEquals("http://srv:8080/s/abc", assertIs<AppResult.Success<String>>(result).value)
    }

    @Test
    fun aListIsParsedWithAPathThatIsHidden() = runTest {
        val api = client {
            respond(
                """{"shares":[{"id":3,"path":null,"is_dir":false,"has_password":true,"expires_at":null,
                    "max_downloads":2,"download_count":1,"created_at":1,"created_by":"bob","active":false}]}""",
                HttpStatusCode.OK,
                JSON,
            )
        }

        val list = assertIs<AppResult.Success<ShareListDto>>(api.listShares("http://srv", "rf_x")).value

        assertNull(list.shares.single().path)
        assertEquals("No longer available to you", ShareWording.title(list.shares.single()))
    }

    @Test
    fun aSummarySaysWhyALinkDoesNotOpen() {
        assertEquals("Active · by bob · 0 downloads", ShareWording.summary(share(active = true), 10))
        assertEquals("Expired · by bob · 0 downloads", ShareWording.summary(share(expiresAt = 5), 10))
        assertEquals("Used up · by bob · 2 of 2 downloads", ShareWording.summary(share(max = 2, count = 2), 10))
        assertEquals("Not available · by bob · 0 downloads", ShareWording.summary(share(), 10))
    }

    @Test
    fun createSendsOnlyWhatIsSetAndShowsTheLinkOnce() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val bodies = mutableListOf<CreateShareBody>()
        val holder = ShareStateHolder(
            list = { AppResult.Success(ShareListDto(listOf(share(active = true)))) },
            add = { bodies += it; AppResult.Success("http://srv/s/abc") },
            remove = { AppResult.Success(Unit) },
            dispatchers = TestDispatchers(dispatcher),
        )

        holder.create("a.txt", "", 0, " ")
        advanceUntilIdle()

        assertEquals(listOf(CreateShareBody("a.txt")), bodies)
        assertEquals("http://srv/s/abc", holder.state.value.createdLink)
        assertEquals(1, holder.state.value.shares.size)

        holder.dismissCreate()
        assertNull(holder.state.value.createdLink)

        holder.create("a.txt", "", 0, "zero")
        assertTrue(holder.state.value.createError != null)
        assertEquals(1, bodies.size)
        holder.clear()
    }

    @Test
    fun aServerWithoutShareLinksIsReportedAsUnsupported() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val holder = ShareStateHolder(
            list = { AppResult.Failure(AppError.Http(404, "Not found")) },
            add = { AppResult.Success("") },
            remove = { AppResult.Success(Unit) },
            dispatchers = TestDispatchers(dispatcher),
        )

        holder.refresh()
        advanceUntilIdle()

        assertTrue(holder.state.value.unsupported)
        holder.clear()
    }
}
