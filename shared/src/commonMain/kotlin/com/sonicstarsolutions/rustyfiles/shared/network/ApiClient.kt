package com.sonicstarsolutions.rustyfiles.shared.network

import com.sonicstarsolutions.rustyfiles.shared.core.AppError
import com.sonicstarsolutions.rustyfiles.shared.core.AppResult
import com.sonicstarsolutions.rustyfiles.shared.network.dto.ChangesPageDto
import com.sonicstarsolutions.rustyfiles.shared.network.dto.DirListingDto
import com.sonicstarsolutions.rustyfiles.shared.network.dto.FavoritesDto
import com.sonicstarsolutions.rustyfiles.shared.network.dto.FileInfoDto
import com.sonicstarsolutions.rustyfiles.shared.network.dto.RecentDto
import com.sonicstarsolutions.rustyfiles.shared.network.dto.RestoreTrashDto
import com.sonicstarsolutions.rustyfiles.shared.network.dto.RestoreVersionDto
import com.sonicstarsolutions.rustyfiles.shared.network.dto.SearchResultsDto
import com.sonicstarsolutions.rustyfiles.shared.network.dto.SignedMediaDto
import com.sonicstarsolutions.rustyfiles.shared.network.dto.SystemStatsDto
import com.sonicstarsolutions.rustyfiles.shared.network.dto.TrashListDto
import com.sonicstarsolutions.rustyfiles.shared.network.dto.VersionListDto
import io.ktor.client.HttpClient
import io.ktor.client.content.ProgressListener
import io.ktor.client.plugins.onDownload
import io.ktor.client.plugins.onUpload
import io.ktor.client.plugins.timeout
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.get
import io.ktor.client.request.head
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.request.delete
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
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
import okio.ByteString.Companion.toByteString
import okio.FileSystem
import okio.Path.Companion.toPath
import okio.buffer
import kotlin.io.encoding.Base64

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
    /** Called with the rejected token whenever an authenticated request returns HTTP 401. */
    private val onUnauthorized: suspend (String) -> Unit = {},
) {
    /** Verifies that `token` is accepted by the server at `serverUrl`. */
    suspend fun validateToken(serverUrl: String, token: String): AppResult<Unit> =
        when (val result = getText(url(serverUrl, "/api/fs"), token, notifyUnauthorized = false)) {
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

    // ── TUS 1.0.0 resumable uploads ────────────────────────────────────────

    /** Creates an upload and returns its id (last segment of the Location header). */
    suspend fun createUpload(
        serverUrl: String,
        token: String,
        filename: String,
        destination: String,
        totalBytes: Long,
    ): AppResult<String> = try {
        val metadata = buildString {
            append("filename ").append(Base64.Default.encode(filename.encodeToByteArray()))
            if (destination.isNotBlank()) {
                append(",destination ")
                append(Base64.Default.encode(destination.encodeToByteArray()))
            }
        }

        val response = httpClient.post(url(serverUrl, "/api/tus")) {
            bearer(token)
            header("Upload-Length", totalBytes.toString())
            header("Upload-Metadata", metadata)
            header("Tus-Resumable", "1.0.0")
        }

        if (response.status.isSuccess()) {
            val location = response.headers[HttpHeaders.Location]
                ?: return AppResult.Failure(AppError.Unexpected("Missing Location header"))
            AppResult.Success(location.substringAfterLast('/'))
        } else {
            AppResult.Failure(response.toApiError(token))
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        AppResult.Failure(AppError.Network(e.message ?: "Upload could not be created"))
    }

    /** Appends one chunk and returns the new server offset. */
    suspend fun uploadChunk(
        serverUrl: String,
        token: String,
        uploadId: String,
        offset: Long,
        chunk: ByteArray,
        withChecksum: Boolean = true,
        onProgress: (suspend (bytesSent: Long) -> Unit)? = null,
    ): AppResult<Long> = try {
        val response = httpClient.patch(url(serverUrl, "/api/tus/$uploadId")) {
            bearer(token)
            header("Upload-Offset", offset.toString())
            header("Tus-Resumable", "1.0.0")
            contentType(ContentType("application", "offset+octet-stream"))
            if (withChecksum) {
                val digest = chunk.toByteString().sha256().toByteArray()
                header("Upload-Checksum", "sha256 " + Base64.Default.encode(digest))
            }
            if (onProgress != null) {
                onUpload(object : ProgressListener {
                    override suspend fun onProgress(bytesSentTotal: Long, contentLength: Long?) {
                        onProgress(bytesSentTotal)
                    }
                })
            }
            setBody(chunk)
        }

        if (response.status.isSuccess()) {
            AppResult.Success(
                response.headers["Upload-Offset"]?.toLongOrNull() ?: (offset + chunk.size),
            )
        } else if (response.status.value == 460) {
            AppResult.Failure(AppError.Unexpected("Chunk checksum mismatch"))
        } else {
            AppResult.Failure(response.toApiError(token))
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        AppResult.Failure(AppError.Network(e.message ?: "Chunk upload failed"))
    }

    /** Current server offset for an upload (resume point). */
    suspend fun uploadOffset(
        serverUrl: String,
        token: String,
        uploadId: String,
    ): AppResult<Long> = try {
        val response = httpClient.head(url(serverUrl, "/api/tus/$uploadId")) {
            bearer(token)
            header("Tus-Resumable", "1.0.0")
        }
        if (response.status.isSuccess()) {
            AppResult.Success(response.headers["Upload-Offset"]?.toLongOrNull() ?: 0L)
        } else {
            AppResult.Failure(response.toApiError(token))
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        AppResult.Failure(AppError.Network(e.message ?: "Upload state unavailable"))
    }

    suspend fun cancelUpload(
        serverUrl: String,
        token: String,
        uploadId: String,
    ): AppResult<Unit> = try {
        val response = httpClient.delete(url(serverUrl, "/api/tus/$uploadId")) {
            bearer(token)
            header("Tus-Resumable", "1.0.0")
        }
        if (response.status.isSuccess()) AppResult.Success(Unit) else AppResult.Failure(response.toApiError(token))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        AppResult.Failure(AppError.Network(e.message ?: "Upload could not be cancelled"))
    }

    /** Overwrites a text file, optionally guarded by the last seen ETag. Returns the new ETag. */
    suspend fun saveText(
        serverUrl: String,
        token: String,
        path: String,
        content: String,
        etag: String? = null,
    ): AppResult<String?> = try {
        val response = httpClient.put(url(serverUrl, "/api/fs/${encodePath(path)}")) {
            bearer(token)
            contentType(ContentType.Text.Plain)
            if (etag != null) header("If-Match", etag)
            setBody(content)
        }
        if (response.status.isSuccess()) {
            AppResult.Success(response.headers[HttpHeaders.ETag])
        } else {
            AppResult.Failure(response.toApiError(token))
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        AppResult.Failure(AppError.Network(e.message ?: "Network request failed"))
    }

    /** Creates a directory (parents included) at [path]. */
    suspend fun createDirectory(serverUrl: String, token: String, path: String): AppResult<Unit> =
        send(HttpMethod.Post, url(serverUrl, "/api/fs/${encodePath(path)}"), token) {
            contentType(ContentType.Application.Json)
            setBody(CreateDirectoryBody(type = "directory"))
        }.mapUnit()

    /** Renames or moves [path] to [destination]. */
    suspend fun rename(
        serverUrl: String,
        token: String,
        path: String,
        destination: String,
    ): AppResult<Unit> =
        send(HttpMethod.Patch, url(serverUrl, "/api/fs/${encodePath(path)}"), token) {
            contentType(ContentType.Application.Json)
            setBody(RenameBody(destination))
        }.mapUnit()

    /** Moves [path] to the trash, or deletes it permanently. */
    suspend fun delete(
        serverUrl: String,
        token: String,
        path: String,
        permanent: Boolean = false,
    ): AppResult<Unit> = send(
        HttpMethod.Delete,
        url(serverUrl, "/api/fs/${encodePath(path)}" + if (permanent) "?permanent=true" else ""),
        token,
    ).mapUnit()

    /** Streams a ZIP of [path] (file or directory) to [targetPath]. */
    suspend fun downloadArchive(
        serverUrl: String,
        token: String,
        path: String,
        targetPath: String,
        onProgress: (suspend (receivedBytes: Long, totalBytes: Long?) -> Unit)? = null,
    ): AppResult<Unit> = streamToFile(
        url(serverUrl, "/api/archive/download"),
        token,
        targetPath,
        onProgress = onProgress,
        configure = {
            parameter("path", path)
            timeout { requestTimeoutMillis = ARCHIVE_REQUEST_TIMEOUT_MS }
        },
    )

    /** Extracts an archive on the server (default destination: sibling directory). */
    suspend fun extractArchive(
        serverUrl: String,
        token: String,
        path: String,
        destination: String? = null,
    ): AppResult<Unit> = send(HttpMethod.Post, url(serverUrl, "/api/archive/extract"), token) {
        contentType(ContentType.Application.Json)
        setBody(ExtractBody(path, destination))
        timeout { requestTimeoutMillis = ARCHIVE_REQUEST_TIMEOUT_MS }
    }.mapUnit()

    /** Storage usage of the served root and internal directories. */
    suspend fun systemStats(serverUrl: String, token: String): AppResult<SystemStatsDto> = getJson(
        url(serverUrl, "/api/system/stats"),
        token,
    ) { json.decodeFromString<SystemStatsDto>(it) }

    /**
     * Short-lived signed URL for native media players (AVPlayer/ExoPlayer)
     * that cannot attach the bearer header. Returns an absolute URL.
     */
    suspend fun signedMediaUrl(
        serverUrl: String,
        token: String,
        path: String,
    ): AppResult<String> = when (
        val result = getJson(url(serverUrl, "/api/media/sign"), token, configure = {
            parameter("path", path)
            parameter("ttl_secs", MEDIA_PLAYBACK_TTL_SECS)
        }) { json.decodeFromString<SignedMediaDto>(it) }
    ) {
        is AppResult.Failure -> result
        is AppResult.Success -> AppResult.Success(
            serverUrl.trim().trimEnd('/') + result.value.url,
        )
    }

    /**
     * Signed HLS playlist URL for adaptive video playback. Reuses the
     * signature from [signedMediaUrl]: the HLS endpoints validate it against
     * the source path and rewrite segment URLs with the same parameters.
     */
    suspend fun signedHlsUrl(
        serverUrl: String,
        token: String,
        path: String,
    ): AppResult<String> = when (val signed = signedMediaUrl(serverUrl, token, path)) {
        is AppResult.Failure -> signed
        is AppResult.Success -> {
            val query = signed.value.substringAfter('?', "")
            val suffix = "/api/hls/playlist/${encodePath(path)}" +
                if (query.isEmpty()) "" else "?$query"
            AppResult.Success(url(serverUrl, suffix))
        }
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
        onProgress: (suspend (receivedBytes: Long, totalBytes: Long?) -> Unit)? = null,
    ): AppResult<Unit> = streamToFile(
        url(serverUrl, "/api/fs/download/${encodePath(path)}"),
        token,
        targetPath,
        onProgress = onProgress,
    )

    // ── Library: trash, versions, favorites, recent ───────────────────────

    suspend fun listTrash(serverUrl: String, token: String): AppResult<TrashListDto> = getJson(
        url(serverUrl, "/api/trash"),
        token,
    ) { json.decodeFromString<TrashListDto>(it) }

    /** Restores a trashed item; returns the (possibly renamed) restored path. */
    suspend fun restoreTrash(
        serverUrl: String,
        token: String,
        id: Long,
        rename: Boolean = false,
    ): AppResult<String> {
        val target = url(serverUrl, "/api/trash/$id/restore" + if (rename) "?rename=true" else "")
        return when (val result = send(HttpMethod.Post, target, token)) {
            is AppResult.Failure -> result
            is AppResult.Success ->
                decodeBody(result.value) { json.decodeFromString<RestoreTrashDto>(it).path }
        }
    }

    suspend fun purgeTrash(serverUrl: String, token: String, id: Long): AppResult<Unit> =
        send(HttpMethod.Delete, url(serverUrl, "/api/trash/$id"), token).mapUnit()

    suspend fun listVersions(
        serverUrl: String,
        token: String,
        path: String,
    ): AppResult<VersionListDto> = getJson(
        url(serverUrl, "/api/versions"),
        token,
        configure = { parameter("path", path) },
    ) { json.decodeFromString<VersionListDto>(it) }

    suspend fun restoreVersion(serverUrl: String, token: String, id: Long): AppResult<String> =
        when (val result = send(HttpMethod.Post, url(serverUrl, "/api/versions/$id/restore"), token)) {
            is AppResult.Failure -> result
            is AppResult.Success ->
                decodeBody(result.value) { json.decodeFromString<RestoreVersionDto>(it).path }
        }

    suspend fun downloadVersion(
        serverUrl: String,
        token: String,
        id: Long,
        targetPath: String,
    ): AppResult<Unit> = streamToFile(url(serverUrl, "/api/versions/$id/download"), token, targetPath)

    suspend fun listFavorites(serverUrl: String, token: String): AppResult<FavoritesDto> = getJson(
        url(serverUrl, "/api/favorites"),
        token,
    ) { json.decodeFromString<FavoritesDto>(it) }

    suspend fun addFavorite(serverUrl: String, token: String, path: String): AppResult<Unit> =
        send(HttpMethod.Put, url(serverUrl, "/api/favorites/${encodePath(path)}"), token).mapUnit()

    suspend fun removeFavorite(serverUrl: String, token: String, path: String): AppResult<Unit> =
        send(HttpMethod.Delete, url(serverUrl, "/api/favorites/${encodePath(path)}"), token).mapUnit()

    suspend fun recent(serverUrl: String, token: String, limit: Int = 50): AppResult<RecentDto> =
        getJson(
            url(serverUrl, "/api/recent"),
            token,
            configure = { parameter("limit", limit) },
        ) { json.decodeFromString<RecentDto>(it) }

    private suspend fun streamToFile(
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

    private suspend fun send(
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

    private suspend fun <T> decodeBody(
        response: HttpResponse,
        decode: (String) -> T,
    ): AppResult<T> = try {
        AppResult.Success(decode(response.bodyAsText()))
    } catch (e: Exception) {
        AppResult.Failure(AppError.Unexpected("Invalid server response: ${e.message}"))
    }

    private fun AppResult<HttpResponse>.mapUnit(): AppResult<Unit> = when (this) {
        is AppResult.Failure -> this
        is AppResult.Success -> AppResult.Success(Unit)
    }

    private suspend fun getText(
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

    private suspend fun <T> getJson(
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
            AppResult.Failure(response.toApiError(token))
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        AppResult.Failure(AppError.Network(e.message ?: "Network request failed"))
    }

    private suspend fun HttpResponse.toApiError(bearerToken: String? = null): AppError {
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

/** Archive extraction/download can queue behind the server's archive semaphore (up to 5 min). */
private const val ARCHIVE_REQUEST_TIMEOUT_MS = 300_000L

/** Session length requested for signed media URLs: long enough for a full movie. */
private const val MEDIA_PLAYBACK_TTL_SECS = 6 * 60 * 60L

@Serializable
private data class ErrorBody(val error: String)

@Serializable
private data class CreateDirectoryBody(val type: String)

@Serializable
private data class RenameBody(val destination: String)

@Serializable
private data class ExtractBody(val path: String, val dest: String? = null)

/** Result of [ApiClient.stat]: the server returns a listing for dirs and file info for files. */
sealed interface StatResult {
    data class File(val info: FileInfoDto) : StatResult
    data class Directory(val listing: DirListingDto) : StatResult
}
