package com.sonicstarsolutions.rustyfiles.shared.domain

import com.sonicstarsolutions.rustyfiles.shared.network.dto.FileEntryDto

/** How the app decides which viewer to open for a file. Mirrors the server's text heuristic. */
object FileKinds {
    private val TEXT_MIME_PARTS = listOf("json", "xml", "javascript", "yaml", "toml")

    fun isImage(entry: FileEntryDto): Boolean = entry.mimeType?.startsWith("image/") == true

    fun isText(entry: FileEntryDto): Boolean {
        val mime = entry.mimeType ?: return false
        return mime.startsWith("text/") || TEXT_MIME_PARTS.any { mime.contains(it) }
    }

    fun isVideo(entry: FileEntryDto): Boolean = entry.mimeType?.startsWith("video/") == true

    fun isAudio(entry: FileEntryDto): Boolean = entry.mimeType?.startsWith("audio/") == true

    /** Files the server makes thumbnails for: raster images and videos. */
    fun hasThumbnail(entry: FileEntryDto): Boolean =
        !entry.isDir && (isVideo(entry) || (isImage(entry) && entry.mimeType != "image/svg+xml"))

    /** ZIP / TAR.GZ archives the server can extract. */
    fun isExtractableArchive(entry: FileEntryDto): Boolean {
        val name = entry.name.lowercase()
        return name.endsWith(".zip") || name.endsWith(".tar.gz") || name.endsWith(".tgz")
    }

    private val DOCUMENT_EXTENSIONS = setOf(
        "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx",
        "odt", "ods", "odp", "rtf", "pages", "numbers", "key",
    )

    /** Office/PDF documents that the app hands to an external viewer/previewer. */
    fun isDocument(entry: FileEntryDto): Boolean {
        if (entry.isDir) return false
        val ext = entry.extension?.lowercase()
            ?: entry.name.substringAfterLast('.', "").lowercase()
        return ext in DOCUMENT_EXTENSIONS
    }
}
