package app.rustyfile.android.ui.browse

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.rustyfile.shared.presentation.BrowseStateHolder
import kotlinx.coroutines.flow.StateFlow

/** Gives the shared [BrowseStateHolder] a ViewModel lifecycle on Android. */
class BrowseViewModel(
    private val stateHolder: BrowseStateHolder,
) : ViewModel() {
    val state: StateFlow<String> = stateHolder.state

    override fun onCleared() {
        stateHolder.clear()
    }

    companion object {
        fun factory(stateHolder: BrowseStateHolder): ViewModelProvider.Factory = viewModelFactory {
            initializer { BrowseViewModel(stateHolder) }
        }
    }
}
