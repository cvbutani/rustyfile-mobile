package com.sonicstarsolutions.rustyfiles.shared.network

import com.sonicstarsolutions.rustyfiles.shared.core.AppError
import com.sonicstarsolutions.rustyfiles.shared.core.AppResult
import com.sonicstarsolutions.rustyfiles.shared.data.UploadConflict
import io.ktor.client.content.ProgressListener
import io.ktor.client.plugins.onUpload
import io.ktor.client.request.head
import io.ktor.client.request.header
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.request.delete
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import okio.ByteString.Companion.toByteString
import kotlin.io.encoding.Base64

// ── TUS 1.0.0 resumable uploads ────────────────────────────────────────

/** Creates an upload and returns its id (last segment of the Location header). */
suspend fun ApiClient.createUpload(
    serverUrl: String,
    token: String,
    filename: String,
    destination: String,
    totalBytes: Long,
    conflict: UploadConflict = UploadConflict.REPLACE,
): AppResult<String> = try {
    val metadata = buildString {
        append("filename ").append(Base64.Default.encode(filename.encodeToByteArray()))
        if (destination.isNotBlank()) {
            append(",destination ")
            append(Base64.Default.encode(destination.encodeToByteArray()))
        }
        append(",conflict ")
        append(Base64.Default.encode(conflict.name.lowercase().encodeToByteArray()))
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
suspend fun ApiClient.uploadChunk(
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
suspend fun ApiClient.uploadOffset(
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
    } else if (response.status.value == 507) {
        // HEAD finishes a fully sent upload and has no body to carry the server's message.
        AppResult.Failure(AppError.Http(507, "Storage quota exceeded"))
    } else {
        AppResult.Failure(response.toApiError(token))
    }
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    AppResult.Failure(AppError.Network(e.message ?: "Upload state unavailable"))
}

suspend fun ApiClient.cancelUpload(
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
