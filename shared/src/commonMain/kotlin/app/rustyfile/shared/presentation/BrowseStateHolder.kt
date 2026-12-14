package app.rustyfile.shared.presentation

import app.rustyfile.shared.core.DefaultDispatcherProvider
import app.rustyfile.shared.core.DispatcherProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Phase 0 smoke state holder.
 *
 * It proves the shared state path end to end: `StateFlow<String>` collected by the Android
 * ViewModel/Compose UI and bridged to SwiftUI as an `AsyncSequence` by SKIE. The real Browse state
 * holder (UiState + intents) replaces it in Phase 2.
 */
class BrowseStateHolder(
    dispatchers: DispatcherProvider = DefaultDispatcherProvider,
) {
    private val scope = CoroutineScope(SupervisorJob() + dispatchers.default)

    private val _state = MutableStateFlow(INITIAL_MESSAGE)
    val state: StateFlow<String> = _state.asStateFlow()

    fun update(message: String) {
        _state.value = message
    }

    /** Cancels any work owned by this holder. Called when the platform wrapper is cleared. */
    fun clear() {
        scope.cancel()
    }

    companion object {
        const val INITIAL_MESSAGE: String = "Shared Kotlin state is connected. File browsing arrives in Phase 2."
    }
}
