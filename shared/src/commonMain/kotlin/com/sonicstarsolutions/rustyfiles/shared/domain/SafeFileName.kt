package com.sonicstarsolutions.rustyfiles.shared.domain

/**
 * Reduces a server-supplied name or path to a single file name that is safe to append to a local
 * directory. Server values are untrusted: `../` must not escape the download folder.
 */
fun safeFileName(name: String, fallback: String = "file"): String {
    val last = name.replace('\\', '/').substringAfterLast('/').replace("\u0000", "")
    return if (last.isBlank() || last == "." || last == "..") fallback else last
}
