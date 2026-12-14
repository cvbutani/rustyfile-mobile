package app.rustyfile.android.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.rustyfile.shared.presentation.library.LibraryStateHolder
import app.rustyfile.shared.presentation.library.LibraryUiState
import kotlinx.coroutines.flow.StateFlow

class LibraryViewModel(
    private val stateHolder: LibraryStateHolder,
) : ViewModel() {
    val state: StateFlow<LibraryUiState> = stateHolder.state

    fun refresh() = stateHolder.refresh()

    fun loadVersions(path: String) = stateHolder.loadVersions(path)

    fun toggleFavorite(path: String) = stateHolder.toggleFavorite(path)

    fun restoreTrash(id: Long, rename: Boolean = false) = stateHolder.restoreTrash(id, rename)

    fun purgeTrash(id: Long) = stateHolder.purgeTrash(id)

    fun restoreVersion(id: Long) = stateHolder.restoreVersion(id)

    companion object {
        fun factory(stateHolder: LibraryStateHolder): ViewModelProvider.Factory = viewModelFactory {
            initializer { LibraryViewModel(stateHolder) }
        }
    }
}
