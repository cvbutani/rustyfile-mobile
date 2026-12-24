package com.sonicstarsolutions.rustyfiles.shared.auth

import com.sonicstarsolutions.rustyfiles.shared.core.AppError
import com.sonicstarsolutions.rustyfiles.shared.core.AppResult
import com.sonicstarsolutions.rustyfiles.shared.core.DefaultDispatcherProvider
import com.sonicstarsolutions.rustyfiles.shared.core.DispatcherProvider
import com.sonicstarsolutions.rustyfiles.shared.settings.SettingsStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Shown on the Connect screen after the server rejects the stored API token. */
const val SESSION_REVOKED_MESSAGE: String =
    "Your API token was revoked or expired. Create a new token in the RustyFile web UI and reconnect."

/** Validates a token against a server before it is persisted. */
fun interface TokenValidator {
    suspend fun validate(serverUrl: String, token: String): AppResult<Unit>
}

interface AuthRepository {
    /** Active server connection, or `null` when signed out / not yet restored. */
    val session: StateFlow<Session?>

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
    /** Drops local server-derived data before a session for a different server starts. */
    private val onServerChanged: suspend () -> Unit = {},
) : AuthRepository {
    private val _session = MutableStateFlow<Session?>(null)
    override val session: StateFlow<Session?> = _session.asStateFlow()

    private val _sessionEndedReason = MutableStateFlow<String?>(null)
    override val sessionEndedReason: StateFlow<String?> = _sessionEndedReason.asStateFlow()

    private val invalidateMutex = Mutex()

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

        when (val result = validator.validate(normalizedUrl, trimmedToken)) {
            is AppResult.Failure -> return result
            is AppResult.Success -> Unit
        }

        // Unknown owner counts as different: never replay data whose server is not known.
        if (withContext(dispatchers.io) { settingsStore.dataServerUrl } != normalizedUrl) {
            onServerChanged()
        }

        withContext(dispatchers.io) {
            tokenStore.save(trimmedToken)
            settingsStore.serverUrl = normalizedUrl
            settingsStore.dataServerUrl = normalizedUrl
        }

        _sessionEndedReason.value = null
        val session = Session(normalizedUrl)
        _session.value = session
        return AppResult.Success(session)
    }

    override suspend fun clear() {
        withContext(dispatchers.io) {
            tokenStore.clear()
            settingsStore.serverUrl = null
            settingsStore.dataServerUrl = null
        }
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
            _sessionEndedReason.value = reason
            _session.value = null
        }
    }
}
