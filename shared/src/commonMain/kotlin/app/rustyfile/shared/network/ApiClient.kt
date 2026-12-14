package app.rustyfile.shared.network

import app.rustyfile.shared.core.AppError
import app.rustyfile.shared.core.AppResult
import app.rustyfile.shared.network.dto.DirListingDto
import io.ktor.client.HttpClient
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Thin, stateless wrapper over the RustyFile HTTP API.
 *
 * Every call takes the server URL and the `rf_` API token explicitly: the same client is used
 * before a session exists (token validation) and after it is restored. Errors are mapped to
 * [AppError] instead of being thrown.
 */
class ApiClient(
    private val httpClient: HttpClient,
    private val json: Json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    },
) {
    /** Verifies that `token` is accepted by the server at `serverUrl`. */
    suspend fun validateToken(serverUrl: String, token: String): AppResult<Unit> =
        when (val result = request { httpClient.get(url(serverUrl, "/api/fs")) { bearer(token) } }) {
            is AppResult.Failure -> result
            is AppResult.Success -> AppResult.Success(Unit)
        }

    /** Lists a directory (root when [path] is blank). */
    suspend fun listDirectory(
        serverUrl: String,
        token: String,
        path: String = "",
    ): AppResult<DirListingDto> {
        val suffix = if (path.isBlank()) "/api/fs" else "/api/fs/$path"
        return when (val result = request { httpClient.get(url(serverUrl, suffix)) { bearer(token) } }) {
            is AppResult.Failure -> result
            is AppResult.Success -> try {
                AppResult.Success(json.decodeFromString<DirListingDto>(result.value.bodyAsText()))
            } catch (e: Exception) {
                AppResult.Failure(AppError.Unexpected("Invalid server response: ${e.message}"))
            }
        }
    }

    private suspend fun request(block: suspend () -> HttpResponse): AppResult<HttpResponse> =
        try {
            val response = block()
            if (response.status.isSuccess()) {
                AppResult.Success(response)
            } else {
                AppResult.Failure(response.toApiError())
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppResult.Failure(AppError.Network(e.message ?: "Network request failed"))
        }

    private suspend fun HttpResponse.toApiError(): AppError {
        val message = runCatching {
            json.decodeFromString<ErrorBody>(bodyAsText()).error
        }.getOrElse { status.description }
        return AppError.Http(status.value, message)
    }

    private fun url(serverUrl: String, path: String): String =
        serverUrl.trim().trimEnd('/') + path

    private fun HttpRequestBuilder.bearer(token: String) {
        header(HttpHeaders.Authorization, "Bearer $token")
    }
}

@Serializable
private data class ErrorBody(val error: String)
