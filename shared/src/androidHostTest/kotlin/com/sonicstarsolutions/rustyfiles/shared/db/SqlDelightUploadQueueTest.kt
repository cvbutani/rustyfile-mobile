package com.sonicstarsolutions.rustyfiles.shared.db

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.sonicstarsolutions.rustyfiles.shared.data.UploadConflict
import com.sonicstarsolutions.rustyfiles.shared.data.UploadTask
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class SqlDelightUploadQueueTest {
    private val task = UploadTask(id = "t", localPath = "/a", destination = "", filename = "a", totalBytes = 1)

    private fun queue(driver: JdbcSqliteDriver) =
        SqlDelightUploadQueue(RustyFileDatabase(driver), Dispatchers.Unconfined)

    @Test
    fun theConflictChoiceIsPersisted() = runTest {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        RustyFileDatabase.Schema.create(driver)

        queue(driver).upsert(task.copy(conflict = UploadConflict.RENAME))

        assertEquals(UploadConflict.RENAME, queue(driver).byId("t")?.conflict)
    }

    @Test
    fun rowsQueuedBeforeTheUpgradeKeepReplacing() = runTest {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        // The version 2 table, as shipped.
        driver.execute(
            null,
            "CREATE TABLE upload_task (id TEXT NOT NULL PRIMARY KEY, local_path TEXT NOT NULL, " +
                "destination TEXT NOT NULL, filename TEXT NOT NULL, total_bytes INTEGER NOT NULL, " +
                "uploaded_bytes INTEGER NOT NULL DEFAULT 0, tus_id TEXT, state TEXT NOT NULL, error TEXT)",
            0,
        )
        driver.execute(null, "INSERT INTO upload_task VALUES ('t', '/a', '', 'a', 1, 0, NULL, 'QUEUED', NULL)", 0)

        RustyFileDatabase.Schema.migrate(driver, 2, RustyFileDatabase.Schema.version)

        assertEquals(UploadConflict.REPLACE, queue(driver).byId("t")?.conflict)
    }
}
