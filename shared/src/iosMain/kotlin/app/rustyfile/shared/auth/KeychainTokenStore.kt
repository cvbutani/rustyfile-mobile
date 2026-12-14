package app.rustyfile.shared.auth

/**
 * iOS [TokenStore] backed by the Keychain.
 *
 * TODO(Phase 1): implement with `SecItemAdd` / `SecItemCopyMatching` / `SecItemDelete` using
 * `kSecClassGenericPassword` and `kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly` so the token
 * survives restarts but never leaves the device.
 */
class KeychainTokenStore : TokenStore {
    override suspend fun read(): String? {
        TODO("TODO(Phase 1): read the token from the iOS Keychain")
    }

    override suspend fun save(token: String) {
        TODO("TODO(Phase 1): store the token in the iOS Keychain")
    }

    override suspend fun clear() {
        TODO("TODO(Phase 1): delete the token from the iOS Keychain")
    }
}
