package app.rustyfile.shared.auth

/**
 * Secure storage for the `rf_...` personal API token.
 *
 * Implementations:
 * - Android: Keystore-backed encrypted storage (`AndroidTokenStore` in `androidMain`)
 * - iOS: Keychain (`KeychainTokenStore` in `iosMain`)
 */
interface TokenStore {
    suspend fun read(): String?

    suspend fun save(token: String)

    suspend fun clear()
}
