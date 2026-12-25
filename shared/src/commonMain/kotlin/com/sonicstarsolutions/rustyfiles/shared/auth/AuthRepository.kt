package com.sonicstarsolutions.rustyfiles.shared.auth

import com.sonicstarsolutions.rustyfiles.shared.core.AppError
import com.sonicstarsolutions.rustyfiles.shared.core.AppResult
import com.sonicstarsolutions.rustyfiles.shared.core.DefaultDispatcherProvider
import com.sonicstarsolutions.rustyfiles.shared.core.DispatcherProvider
import com.sonicstarsolutions.rustyfiles.shared.core.isUnauthorized
import com.sonicstarsolutions.rustyfiles.shared.settings.SettingsStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Shown on the Connect screen after the server rejects the stored API token. */
const val SESSION_REVOKED_MESSAGE: String =
    "Your API token was revoked or expired. Create a new token in the RustyDrive web UI and reconnect."

/**
 * Checks a token against a server and says whose it is: `null` when the server is too old to
 * tell (single owner).
 */
fun interface TokenValidator {
    suspend fun validate(serverUrl: String, token: String): AppResult<Account?>
}

interface AuthRepository {
    /** Active server connection, or `null` when signed out / not yet restored. */
    val session: StateFlow<Session?>

    /** Who is signed in; `null` when signed out, not yet fetched, or the server cannot say. */
    val account: StateFlow<Account?>

    /**
     * Fetches the signed-in user. Drops local data that belongs to someone else, and ends the
     * session when the server rejects the token (e.g. a disabled account).
     */
    suspend fun refreshAccount()

    /** User-facing reason when the last session ended because the token was rejected. */
    val sessionEndedReason: StateFlow<String?>

    /** Loads the persisted token and server URL into [session]. Call once at startup. */
    suspend fun restore()

    /** Raw bearer token for API calls, read from secure storage. */
    suspend fun currentToken(): String?

    /** Validates the token against [serverUrl], then persists it and activates the session. */
    suspend fun saveSession(serverUrl: String, token: String): AppResult<Session>

    /** Deletes the token and server URL and clears the active session. */
    suspend fun clear()

    /**
     * Clears credentials after the server rejected the token. When [expiredToken] is supplied,
     * the call is ignored if a newer token was already saved, so a late 401 from an old request
     * cannot sign out a fresh session.
     */
    suspend fun invalidate(
        expiredToken: String? = null,
        reason: String = SESSION_REVOKED_MESSAGE,
    )
}

class StoredAuthRepository(
    private val tokenStore: TokenStore,
    private val settingsStore: SettingsStore,
    private val validator: TokenValidator,
    private val dispatchers: DispatcherProvider = DefaultDispatcherProvider,
    /** Drops local server-derived data that belongs to a different server or user. */
    private val onDataOwnerChanged: suspend () -> Unit = {},
) : AuthRepository {
    private val _session = MutableStateFlow<Session?>(null)
    override val session: StateFlow<Session?> = _session.asStateFlow()

    private val _sessionEndedReason = MutableStateFlow<String?>(null)
    override val sessionEndedReason: StateFlow<String?> = _sessionEndedReason.asStateFlow()

    private val _account = MutableStateFlow<Account?>(null)
    override val account: StateFlow<Account?> = _account.asStateFlow()

    private val invalidateMutex = Mutex()

    /**
     * Guards the data owner. Separate from [invalidateMutex]: a wipe waits for transfers, which
     * may be waiting to invalidate.
     */
    private val accountMutex = Mutex()

    override suspend fun restore() {
        val serverUrl = withContext(dispatchers.io) { settingsStore.serverUrl } ?: return
        val token = withContext(dispatchers.io) { tokenStore.read() } ?: return
        if (token.isNotBlank()) {
            // Installs from before dataServerUrl existed: the data belongs to this session.
            withContext(dispatchers.io) {
                if (settingsStore.dataServerUrl == null) settingsStore.dataServerUrl = serverUrl.trimEnd('/')
            }
            _session.value = Session(serverUrl.trimEnd('/'))
        }
    }

    override suspend fun currentToken(): String? = withContext(dispatchers.io) { tokenStore.read() }

    override suspend fun saveSession(serverUrl: String, token: String): AppResult<Session> {
        val normalizedUrl = serverUrl.trim().trimEnd('/')
        val trimmedToken = token.trim()

        if (normalizedUrl.isBlank()) {
            return AppResult.Failure(AppError.Validation("Server URL is required"))
        }
        if (trimmedToken.isBlank()) {
            return AppResult.Failure(AppError.Validation("API token is required"))
        }

        val account = when (val result = validator.validate(normalizedUrl, trimmedToken)) {
            is AppResult.Failure -> return result
            is AppResult.Success -> result.value
        }

        return accountMutex.withLock {
            // Unknown owner counts as different: never replay data whose server or user is not
            // known. An old server names no user, so both sides are null there.
            val changed = withContext(dispatchers.io) {
                settingsStore.dataServerUrl != normalizedUrl || settingsStore.dataOwner != account?.owner
            }
            if (changed) onDataOwnerChanged()

            withContext(dispatchers.io) {
                settingsStore.dataServerUrl = normalizedUrl
                settingsStore.dataOwner = account?.owner
                tokenStore.save(trimmedToken)
                settingsStore.serverUrl = normalizedUrl
            }

            _account.value = account
            _sessionEndedReason.value = null
            val session = Session(normalizedUrl)
            _session.value = session
            AppResult.Success(session)
        }
    }

    override suspend fun refreshAccount() {
        accountMutex.withLock {
            val serverUrl = _session.value?.serverUrl ?: return
            val token = currentToken() ?: return
            when (val result = validator.validate(serverUrl, token)) {
                is AppResult.Failure -> if (result.error.isUnauthorized) invalidate(expiredToken = token)
                is AppResult.Success -> {
                    // Signed out while the server was answering.
                    if (_session.value == null || currentToken() != token) return
                    val account = result.value
                    if (account != null) {
                        val stored = withContext(dispatchers.io) { settingsStore.dataOwner }
                        // No stored owner: the data was made with this same token.
                        if (stored != null && stored != account.owner) onDataOwnerChanged()
                        withContext(dispatchers.io) { settingsStore.dataOwner = account.owner }
                    }
                    _account.value = account
                }
            }
        }
    }

    override suspend fun clear() {
        withContext(dispatchers.io) {
            tokenStore.clear()
            settingsStore.serverUrl = null
            settingsStore.dataServerUrl = null
            settingsStore.dataOwner = null
        }
        _account.value = null
        _sessionEndedReason.value = null
        _session.value = null
    }

    override suspend fun invalidate(expiredToken: String?, reason: String) {
        invalidateMutex.withLock {
            val current = withContext(dispatchers.io) { tokenStore.read() }
            if (expiredToken != null && current != expiredToken) {
                // A different (newer) token is stored, or the session was already cleared;
                // ignore this stale rejection.
                return@withLock
            }
            withContext(dispatchers.io) {
                tokenStore.clear()
                settingsStore.serverUrl = null
            }
            _account.value = null
            _sessionEndedReason.value = reason
            _session.value = null
        }
    }
}
