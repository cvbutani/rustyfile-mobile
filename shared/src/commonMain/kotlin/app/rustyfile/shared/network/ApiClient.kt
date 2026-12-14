package app.rustyfile.shared.network

import app.rustyfile.shared.core.AppError
import app.rustyfile.shared.core.AppResult
import app.rustyfile.shared.network.dto.ChangesPageDto
import app.rustyfile.shared.network.dto.DirListingDto
import app.rustyfile.shared.network.dto.FileInfoDto
import app.rustyfile.shared.network.dto.SearchResultsDto
import io.ktor.client.HttpClient
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.encodeURLPathPart
import io.ktor.http.isSuccess
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonObject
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
    private val httpClient: HttpClient,
    private val fileSystem: FileSystem = FileSystem.SYSTEM,
    private val json: Json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    },
) {
    /** Verifies that `token` is accepted by the server at `serverUrl`. */
    suspend fun validateToken(serverUrl: String, token: String): AppResult<Unit> =
        when (val result = getText(url(serverUrl, "/api/fs"), token)) {
            is AppResult.Failure -> result
            is AppResult.Success -> AppResult.Success(Unit)
        }

    /** Lists a directory (root when [path] is blank), optionally paged. */
    suspend fun listDirectory(
        serverUrl: String,
        token: String,
        path: String = "",
        limit: Int? = null,
        cursor: String? = null,
    ): AppResult<DirListingDto> {
        val suffix = if (path.isBlank()) "/api/fs" else "/api/fs/${encodePath(path)}"
        return getJson(
            url(serverUrl, suffix),
            token,
            configure = {
                if (limit != null) parameter("limit", limit)
                if (cursor != null) parameter("cursor", cursor)
            },
        ) { json.decodeFromString<DirListingDto>(it) }
    }

    /** Full-text search over names and/or contents. */
    suspend fun search(
        serverUrl: String,
        token: String,
        query: String,
        scope: String = "names",
        limit: Int = 50,
        offset: Int = 0,
    ): AppResult<SearchResultsDto> = getJson(
        url(serverUrl, "/api/fs/search"),
        token,
        configure = {
            parameter("q", query)
            parameter("scope", scope)
            parameter("limit", limit)
            parameter("offset", offset)
        },
    ) { json.decodeFromString<SearchResultsDto>(it) }

    /** File metadata plus text content when the server can read it as text. */
    suspend fun readFileInfo(
        serverUrl: String,
        token: String,
        path: String,
    ): AppResult<FileInfoDto> = getJson(
        url(serverUrl, "/api/fs/${encodePath(path)}"),
        token,
        configure = { parameter("content", true) },
    ) { json.decodeFromString<FileInfoDto>(it) }

    /** Metadata for a file or a directory, discriminated from the JSON shape. */
    suspend fun stat(
        serverUrl: String,
        token: String,
        path: String,
    ): AppResult<StatResult> = when (val text = getText(url(serverUrl, "/api/fs/${encodePath(path)}"), token)) {
        is AppResult.Failure -> text
        is AppResult.Success -> try {
            val element = json.parseToJsonElement(text.value)
            val isDirectory = element is JsonObject && element.jsonObject["items"] != null
            if (isDirectory) {
                AppResult.Success(StatResult.Directory(json.decodeFromJsonElement<DirListingDto>(element)))
            } else {
                AppResult.Success(StatResult.File(json.decodeFromJsonElement<FileInfoDto>(element)))
            }
        } catch (e: Exception) {
            AppResult.Failure(AppError.Unexpected("Invalid server response: ${e.message}"))
        }
    }

    /** One page of the delta-sync journal. */
    suspend fun changes(
        serverUrl: String,
        token: String,
        since: Long,
        limit: Int = 500,
    ): AppResult<ChangesPageDto> = getJson(
        url(serverUrl, "/api/changes"),
        token,
        configure = {
            parameter("since", since)
            parameter("limit", limit)
        },
    ) { json.decodeFromString<ChangesPageDto>(it) }

    /** Overwrites a text file. */
    suspend fun saveText(
        serverUrl: String,
        token: String,
        path: String,
        content: String,
    ): AppResult<Unit> = try {
        val response = httpClient.put(url(serverUrl, "/api/fs/${encodePath(path)}")) {
            bearer(token)
            contentType(ContentType.Text.Plain)
            setBody(content)
        }
        if (response.status.isSuccess()) {
            AppResult.Success(Unit)
        } else {
            AppResult.Failure(response.toApiError())
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        AppResult.Failure(AppError.Network(e.message ?: "Network request failed"))
    }

    /** Raw file bytes (used for image previews). */
    suspend fun readBytes(
        serverUrl: String,
        token: String,
        path: String,
        inline: Boolean = true,
    ): AppResult<ByteArray> = getBytes(
        url(serverUrl, "/api/fs/download/${encodePath(path)}"),
        token,
        configure = { if (inline) parameter("inline", true) },
    )

    /** JPEG thumbnail bytes. */
    suspend fun thumbnail(
        serverUrl: String,
        token: String,
        path: String,
        size: Int = 256,
    ): AppResult<ByteArray> = getBytes(
        url(serverUrl, "/api/thumbs/${encodePath(path)}"),
        token,
        configure = { parameter("size", size) },
    )

    /** Streams a file to [targetPath] (resumable at the app level: re-download overwrites). */
    suspend fun downloadTo(
        serverUrl: String,
        token: String,
        path: String,
        targetPath: String,
    ): AppResult<Unit> = try {
        val response = httpClient.get(url(serverUrl, "/api/fs/download/${encodePath(path)}")) {
            bearer(token)
        }
        if (!response.status.isSuccess()) {
            AppResult.Failure(response.toApiError())
        } else {
            val target = targetPath.toPath()
            target.parent?.let { fileSystem.createDirectories(it) }
            fileSystem.sink(target).buffer().use { sink ->
                copyChannel(response.bodyAsChannel(), sink)
            }
            AppResult.Success(Unit)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        AppResult.Failure(AppError.Network(e.message ?: "Download failed"))
    }

    private suspend fun getText(
        url: String,
        token: String,
        configure: HttpRequestBuilder.() -> Unit = {},
    ): AppResult<String> = try {
        val response = httpClient.get(url) {
            bearer(token)
            configure()
        }
        if (response.status.isSuccess()) {
            AppResult.Success(response.bodyAsText())
        } else {
            AppResult.Failure(response.toApiError())
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        AppResult.Failure(AppError.Network(e.message ?: "Network request failed"))
    }

    private suspend fun <T> getJson(
        url: String,
        token: String,
        configure: HttpRequestBuilder.() -> Unit = {},
        decode: (String) -> T,
    ): AppResult<T> = when (val result = getText(url, token, configure)) {
        is AppResult.Failure -> result
        is AppResult.Success -> try {
            AppResult.Success(decode(result.value))
        } catch (e: Exception) {
            AppResult.Failure(AppError.Unexpected("Invalid server response: ${e.message}"))
        }
    }

    private suspend fun getBytes(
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

    /** Percent-encodes each path segment, preserving `/` separators. */
    private fun encodePath(path: String): String =
        path.trimStart('/').split('/').joinToString("/") { it.encodeURLPathPart() }

    private fun HttpRequestBuilder.bearer(token: String) {
        header(HttpHeaders.Authorization, "Bearer $token")
    }

    /** Streams a response body into an okio sink without buffering the whole file. */
    private suspend fun copyChannel(channel: ByteReadChannel, sink: BufferedSink) {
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

/** Result of [ApiClient.stat]: the server returns a listing for dirs and file info for files. */
sealed interface StatResult {
    data class File(val info: FileInfoDto) : StatResult
    data class Directory(val listing: DirListingDto) : StatResult
}
