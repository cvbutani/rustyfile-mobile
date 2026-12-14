package app.rustyfile.shared.data

import app.rustyfile.shared.auth.AuthRepository
import app.rustyfile.shared.core.AppError
import app.rustyfile.shared.core.AppResult
import app.rustyfile.shared.network.ApiClient
import app.rustyfile.shared.network.dto.DirListingDto
import app.rustyfile.shared.network.dto.FileEntryDto
import app.rustyfile.shared.network.dto.SearchResultsDto

/** Text file content plus the validator needed for conflict-safe saves. */
data class TextFile(
    val path: String,
    val content: String,
    val etag: String?,
)

/** File operations used by the presentation layer. Kept as an interface for test fakes. */
interface FileRepository {
    suspend fun list(path: String, cursor: String? = null): AppResult<DirListingDto>

    suspend fun search(query: String, scope: String = "names"): AppResult<SearchResultsDto>

    suspend fun readText(path: String): AppResult<TextFile>

    /** Returns the new ETag, or fails with 412 when [etag] no longer matches. */
    suspend fun saveText(path: String, content: String, etag: String? = null): AppResult<String?>

    suspend fun readBytes(path: String): AppResult<ByteArray>

    suspend fun thumbnail(path: String, size: Int = 256): AppResult<ByteArray>

    suspend fun download(path: String, targetPath: String): AppResult<Unit>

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

    override suspend fun list(path: String, cursor: String?): AppResult<DirListingDto> =
        when (val result = withConnection { url, token -> api.listDirectory(url, token, path, cursor = cursor) }) {
            is AppResult.Success -> {
                // Populate the cache as the user browses (the sync engine keeps it fresh).
                cache.upsert(result.value.items)
                result
            }
            is AppResult.Failure -> result
        }

    override suspend fun search(query: String, scope: String): AppResult<SearchResultsDto> =
        withConnection { url, token -> api.search(url, token, query, scope) }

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

    override suspend fun cachedListing(path: String): List<FileEntryDto> = cache.children(path)
}
