package com.sonicstarsolutions.rustyfiles.shared.auth

/**
 * Active RustyFile server connection. The API token itself is never part of this UI-facing state;
 * it lives in the platform [TokenStore].
 */
data class Session(
    val serverUrl: String,
)

/** The signed-in user, from `/api/auth/me`. */
data class Account(
    val id: Long,
    val username: String,
    val role: String,
    val createdAt: String,
) {
    /** Identifies whose local data this is; survives a rename, differs for a recreated account. */
    val owner: String get() = "$id:$createdAt"
}
