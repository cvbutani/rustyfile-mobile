package app.rustyfile.shared.network.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** One entry of a directory listing (`FileEntry` in the Rust API). */
@Serializable
data class FileEntryDto(
    val name: String,
    val path: String,
    @SerialName("is_dir") val isDir: Boolean,
    val size: Long,
    val modified: String,
    @SerialName("mime_type") val mimeType: String? = null,
    val extension: String? = null,
)

/** `GET /api/fs/{path}` response for directories. */
@Serializable
data class DirListingDto(
    val path: String,
    val items: List<FileEntryDto> = emptyList(),
    @SerialName("num_dirs") val numDirs: Int = 0,
    @SerialName("num_files") val numFiles: Int = 0,
    val total: Int? = null,
    val truncated: Boolean = false,
    @SerialName("next_cursor") val nextCursor: String? = null,
)

/** `GET /api/fs/{path}?content=true` response for files. */
@Serializable
data class FileInfoDto(
    val name: String,
    val path: String,
    @SerialName("is_dir") val isDir: Boolean,
    val size: Long,
    val modified: String,
    @SerialName("mime_type") val mimeType: String? = null,
    val extension: String? = null,
    val content: String? = null,
    val subtitles: List<String>? = null,
    val etag: String? = null,
)

/** One search result: a file entry plus an optional highlighted snippet. */
@Serializable
data class SearchHitDto(
    val name: String,
    val path: String,
    @SerialName("is_dir") val isDir: Boolean,
    val size: Long,
    val modified: String,
    @SerialName("mime_type") val mimeType: String? = null,
    val extension: String? = null,
    val snippet: String? = null,
)

/** `GET /api/fs/search` response. */
@Serializable
data class SearchResultsDto(
    val results: List<SearchHitDto> = emptyList(),
    val total: Int = 0,
    val query: String = "",
)

/** One entry of the delta-sync journal. */
@Serializable
data class ChangeDto(
    val id: Long,
    val path: String,
    /** `created`, `modified`, `deleted` or `renamed`. */
    val kind: String,
    @SerialName("old_path") val oldPath: String? = null,
    val ts: Long = 0,
)

/** `GET /api/changes` response. */
@Serializable
data class ChangesPageDto(
    val changes: List<ChangeDto> = emptyList(),
    @SerialName("next_cursor") val nextCursor: Long = 0,
    @SerialName("has_more") val hasMore: Boolean = false,
    /** Cursor too old or ahead of the journal: the client must resync fully. */
    val reset: Boolean = false,
)
