package com.sonicstarsolutions.rustyfiles.shared.network

import com.sonicstarsolutions.rustyfiles.shared.core.AppError
import com.sonicstarsolutions.rustyfiles.shared.core.AppResult
import com.sonicstarsolutions.rustyfiles.shared.domain.FileSort
import com.sonicstarsolutions.rustyfiles.shared.network.dto.ChangesPageDto
import com.sonicstarsolutions.rustyfiles.shared.network.dto.DirListingDto
import com.sonicstarsolutions.rustyfiles.shared.network.dto.FileInfoDto
import com.sonicstarsolutions.rustyfiles.shared.network.dto.SearchResultsDto
import io.ktor.client.request.delete
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.put
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonObject

/** Lists a directory (root when [path] is blank), optionally paged. */
suspend fun ApiClient.listDirectory(
    serverUrl: String,
    token: String,
    path: String = "",
    limit: Int? = null,
    cursor: String? = null,
    sort: FileSort = FileSort(),
): AppResult<DirListingDto> {
    val suffix = if (path.isBlank()) "/api/fs" else "/api/fs/${encodePath(path)}"
    return getJson(
        url(serverUrl, suffix),
        token,
        configure = {
            // The default is left off so the request is the same as before sorting existed.
            if (sort != FileSort()) {
                parameter("sort", sort.field.wire)
                parameter("order", sort.order.wire)
            }
            if (limit != null) parameter("limit", limit)
            if (cursor != null) parameter("cursor", cursor)
        },
    ) { json.decodeFromString<DirListingDto>(it) }
}

/** Full-text search over names and/or contents. */
suspend fun ApiClient.search(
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
suspend fun ApiClient.readFileInfo(
    serverUrl: String,
    token: String,
    path: String,
): AppResult<FileInfoDto> = getJson(
    url(serverUrl, "/api/fs/${encodePath(path)}"),
    token,
    configure = { parameter("content", true) },
) { json.decodeFromString<FileInfoDto>(it) }

/** Metadata for a file or a directory, discriminated from the JSON shape. */
suspend fun ApiClient.stat(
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
suspend fun ApiClient.changes(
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

/** Overwrites a text file, optionally guarded by the last seen ETag. Returns the new ETag. */
suspend fun ApiClient.saveText(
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
suspend fun ApiClient.createDirectory(serverUrl: String, token: String, path: String): AppResult<Unit> =
    send(HttpMethod.Post, url(serverUrl, "/api/fs/${encodePath(path)}"), token) {
        contentType(ContentType.Application.Json)
        setBody(CreateDirectoryBody(type = "directory"))
    }.mapUnit()

/**
 * Renames or moves [path] to [destination]. A taken destination fails with 409 unless
 * [overwrite], which destroys the replaced file (no trash entry, no version).
 */
suspend fun ApiClient.rename(
    serverUrl: String,
    token: String,
    path: String,
    destination: String,
    overwrite: Boolean = false,
): AppResult<Unit> =
    send(HttpMethod.Patch, url(serverUrl, "/api/fs/${encodePath(path)}"), token) {
        contentType(ContentType.Application.Json)
        setBody(RenameBody(destination, overwrite))
    }.mapUnit()

/** Moves [path] to the trash, or deletes it permanently. */
suspend fun ApiClient.delete(
    serverUrl: String,
    token: String,
    path: String,
    permanent: Boolean = false,
): AppResult<Unit> = send(
    HttpMethod.Delete,
    url(serverUrl, "/api/fs/${encodePath(path)}" + if (permanent) "?permanent=true" else ""),
    token,
).mapUnit()

@Serializable
private data class CreateDirectoryBody(val type: String)

@Serializable
private data class RenameBody(val destination: String, val overwrite: Boolean = false)

/** Result of [ApiClient.stat]: the server returns a listing for dirs and file info for files. */
sealed interface StatResult {
    data class File(val info: FileInfoDto) : StatResult
    data class Directory(val listing: DirListingDto) : StatResult
}
