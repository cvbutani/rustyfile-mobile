package com.sonicstarsolutions.rustyfiles.shared.domain

import com.sonicstarsolutions.rustyfiles.shared.network.dto.FileEntryDto

/** What a directory listing is ordered by. */
enum class SortField(internal val wire: String) {
    NAME("name"),
    SIZE("size"),
    MODIFIED("modified"),
    TYPE("type"),
}

enum class SortDirection(internal val wire: String) {
    ASCENDING("asc"),
    DESCENDING("desc"),
}

data class FileSort(
    val field: SortField = SortField.NAME,
    val order: SortDirection = SortDirection.ASCENDING,
)

/** Orders cached entries the way the server orders a listing: folders first in both directions. */
internal fun sortEntries(entries: List<FileEntryDto>, sort: FileSort): List<FileEntryDto> {
    val byField: Comparator<FileEntryDto> = when (sort.field) {
        SortField.NAME -> compareBy { it.name.lowercase() }
        SortField.SIZE -> compareBy { it.size }
        SortField.MODIFIED -> compareBy { timeKey(it.modified) }
        SortField.TYPE -> compareBy { it.extension.orEmpty().lowercase() }
    }
    val ordered = if (sort.order == SortDirection.ASCENDING) byField else byField.reversed()
    return entries.sortedWith(compareByDescending<FileEntryDto> { it.isDir }.then(ordered))
}

/** An RFC 3339 UTC time with a fixed-width fraction, so it compares correctly as text. */
private fun timeKey(modified: String): String {
    val bare = modified.removeSuffix("Z").removeSuffix("+00:00")
    return bare.substringBefore('.') + "." + bare.substringAfter('.', "").padEnd(9, '0')
}
