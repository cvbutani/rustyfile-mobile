package com.sonicstarsolutions.rustyfiles.shared.presentation.login

import com.sonicstarsolutions.rustyfiles.shared.auth.AuthRepository
import com.sonicstarsolutions.rustyfiles.shared.core.AppResult
import com.sonicstarsolutions.rustyfiles.shared.core.DefaultDispatcherProvider
import com.sonicstarsolutions.rustyfiles.shared.core.DispatcherProvider
import com.sonicstarsolutions.rustyfiles.shared.core.message
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LoginUiState(
    val serverUrl: String,
    val token: String = "",
    val connecting: Boolean = false,
    val error: String? = null,
    /** Set when the previous session ended because the server revoked or expired its token. */
    val notice: String? = null,
    /** Waiting for the user to accept an unencrypted connection. */
    val confirmInsecure: Boolean = false,
) {
    val canConnect: Boolean
        get() = serverUrl.isNotBlank() && token.isNotBlank() && !connecting
}

/**
 * Login flow shared by both platforms: the user enters the server URL and pastes an `rf_` API
 * token created in the RustyFile web UI. Success updates [AuthRepository.session], which the UI
 * observes to navigate.
 */
class LoginStateHolder(
    private val authRepository: AuthRepository,
    defaultServerUrl: String,
    dispatchers: DispatcherProvider = DefaultDispatcherProvider,
) {
    private val scope = CoroutineScope(SupervisorJob() + dispatchers.main)

    private val _state = MutableStateFlow(LoginUiState(serverUrl = defaultServerUrl))
    val state: StateFlow<LoginUiState> = _state.asStateFlow()

    init {
        scope.launch {
            authRepository.sessionEndedReason.collect { reason ->
                _state.update { current ->
                    if (reason != null) {
                        current.copy(
                            token = "",
                            connecting = false,
                            error = null,
                            notice = reason,
                        )
                    } else {
                        current.copy(notice = null)
                    }
                }
            }
        }
    }

    fun onServerUrlChange(value: String) {
        _state.update { it.copy(serverUrl = value, error = null, confirmInsecure = false) }
    }

    fun onTokenChange(value: String) {
        _state.update { it.copy(token = value, error = null) }
    }

    /** Clears credentials and errors left in the Connect form after a session ends. */
    fun reset() {
        _state.update {
            it.copy(token = "", connecting = false, error = null, notice = null, confirmInsecure = false)
        }
    }

    /** Connects, first asking for confirmation when the address is not HTTPS. */
    fun connect() {
        val current = _state.value
        if (!current.canConnect) return

        if (!current.serverUrl.trim().startsWith("https://", ignoreCase = true)) {
            _state.update { it.copy(confirmInsecure = true) }
            return
        }
        submit(current)
    }

    /** The user accepted the unencrypted connection. */
    fun confirmInsecureConnect() {
        val current = _state.value
        if (!current.confirmInsecure || !current.canConnect) return

        _state.update { it.copy(confirmInsecure = false) }
        submit(current)
    }

    fun cancelInsecureConnect() {
        _state.update { it.copy(confirmInsecure = false) }
    }

    private fun submit(current: LoginUiState) {
        scope.launch {
            _state.update { it.copy(connecting = true, error = null, notice = null) }

            when (val result = authRepository.saveSession(current.serverUrl, current.token)) {
                is AppResult.Success -> _state.update { it.copy(connecting = false) }
                is AppResult.Failure ->
                    _state.update { it.copy(connecting = false, error = result.error.message()) }
            }
        }
    }

    fun clear() {
        scope.cancel()
    }
}
