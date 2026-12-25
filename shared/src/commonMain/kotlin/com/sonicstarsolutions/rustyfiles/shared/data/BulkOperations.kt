package com.sonicstarsolutions.rustyfiles.shared.data

import com.sonicstarsolutions.rustyfiles.shared.auth.AuthRepository
import com.sonicstarsolutions.rustyfiles.shared.core.AppError
import com.sonicstarsolutions.rustyfiles.shared.core.AppResult
import com.sonicstarsolutions.rustyfiles.shared.core.message
import com.sonicstarsolutions.rustyfiles.shared.core.retryOnRateLimit
import com.sonicstarsolutions.rustyfiles.shared.network.ApiClient
import com.sonicstarsolutions.rustyfiles.shared.network.BulkDeleteBody
import com.sonicstarsolutions.rustyfiles.shared.network.BulkPathItemDto
import com.sonicstarsolutions.rustyfiles.shared.network.BulkRestoreBody
import com.sonicstarsolutions.rustyfiles.shared.network.BulkTransferBody
import com.sonicstarsolutions.rustyfiles.shared.network.BulkTrashItemDto
import com.sonicstarsolutions.rustyfiles.shared.network.bulkCopy
import com.sonicstarsolutions.rustyfiles.shared.network.bulkDelete
import com.sonicstarsolutions.rustyfiles.shared.network.bulkMove
import com.sonicstarsolutions.rustyfiles.shared.network.bulkRestore
import com.sonicstarsolutions.rustyfiles.shared.network.emptyTrash
import kotlinx.coroutines.CancellationException

/** What a bulk copy or move does when the destination name is taken. */
enum class BulkConflict {
    /** That item fails with 409. */
    FAIL,

    /** A file replaces a file; the server keeps the old content as a version. */
    REPLACE,

    /** Keep both, under the first free `name (n).ext`. */
    RENAME,
}

enum class BulkOutcome {
    DONE,

    /** The server refused it; nothing changed. */
    FAILED,

    /** The answer was lost. The server may have done it, or still be doing it. */
    UNKNOWN,

    /** Never sent, because an earlier request failed. */
    NOT_SENT,
}

/** One item of a copy, move, delete or folder creation. */
data class PathResult(
    /** The path as it was asked for. */
    val path: String,
    val outcome: BulkOutcome,
    /** HTTP status of this item, when the server answered. */
    val status: Int? = null,
    /** Where a copied or moved item ended up. */
    val target: String? = null,
    val error: String? = null,
)

/** One trash entry of a restore or of emptying the trash. */
data class TrashResult(
    val id: Long,
    val outcome: BulkOutcome,
    val status: Int? = null,
    /** Path the entry was restored to. */
    val path: String? = null,
    val error: String? = null,
)

data class PathBulkResult(
    /** One per requested path, in request order. */
    val items: List<PathResult>,
    /** Why a whole request failed and the run stopped; `null` when every request was answered. */
    val error: String? = null,
    /** The server may still be working. Do not retry automatically. */
    val outcomeUnknown: Boolean = false,
)

data class TrashBulkResult(
    /** One per entry. Empty when emptying the trash got no answer. */
    val items: List<TrashResult>,
    val error: String? = null,
    val outcomeUnknown: Boolean = false,
)

/**
 * Copy, move, delete, restore and empty trash. Requests are split into chunks the server
 * accepts. A request that fails stops the run and is never repeated (except when rate
 * limited, which the server rejects before doing anything).
 */
class BulkOperations(
    private val api: ApiClient,
    private val authRepository: AuthRepository,
    private val cache: FileCache,
) {
    /** Copies [paths] into the existing folder [destination] (`""` is the root). */
    suspend fun copyItems(paths: List<String>, destination: String, conflict: BulkConflict): PathBulkResult =
        runPaths(
            paths,
            send = { url, token, chunk ->
                api.bulkCopy(url, token, BulkTransferBody(chunk, destination, conflict.wire))
            },
            apply = ::cacheCopy,
        )

    /** Moves [paths] into the existing folder [destination] (`""` is the root). */
    suspend fun moveItems(paths: List<String>, destination: String, conflict: BulkConflict): PathBulkResult =
        runPaths(
            paths,
            send = { url, token, chunk ->
                api.bulkMove(url, token, BulkTransferBody(chunk, destination, conflict.wire))
            },
            apply = ::cacheMove,
        )

    /** Moves [paths] to the trash, or deletes them for good when [permanent]. */
    suspend fun deleteItems(paths: List<String>, permanent: Boolean): PathBulkResult =
        runPaths(
            paths,
            send = { url, token, chunk -> api.bulkDelete(url, token, BulkDeleteBody(chunk, permanent)) },
            apply = ::cacheDelete,
        )

    /** Restores trash entries. The next sync brings them back into the cache. */
    suspend fun restoreItems(ids: List<Long>, rename: Boolean): TrashBulkResult {
        val connection = connection()
        val items = mutableListOf<TrashResult>()
        var failure: AppError? = if (connection == null) notConnected else null
        var unsent = BulkOutcome.FAILED
        for (chunk in ids.chunked(MAX_ITEMS)) {
            if (connection == null || failure != null) {
                items += chunk.map { TrashResult(it, unsent, error = failure?.message()) }
                continue
            }
            val (url, token) = connection
            when (val result = retryOnRateLimit { api.bulkRestore(url, token, BulkRestoreBody(chunk, rename)) }) {
                is AppResult.Success -> items += chunk.mapIndexed { index, id ->
                    result.value.getOrNull(index)?.toResult() ?: TrashResult(id, BulkOutcome.UNKNOWN)
                }
                is AppResult.Failure -> {
                    val error = result.error
                    failure = error
                    unsent = BulkOutcome.NOT_SENT
                    items += chunk.map {
                        TrashResult(it, error.outcome(), status = error.status, error = error.message())
                    }
                }
            }
        }
        return TrashBulkResult(
            items,
            error = failure?.message(),
            outcomeUnknown = items.any { it.outcome == BulkOutcome.UNKNOWN },
        )
    }

    /** Permanently deletes everything in the trash. */
    suspend fun emptyTrash(): TrashBulkResult {
        val (url, token) = connection()
            ?: return TrashBulkResult(emptyList(), error = notConnected.message())
        return when (val result = retryOnRateLimit { api.emptyTrash(url, token) }) {
            is AppResult.Success -> TrashBulkResult(result.value.map { it.toResult() })
            is AppResult.Failure -> TrashBulkResult(
                emptyList(),
                error = result.error.message(),
                outcomeUnknown = result.error.outcome() == BulkOutcome.UNKNOWN,
            )
        }
    }

    private suspend fun runPaths(
        paths: List<String>,
        send: suspend (url: String, token: String, chunk: List<String>) -> AppResult<List<BulkPathItemDto>>,
        apply: suspend (PathResult) -> Unit,
    ): PathBulkResult {
        val connection = connection()
        val items = mutableListOf<PathResult>()
        var failure: AppError? = if (connection == null) notConnected else null
        var unsent = BulkOutcome.FAILED
        for (chunk in chunks(paths)) {
            if (connection == null || failure != null) {
                items += chunk.map { PathResult(it, unsent, error = failure?.message()) }
                continue
            }
            val (url, token) = connection
            when (val result = retryOnRateLimit { send(url, token, chunk) }) {
                is AppResult.Success -> chunk.forEachIndexed { index, path ->
                    val answer = result.value.getOrNull(index)
                    val item = if (answer == null) {
                        PathResult(path, BulkOutcome.UNKNOWN)
                    } else {
                        PathResult(path, outcomeOf(answer.status), answer.status, answer.target, answer.error)
                    }
                    items += item
                    updateCache { apply(item) }
                }
                is AppResult.Failure -> {
                    val error = result.error
                    failure = error
                    unsent = BulkOutcome.NOT_SENT
                    items += chunk.map {
                        PathResult(it, error.outcome(), status = error.status, error = error.message())
                    }
                }
            }
        }
        return PathBulkResult(
            items,
            error = failure?.message(),
            outcomeUnknown = items.any { it.outcome == BulkOutcome.UNKNOWN },
        )
    }

    /** At most [MAX_ITEMS] paths per chunk, and small enough for the server's body limit. */
    private fun chunks(paths: List<String>): List<List<String>> {
        val chunks = mutableListOf<MutableList<String>>()
        var bytes = 0
        for (path in paths) {
            val size = path.encodeToByteArray().size + 3
            val current = chunks.lastOrNull()
            if (current == null || current.size >= MAX_ITEMS || bytes + size > MAX_PATH_BYTES) {
                chunks += mutableListOf(path)
                bytes = size
            } else {
                current += path
                bytes += size
            }
        }
        return chunks
    }

    private suspend fun cacheMove(item: PathResult) {
        val target = item.target ?: return
        if (item.outcome != BulkOutcome.DONE || target == item.path) return
        // Whatever was cached at the target has been replaced.
        cache.remove(target)
        cache.rename(item.path, target)
    }

    private suspend fun cacheCopy(item: PathResult) {
        val target = item.target ?: return
        if (item.outcome != BulkOutcome.DONE || target == item.path) return
        val source = cache.get(item.path)
        cache.remove(target)
        // A folder's contents arrive with the next sync, as for a folder seen while browsing.
        if (source != null) cache.upsert(source.copy(path = target, name = target.substringAfterLast('/')))
    }

    private suspend fun cacheDelete(item: PathResult) {
        // 404 means it is already gone.
        if (item.outcome == BulkOutcome.DONE || item.status == 404) cache.remove(item.path)
    }

    /** The server has already made the change, so a cache error must not hide the result. */
    private suspend fun updateCache(block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // The next sync repairs the cache.
        }
    }

    private fun BulkTrashItemDto.toResult() = TrashResult(id, outcomeOf(status), status, path, error)

    private fun outcomeOf(status: Int): BulkOutcome =
        if (status in 200..299) BulkOutcome.DONE else BulkOutcome.FAILED

    private suspend fun connection(): Pair<String, String>? {
        val serverUrl = authRepository.session.value?.serverUrl ?: return null
        val token = authRepository.currentToken() ?: return null
        return serverUrl to token
    }

    private val BulkConflict.wire: String get() = name.lowercase()

    private companion object {
        const val MAX_ITEMS = 1000

        /** The server's body limit is 1 MiB; the rest is room for JSON escaping. */
        const val MAX_PATH_BYTES = 512 * 1024

        val notConnected = AppError.Validation("Not connected")
    }
}

/** Whether a request that failed with this error may still have changed something. */
internal fun AppError.outcome(): BulkOutcome = when (this) {
    is AppError.Network, is AppError.Unexpected -> BulkOutcome.UNKNOWN
    is AppError.Http -> if (status == 408 || status >= 500) BulkOutcome.UNKNOWN else BulkOutcome.FAILED
    is AppError.Validation -> BulkOutcome.FAILED
}

private val AppError.status: Int? get() = (this as? AppError.Http)?.status
