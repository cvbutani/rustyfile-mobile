package com.sonicstarsolutions.rustyfiles.shared.auth

/**
 * Active RustyFile server connection. The API token itself is never part of this UI-facing state;
 * it lives in the platform [TokenStore].
 */
data class Session(
    val serverUrl: String,
)
