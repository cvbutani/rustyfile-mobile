package com.sonicstarsolutions.rustyfiles.shared.data

import com.sonicstarsolutions.rustyfiles.shared.auth.AuthRepository
import com.sonicstarsolutions.rustyfiles.shared.core.AppError
import com.sonicstarsolutions.rustyfiles.shared.core.AppResult
import com.sonicstarsolutions.rustyfiles.shared.network.ApiClient
import com.sonicstarsolutions.rustyfiles.shared.network.addFavorite
import com.sonicstarsolutions.rustyfiles.shared.network.diskSpace
import com.sonicstarsolutions.rustyfiles.shared.network.downloadVersion
import com.sonicstarsolutions.rustyfiles.shared.network.dto.DiskSpaceDto
import com.sonicstarsolutions.rustyfiles.shared.network.dto.RecentEntryDto
import com.sonicstarsolutions.rustyfiles.shared.network.dto.SystemStatsDto
import com.sonicstarsolutions.rustyfiles.shared.network.dto.TrashEntryDto
import com.sonicstarsolutions.rustyfiles.shared.network.dto.VersionDto
import com.sonicstarsolutions.rustyfiles.shared.network.listFavorites
import com.sonicstarsolutions.rustyfiles.shared.network.listTrash
import com.sonicstarsolutions.rustyfiles.shared.network.listVersions
import com.sonicstarsolutions.rustyfiles.shared.network.purgeTrash
import com.sonicstarsolutions.rustyfiles.shared.network.recent
import com.sonicstarsolutions.rustyfiles.shared.network.removeFavorite
import com.sonicstarsolutions.rustyfiles.shared.network.restoreTrash
import com.sonicstarsolutions.rustyfiles.shared.network.restoreVersion
import com.sonicstarsolutions.rustyfiles.shared.network.systemStats

/** Trash, version history, favorites and recent files. */
interface LibraryRepository {
    suspend fun favorites(): AppResult<List<String>>

    suspend fun addFavorite(path: String): AppResult<Unit>

    suspend fun removeFavorite(path: String): AppResult<Unit>

    suspend fun recent(limit: Int = 50): AppResult<List<RecentEntryDto>>

    suspend fun trash(): AppResult<List<TrashEntryDto>>

    suspend fun restoreTrash(id: Long, rename: Boolean = false): AppResult<String>

    suspend fun purgeTrash(id: Long): AppResult<Unit>

    suspend fun versions(path: String): AppResult<List<VersionDto>>

    suspend fun restoreVersion(id: Long): AppResult<String>

    suspend fun downloadVersion(id: Long, targetPath: String): AppResult<Unit>

    suspend fun systemStats(): AppResult<SystemStatsDto>

    suspend fun diskSpace(): AppResult<DiskSpaceDto>
}

class RemoteLibraryRepository(
    private val api: ApiClient,
    private val authRepository: AuthRepository,
) : LibraryRepository {
    private suspend fun connection(): Pair<String, String>? {
        val serverUrl = authRepository.session.value?.serverUrl ?: return null
        val token = authRepository.currentToken() ?: return null
        return serverUrl to token
    }

    private suspend fun <T> withConnection(
        block: suspend (serverUrl: String, token: String) -> AppResult<T>,
    ): AppResult<T> {
        val connection = connection()
            ?: return AppResult.Failure(AppError.Validation("Not connected"))
        return block(connection.first, connection.second)
    }

    override suspend fun favorites(): AppResult<List<String>> =
        withConnection { url, token ->
            when (val result = api.listFavorites(url, token)) {
                is AppResult.Failure -> result
                is AppResult.Success -> AppResult.Success(result.value.favorites)
            }
        }

    override suspend fun addFavorite(path: String): AppResult<Unit> =
        withConnection { url, token -> api.addFavorite(url, token, path) }

    override suspend fun removeFavorite(path: String): AppResult<Unit> =
        withConnection { url, token -> api.removeFavorite(url, token, path) }

    override suspend fun recent(limit: Int): AppResult<List<RecentEntryDto>> =
        withConnection { url, token ->
            when (val result = api.recent(url, token, limit)) {
                is AppResult.Failure -> result
                is AppResult.Success -> AppResult.Success(result.value.entries)
            }
        }

    override suspend fun trash(): AppResult<List<TrashEntryDto>> =
        withConnection { url, token ->
            when (val result = api.listTrash(url, token)) {
                is AppResult.Failure -> result
                is AppResult.Success -> AppResult.Success(result.value.entries)
            }
        }

    override suspend fun restoreTrash(id: Long, rename: Boolean): AppResult<String> =
        withConnection { url, token -> api.restoreTrash(url, token, id, rename) }

    override suspend fun purgeTrash(id: Long): AppResult<Unit> =
        withConnection { url, token -> api.purgeTrash(url, token, id) }

    override suspend fun versions(path: String): AppResult<List<VersionDto>> =
        withConnection { url, token ->
            when (val result = api.listVersions(url, token, path)) {
                is AppResult.Failure -> result
                is AppResult.Success -> AppResult.Success(result.value.versions)
            }
        }

    override suspend fun restoreVersion(id: Long): AppResult<String> =
        withConnection { url, token -> api.restoreVersion(url, token, id) }

    override suspend fun downloadVersion(id: Long, targetPath: String): AppResult<Unit> =
        withConnection { url, token -> api.downloadVersion(url, token, id, targetPath) }

    override suspend fun systemStats(): AppResult<SystemStatsDto> =
        withConnection { url, token -> api.systemStats(url, token) }

    override suspend fun diskSpace(): AppResult<DiskSpaceDto> =
        withConnection { url, token -> api.diskSpace(url, token) }
}
