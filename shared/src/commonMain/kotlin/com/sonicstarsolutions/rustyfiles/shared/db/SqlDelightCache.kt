package com.sonicstarsolutions.rustyfiles.shared.db

import com.sonicstarsolutions.rustyfiles.shared.data.FileCache
import com.sonicstarsolutions.rustyfiles.shared.data.SyncStateStore
import com.sonicstarsolutions.rustyfiles.shared.network.dto.FileEntryDto
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext

/** SQLDelight-backed [FileCache] and [SyncStateStore]. */
class SqlDelightCache(
    private val database: RustyFileDatabase,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : FileCache, SyncStateStore {
    private val files = database.file_nodeQueries
    private val syncState = database.sync_stateQueries

    override suspend fun upsert(entry: FileEntryDto) = upsert(listOf(entry))

    override suspend fun upsert(entries: List<FileEntryDto>) = withContext(io) {
        database.transaction {
            entries.forEach { entry ->
                files.upsert(
                    path = entry.path,
                    parent = parentOf(entry.path),
                    name = entry.name,
                    is_dir = if (entry.isDir) 1L else 0L,
                    size = entry.size,
                    modified = entry.modified,
                    mime_type = entry.mimeType,
                    extension = entry.extension,
                )
            }
        }
    }

    override suspend fun remove(path: String) = withContext(io) {
        files.deletePath(path, prefixPattern(path))
        Unit
    }

    override suspend fun removeChildren(parent: String) = withContext(io) {
        files.deleteChildren(parent)
        Unit
    }

    override suspend fun rename(oldPath: String, newPath: String) = withContext(io) {
        val affected = files.byPrefix(oldPath, prefixPattern(oldPath)).executeAsList()
        database.transaction {
            files.deletePath(oldPath, prefixPattern(oldPath))
            affected.forEach { row ->
                val movedPath = newPath + row.path.removePrefix(oldPath)
                files.upsert(
                    path = movedPath,
                    parent = parentOf(movedPath),
                    name = if (row.path == oldPath) newPath.substringAfterLast('/') else row.name,
                    is_dir = row.is_dir,
                    size = row.size,
                    modified = row.modified,
                    mime_type = row.mime_type,
                    extension = row.extension,
                )
            }
        }
    }

    override suspend fun children(parent: String): List<FileEntryDto> = withContext(io) {
        files.children(parent).executeAsList().map { it.toDto() }
    }

    override suspend fun get(path: String): FileEntryDto? = withContext(io) {
        files.byPath(path).executeAsOneOrNull()?.toDto()
    }

    override suspend fun clear() = withContext(io) {
        files.deleteAll()
        Unit
    }

    override suspend fun count(): Long = withContext(io) {
        files.countAll().executeAsOne()
    }

    override suspend fun cursor(): Long = withContext(io) {
        syncState.get(CURSOR_KEY).executeAsOneOrNull()?.toLongOrNull() ?: 0L
    }

    override suspend fun setCursor(cursor: Long) = withContext(io) {
        syncState.put(CURSOR_KEY, cursor.toString())
        Unit
    }

    override suspend fun walked(path: String): String? = withContext(io) {
        syncState.get(WALKED_PREFIX + path).executeAsOneOrNull()
    }

    override suspend fun setWalked(path: String, modified: String) = withContext(io) {
        syncState.put(WALKED_PREFIX + path, modified)
        Unit
    }

    override suspend fun clearState() = withContext(io) {
        syncState.deleteAll()
        Unit
    }

    /** Clears both the cached tree and the sync cursor. */
    suspend fun reset() = withContext(io) {
        database.transaction {
            files.deleteAll()
            syncState.deleteAll()
        }
        Unit
    }

    private fun parentOf(path: String): String = path.substringBeforeLast('/', "")

    private fun prefixPattern(path: String): String =
        path.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "/%"

    private fun File_node.toDto() = FileEntryDto(
        name = name,
        path = path,
        isDir = is_dir == 1L,
        size = size,
        modified = modified,
        mimeType = mime_type,
        extension = extension,
    )

    private companion object {
        const val CURSOR_KEY = "changes_cursor"
        const val WALKED_PREFIX = "walked:"
    }
}
