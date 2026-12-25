package com.sonicstarsolutions.rustyfiles.shared.network

import com.sonicstarsolutions.rustyfiles.shared.core.AppResult
import com.sonicstarsolutions.rustyfiles.shared.network.dto.CreateShareBody
import com.sonicstarsolutions.rustyfiles.shared.network.dto.CreatedShareDto
import com.sonicstarsolutions.rustyfiles.shared.network.dto.ShareListDto
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.contentType

suspend fun ApiClient.listShares(serverUrl: String, token: String): AppResult<ShareListDto> = getJson(
    url(serverUrl, "/api/shares"),
    token,
) { json.decodeFromString<ShareListDto>(it) }

/** Creates a share link and returns its full address, which cannot be asked for again. */
suspend fun ApiClient.createShare(
    serverUrl: String,
    token: String,
    body: CreateShareBody,
): AppResult<String> {
    val result = send(HttpMethod.Post, url(serverUrl, "/api/shares"), token) {
        contentType(ContentType.Application.Json)
        setBody(body)
    }
    return when (result) {
        is AppResult.Failure -> result
        is AppResult.Success -> decodeBody(result.value) {
            url(serverUrl, "/s/" + json.decodeFromString<CreatedShareDto>(it).token)
        }
    }
}

suspend fun ApiClient.revokeShare(serverUrl: String, token: String, id: Long): AppResult<Unit> =
    send(HttpMethod.Delete, url(serverUrl, "/api/shares/$id"), token).mapUnit()
