package com.sonicstarsolutions.rustyfiles.shared.network

import com.sonicstarsolutions.rustyfiles.shared.core.AppResult
import com.sonicstarsolutions.rustyfiles.shared.network.dto.SignedMediaDto
import io.ktor.client.plugins.timeout
import io.ktor.client.request.parameter
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.contentType
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Streams a ZIP of [path] (file or directory) to [targetPath]. */
suspend fun ApiClient.downloadArchive(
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
suspend fun ApiClient.extractArchive(
    serverUrl: String,
    token: String,
    path: String,
    destination: String? = null,
): AppResult<Unit> = send(HttpMethod.Post, url(serverUrl, "/api/archive/extract"), token) {
    contentType(ContentType.Application.Json)
    setBody(ExtractBody(path, destination))
    timeout { requestTimeoutMillis = ARCHIVE_REQUEST_TIMEOUT_MS }
}.mapUnit()

/**
 * Short-lived signed URL for native media players (AVPlayer/ExoPlayer)
 * that cannot attach the bearer header. Returns an absolute URL.
 */
suspend fun ApiClient.signedMediaUrl(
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
suspend fun ApiClient.signedHlsUrl(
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
suspend fun ApiClient.readBytes(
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
suspend fun ApiClient.thumbnail(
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
suspend fun ApiClient.downloadTo(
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

/** Archive extraction/download can queue behind the server's archive semaphore (up to 5 min). */
private const val ARCHIVE_REQUEST_TIMEOUT_MS = 300_000L

/** Session length requested for signed media URLs: long enough for a full movie. */
private const val MEDIA_PLAYBACK_TTL_SECS = 6 * 60 * 60L

@Serializable
private data class ExtractBody(val path: String, val dest: String? = null)
