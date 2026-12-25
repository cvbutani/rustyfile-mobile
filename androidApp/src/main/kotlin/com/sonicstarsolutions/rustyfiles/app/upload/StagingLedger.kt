package com.sonicstarsolutions.rustyfiles.app.upload

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/** What has to survive process death: files waiting to be queued and copies not finished. */
data class Ledger(
    val staged: List<StagedUpload> = emptyList(),
    /** Sandbox directories of picks still being copied. */
    val copying: Set<String> = emptySet(),
)

interface LedgerStore {
    fun load(): Ledger

    /** Must be durable on return. */
    fun save(ledger: Ledger)
}

/**
 * Bookkeeping for files between the picker and the upload queue. [clear] starts a new
 * generation, so a copy that began before a disconnect can never be recorded after it.
 * [reserve], [cancel] and [protectedDirectories] do not block on writes.
 */
class StagingLedger(private val store: LedgerStore) {
    private val generation = AtomicInteger()

    /** Directories this process is copying into; anything else in [Ledger.copying] was cut off. */
    private val inFlight: MutableSet<String> = ConcurrentHashMap.newKeySet()

    /** Protects [directories] before anything is created in them. */
    fun reserve(directories: List<String>): Int {
        inFlight.addAll(directories)
        return generation.get()
    }

    fun release(directories: List<String>) {
        inFlight.removeAll(directories.toSet())
    }

    /** Outdates every copy reserved so far. */
    fun cancel() {
        generation.incrementAndGet()
    }

    @Synchronized
    fun recordCopying(reserved: Int, directories: List<String>): Boolean {
        if (reserved != generation.get()) return false
        val ledger = store.load()
        store.save(ledger.copy(copying = ledger.copying + directories))
        return true
    }

    /** Records one finished copy; a null [upload] is a pick that could not be read. */
    @Synchronized
    fun finishCopy(reserved: Int, directory: String, upload: StagedUpload?): Boolean {
        if (reserved != generation.get()) return false
        val ledger = store.load()
        store.save(
            Ledger(
                staged = ledger.staged + listOfNotNull(upload),
                copying = ledger.copying - directory,
            ),
        )
        inFlight.remove(directory)
        return true
    }

    /** Directories of picks a dead process never finished copying, each reported once. */
    @Synchronized
    fun takeInterrupted(): Set<String> {
        val ledger = store.load()
        val interrupted = ledger.copying - inFlight
        if (interrupted.isNotEmpty()) store.save(ledger.copy(copying = ledger.copying - interrupted))
        return interrupted
    }

    fun staged(): List<StagedUpload> = store.load().staged

    @Synchronized
    fun remove(upload: StagedUpload) {
        val ledger = store.load()
        store.save(ledger.copy(staged = ledger.staged - upload))
    }

    @Synchronized
    fun clear() {
        cancel()
        store.save(Ledger())
    }

    /** Directories Clear cache must leave alone. */
    fun protectedDirectories(): Set<String> {
        // In this order: a copy leaves inFlight only after it is in the store.
        val copying = inFlight.toSet()
        return copying + staged().mapNotNull { java.io.File(it.localPath).parent }
    }
}
