package app.rustyfile.shared.auth

import android.content.Context

/**
 * Android [TokenStore] backed by an Android Keystore key.
 *
 * TODO(Phase 1): generate an AES-GCM key in the Android Keystore (`AndroidKeyStore`), encrypt the
 * token, and persist the ciphertext plus IV in private storage (SharedPreferences or DataStore).
 * `clear()` must delete both the ciphertext and the Keystore key.
 */
class AndroidTokenStore(context: Context) : TokenStore {
    @Suppress("unused") // Used by the encrypted storage implementation in Phase 1.
    private val appContext: Context = context.applicationContext

    override suspend fun read(): String? {
        TODO("TODO(Phase 1): decrypt and return the token from Keystore-backed storage")
    }

    override suspend fun save(token: String) {
        TODO("TODO(Phase 1): encrypt the token with an Android Keystore key and persist it")
    }

    override suspend fun clear() {
        TODO("TODO(Phase 1): delete the stored ciphertext and Keystore key")
    }
}
