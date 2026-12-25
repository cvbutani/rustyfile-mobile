package com.sonicstarsolutions.rustyfiles.shared.network

import com.sonicstarsolutions.rustyfiles.shared.core.AppResult
import com.sonicstarsolutions.rustyfiles.shared.network.dto.CommentBodyDto
import com.sonicstarsolutions.rustyfiles.shared.network.dto.CommentListDto
import com.sonicstarsolutions.rustyfiles.shared.network.dto.CreateTagDto
import com.sonicstarsolutions.rustyfiles.shared.network.dto.TagDto
import com.sonicstarsolutions.rustyfiles.shared.network.dto.TagListDto
import com.sonicstarsolutions.rustyfiles.shared.network.dto.TaggedDto
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.contentType

suspend fun ApiClient.listTags(serverUrl: String, token: String): AppResult<TagListDto> = getJson(
    url(serverUrl, "/api/tags"),
    token,
) { json.decodeFromString<TagListDto>(it) }

/** Every tagged item the caller can access. */
suspend fun ApiClient.listTagged(serverUrl: String, token: String): AppResult<TaggedDto> = getJson(
    url(serverUrl, "/api/tags/assignments"),
    token,
) { json.decodeFromString<TaggedDto>(it) }

suspend fun ApiClient.createTag(
    serverUrl: String,
    token: String,
    name: String,
    color: String,
): AppResult<TagDto> {
    val result = send(HttpMethod.Post, url(serverUrl, "/api/tags"), token) {
        contentType(ContentType.Application.Json)
        setBody(json.encodeToString(CreateTagDto.serializer(), CreateTagDto(name, color)))
    }
    return when (result) {
        is AppResult.Failure -> result
        is AppResult.Success -> decodeBody(result.value) { json.decodeFromString<TagDto>(it) }
    }
}

/** Puts the tag on [path], or takes it off. */
suspend fun ApiClient.setTag(
    serverUrl: String,
    token: String,
    tagId: Long,
    path: String,
    on: Boolean,
): AppResult<Unit> = send(
    if (on) HttpMethod.Put else HttpMethod.Delete,
    url(serverUrl, "/api/tags/$tagId/files/${encodePath(path)}"),
    token,
).mapUnit()

suspend fun ApiClient.listComments(
    serverUrl: String,
    token: String,
    path: String,
): AppResult<CommentListDto> = getJson(
    url(serverUrl, "/api/comments/files/${encodePath(path)}"),
    token,
) { json.decodeFromString<CommentListDto>(it) }

suspend fun ApiClient.addComment(
    serverUrl: String,
    token: String,
    path: String,
    body: String,
): AppResult<Unit> = sendComment(
    HttpMethod.Post,
    url(serverUrl, "/api/comments/files/${encodePath(path)}"),
    token,
    body,
)

suspend fun ApiClient.editComment(serverUrl: String, token: String, id: Long, body: String): AppResult<Unit> =
    sendComment(HttpMethod.Patch, url(serverUrl, "/api/comments/$id"), token, body)

suspend fun ApiClient.deleteComment(serverUrl: String, token: String, id: Long): AppResult<Unit> =
    send(HttpMethod.Delete, url(serverUrl, "/api/comments/$id"), token).mapUnit()

private suspend fun ApiClient.sendComment(
    method: HttpMethod,
    target: String,
    token: String,
    body: String,
): AppResult<Unit> = send(method, target, token) {
    contentType(ContentType.Application.Json)
    setBody(json.encodeToString(CommentBodyDto.serializer(), CommentBodyDto(body)))
}.mapUnit()
