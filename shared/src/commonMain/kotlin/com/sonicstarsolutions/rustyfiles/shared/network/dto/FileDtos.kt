package com.sonicstarsolutions.rustyfiles.shared.network.dto

import com.sonicstarsolutions.rustyfiles.shared.domain.SnippetSegment
import com.sonicstarsolutions.rustyfiles.shared.domain.parseSnippet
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
) {
    /** [snippet] split into plain and matched runs; empty for name-only matches. */
    val snippetSegments: List<SnippetSegment>
        get() = snippet?.let(::parseSnippet).orEmpty()
}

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

// ── Library (trash / versions / favorites / recent) ──────────────────────

@Serializable
data class TrashEntryDto(
    val id: Long,
    @SerialName("original_path") val originalPath: String,
    @SerialName("is_dir") val isDir: Boolean,
    @SerialName("size_bytes") val sizeBytes: Long? = null,
    @SerialName("trashed_at") val trashedAt: Long,
)

@Serializable
data class TrashListDto(val entries: List<TrashEntryDto> = emptyList())

@Serializable
data class RestoreTrashDto(val path: String, val message: String = "")

@Serializable
data class VersionDto(
    val id: Long,
    val path: String,
    val version: Long,
    @SerialName("size_bytes") val sizeBytes: Long,
    @SerialName("created_at") val createdAt: Long,
)

@Serializable
data class VersionListDto(val versions: List<VersionDto> = emptyList())

@Serializable
data class RestoreVersionDto(val path: String, val message: String = "")

@Serializable
data class FavoritesDto(val favorites: List<String> = emptyList())

@Serializable
data class RecentEntryDto(val path: String, val kind: String, val ts: Long)

@Serializable
data class RecentDto(val entries: List<RecentEntryDto> = emptyList())

@Serializable
data class SystemStatsDto(
    val files: Long = 0,
    val directories: Long = 0,
    @SerialName("total_bytes") val totalBytes: Long = 0,
    @SerialName("trash_entries") val trashEntries: Long = 0,
    @SerialName("trash_bytes") val trashBytes: Long = 0,
    @SerialName("version_entries") val versionEntries: Long = 0,
    @SerialName("versions_bytes") val versionsBytes: Long = 0,
    @SerialName("thumbnails_bytes") val thumbnailsBytes: Long = 0,
    @SerialName("db_bytes") val dbBytes: Long = 0,
    /** Size of the filesystem holding the files; `null` when the server cannot read it. */
    @SerialName("disk_total_bytes") val diskTotalBytes: Long? = null,
    @SerialName("disk_free_bytes") val diskFreeBytes: Long? = null,
)

/** `GET /api/system/disk` response. Fields are `null` when the server cannot read them. */
@Serializable
data class DiskSpaceDto(
    @SerialName("disk_total_bytes") val diskTotalBytes: Long? = null,
    @SerialName("disk_free_bytes") val diskFreeBytes: Long? = null,
)

/** `GET /api/media/sign` response: a short-lived URL usable without auth headers. */
@Serializable
data class SignedMediaDto(
    /** Server-relative URL including `exp` and `sig` query parameters. */
    val url: String,
    @SerialName("expires_at") val expiresAt: Long = 0,
)
