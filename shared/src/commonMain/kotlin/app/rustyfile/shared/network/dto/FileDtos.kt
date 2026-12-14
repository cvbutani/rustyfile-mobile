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
