package com.sonicstarsolutions.rustyfiles.shared.network

import com.sonicstarsolutions.rustyfiles.shared.core.AppResult
import com.sonicstarsolutions.rustyfiles.shared.network.dto.ActivityPageDto
import com.sonicstarsolutions.rustyfiles.shared.network.dto.DiskSpaceDto
import com.sonicstarsolutions.rustyfiles.shared.network.dto.FavoritesDto
import com.sonicstarsolutions.rustyfiles.shared.network.dto.RecentDto
import com.sonicstarsolutions.rustyfiles.shared.network.dto.RestoreTrashDto
import com.sonicstarsolutions.rustyfiles.shared.network.dto.RestoreVersionDto
import com.sonicstarsolutions.rustyfiles.shared.network.dto.SystemStatsDto
import com.sonicstarsolutions.rustyfiles.shared.network.dto.TrashListDto
import com.sonicstarsolutions.rustyfiles.shared.network.dto.VersionListDto
import io.ktor.client.request.parameter
import io.ktor.http.HttpMethod

/** One page of the activity feed, newest first; [before] is the previous page's `nextBefore`. */
suspend fun ApiClient.activity(
    serverUrl: String,
    token: String,
    before: Long? = null,
    limit: Int = 50,
): AppResult<ActivityPageDto> = getJson(
    url(serverUrl, "/api/activity"),
    token,
    configure = {
        parameter("limit", limit)
        if (before != null) parameter("before", before)
    },
) { json.decodeFromString<ActivityPageDto>(it) }

/** Storage usage of the served root and internal directories. */
suspend fun ApiClient.systemStats(serverUrl: String, token: String): AppResult<SystemStatsDto> = getJson(
    url(serverUrl, "/api/system/stats"),
    token,
) { json.decodeFromString<SystemStatsDto>(it) }

/** Free and total disk space only; cheap enough to call on every screen load. */
suspend fun ApiClient.diskSpace(serverUrl: String, token: String): AppResult<DiskSpaceDto> = getJson(
    url(serverUrl, "/api/system/disk"),
    token,
) { json.decodeFromString<DiskSpaceDto>(it) }

// ── Library: trash, versions, favorites, recent ───────────────────────

suspend fun ApiClient.listTrash(serverUrl: String, token: String): AppResult<TrashListDto> = getJson(
    url(serverUrl, "/api/trash"),
    token,
) { json.decodeFromString<TrashListDto>(it) }

/** Restores a trashed item; returns the (possibly renamed) restored path. */
suspend fun ApiClient.restoreTrash(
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

suspend fun ApiClient.purgeTrash(serverUrl: String, token: String, id: Long): AppResult<Unit> =
    send(HttpMethod.Delete, url(serverUrl, "/api/trash/$id"), token).mapUnit()

suspend fun ApiClient.listVersions(
    serverUrl: String,
    token: String,
    path: String,
): AppResult<VersionListDto> = getJson(
    url(serverUrl, "/api/versions"),
    token,
    configure = { parameter("path", path) },
) { json.decodeFromString<VersionListDto>(it) }

suspend fun ApiClient.restoreVersion(serverUrl: String, token: String, id: Long): AppResult<String> =
    when (val result = send(HttpMethod.Post, url(serverUrl, "/api/versions/$id/restore"), token)) {
        is AppResult.Failure -> result
        is AppResult.Success ->
            decodeBody(result.value) { json.decodeFromString<RestoreVersionDto>(it).path }
    }

suspend fun ApiClient.downloadVersion(
    serverUrl: String,
    token: String,
    id: Long,
    targetPath: String,
): AppResult<Unit> = streamToFile(url(serverUrl, "/api/versions/$id/download"), token, targetPath)

suspend fun ApiClient.listFavorites(serverUrl: String, token: String): AppResult<FavoritesDto> = getJson(
    url(serverUrl, "/api/favorites"),
    token,
) { json.decodeFromString<FavoritesDto>(it) }

suspend fun ApiClient.addFavorite(serverUrl: String, token: String, path: String): AppResult<Unit> =
    send(HttpMethod.Put, url(serverUrl, "/api/favorites/${encodePath(path)}"), token).mapUnit()

suspend fun ApiClient.removeFavorite(serverUrl: String, token: String, path: String): AppResult<Unit> =
    send(HttpMethod.Delete, url(serverUrl, "/api/favorites/${encodePath(path)}"), token).mapUnit()

suspend fun ApiClient.recent(serverUrl: String, token: String, limit: Int = 50): AppResult<RecentDto> =
    getJson(
        url(serverUrl, "/api/recent"),
        token,
        configure = { parameter("limit", limit) },
    ) { json.decodeFromString<RecentDto>(it) }
