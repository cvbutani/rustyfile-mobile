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

    /** ZIP / TAR.GZ archives the server can extract. */
    fun isExtractableArchive(entry: FileEntryDto): Boolean {
        val name = entry.name.lowercase()
        return name.endsWith(".zip") || name.endsWith(".tar.gz") || name.endsWith(".tgz")
    }
}
