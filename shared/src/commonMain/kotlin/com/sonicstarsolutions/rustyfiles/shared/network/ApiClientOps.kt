package com.sonicstarsolutions.rustyfiles.shared.network

import com.sonicstarsolutions.rustyfiles.shared.core.AppResult
import io.ktor.client.plugins.timeout
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.contentType
import kotlinx.serialization.Serializable

// ── Bulk operations: one request, one result per item ──────────────────

/** `conflict` is `fail`, `replace` or `rename`. */
@Serializable
internal data class BulkTransferBody(val paths: List<String>, val destination: String, val conflict: String)

@Serializable
internal data class BulkDeleteBody(val paths: List<String>, val permanent: Boolean)

@Serializable
internal data class BulkRestoreBody(val ids: List<Long>, val rename: Boolean)

@Serializable
internal data class BulkPathItemDto(
    val path: String,
    val status: Int,
    val target: String? = null,
    val error: String? = null,
)

@Serializable
internal data class BulkPathsDto(val results: List<BulkPathItemDto>)

@Serializable
internal data class BulkTrashItemDto(
    val id: Long,
    val status: Int,
    val path: String? = null,
    val error: String? = null,
)

@Serializable
internal data class BulkTrashDto(val results: List<BulkTrashItemDto>)

internal suspend fun ApiClient.bulkCopy(serverUrl: String, token: String, body: BulkTransferBody) =
    bulkPaths(send(HttpMethod.Post, url(serverUrl, "/api/ops/copy"), token) { bulkRequest(body) })

internal suspend fun ApiClient.bulkMove(serverUrl: String, token: String, body: BulkTransferBody) =
    bulkPaths(send(HttpMethod.Post, url(serverUrl, "/api/ops/move"), token) { bulkRequest(body) })

internal suspend fun ApiClient.bulkDelete(serverUrl: String, token: String, body: BulkDeleteBody) =
    bulkPaths(send(HttpMethod.Post, url(serverUrl, "/api/ops/delete"), token) { bulkRequest(body) })

internal suspend fun ApiClient.bulkRestore(serverUrl: String, token: String, body: BulkRestoreBody) =
    bulkTrash(send(HttpMethod.Post, url(serverUrl, "/api/trash/restore"), token) { bulkRequest(body) })

internal suspend fun ApiClient.emptyTrash(serverUrl: String, token: String) =
    bulkTrash(send(HttpMethod.Delete, url(serverUrl, "/api/trash"), token) { longTimeout() })

/** Longer than the server's 300 s, so that its answer arrives before the client gives up. */
private const val BULK_TIMEOUT_MS = 330_000L

private fun HttpRequestBuilder.longTimeout() {
    timeout {
        requestTimeoutMillis = BULK_TIMEOUT_MS
        socketTimeoutMillis = BULK_TIMEOUT_MS
    }
}

private inline fun <reified T : Any> HttpRequestBuilder.bulkRequest(body: T) {
    longTimeout()
    contentType(ContentType.Application.Json)
    setBody(body)
}

private suspend fun ApiClient.bulkPaths(result: AppResult<HttpResponse>): AppResult<List<BulkPathItemDto>> =
    when (result) {
        is AppResult.Failure -> result
        is AppResult.Success -> decodeBody(result.value) { json.decodeFromString<BulkPathsDto>(it).results }
    }

private suspend fun ApiClient.bulkTrash(result: AppResult<HttpResponse>): AppResult<List<BulkTrashItemDto>> =
    when (result) {
        is AppResult.Failure -> result
        is AppResult.Success -> decodeBody(result.value) { json.decodeFromString<BulkTrashDto>(it).results }
    }
