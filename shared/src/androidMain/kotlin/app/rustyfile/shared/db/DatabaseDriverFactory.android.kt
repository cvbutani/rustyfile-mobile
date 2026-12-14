package app.rustyfile.shared.db

import android.content.Context
import app.cash.sqldelight.db.SqlDriver

actual class DatabaseDriverFactory(
    @Suppress("unused") // Used by AndroidSqliteDriver once the schema exists (Phase 3).
    private val context: Context,
) {
    actual fun createDriver(): SqlDriver {
        // TODO(Phase 3): AndroidSqliteDriver(RustyFileDatabase.Schema, context, "rustyfile.db")
        TODO("SQLDelight schema lands in Phase 3")
    }
}
