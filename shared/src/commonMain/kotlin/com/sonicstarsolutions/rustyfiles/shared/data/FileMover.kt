package com.sonicstarsolutions.rustyfiles.shared.data

import com.sonicstarsolutions.rustyfiles.shared.core.AppError
import com.sonicstarsolutions.rustyfiles.shared.core.AppResult
import com.sonicstarsolutions.rustyfiles.shared.network.dto.FileEntryDto

/** What [FileMover.move] does when the destination name is taken. */
enum class MoveConflict {
    /** Change nothing and report [MoveResult.Conflict]. */
    FAIL,

    /**
     * Overwrite the existing file. It is destroyed: it does not go to the trash and no version of
     * it is kept, so confirm with the user first. Files only.
     */
    REPLACE_PERMANENTLY,

    /** Move under the first free `name (n).ext`. */
    KEEP_BOTH,
}

sealed interface MoveResult {
    /** [destination] is the path the item now has. */
    data class Moved(val destination: String) : MoveResult

    /**
     * The name is taken and nothing changed. [canReplace] is true only when both items are known
     * to be files.
     */
    data class Conflict(val destination: String, val canReplace: Boolean) : MoveResult

    data class Failed(val error: AppError) : MoveResult
}

/** The move-to-folder flow: pick a folder, move, resolve a name conflict. */
class FileMover(private val repository: FileRepository) {
    /** The folders inside [path] (root when blank), by name, for the picker. */
    suspend fun folders(path: String): AppResult<List<FileEntryDto>> =
        when (val result = listAll(path)) {
            is AppResult.Failure -> result
            is AppResult.Success -> AppResult.Success(result.value.filter { it.isDir })
        }

    /** False for the folder the entry is already in, and for a folder's own subtree. */
    fun canMoveInto(entry: FileEntryDto, folder: String): Boolean =
        folder != entry.path.substringBeforeLast('/', "") &&
            folder != entry.path &&
            !folder.startsWith(entry.path + "/")

    suspend fun move(
        entry: FileEntryDto,
        folder: String,
        conflict: MoveConflict = MoveConflict.FAIL,
    ): MoveResult {
        if (!canMoveInto(entry, folder)) return refused("Choose a different folder.")
        if (conflict == MoveConflict.REPLACE_PERMANENTLY && entry.isDir) {
            return refused("A folder cannot replace another item.")
        }
        val name = entry.path.substringAfterLast('/')
        val destination = join(folder, name)
        return when (conflict) {
            MoveConflict.FAIL -> rename(entry, destination, overwrite = false)
                ?: conflictAt(entry, folder, destination)
            // The server itself refuses to put a file over a folder.
            MoveConflict.REPLACE_PERMANENTLY -> rename(entry, destination, overwrite = true)
                ?: MoveResult.Conflict(destination, canReplace = false)
            MoveConflict.KEEP_BOTH -> keepBoth(entry, folder, name)
        }
    }

    /** `null` when the server reports the destination as taken. */
    private suspend fun rename(entry: FileEntryDto, destination: String, overwrite: Boolean): MoveResult? =
        when (val result = repository.rename(entry.path, destination, overwrite)) {
            is AppResult.Success -> MoveResult.Moved(destination)
            is AppResult.Failure ->
                if ((result.error as? AppError.Http)?.status == 409) null
                else MoveResult.Failed(result.error)
        }

    private suspend fun conflictAt(
        entry: FileEntryDto,
        folder: String,
        destination: String,
    ): MoveResult {
        val existing = (listAll(folder) as? AppResult.Success)?.value
            ?.firstOrNull { it.path == destination }
        return MoveResult.Conflict(
            destination,
            canReplace = !entry.isDir && existing != null && !existing.isDir,
        )
    }

    private suspend fun keepBoth(entry: FileEntryDto, folder: String, name: String): MoveResult {
        val listing = when (val result = listAll(folder)) {
            is AppResult.Failure -> return MoveResult.Failed(result.error)
            is AppResult.Success -> result.value
        }
        // Case-insensitive, because the server's filesystem may be.
        val taken = listing.mapTo(mutableSetOf()) { it.name.lowercase() }
        val dot = if (entry.isDir) -1 else name.lastIndexOf('.')
        val stem = if (dot > 0) name.substring(0, dot) else name
        val extension = if (dot > 0) name.substring(dot) else ""
        var candidate = name
        var number = 1
        repeat(KEEP_BOTH_ATTEMPTS) {
            while (candidate.lowercase() in taken) candidate = "$stem (${number++})$extension"
            rename(entry, join(folder, candidate), overwrite = false)?.let { return it }
            taken += candidate.lowercase()
        }
        return MoveResult.Conflict(join(folder, candidate), canReplace = false)
    }

    private suspend fun listAll(path: String): AppResult<List<FileEntryDto>> {
        val entries = mutableListOf<FileEntryDto>()
        var cursor: String? = null
        do {
            when (val result = repository.list(path, cursor)) {
                is AppResult.Failure -> return result
                is AppResult.Success -> {
                    entries += result.value.items
                    cursor = result.value.nextCursor
                }
            }
        } while (cursor != null)
        return AppResult.Success(entries)
    }

    private fun refused(message: String) = MoveResult.Failed(AppError.Validation(message))

    private fun join(folder: String, name: String): String =
        if (folder.isBlank()) name else "$folder/$name"

    private companion object {
        /** Retries when another client takes the chosen name first. */
        const val KEEP_BOTH_ATTEMPTS = 3
    }
}
