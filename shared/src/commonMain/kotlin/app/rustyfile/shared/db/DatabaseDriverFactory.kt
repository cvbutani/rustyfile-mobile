package app.rustyfile.shared.db

import app.cash.sqldelight.db.SqlDriver


/**
 * Creates the platform SQLDelight driver.
 *
 * TODO(Phase 3): return `AndroidSqliteDriver(RustyFileDatabase.Schema, context, "rustyfile.db")` on
 * Android and `NativeSqliteDriver(RustyFileDatabase.Schema, "rustyfile.db")` on iOS once the schema
 * (`src/commonMain/sqldelight/app/rustyfile/shared/db/"*.sq"`) exists.
 */
expect class DatabaseDriverFactory {
    fun createDriver(): SqlDriver
}
