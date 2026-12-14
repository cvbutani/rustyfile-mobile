package app.rustyfile.android.ui.login

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.rustyfile.shared.presentation.login.LoginStateHolder
import app.rustyfile.shared.presentation.login.LoginUiState
import kotlinx.coroutines.flow.StateFlow

/** Gives the shared [LoginStateHolder] a ViewModel lifecycle on Android. */
class LoginViewModel(
    private val stateHolder: LoginStateHolder,
) : ViewModel() {
    val state: StateFlow<LoginUiState> = stateHolder.state

    fun onServerUrlChange(value: String) = stateHolder.onServerUrlChange(value)

    fun onTokenChange(value: String) = stateHolder.onTokenChange(value)

    fun connect() = stateHolder.connect()

    companion object {
        fun factory(stateHolder: LoginStateHolder): ViewModelProvider.Factory = viewModelFactory {
            initializer { LoginViewModel(stateHolder) }
        }
    }
}
