package com.sonicstarsolutions.rustyfiles.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.sonicstarsolutions.rustyfiles.shared.AppContainer
import com.sonicstarsolutions.rustyfiles.shared.auth.Account
import com.sonicstarsolutions.rustyfiles.shared.settings.CacheUsage
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SettingsUiState(
    val serverUrl: String = "",
    /** `null` when not known yet, or the server is too old to say. */
    val account: Account? = null,
    /** Null while the shared cache maintenance layer is measuring. */
    val cacheUsage: CacheUsage? = null,
    val clearingCache: Boolean = false,
)

data class SettingsMessage(
    val text: String,
    val cacheCleared: Boolean = false,
)

/**
 * Backs the Settings destination. Filesystem/database work lives in shared [CacheUsage]
 * maintenance; this view model only mirrors the session URL and publishes UI state/events.
 */
class SettingsViewModel(
    private val container: AppContainer,
) : ViewModel() {
    private val _state = MutableStateFlow(
        SettingsUiState(serverUrl = container.authRepository.session.value?.serverUrl.orEmpty()),
    )
    val state: StateFlow<SettingsUiState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<SettingsMessage>(extraBufferCapacity = 1)
    val events: SharedFlow<SettingsMessage> = _events.asSharedFlow()

    private var refreshJob: Job? = null

    init {
        viewModelScope.launch {
            container.authRepository.session.collect { session ->
                _state.update { it.copy(serverUrl = session?.serverUrl.orEmpty()) }
            }
        }
        viewModelScope.launch {
            container.authRepository.account.collect { account ->
                _state.update { it.copy(account = account) }
            }
        }
    }

    /** Re-reads who is signed in; a role can change while the app runs. */
    fun refreshAccount() {
        viewModelScope.launch { container.authRepository.refreshAccount() }
    }

    /** Re-measures removable cache usage; called when Settings opens or re-enters composition. */
    fun refreshStats() {
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            _state.update { it.copy(cacheUsage = null) }
            val usage = container.cacheUsage()
            _state.update { it.copy(cacheUsage = usage) }
        }
    }

    fun clearCache() {
        if (_state.value.clearingCache) return
        _state.update { it.copy(clearingCache = true) }
        viewModelScope.launch {
            val result = container.clearCache()
            _state.update { it.copy(clearingCache = false, cacheUsage = result.usage) }
            if (result.success) {
                _events.tryEmit(SettingsMessage(text = "Cache cleared", cacheCleared = true))
            } else {
                _events.tryEmit(SettingsMessage(text = result.errorMessage ?: "Couldn't clear cache"))
            }
        }
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer { SettingsViewModel(container) }
        }
    }
}
