package com.sonicstarsolutions.rustyfiles.shared.db

import app.cash.sqldelight.db.SqlDriver

/** Creates the platform SQLDelight driver. Implementations: `AndroidDatabaseDriverFactory`, `IosDatabaseDriverFactory`. */
interface DatabaseDriverFactory {
    fun createDriver(): SqlDriver
}
