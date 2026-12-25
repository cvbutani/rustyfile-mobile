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
            AppResult.Success(Unit)
        }
        "created", "modified" -> refreshPath(serverUrl, token, change.path)
        else -> AppResult.Success(Unit)
    }

    private suspend fun refreshPath(
        serverUrl: String,
        token: String,
        path: String,
    ): AppResult<Unit> = when (val result = api.stat(serverUrl, token, path)) {
        is AppResult.Failure ->
            if (result.error is AppError.Http && result.error.status == 404) {
                // Deleted between the journal entry and the fetch.
                cache.remove(path)
                AppResult.Success(Unit)
            } else {
                result
            }
        is AppResult.Success -> {
            when (val stat = result.value) {
                is StatResult.Directory -> {
                    cache.removeChildren(path)
                    cache.upsert(stat.listing.items)
                }
                is StatResult.File -> cache.upsert(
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
            }
            AppResult.Success(Unit)
        }
    }

    private suspend fun connection(): Pair<String, String>? {
        val serverUrl = authRepository.session.value?.serverUrl ?: return null
        val token = authRepository.currentToken() ?: return null
        return serverUrl to token
    }
}
