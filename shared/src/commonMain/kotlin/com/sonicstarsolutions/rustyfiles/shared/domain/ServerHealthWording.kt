package com.sonicstarsolutions.rustyfiles.shared.domain

/** Wording for the Settings rows backed by `GET /api/health`. */
object ServerHealthWording {
    /** e.g. "Healthy · Database connected" or "Degraded · Database unreachable". */
    fun summary(status: String, db: String): String {
        val label = when (status.trim().lowercase()) {
            "ok" -> "Healthy"
            "degraded" -> "Degraded"
            else -> status.trim().ifBlank { "Unknown" }
        }
        val database = when (db.trim().lowercase()) {
            "" -> ""
            "connected" -> "Database connected"
            "unreachable" -> "Database unreachable"
            else -> "Database ${db.trim()}"
        }
        return if (database.isEmpty()) label else "$label · $database"
    }

    /** The server version reported by health, or "Not reported" for older servers. */
    fun version(version: String?): String =
        version?.trim()?.takeIf { it.isNotEmpty() }?.let { "v$it" } ?: "Not reported"
}
