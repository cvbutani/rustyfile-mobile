package com.sonicstarsolutions.rustyfiles.app.upload

import com.sonicstarsolutions.rustyfiles.shared.data.UploadConflict
import com.sonicstarsolutions.rustyfiles.shared.transfers.LocalUpload

/** A picked folder, fully copied into the app cache but not queued yet. */
data class StagedFolder(
    val id: String,
    val name: String,
    val destination: String,
    val serverUrl: String,
    val files: List<LocalUpload>,
    val emptyFolders: List<String>,
    /** `null` until it is known that no name is taken or the user has chosen. */
    val conflict: UploadConflict? = null,
    /**
     * The relative paths the user was asked about; only these may be replaced. `null` in a
     * record saved before this was kept: [conflict] then applies to every file.
     */
    val taken: Set<String>? = null,
)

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
