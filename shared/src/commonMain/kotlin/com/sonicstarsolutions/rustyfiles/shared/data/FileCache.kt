package com.sonicstarsolutions.rustyfiles.shared.data

import com.sonicstarsolutions.rustyfiles.shared.network.dto.FileEntryDto

/** Local mirror of the server tree, used for offline browsing and delta sync. */
interface FileCache {
    suspend fun upsert(entry: FileEntryDto)

    suspend fun upsert(entries: List<FileEntryDto>)

    /** Removes a path and all of its descendants. */
    suspend fun remove(path: String)

    /** Removes only the direct children of a directory. */
    suspend fun removeChildren(parent: String)

    /** Moves a path and all of its descendants to a new prefix. */
    suspend fun rename(oldPath: String, newPath: String)

    suspend fun children(parent: String): List<FileEntryDto>

    suspend fun get(path: String): FileEntryDto?

    suspend fun clear()

    suspend fun count(): Long
}

/** Persists the delta-sync cursor and which folders have been walked. */
interface SyncStateStore {
    suspend fun cursor(): Long

    suspend fun setCursor(cursor: Long)

    /** The folder's `modified` when sync last cached its contents, if it ever did. */
    suspend fun walked(path: String): String?

    suspend fun setWalked(path: String, modified: String)

    suspend fun clearState()
}
