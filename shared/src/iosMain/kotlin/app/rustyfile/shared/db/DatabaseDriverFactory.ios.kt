package app.rustyfile.shared.db

import app.cash.sqldelight.db.SqlDriver

actual class DatabaseDriverFactory {
    actual fun createDriver(): SqlDriver {
        // TODO(Phase 3): NativeSqliteDriver(RustyFileDatabase.Schema, "rustyfile.db")
        TODO("SQLDelight schema lands in Phase 3")
    }
}
