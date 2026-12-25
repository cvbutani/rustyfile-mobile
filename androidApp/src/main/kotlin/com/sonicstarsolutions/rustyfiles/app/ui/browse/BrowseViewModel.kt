package com.sonicstarsolutions.rustyfiles.app.ui.browse

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.sonicstarsolutions.rustyfiles.shared.auth.AuthRepository
import com.sonicstarsolutions.rustyfiles.shared.data.DownloadTask
import com.sonicstarsolutions.rustyfiles.shared.data.FileMover
import com.sonicstarsolutions.rustyfiles.shared.data.FileRepository
import com.sonicstarsolutions.rustyfiles.shared.data.ThumbnailLoader
import com.sonicstarsolutions.rustyfiles.shared.domain.FileSort
import com.sonicstarsolutions.rustyfiles.shared.domain.SearchScope
import com.sonicstarsolutions.rustyfiles.shared.data.UploadTask
import com.sonicstarsolutions.rustyfiles.shared.domain.FileKinds
import com.sonicstarsolutions.rustyfiles.shared.network.dto.FileEntryDto
import com.sonicstarsolutions.rustyfiles.shared.presentation.browse.BrowseStateHolder
import com.sonicstarsolutions.rustyfiles.shared.presentation.browse.BrowseUiState
import com.sonicstarsolutions.rustyfiles.shared.presentation.library.LibraryStateHolder
import com.sonicstarsolutions.rustyfiles.shared.transfers.DownloadManager
import com.sonicstarsolutions.rustyfiles.shared.transfers.UploadManager
import com.sonicstarsolutions.rustyfiles.app.upload.UploadIntake
import com.sonicstarsolutions.rustyfiles.app.util.resolveMimeType
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Wraps the shared browse state holder and adds Android-only file viewing. */
class BrowseViewModel(
    internal val stateHolder: BrowseStateHolder,
    internal val repository: FileRepository,
    internal val uploadManager: UploadManager,
    internal val downloadManager: DownloadManager,
    private val libraryStateHolder: LibraryStateHolder,
    private val authRepository: AuthRepository,
    internal val downloadDir: String,
    internal val openCacheDir: String,
    private val launchExternalApp: (File, String) -> String?,
    internal val uploadIntake: UploadIntake,
    private val preferences: BrowsePreferences,
    private val fileMover: FileMover,
    thumbnailLoader: ThumbnailLoader,
) : ViewModel() {
    val thumbnails: ThumbnailSource = { entry -> thumbnailLoader.load(entry) }

    private val _gridView = MutableStateFlow(preferences.gridView)
    val gridView: StateFlow<Boolean> = _gridView.asStateFlow()

    val mover = MoveController(
        scope = viewModelScope,
        loadFolders = fileMover::folders,
        move = fileMover::move,
        onMoved = { entry, destination ->
            stateHolder.refresh()
            libraryStateHolder.refresh()
            _notice.value = "Moved ${entry.name} to /$destination"
        },
        onAbandoned = { _notice.value = it },
    )

    init {
        stateHolder.setSort(preferences.sort)
        viewModelScope.launch {
            authRepository.session.collect { session ->
                if (session == null) {
                    _viewer.value = null
                    mover.dismiss()
                    _notice.value = null
                }
            }
        }
    }

    val state: StateFlow<BrowseUiState> = stateHolder.state

    /** Upload queue exposed to the transfers ticker. */
    val uploads: StateFlow<List<UploadTask>> = uploadManager.uploads

    /** Download queue exposed to the badge and Transfers screen. */
    val downloads: StateFlow<List<DownloadTask>> = downloadManager.downloads

    /** Favourite paths, shared with Library so the action sheet and image viewer stay in sync. */
    val favorites: StateFlow<List<String>> = libraryStateHolder.state
        .map { it.favorites }
        .stateIn(viewModelScope, SharingStarted.Eagerly, libraryStateHolder.state.value.favorites)

    internal val _viewer = MutableStateFlow<ViewerScreen?>(null)
    val viewer: StateFlow<ViewerScreen?> = _viewer.asStateFlow()

    internal val _notice = MutableStateFlow<String?>(null)
    val notice: StateFlow<String?> = _notice.asStateFlow()

    fun open(path: String) = stateHolder.open(path)

    fun up() = stateHolder.up()

    fun refresh() = stateHolder.refresh()

    fun loadMore() = stateHolder.loadMore()

    fun setSort(sort: FileSort) {
        preferences.sort = sort
        stateHolder.setSort(sort)
    }

    fun toggleGridView() {
        preferences.gridView = !_gridView.value
        _gridView.value = preferences.gridView
    }

    fun setContentSearch(enabled: Boolean) =
        stateHolder.setSearchScope(if (enabled) SearchScope.BOTH else SearchScope.NAMES)

    fun canMoveInto(entry: FileEntryDto, folder: String): Boolean = fileMover.canMoveInto(entry, folder)

    fun onSearchQueryChange(query: String) = stateHolder.onSearchQueryChange(query)

    fun clearSearch() = stateHolder.clearSearch()

    /** Re-runs the current search after a network failure (the shared holder debounces changes). */
    fun retrySearch() {
        val query = stateHolder.state.value.searchQuery
        if (query.isBlank()) return
        stateHolder.clearSearch()
        stateHolder.onSearchQueryChange(query)
    }

    fun createDirectory(name: String) = stateHolder.createDirectory(name)

    fun rename(path: String, destination: String) = stateHolder.rename(path, destination)

    fun delete(path: String) = stateHolder.delete(path)

    fun toggleFavorite(path: String) = libraryStateHolder.toggleFavorite(path)

    fun onEntryClick(entry: FileEntryDto) {
        when {
            entry.isDir -> stateHolder.open(entry.path)
            FileKinds.isText(entry) -> openEditor(entry.path)
            FileKinds.isImage(entry) -> openImage(entry)
            FileKinds.isVideo(entry) || FileKinds.isAudio(entry) -> openMedia(entry)
            FileKinds.isDocument(entry) -> openExternally(entry)
            else -> downloadPath(entry.path)
        }
    }

    fun closeViewer() {
        _viewer.value = null
    }

    /** Called for each completed download event from the shared download queue. */
    fun onDownloadCompleted(task: DownloadTask) {
        if (task.ephemeral) {
            val error = launchExternalApp(
                File(task.targetPath),
                resolveMimeType(task.filename, null),
            )
            _notice.value = error ?: "Opening ${task.filename}…"
            // Keep the completed row visible in Transfers (Finished → Opened externally).
        } else {
            _notice.value = "Downloaded ${task.filename} to ${task.destinationLabel}"
        }
    }

    fun extractArchive(entry: FileEntryDto) {
        stateHolder.extractArchive(entry.path)
    }

    fun clearNotice() {
        _notice.value = null
    }

    companion object {
        fun factory(
            stateHolder: BrowseStateHolder,
            repository: FileRepository,
            uploadManager: UploadManager,
            downloadManager: DownloadManager,
            libraryStateHolder: LibraryStateHolder,
            authRepository: AuthRepository,
            downloadDir: String,
            openCacheDir: String,
            launchExternalApp: (File, String) -> String?,
            uploadIntake: UploadIntake,
            preferences: BrowsePreferences,
            fileMover: FileMover,
            thumbnailLoader: ThumbnailLoader,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                BrowseViewModel(
                    stateHolder,
                    repository,
                    uploadManager,
                    downloadManager,
                    libraryStateHolder,
                    authRepository,
                    downloadDir,
                    openCacheDir,
                    launchExternalApp,
                    uploadIntake,
                    preferences,
                    fileMover,
                    thumbnailLoader,
                )
            }
        }
    }
}
