package com.sonicstarsolutions.rustyfiles.shared.sync

import com.sonicstarsolutions.rustyfiles.shared.auth.AuthRepository
import com.sonicstarsolutions.rustyfiles.shared.core.AppError
import com.sonicstarsolutions.rustyfiles.shared.core.AppResult
import com.sonicstarsolutions.rustyfiles.shared.data.FileCache
import com.sonicstarsolutions.rustyfiles.shared.data.SyncStateStore
import com.sonicstarsolutions.rustyfiles.shared.network.ApiClient
import com.sonicstarsolutions.rustyfiles.shared.network.StatResult
import com.sonicstarsolutions.rustyfiles.shared.network.changes
import com.sonicstarsolutions.rustyfiles.shared.network.dto.ChangeDto
import com.sonicstarsolutions.rustyfiles.shared.network.dto.DirListingDto
import com.sonicstarsolutions.rustyfiles.shared.network.dto.FileEntryDto
import com.sonicstarsolutions.rustyfiles.shared.network.listDirectory
import com.sonicstarsolutions.rustyfiles.shared.network.stat
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** What a [SyncEngine.sync] call did. */
sealed interface SyncOutcome {
    data class Applied(val changes: Int) : SyncOutcome

    data object UpToDate : SyncOutcome

    data object FullResync : SyncOutcome
}

/**
 * Keeps the local [FileCache] in step with the server through `/api/changes`.
 *
 * Flow: pull journal pages from the stored cursor, apply each change to the
 * cache, persist the new cursor after every page. A `reset` response (cursor
 * pruned or ahead) triggers a full paginated tree walk, then the cursor is
 * moved to the journal head.
 *
 * The server's filesystem watcher journals only the top of a tree that was
 * moved or copied in, so refreshing a folder also walks the subfolders that
 * are new or changed.
 */
class SyncEngine(
    private val api: ApiClient,
    private val authRepository: AuthRepository,
    private val cache: FileCache,
    private val stateStore: SyncStateStore,
) {
    private val mutex = Mutex()

    suspend fun sync(): AppResult<SyncOutcome> = mutex.withLock {
        val connection = connection()
            ?: return@withLock AppResult.Failure(AppError.Validation("Not connected"))
        val (serverUrl, token) = connection

        var applied = 0
        var hasMore = true

        while (hasMore) {
            val page = when (val result = api.changes(serverUrl, token, stateStore.cursor())) {
                is AppResult.Failure -> return@withLock result
                is AppResult.Success -> result.value
            }

            if (page.reset) {
                return@withLock fullSyncLocked(serverUrl, token)
            }

            for (change in page.changes) {
                when (val result = apply(serverUrl, token, change)) {
                    is AppResult.Failure -> return@withLock result
                    is AppResult.Success -> applied++
                }
            }

            stateStore.setCursor(page.nextCursor)
            hasMore = page.hasMore
        }

        AppResult.Success(if (applied == 0) SyncOutcome.UpToDate else SyncOutcome.Applied(applied))
    }

    /** Forces a full tree walk (e.g. a manual refresh action). */
    suspend fun fullSync(): AppResult<SyncOutcome> = mutex.withLock {
        val connection = connection()
            ?: return@withLock AppResult.Failure(AppError.Validation("Not connected"))
        fullSyncLocked(connection.first, connection.second)
    }

    private suspend fun fullSyncLocked(serverUrl: String, token: String): AppResult<SyncOutcome> {
        cache.clear()
        stateStore.clearState()

        val queue = ArrayDeque<String>()
        queue.add("")

        while (queue.isNotEmpty()) {
            val dir = queue.removeFirst()
            var cursor: String? = null

            do {
                val listing = when (
                    val result = api.listDirectory(serverUrl, token, dir, limit = 200, cursor = cursor)
                ) {
                    is AppResult.Failure -> return result
                    is AppResult.Success -> result.value
                }

                cache.upsert(listing.items)
                listing.items.filter { it.isDir }.forEach { queue.add(it.path) }
                cursor = listing.nextCursor
            } while (cursor != null)
        }

        // Move the cursor to the journal head: a `since` beyond the journal
        // returns reset with next_cursor = max id.
        return when (val head = api.changes(serverUrl, token, since = Long.MAX_VALUE)) {
            is AppResult.Failure -> head
            is AppResult.Success -> {
                stateStore.setCursor(head.value.nextCursor)
                AppResult.Success(SyncOutcome.FullResync)
            }
        }
    }

    private suspend fun apply(
        serverUrl: String,
        token: String,
        change: ChangeDto,
    ): AppResult<Unit> = when (change.kind) {
        "deleted" -> {
            cache.remove(change.path)
            AppResult.Success(Unit)
        }
        "renamed" -> {
            cache.rename(change.oldPath ?: change.path, change.path)
            val cached = cache.get(change.path) != null || cache.children(change.path).isNotEmpty()
            if (cached && missingAncestor(change.path) == null) {
                AppResult.Success(Unit)
            } else {
                // Nothing to move (it was never cached), so fetch it.
                refreshPath(serverUrl, token, change.path)
            }
        }
        "created", "modified" -> refreshPath(serverUrl, token, change.path)
        else -> AppResult.Success(Unit)
    }

    private suspend fun refreshPath(
        serverUrl: String,
        token: String,
        path: String,
    ): AppResult<Unit> {
        // A folder that was never cached would leave [path] unreachable offline.
        val missing = missingAncestor(path)
        if (missing != null) {
            val result = refreshEntry(serverUrl, token, missing)
            if (result is AppResult.Failure) return result
        }
        return refreshEntry(serverUrl, token, path)
    }

    /** The highest folder above [path] that is not cached, if any. */
    private suspend fun missingAncestor(path: String): String? {
        val segments = path.split('/')
        return (1 until segments.size)
            .map { segments.take(it).joinToString("/") }
            .firstOrNull { cache.get(it) == null }
    }

    private suspend fun refreshEntry(
        serverUrl: String,
        token: String,
        path: String,
    ): AppResult<Unit> = when (val result = api.stat(serverUrl, token, path)) {
        is AppResult.Failure -> removeIfGone(path, result)
        is AppResult.Success -> {
            when (val stat = result.value) {
                is StatResult.Directory -> {
                    when (val walked = refreshDirectory(serverUrl, token, path, stat.listing)) {
                        is AppResult.Failure -> walked
                        is AppResult.Success -> cacheDirectoryEntry(serverUrl, token, path)
                    }
                }
                is StatResult.File -> {
                    // A folder replaced by a file must not keep its children.
                    if (cache.get(path)?.isDir == true) cache.remove(path)
                    cache.upsert(
                        FileEntryDto(
                            name = stat.info.name,
                            path = stat.info.path,
                            isDir = stat.info.isDir,
                            size = stat.info.size,
                            modified = stat.info.modified,
                            mimeType = stat.info.mimeType,
                            extension = stat.info.extension,
                        ),
                    )
                    AppResult.Success(Unit)
                }
            }
        }
    }

    /** Deleted between the journal entry and the fetch. */
    private suspend fun removeIfGone(path: String, failure: AppResult.Failure): AppResult<Unit> {
        val error = failure.error
        if (error !is AppError.Http || error.status != 404) return failure
        cache.remove(path)
        return AppResult.Success(Unit)
    }

    /**
     * Makes the cached contents of [path] match the server, starting from its
     * [firstPage]. A subfolder is cached only after its own contents, so a walk
     * that fails part-way is repeated by the next sync.
     */
    private suspend fun refreshDirectory(
        serverUrl: String,
        token: String,
        path: String,
        firstPage: DirListingDto,
    ): AppResult<Unit> {
        val items = firstPage.items.toMutableList()
        var cursor = firstPage.nextCursor
        while (cursor != null) {
            when (val result = api.listDirectory(serverUrl, token, path, limit = 200, cursor = cursor)) {
                is AppResult.Failure -> return result
                is AppResult.Success -> {
                    items += result.value.items
                    cursor = result.value.nextCursor
                }
            }
        }

        val present = items.mapTo(HashSet()) { it.path }
        cache.children(path).filter { it.path !in present }.forEach { cache.remove(it.path) }

        for (item in items) {
            val known = cache.get(item.path)
            if (known != null && known.isDir != item.isDir) cache.remove(item.path)
            val stale = item.isDir &&
                (known == null || !known.isDir || known.modified != item.modified)
            if (stale) {
                when (val listing = api.listDirectory(serverUrl, token, item.path, limit = 200)) {
                    is AppResult.Failure -> {
                        val gone = removeIfGone(item.path, listing)
                        if (gone is AppResult.Failure) return gone
                        continue
                    }
                    is AppResult.Success -> {
                        val walked = refreshDirectory(serverUrl, token, item.path, listing.value)
                        if (walked is AppResult.Failure) return walked
                    }
                }
            }
            cache.upsert(item)
        }
        return AppResult.Success(Unit)
    }

    /** A folder's own metadata is only available from its parent's listing. */
    private suspend fun cacheDirectoryEntry(
        serverUrl: String,
        token: String,
        path: String,
    ): AppResult<Unit> {
        if (path.isEmpty() || cache.get(path)?.isDir == true) return AppResult.Success(Unit)
        val parent = path.substringBeforeLast('/', "")
        var cursor: String? = null
        do {
            val listing = when (
                val result = api.listDirectory(serverUrl, token, parent, limit = 200, cursor = cursor)
            ) {
                is AppResult.Failure -> return removeIfGone(path, result)
                is AppResult.Success -> result.value
            }
            val entry = listing.items.firstOrNull { it.path == path }
            if (entry != null) {
                cache.upsert(entry)
                break
            }
            cursor = listing.nextCursor
        } while (cursor != null)
        return AppResult.Success(Unit)
    }

    private suspend fun connection(): Pair<String, String>? {
        val serverUrl = authRepository.session.value?.serverUrl ?: return null
        val token = authRepository.currentToken() ?: return null
        return serverUrl to token
    }
}
