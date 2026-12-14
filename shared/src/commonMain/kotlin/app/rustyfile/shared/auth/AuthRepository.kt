package app.rustyfile.shared.auth

import app.rustyfile.shared.core.AppResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

interface AuthRepository {
    /** Currently connected server, or `null` when logged out or not yet restored from [TokenStore]. */
    val session: StateFlow<Session?>

    /** Raw bearer token for the HTTP client, read from secure storage. */
    suspend fun currentToken(): String?

    /**
     * Persists the token and marks the session active.
     * TODO(Phase 1): validate the token with `GET /api/fs` before persisting and surface errors as [AppResult.Failure].
     */
    suspend fun saveSession(serverUrl: String, token: String): AppResult<Session>

    /** Deletes the token from secure storage and clears the active session. */
    suspend fun clear()
}

/**
 * Phase 0 implementation backed only by [TokenStore]. Server-URL persistence (settings) and
 * token validation are added in Phase 1.
 */
class StoredAuthRepository(
    private val tokenStore: TokenStore,
    private val defaultServerUrl: String,
) : AuthRepository {
    private val _session = MutableStateFlow<Session?>(null)
    override val session: StateFlow<Session?> = _session.asStateFlow()

    override suspend fun currentToken(): String? = tokenStore.read()

    override suspend fun saveSession(serverUrl: String, token: String): AppResult<Session> {
        tokenStore.save(token)
        val session = Session(serverUrl.ifBlank { defaultServerUrl })
        _session.value = session
        return AppResult.Success(session)
    }

    override suspend fun clear() {
        tokenStore.clear()
        _session.value = null
    }
}
