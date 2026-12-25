package com.sonicstarsolutions.rustyfiles.shared.network

import com.sonicstarsolutions.rustyfiles.shared.auth.Account
import com.sonicstarsolutions.rustyfiles.shared.core.AppError
import com.sonicstarsolutions.rustyfiles.shared.core.AppResult
import com.sonicstarsolutions.rustyfiles.shared.network.dto.MeDto
import io.ktor.client.HttpClient
import io.ktor.client.content.ProgressListener
import io.ktor.client.plugins.onDownload
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.request
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.encodeURLPathPart
import io.ktor.http.isSuccess
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okio.BufferedSink
import okio.FileSystem
import okio.Path.Companion.toPath
import okio.buffer

/**
 * Thin, stateless wrapper over the RustyFile HTTP API.
 *
 * Every call takes the server URL and the `rf_` API token explicitly: the same client is used
 * before a session exists (token validation) and after it is restored. Errors are mapped to
 * [AppError] instead of being thrown.
 */
class ApiClient(
    internal val httpClient: HttpClient,
    internal val fileSystem: FileSystem = FileSystem.SYSTEM,
    internal val json: Json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    },
    /** Called with the rejected token whenever an authenticated request returns HTTP 401. */
    private val onUnauthorized: suspend (String) -> Unit = {},
) {
    /**
     * Verifies that `token` is accepted by the server at `serverUrl` and says whose it is.
     * A server without `/api/auth/me` is checked with a listing instead and names nobody.
     */
    suspend fun validateToken(serverUrl: String, token: String): AppResult<Account?> {
        val me = getJson(url(serverUrl, "/api/auth/me"), token, notifyUnauthorized = false) {
            json.decodeFromString<MeDto>(it).user.toAccount()
        }
        if (me !is AppResult.Failure) return me
        val error = me.error
        // Unreadable rather than 404: an old server may answer unknown paths with its web page.
        val unknownRoute = error is AppError.Unexpected || (error is AppError.Http && error.status == 404)
        if (!unknownRoute) return me
        return when (val result = getText(url(serverUrl, "/api/fs"), token, notifyUnauthorized = false)) {
            is AppResult.Failure -> result
            is AppResult.Success -> AppResult.Success(null)
        }
    }

    internal suspend fun streamToFile(
        url: String,
        token: String,
        targetPath: String,
        onProgress: (suspend (receivedBytes: Long, totalBytes: Long?) -> Unit)? = null,
        configure: HttpRequestBuilder.() -> Unit = {},
    ): AppResult<Unit> = try {
        val response = httpClient.get(url) {
            bearer(token)
            if (onProgress != null) {
                onDownload(object : ProgressListener {
                    override suspend fun onProgress(bytesSentTotal: Long, contentLength: Long?) {
                        onProgress(bytesSentTotal, contentLength)
                    }
                })
            }
            configure()
        }
        if (!response.status.isSuccess()) {
            AppResult.Failure(response.toApiError(token))
        } else {
            val target = targetPath.toPath()
            target.parent?.let { fileSystem.createDirectories(it) }
            val sink = fileSystem.sink(target).buffer()
            try {
                copyChannel(response.bodyAsChannel(), sink)
            } finally {
                sink.close()
            }
            AppResult.Success(Unit)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        AppResult.Failure(AppError.Network(e.message ?: "Download failed"))
    }

    internal suspend fun send(
        method: HttpMethod,
        url: String,
        token: String,
        configure: HttpRequestBuilder.() -> Unit = {},
    ): AppResult<HttpResponse> = try {
        val response = httpClient.request(url) {
            this.method = method
            bearer(token)
            configure()
        }
        if (response.status.isSuccess()) {
            AppResult.Success(response)
        } else {
            AppResult.Failure(response.toApiError(token))
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        AppResult.Failure(AppError.Network(e.message ?: "Network request failed"))
    }

    internal suspend fun <T> decodeBody(
        response: HttpResponse,
        decode: (String) -> T,
    ): AppResult<T> = try {
        AppResult.Success(decode(response.bodyAsText()))
    } catch (e: Exception) {
        AppResult.Failure(AppError.Unexpected("Invalid server response: ${e.message}"))
    }

    internal fun AppResult<HttpResponse>.mapUnit(): AppResult<Unit> = when (this) {
        is AppResult.Failure -> this
        is AppResult.Success -> AppResult.Success(Unit)
    }

    internal suspend fun getText(
        url: String,
        token: String,
        configure: HttpRequestBuilder.() -> Unit = {},
        notifyUnauthorized: Boolean = true,
    ): AppResult<String> = try {
        val response = httpClient.get(url) {
            bearer(token)
            configure()
        }
        if (response.status.isSuccess()) {
            AppResult.Success(response.bodyAsText())
        } else {
            AppResult.Failure(response.toApiError(if (notifyUnauthorized) token else null))
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        AppResult.Failure(AppError.Network(e.message ?: "Network request failed"))
    }

    internal suspend fun <T> getJson(
        url: String,
        token: String,
        configure: HttpRequestBuilder.() -> Unit = {},
        notifyUnauthorized: Boolean = true,
        decode: (String) -> T,
    ): AppResult<T> = when (
        val result = getText(url, token, configure, notifyUnauthorized = notifyUnauthorized)
    ) {
        is AppResult.Failure -> result
        is AppResult.Success -> try {
            AppResult.Success(decode(result.value))
        } catch (e: Exception) {
            AppResult.Failure(AppError.Unexpected("Invalid server response: ${e.message}"))
        }
    }

    internal suspend fun getBytes(
        url: String,
        token: String,
        configure: HttpRequestBuilder.() -> Unit = {},
    ): AppResult<ByteArray> = try {
        val response = httpClient.get(url) {
            bearer(token)
            configure()
        }
        if (response.status.isSuccess()) {
            val channel = response.bodyAsChannel()
            val buffer = okio.Buffer()
            copyChannel(channel, buffer)
            AppResult.Success(buffer.readByteArray())
        } else {
            AppResult.Failure(response.toApiError(token))
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        AppResult.Failure(AppError.Network(e.message ?: "Network request failed"))
    }

    internal suspend fun HttpResponse.toApiError(bearerToken: String? = null): AppError {
        val message = runCatching {
            json.decodeFromString<ErrorBody>(bodyAsText()).error
        }.getOrElse { status.description }
        if (bearerToken != null && status.value == 401) {
            try {
                onUnauthorized(bearerToken)
            } catch (_: Exception) {
                // The error response is still returned to the caller.
            }
        }
        return AppError.Http(status.value, message)
    }

    internal fun url(serverUrl: String, path: String): String =
        serverUrl.trim().trimEnd('/') + path

    /** Percent-encodes each path segment, preserving `/` separators. */
    internal fun encodePath(path: String): String =
        path.trimStart('/').split('/').joinToString("/") { it.encodeURLPathPart() }

    internal fun HttpRequestBuilder.bearer(token: String) {
        header(HttpHeaders.Authorization, "Bearer $token")
    }

    /** Streams a response body into an okio sink without buffering the whole file. */
    internal suspend fun copyChannel(channel: ByteReadChannel, sink: BufferedSink) {
        val chunk = ByteArray(STREAM_BUFFER_BYTES)
        while (!channel.isClosedForRead) {
            val read = channel.readAvailable(chunk)
            if (read > 0) sink.write(chunk, 0, read)
        }
    }
}

private const val STREAM_BUFFER_BYTES = 64 * 1024

@Serializable
private data class ErrorBody(val error: String)
