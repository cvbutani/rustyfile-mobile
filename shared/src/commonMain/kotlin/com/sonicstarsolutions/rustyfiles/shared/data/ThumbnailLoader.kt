package com.sonicstarsolutions.rustyfiles.shared.data

import com.sonicstarsolutions.rustyfiles.shared.core.AppError
import com.sonicstarsolutions.rustyfiles.shared.core.AppResult
import com.sonicstarsolutions.rustyfiles.shared.core.retryOnRateLimit
import com.sonicstarsolutions.rustyfiles.shared.domain.FileKinds
import com.sonicstarsolutions.rustyfiles.shared.network.dto.FileEntryDto
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/**
 * Thumbnails for list rows: a memory cache bounded by [maxBytes], at most [maxConcurrent]
 * requests at once, and one request per thumbnail however many rows ask for it. The server
 * rate limits thumbnails per IP, so cancel [load] when its row scrolls away.
 */
class ThumbnailLoader internal constructor(
    private val fetch: suspend (path: String, size: Int) -> AppResult<ByteArray>,
    private val maxBytes: Int = 16 * 1024 * 1024,
    maxConcurrent: Int = 4,
) {
    private data class Key(val path: String, val size: Int, val modified: String, val length: Long)

    private class Pending(val mutex: Mutex = Mutex(), var waiters: Int = 0)

    private val lock = Mutex()
    private val permits = Semaphore(maxConcurrent)

    /** Insertion order is eviction order: a hit is re-inserted at the end. */
    private val cache = LinkedHashMap<Key, ByteArray>()
    private var cachedBytes = 0
    private val unrenderable = LinkedHashSet<Key>()
    private val pending = mutableMapOf<Key, Pending>()

    /** Bumped by [clear] so a request still in flight does not refill the cache. */
    private var generation = 0

    /**
     * JPEG bytes with a longest edge of at least [size] pixels (up to 512), or `null` when the
     * entry has no thumbnail or it cannot be fetched now.
     */
    suspend fun load(entry: FileEntryDto, size: Int = 256): ByteArray? {
        if (entry.isDir || !FileKinds.isImage(entry) || entry.mimeType == "image/svg+xml") return null
        val edge = SIZES.firstOrNull { it >= size } ?: SIZES.last()
        val key = Key(entry.path, edge, entry.modified, entry.size)

        val request = lock.withLock {
            cached(key)?.let { return it }
            if (key in unrenderable) return null
            pending.getOrPut(key) { Pending() }.also { it.waiters += 1 }
        }
        try {
            return request.mutex.withLock { fetchAndStore(key) }
        } finally {
            release(key, request)
        }
    }

    /** Forgets every thumbnail (sign-out, server change, memory pressure). */
    suspend fun clear() {
        lock.withLock {
            generation += 1
            cache.clear()
            cachedBytes = 0
            unrenderable.clear()
        }
    }

    private suspend fun fetchAndStore(key: Key): ByteArray? {
        val startedIn = lock.withLock {
            cached(key)?.let { return it }
            if (key in unrenderable) return null
            generation
        }
        val result = permits.withPermit { retryOnRateLimit { fetch(key.path, key.size) } }
        return lock.withLock {
            if (startedIn != generation) return null
            when (result) {
                is AppResult.Success -> result.value.also { store(key, it) }
                is AppResult.Failure -> {
                    remember(key, result.error)
                    null
                }
            }
        }
    }

    private fun cached(key: Key): ByteArray? = cache.remove(key)?.also { cache[key] = it }

    private fun store(key: Key, bytes: ByteArray) {
        if (bytes.size > maxBytes) return
        cache.remove(key)?.let { cachedBytes -= it.size }
        cache[key] = bytes
        cachedBytes += bytes.size
        val oldest = cache.entries.iterator()
        while (cachedBytes > maxBytes) {
            cachedBytes -= oldest.next().value.size
            oldest.remove()
        }
    }

    /** Only answers about the file itself are remembered; network and auth failures are not. */
    private fun remember(key: Key, error: AppError) {
        if (error !is AppError.Http || error.status !in PERMANENT_STATUSES) return
        unrenderable += key
        if (unrenderable.size > MAX_UNRENDERABLE) unrenderable.remove(unrenderable.first())
    }

    private suspend fun release(key: Key, request: Pending) {
        // Runs for cancelled rows too, so it must not itself be cancellable.
        withContext(NonCancellable) {
            lock.withLock {
                request.waiters -= 1
                if (request.waiters == 0) pending.remove(key)
            }
        }
    }

    private companion object {
        /** The edge sizes the server generates. */
        val SIZES = listOf(64, 128, 256, 300, 512)

        /** 500 is what the server answers for an image it cannot decode. */
        val PERMANENT_STATUSES = setOf(400, 404, 415, 500)
        const val MAX_UNRENDERABLE = 500
    }
}
