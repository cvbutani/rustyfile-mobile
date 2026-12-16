package com.sonicstarsolutions.rustyfiles.shared.auth

import com.sonicstarsolutions.rustyfiles.shared.core.AppError
import com.sonicstarsolutions.rustyfiles.shared.core.AppResult
import com.sonicstarsolutions.rustyfiles.shared.core.DefaultDispatcherProvider
import com.sonicstarsolutions.rustyfiles.shared.core.DispatcherProvider
import com.sonicstarsolutions.rustyfiles.shared.settings.SettingsStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/** Validates a token against a server before it is persisted. */
fun interface TokenValidator {
    suspend fun validate(serverUrl: String, token: String): AppResult<Unit>
}

interface AuthRepository {
    /** Active server connection, or `null` when signed out / not yet restored. */
    val session: StateFlow<Session?>

    /** Loads the persisted token and server URL into [session]. Call once at startup. */
    suspend fun restore()

    /** Raw bearer token for API calls, read from secure storage. */
    suspend fun currentToken(): String?

    /** Validates the token against [serverUrl], then persists it and activates the session. */
    suspend fun saveSession(serverUrl: String, token: String): AppResult<Session>

    /** Deletes the token and server URL and clears the active session. */
    suspend fun clear()
}

class StoredAuthRepository(
    private val tokenStore: TokenStore,
    private val settingsStore: SettingsStore,
    private val validator: TokenValidator,
    private val dispatchers: DispatcherProvider = DefaultDispatcherProvider,
) : AuthRepository {
    private val _session = MutableStateFlow<Session?>(null)
    override val session: StateFlow<Session?> = _session.asStateFlow()

    override suspend fun restore() {
        val serverUrl = withContext(dispatchers.io) { settingsStore.serverUrl } ?: return
        val token = withContext(dispatchers.io) { tokenStore.read() } ?: return
        if (token.isNotBlank()) {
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

        withContext(dispatchers.io) {
            tokenStore.save(trimmedToken)
            settingsStore.serverUrl = normalizedUrl
        }

        val session = Session(normalizedUrl)
        _session.value = session
        return AppResult.Success(session)
    }

    override suspend fun clear() {
        withContext(dispatchers.io) {
            tokenStore.clear()
            settingsStore.serverUrl = null
        }
        _session.value = null
    }
}
