package com.sonicstarsolutions.rustyfiles.app.upload

/** A file copied into the app cache that is not in the upload queue yet. */
data class StagedUpload(
    val localPath: String,
    val destination: String,
    /** The server it was picked for; it is never uploaded to another. */
    val serverUrl: String = "",
) {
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
