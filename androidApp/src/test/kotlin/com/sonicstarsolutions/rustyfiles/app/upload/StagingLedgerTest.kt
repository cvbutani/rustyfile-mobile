package com.sonicstarsolutions.rustyfiles.app.upload

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StagingLedgerTest {
    private class MemoryStore : LedgerStore {
        var saved = Ledger()

        override fun load() = saved

        override fun save(ledger: Ledger) {
            saved = ledger
        }
    }

    private val store = MemoryStore()
    private val ledger = StagingLedger(store)
    private val upload = StagedUpload("/uploads/1/a.txt", "docs", "http://server")

    @Test
    fun aCopyStartedBeforeClearIsNeverRecorded() {
        val reserved = ledger.reserve(listOf("/uploads/1"))
        assertTrue(ledger.recordCopying(reserved, listOf("/uploads/1")))

        ledger.clear()

        assertFalse(ledger.finishCopy(reserved, "/uploads/1", upload))
        assertFalse(ledger.recordCopying(reserved, listOf("/uploads/1")))
        assertEquals(Ledger(), store.saved)
    }

    @Test
    fun copiesCutOffByProcessDeathAreReportedOnce() {
        val reserved = ledger.reserve(listOf("/uploads/1", "/uploads/2"))
        ledger.recordCopying(reserved, listOf("/uploads/1", "/uploads/2"))
        ledger.finishCopy(reserved, "/uploads/1", upload)

        assertEquals(emptySet<String>(), ledger.takeInterrupted())
        val restarted = StagingLedger(store)

        assertEquals(setOf("/uploads/2"), restarted.takeInterrupted())
        assertEquals(emptySet<String>(), restarted.takeInterrupted())
        assertEquals(listOf(upload), restarted.staged())
    }

    @Test
    fun aFolderCutOffBeforeItIsCompleteIsNeverStaged() {
        val directories = listOf("/uploads/1", "/uploads/2")
        val reserved = ledger.reserve(directories)
        ledger.recordCopying(reserved, directories)

        val restarted = StagingLedger(store)

        assertEquals(directories.toSet(), restarted.takeInterrupted())
        assertEquals(emptyList<StagedFolder>(), restarted.folders())
    }

    @Test
    fun foldersAreProtectedFromReservationUntilTheUploadIsRemoved() {
        val reserved = ledger.reserve(listOf("/uploads/1"))
        assertEquals(setOf("/uploads/1"), ledger.protectedDirectories())

        ledger.finishCopy(reserved, "/uploads/1", upload)
        assertEquals(setOf(java.io.File(upload.localPath).parent), ledger.protectedDirectories())

        ledger.remove(upload)
        assertEquals(emptySet<String>(), ledger.protectedDirectories())
    }
}
