package com.sonicstarsolutions.rustyfiles.shared.data

import com.sonicstarsolutions.rustyfiles.shared.auth.AuthRepository
import com.sonicstarsolutions.rustyfiles.shared.core.AppError
import com.sonicstarsolutions.rustyfiles.shared.core.AppResult
import com.sonicstarsolutions.rustyfiles.shared.core.retryOnRateLimit
import com.sonicstarsolutions.rustyfiles.shared.domain.FileSort
import com.sonicstarsolutions.rustyfiles.shared.domain.SearchScope
import com.sonicstarsolutions.rustyfiles.shared.network.ApiClient
import com.sonicstarsolutions.rustyfiles.shared.network.createDirectory
import com.sonicstarsolutions.rustyfiles.shared.network.delete
import com.sonicstarsolutions.rustyfiles.shared.network.downloadArchive
import com.sonicstarsolutions.rustyfiles.shared.network.downloadTo
import com.sonicstarsolutions.rustyfiles.shared.network.dto.DirListingDto
import com.sonicstarsolutions.rustyfiles.shared.network.dto.FileEntryDto
import com.sonicstarsolutions.rustyfiles.shared.network.dto.SearchResultsDto
import com.sonicstarsolutions.rustyfiles.shared.network.extractArchive
import com.sonicstarsolutions.rustyfiles.shared.network.listDirectory
import com.sonicstarsolutions.rustyfiles.shared.network.readBytes
import com.sonicstarsolutions.rustyfiles.shared.network.readFileInfo
import com.sonicstarsolutions.rustyfiles.shared.network.rename
import com.sonicstarsolutions.rustyfiles.shared.network.saveText
import com.sonicstarsolutions.rustyfiles.shared.network.search
import com.sonicstarsolutions.rustyfiles.shared.network.signedHlsUrl
import com.sonicstarsolutions.rustyfiles.shared.network.signedMediaUrl
import com.sonicstarsolutions.rustyfiles.shared.network.thumbnail

/** Text file content plus the validator needed for conflict-safe saves. */
data class TextFile(
    val path: String,
    val content: String,
    val etag: String?,
)

/** File operations used by the presentation layer. Kept as an interface for test fakes. */
interface FileRepository {
    /**
     * One page of a directory. [limit] of `null` returns everything. A [cursor] only works with
     * the same [path] and [sort] it came from.
     */
    suspend fun list(
        path: String,
        cursor: String? = null,
        sort: FileSort = FileSort(),
        limit: Int? = null,
    ): AppResult<DirListingDto>

    suspend fun search(
        query: String,
        scope: SearchScope = SearchScope.NAMES,
    ): AppResult<SearchResultsDto>

    suspend fun readText(path: String): AppResult<TextFile>

    /** Returns the new ETag, or fails with 412 when [etag] no longer matches. */
    suspend fun saveText(path: String, content: String, etag: String? = null): AppResult<String?>

    suspend fun readBytes(path: String): AppResult<ByteArray>

    suspend fun thumbnail(path: String, size: Int = 256): AppResult<ByteArray>

    suspend fun download(path: String, targetPath: String): AppResult<Unit>

    /** Streams a file to [targetPath] and reports received bytes plus optional total length. */
    suspend fun downloadWithProgress(
        path: String,
        targetPath: String,
        onProgress: suspend (receivedBytes: Long, totalBytes: Long?) -> Unit,
    ): AppResult<Unit> = download(path, targetPath)

    /** Creates a directory (parents included). */
    suspend fun createDirectory(path: String): AppResult<Unit>

    /**
     * Renames or moves a path. [overwrite] destroys the file at [destination]: it is not trashed
     * and no version is kept.
     */
    suspend fun rename(
        path: String,
        destination: String,
        overwrite: Boolean = false,
    ): AppResult<Unit>

    /** Moves a path to the trash (or deletes permanently). */
    suspend fun delete(path: String, permanent: Boolean = false): AppResult<Unit>

    /** Streams a ZIP of a file or directory to [targetPath]. */
    suspend fun downloadArchive(path: String, targetPath: String): AppResult<Unit>

    /** Streams a ZIP of a file or directory to [targetPath] with progress reporting. */
    suspend fun downloadArchiveWithProgress(
        path: String,
        targetPath: String,
        onProgress: suspend (receivedBytes: Long, totalBytes: Long?) -> Unit,
    ): AppResult<Unit> = downloadArchive(path, targetPath)

    /** Extracts an archive on the server next to the archive. */
    suspend fun extractArchive(path: String): AppResult<Unit>

    /** Short-lived signed URL for native media playback. */
    suspend fun mediaUrl(path: String): AppResult<String>

    /** Short-lived signed HLS playlist URL for adaptive video playback. */
    suspend fun hlsUrl(path: String): AppResult<String>

    /** Offline fallback: entries for a directory from the local cache. */
    suspend fun cachedListing(path: String): List<FileEntryDto>
}

/** [FileRepository] backed by the RustyFile HTTP API and the active session. */
class RemoteFileRepository(
    private val api: ApiClient,
    private val authRepository: AuthRepository,
    private val cache: FileCache,
) : FileRepository {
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

    override suspend fun list(
        path: String,
        cursor: String?,
        sort: FileSort,
        limit: Int?,
    ): AppResult<DirListingDto> =
        when (
            val result = withConnection { url, token ->
                api.listDirectory(url, token, path, limit = limit, cursor = cursor, sort = sort)
            }
        ) {
            is AppResult.Success -> {
                // Populate the cache as the user browses (the sync engine keeps it fresh).
                cache.upsert(result.value.items)
                result
            }
            is AppResult.Failure -> result
        }

    override suspend fun search(query: String, scope: SearchScope): AppResult<SearchResultsDto> =
        withConnection { url, token ->
            retryOnRateLimit(maxAttempts = 2, initialDelayMs = 750L) {
                api.search(url, token, query, scope.wire)
            }
        }

    override suspend fun readText(path: String): AppResult<TextFile> =
        withConnection { url, token ->
            when (val result = api.readFileInfo(url, token, path)) {
                is AppResult.Failure -> result
                is AppResult.Success -> AppResult.Success(
                    TextFile(
                        path = result.value.path,
                        content = result.value.content.orEmpty(),
                        etag = result.value.etag,
                    ),
                )
            }
        }

    override suspend fun saveText(path: String, content: String, etag: String?): AppResult<String?> =
        withConnection { url, token -> api.saveText(url, token, path, content, etag) }

    override suspend fun readBytes(path: String): AppResult<ByteArray> =
        withConnection { url, token -> api.readBytes(url, token, path) }

    override suspend fun thumbnail(path: String, size: Int): AppResult<ByteArray> =
        withConnection { url, token -> api.thumbnail(url, token, path, size) }

    override suspend fun download(path: String, targetPath: String): AppResult<Unit> =
        withConnection { url, token -> api.downloadTo(url, token, path, targetPath) }

    override suspend fun downloadWithProgress(
        path: String,
        targetPath: String,
        onProgress: suspend (receivedBytes: Long, totalBytes: Long?) -> Unit,
    ): AppResult<Unit> =
        withConnection { url, token ->
            api.downloadTo(url, token, path, targetPath, onProgress = onProgress)
        }

    override suspend fun createDirectory(path: String): AppResult<Unit> =
        withConnection { url, token -> api.createDirectory(url, token, path) }

    override suspend fun rename(path: String, destination: String, overwrite: Boolean): AppResult<Unit> =
        withConnection { url, token -> api.rename(url, token, path, destination, overwrite) }

    override suspend fun delete(path: String, permanent: Boolean): AppResult<Unit> =
        withConnection { url, token -> api.delete(url, token, path, permanent) }

    override suspend fun downloadArchive(path: String, targetPath: String): AppResult<Unit> =
        withConnection { url, token ->
            retryOnRateLimit {
                api.downloadArchive(url, token, path, targetPath)
            }
        }

    override suspend fun downloadArchiveWithProgress(
        path: String,
        targetPath: String,
        onProgress: suspend (receivedBytes: Long, totalBytes: Long?) -> Unit,
    ): AppResult<Unit> =
        withConnection { url, token ->
            retryOnRateLimit {
                api.downloadArchive(url, token, path, targetPath, onProgress = onProgress)
            }
        }

    override suspend fun extractArchive(path: String): AppResult<Unit> =
        withConnection { url, token ->
            retryOnRateLimit {
                api.extractArchive(url, token, path)
            }
        }

    override suspend fun mediaUrl(path: String): AppResult<String> =
        withConnection { url, token -> api.signedMediaUrl(url, token, path) }

    override suspend fun hlsUrl(path: String): AppResult<String> =
        withConnection { url, token -> api.signedHlsUrl(url, token, path) }

    override suspend fun cachedListing(path: String): List<FileEntryDto> = cache.children(path)
}
