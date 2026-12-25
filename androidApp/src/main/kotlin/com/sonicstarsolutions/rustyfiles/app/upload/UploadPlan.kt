package com.sonicstarsolutions.rustyfiles.app.upload

/** A file copied into the app cache that is not in the upload queue yet. */
data class StagedUpload(val localPath: String, val destination: String) {
    val filename: String get() = localPath.substringAfterLast('/').substringAfterLast('\\')
}

/**
 * Splits one destination's staged files into those safe to queue and those to ask about.
 * A name is taken when [taken] holds it or an earlier file in [items] already uses it.
 */
fun splitByName(
    items: List<StagedUpload>,
    taken: Set<String>,
): Pair<List<StagedUpload>, List<StagedUpload>> {
    val seen = taken.toMutableSet()
    return items.partition { seen.add(it.filename) }
}

/** `report.pdf` → `report (2).pdf`; a leading dot is not an extension. */
fun numberedName(filename: String, number: Int): String {
    val dot = filename.lastIndexOf('.').takeIf { it > 0 } ?: filename.length
    return "${filename.substring(0, dot)} ($number)${filename.substring(dot)}"
}
