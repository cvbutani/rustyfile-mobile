package app.rustyfile.shared.network

import app.rustyfile.shared.core.AppError
import app.rustyfile.shared.core.AppResult
import app.rustyfile.shared.network.dto.DirListingDto
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandler
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs

class ApiClientTest {
    private fun client(handler: MockRequestHandler): ApiClient =
        ApiClient(HttpClientFactory().create(MockEngine(handler)))

    @Test
    fun validateTokenSendsBearerHeaderAndNormalizesUrl() = runTest {
        var authorization: String? = null
        var requestUrl: String? = null

        val api = client { request ->
            authorization = request.headers[HttpHeaders.Authorization]
            requestUrl = request.url.toString()
            respond(
                content = """{"path":"","items":[],"num_dirs":0,"num_files":0}""",
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }

        val result = api.validateToken("http://srv:8080/", "rf_abc")

        assertIs<AppResult.Success<Unit>>(result)
        assertEquals("Bearer rf_abc", authorization)
        assertEquals("http://srv:8080/api/fs", requestUrl)
    }

    @Test
    fun unauthorizedMapsToHttpErrorWithServerMessage() = runTest {
        val api = client {
            respond(
                content = """{"error":"Invalid or expired API token"}""",
                status = HttpStatusCode.Unauthorized,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }

        val result = api.validateToken("http://srv", "rf_bad")

        val failure = assertIs<AppResult.Failure>(result)
        val error = assertIs<AppError.Http>(failure.error)
        assertEquals(401, error.status)
        assertEquals("Invalid or expired API token", error.message)
    }

    @Test
    fun listDirectoryParsesTheListing() = runTest {
        val json = """
            {
              "path": "photos",
              "items": [
                {
                  "name": "a.jpg",
                  "path": "photos/a.jpg",
                  "is_dir": false,
                  "size": 42,
                  "modified": "2026-01-01T00:00:00Z",
                  "mime_type": "image/jpeg",
                  "extension": "jpg"
                }
              ],
              "num_dirs": 0,
              "num_files": 1,
              "total": 1,
              "truncated": false,
              "next_cursor": "abc"
            }
        """.trimIndent()

        val api = client {
            respond(
                content = json,
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }

        val result = api.listDirectory("http://srv", "rf_x", "photos")

        val listing = assertIs<AppResult.Success<DirListingDto>>(result).value
        assertEquals(1, listing.items.size)
        assertEquals("photos/a.jpg", listing.items.first().path)
        assertFalse(listing.items.first().isDir)
        assertEquals("abc", listing.nextCursor)
    }

    @Test
    fun invalidJsonMapsToUnexpectedError() = runTest {
        val api = client { respond("not json", HttpStatusCode.OK) }

        val result = api.listDirectory("http://srv", "rf_x")

        assertIs<AppResult.Failure>(result)
    }
}
