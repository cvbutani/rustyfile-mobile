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

    /** Runs [clear] between syncs, so a sync in flight cannot refill what it dropped. */
    suspend fun reset(clear: suspend () -> Unit) = mutex.withLock { clear() }

    /** Forces a full tree walk (e.g. a manual refresh action). */
    suspend fun fullSync(): AppResult<SyncOutcome> = mutex.withLock {
        val connection = connection()
            ?: return@withLock AppResult.Failure(AppError.Validation("Not connected"))
        fullSyncLocked(connection.first, connection.second)
    }

    private suspend fun fullSyncLocked(serverUrl: String, token: String): AppResult<SyncOutcome> {
        cache.clear()
        stateStore.clearState()

        // Each folder with the `modified` its parent listed it with (none for the root).
        val queue = ArrayDeque<Pair<String, String?>>()
        queue.add("" to null)

        while (queue.isNotEmpty()) {
            val (dir, modified) = queue.removeFirst()
            val listing = when (val result = api.listDirectory(serverUrl, token, dir)) {
                is AppResult.Failure -> {
                    val gone = (result.error as? AppError.Http)?.status == 404
                    if (dir.isEmpty() || !(gone || result.error.isUnlistable)) return result
                    cache.remove(dir)
                    continue
                }
                is AppResult.Success -> result.value
            }

            cache.upsert(listing.items)
            listing.items.filter { it.isDir }.forEach { queue.add(it.path to it.modified) }
            if (modified != null) stateStore.setWalked(dir, modified)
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
        is AppResult.Failure ->
            if (result.error.isUnlistable) AppResult.Success(Unit) else removeIfGone(path, result)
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

    /**
     * The server cannot read this one folder (e.g. permission denied). It is
     * skipped so that it does not hold back the rest of the sync.
     */
    private val AppError.isUnlistable: Boolean
        get() = this is AppError.Http && (status == 403 || status == 500)

    /** Deleted between the journal entry and the fetch. */
    private suspend fun removeIfGone(path: String, failure: AppResult.Failure): AppResult<Unit> {
        val error = failure.error
        if (error !is AppError.Http || error.status != 404) return failure
        cache.remove(path)
        return AppResult.Success(Unit)
    }

    /**
     * Makes the cached contents of [path] match its [listing]. Subfolders are
     * walked unless already walked at the same `modified`; browsing caches
     * their entries without their contents, so a cached entry proves nothing.
     *
     * Folders are listed without a limit: with offset paging, a concurrent
     * delete shifts a live entry out of the next page.
     */
    private suspend fun refreshDirectory(
        serverUrl: String,
        token: String,
        path: String,
        listing: DirListingDto,
    ): AppResult<Unit> {
        // A listing cut off at the server's cap says nothing about the rest.
        if (!listing.truncated) {
            val present = listing.items.mapTo(HashSet()) { it.path }
            cache.children(path).filter { it.path !in present }.forEach { cache.remove(it.path) }
        }

        for (item in listing.items) {
            val known = cache.get(item.path)
            if (known != null && known.isDir != item.isDir) cache.remove(item.path)
            val stale = item.isDir &&
                (known == null || !known.isDir || stateStore.walked(item.path) != item.modified)
            if (stale) {
                when (val children = api.listDirectory(serverUrl, token, item.path)) {
                    is AppResult.Failure -> {
                        if (children.error.isUnlistable) continue
                        val gone = removeIfGone(item.path, children)
                        if (gone is AppResult.Failure) return gone
                        continue
                    }
                    is AppResult.Success -> {
                        val walked = refreshDirectory(serverUrl, token, item.path, children.value)
                        if (walked is AppResult.Failure) return walked
                        stateStore.setWalked(item.path, item.modified)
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
        return when (val result = api.listDirectory(serverUrl, token, parent)) {
            is AppResult.Failure -> removeIfGone(path, result)
            is AppResult.Success -> {
                result.value.items.firstOrNull { it.path == path }?.let { cache.upsert(it) }
                AppResult.Success(Unit)
            }
        }
    }

    private suspend fun connection(): Pair<String, String>? {
        val serverUrl = authRepository.session.value?.serverUrl ?: return null
        val token = authRepository.currentToken() ?: return null
        return serverUrl to token
    }
}
