package com.sonicstarsolutions.rustyfiles.shared.auth

/**
 * Secure storage for the `rf_...` personal API token.
 *
 * Implementations:
 * - Android: Keystore-backed AES-GCM storage (`AndroidTokenStore` in `androidMain`)
 * - iOS: Keychain (`KeychainTokenStore` implemented in Swift and passed into `AppContainer`)
 *
 * Operations are synchronous: they are fast, local, and always invoked from a suspend
 * context that dispatches to IO where needed.
 */
interface TokenStore {
    fun read(): String?

    fun save(token: String)

    fun clear()
}
