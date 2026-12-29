package com.sonicstarsolutions.rustyfiles.shared.network

import com.sonicstarsolutions.rustyfiles.shared.core.AppError
import com.sonicstarsolutions.rustyfiles.shared.core.AppResult
import com.sonicstarsolutions.rustyfiles.shared.core.isRateLimited
import com.sonicstarsolutions.rustyfiles.shared.core.message
import com.sonicstarsolutions.rustyfiles.shared.network.dto.DirListingDto
import com.sonicstarsolutions.rustyfiles.shared.domain.FileSort
import com.sonicstarsolutions.rustyfiles.shared.domain.SortField
import com.sonicstarsolutions.rustyfiles.shared.domain.SortDirection
import com.sonicstarsolutions.rustyfiles.shared.network.dto.DiskSpaceDto
import com.sonicstarsolutions.rustyfiles.shared.network.dto.HealthDto
import com.sonicstarsolutions.rustyfiles.shared.network.dto.SystemStatsDto
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandler
import io.ktor.client.engine.mock.MockRequestHandleScope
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
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ApiClientTest {
    private fun MockRequestHandleScope.json(body: String) =
        respond(body, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))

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
    fun unauthorizedOnAuthenticatedCallNotifiesWithTheRejectedToken() = runTest {
        val rejected = mutableListOf<String>()
        val api = ApiClient(
            HttpClientFactory().create(
                MockEngine {
                    respond(
                        content = """{"error":"Invalid or expired API token"}""",
                        status = HttpStatusCode.Unauthorized,
                        headers = headersOf(HttpHeaders.ContentType, "application/json"),
                    )
                },
            ),
            onUnauthorized = { rejected += it },
        )

        val result = api.listDirectory("http://srv", "rf_stale")

        assertIs<AppResult.Failure>(result)
        assertEquals(listOf("rf_stale"), rejected)
    }

    @Test
    fun tokenValidationAloneDoesNotTriggerSessionInvalidation() = runTest {
        val rejected = mutableListOf<String>()
        val api = ApiClient(
            HttpClientFactory().create(
                MockEngine {
                    respond(
                        content = """{"error":"Invalid or expired API token"}""",
                        status = HttpStatusCode.Unauthorized,
                        headers = headersOf(HttpHeaders.ContentType, "application/json"),
                    )
                },
            ),
            onUnauthorized = { rejected += it },
        )

        assertIs<AppResult.Failure>(api.validateToken("http://srv", "rf_bad"))
        assertTrue(rejected.isEmpty())
    }

    @Test
    fun unauthorizedOnTusRequestNotifiesWithTheRejectedToken() = runTest {
        val rejected = mutableListOf<String>()
        val api = ApiClient(
            HttpClientFactory().create(
                MockEngine {
                    respond(
                        content = """{"error":"Invalid or expired API token"}""",
                        status = HttpStatusCode.Unauthorized,
                    )
                },
            ),
            onUnauthorized = { rejected += it },
        )

        val result = api.createUpload("http://srv", "rf_stale", "a.bin", "", 4)

        assertIs<AppResult.Failure>(result)
        assertEquals(listOf("rf_stale"), rejected)
    }

    @Test
    fun rateLimitedErrorSuggestsRetryingLater() {
        val error = AppError.Http(429, "Rate limit exceeded. Please slow down.")
        assertTrue(error.isRateLimited)
        assertTrue(error.message().contains("Try again", ignoreCase = true))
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

    @Test
    fun saveTextSendsIfMatchAndReturnsTheNewEtag() = runTest {
        var ifMatch: String? = null
        val api = client { request ->
            ifMatch = request.headers["If-Match"]
            respond("", HttpStatusCode.OK, headersOf(HttpHeaders.ETag, "\"new\""))
        }

        val result = api.saveText("http://srv", "rf_x", "a.txt", "content", etag = "\"old\"")

        assertEquals("\"old\"", ifMatch)
        assertEquals("\"new\"", assertIs<AppResult.Success<String?>>(result).value)
    }

    @Test
    fun fileMutationsUseTheRightMethodsAndBodies() = runTest {
        val requests = mutableListOf<Pair<HttpMethod, String>>()
        var lastBody: String? = null

        val api = client { request ->
            requests += request.method to request.url.encodedPath
            lastBody = request.body.toByteArray().decodeToString()
            respond("", HttpStatusCode.OK)
        }

        api.createDirectory("http://srv", "rf_x", "new dir")
        assertEquals(HttpMethod.Post to "/api/fs/new%20dir", requests.last())
        assertEquals("""{"type":"directory"}""", lastBody)

        api.rename("http://srv", "rf_x", "a.txt", "b.txt")
        assertEquals(HttpMethod.Patch to "/api/fs/a.txt", requests.last())
        assertEquals("""{"destination":"b.txt"}""", lastBody)

        api.delete("http://srv", "rf_x", "a.txt")
        assertEquals(HttpMethod.Delete to "/api/fs/a.txt", requests.last())
    }

    @Test
    fun libraryEndpointsParseResponses() = runTest {
        val api = client { request ->
            when (request.url.encodedPath) {
                "/api/favorites" -> json("""{"favorites":["a.txt"]}""")
                "/api/trash" -> json(
                    """{"entries":[{"id":1,"original_path":"old.txt","is_dir":false,"size_bytes":5,"trashed_at":1}]}""",
                )
                "/api/versions" -> json(
                    """{"versions":[{"id":10,"path":"a.txt","version":1,"size_bytes":3,"created_at":1}]}""",
                )
                "/api/recent" -> json("""{"entries":[{"path":"a.txt","kind":"modified","ts":1}]}""")
                else -> respond("", HttpStatusCode.NotFound)
            }
        }

        val favorites = assertIs<AppResult.Success<com.sonicstarsolutions.rustyfiles.shared.network.dto.FavoritesDto>>(
            api.listFavorites("http://srv", "rf_x"),
        ).value
        assertEquals(listOf("a.txt"), favorites.favorites)

        val trash = assertIs<AppResult.Success<com.sonicstarsolutions.rustyfiles.shared.network.dto.TrashListDto>>(
            api.listTrash("http://srv", "rf_x"),
        ).value
        assertEquals("old.txt", trash.entries.single().originalPath)

        val versions = assertIs<AppResult.Success<com.sonicstarsolutions.rustyfiles.shared.network.dto.VersionListDto>>(
            api.listVersions("http://srv", "rf_x", "a.txt"),
        ).value
        assertEquals(1, versions.versions.size)

        val recent = assertIs<AppResult.Success<com.sonicstarsolutions.rustyfiles.shared.network.dto.RecentDto>>(
            api.recent("http://srv", "rf_x"),
        ).value
        assertEquals("a.txt", recent.entries.single().path)
    }

    @Test
    fun healthParsesStatusDatabaseAndVersionWithoutAuth() = runTest {
        var authorization: String? = null
        var requestUrl: String? = null
        val api = client { request ->
            authorization = request.headers[HttpHeaders.Authorization]
            requestUrl = request.url.toString()
            json("""{"status":"ok","db":"connected","version":"1.0.0"}""")
        }

        val result = api.health("http://srv:8080/")

        val health = assertIs<AppResult.Success<HealthDto>>(result).value
        assertEquals("http://srv:8080/api/health", requestUrl)
        assertNull(authorization)
        assertEquals(HealthDto("ok", "connected", "1.0.0"), health)
    }

    @Test
    fun healthAcceptsAnOlderServerWithoutVersion() = runTest {
        val api = client { json("""{"status":"degraded","db":"unreachable"}""") }

        val result = api.health("http://srv")

        val health = assertIs<AppResult.Success<HealthDto>>(result).value
        assertEquals("degraded", health.status)
        assertNull(health.version)
    }

    @Test
    fun latestServerReleaseReadsTheTagAndReleasePage() = runTest {
        var requestUrl: String? = null
        var userAgent: String? = null
        val api = client { request ->
            requestUrl = request.url.toString()
            userAgent = request.headers[HttpHeaders.UserAgent]
            json(
                """
                {
                  "tag_name": "v1.1.0",
                  "html_url": "https://github.com/cvbutani/RustyDrive/releases/tag/v1.1.0"
                }
                """.trimIndent(),
            )
        }

        val result = api.latestServerRelease()

        val release = assertIs<AppResult.Success<ServerRelease>>(result).value
        assertEquals(
            "https://api.github.com/repos/cvbutani/RustyDrive/releases/latest",
            requestUrl,
        )
        assertEquals("RustyDrive-Mobile", userAgent)
        assertEquals("v1.1.0", release.tagName)
        assertEquals(
            "https://github.com/cvbutani/RustyDrive/releases/tag/v1.1.0",
            release.releaseUrl,
        )
    }

    @Test
    fun latestServerReleaseRejectsAResponseWithoutATag() = runTest {
        val api = client { json("""{"html_url":"https://example.test"}""") }

        val result = api.latestServerRelease()

        assertIs<AppResult.Failure>(result)
    }

    @Test
    fun listDirectorySendsSortOrderAndLimit() = runTest {
        var query = ""
        val api = client { request ->
            query = request.url.encodedQuery
            json("""{"path":"","items":[]}""")
        }

        api.listDirectory(
            "http://srv",
            "rf_abc",
            limit = 50,
            sort = FileSort(SortField.MODIFIED, SortDirection.DESCENDING),
        )

        assertEquals("sort=modified&order=desc&limit=50", query)
    }

    @Test
    fun diskSpaceAndStatsReportFreeAndTotal() = runTest {
        val api = client { request ->
            if (request.url.encodedPath == "/api/system/disk") {
                json("""{"disk_total_bytes":100,"disk_free_bytes":40}""")
            } else {
                json("""{"total_bytes":7,"disk_total_bytes":100}""")
            }
        }

        val disk = assertIs<AppResult.Success<DiskSpaceDto>>(api.diskSpace("http://srv", "rf_abc"))
        val stats = assertIs<AppResult.Success<SystemStatsDto>>(api.systemStats("http://srv", "rf_abc"))

        assertEquals(DiskSpaceDto(100, 40), disk.value)
        assertEquals(100L, stats.value.diskTotalBytes)
        assertNull(stats.value.diskFreeBytes)
    }
}
