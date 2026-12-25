package com.sonicstarsolutions.rustyfiles.app.ui.browse

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.sonicstarsolutions.rustyfiles.app.bulk.FileBulkController
import com.sonicstarsolutions.rustyfiles.app.bulk.FileBulkKind
import com.sonicstarsolutions.rustyfiles.shared.auth.AuthRepository
import com.sonicstarsolutions.rustyfiles.shared.data.BulkOperations
import com.sonicstarsolutions.rustyfiles.shared.data.DownloadTask
import com.sonicstarsolutions.rustyfiles.shared.data.FileMover
import com.sonicstarsolutions.rustyfiles.shared.data.FileRepository
import com.sonicstarsolutions.rustyfiles.shared.data.ThumbnailLoader
import com.sonicstarsolutions.rustyfiles.shared.domain.FileSort
import com.sonicstarsolutions.rustyfiles.shared.domain.SearchScope
import com.sonicstarsolutions.rustyfiles.shared.data.UploadTask
import com.sonicstarsolutions.rustyfiles.shared.domain.FileKinds
import com.sonicstarsolutions.rustyfiles.shared.network.dto.FileEntryDto
import com.sonicstarsolutions.rustyfiles.shared.presentation.annotations.AnnotationsStateHolder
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
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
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
    bulkOperations: BulkOperations,
    internal val annotations: AnnotationsStateHolder,
) : ViewModel() {
    val thumbnails: ThumbnailSource = { entry -> thumbnailLoader.load(entry) }

    val thumbnailMemory = ThumbnailMemory()

    /** Paths picked in the current folder; not empty means selection mode. */
    private val _selection = MutableStateFlow<Set<String>>(emptySet())
    val selection: StateFlow<Set<String>> = _selection.asStateFlow()

    val bulk = FileBulkController(
        scope = viewModelScope,
        copy = bulkOperations::copyItems,
        move = bulkOperations::moveItems,
        trash = { bulkOperations.deleteItems(it, permanent = false) },
        onChanged = {
            stateHolder.onFilesChanged()
            libraryStateHolder.refresh()
        },
        onNotice = { _notice.value = it },
    )

    private val _gridView = MutableStateFlow(preferences.gridView)
    val gridView: StateFlow<Boolean> = _gridView.asStateFlow()

    val mover = MoveController(
        scope = viewModelScope,
        loadFolders = fileMover::folders,
        move = fileMover::move,
        onMoved = { entry, destination ->
            stateHolder.onFilesChanged()
            libraryStateHolder.refresh()
            _notice.value = "Moved ${entry.name} to /$destination"
        },
        onAbandoned = { _notice.value = it },
        onBulkPicked = { entries, folder, copy ->
            val kind = if (copy) FileBulkKind.COPY else FileBulkKind.MOVE
            if (bulk.run(kind, entries, folder)) clearSelection()
        },
    )

    fun toggleSelection(entry: FileEntryDto) {
        _selection.value = _selection.value.let { if (entry.path in it) it - entry.path else it + entry.path }
    }

    fun selectAll() {
        _selection.value = stateHolder.state.value.visibleItems.mapTo(mutableSetOf()) { it.path }
    }

    fun clearSelection() {
        _selection.value = emptySet()
    }

    private fun selected(): List<FileEntryDto> =
        stateHolder.state.value.visibleItems.filter { it.path in _selection.value }

    fun moveSelection() = mover.startBulk(selected(), copy = false)

    fun copySelection() = mover.startBulk(selected(), copy = true)

    fun duplicateSelection() = duplicate(selected())

    fun trashSelection() {
        if (bulk.run(FileBulkKind.TRASH, selected())) clearSelection()
    }

    fun copyEntry(entry: FileEntryDto) = mover.startBulk(listOf(entry), copy = true)

    fun duplicate(entries: List<FileEntryDto>) {
        val folder = entries.firstOrNull()?.path?.substringBeforeLast('/', "") ?: return
        if (bulk.run(FileBulkKind.DUPLICATE, entries, folder)) clearSelection()
    }

    init {
        stateHolder.setSort(preferences.sort)
        viewModelScope.launch {
            annotations.state.map { it.filteredPaths }.distinctUntilChanged().collect {
                stateHolder.showOnly(it)
            }
        }
        viewModelScope.launch {
            // Nothing may stay selected out of sight.
            annotations.state.map { it.filter }.distinctUntilChanged().drop(1).collect { clearSelection() }
        }
        viewModelScope.launch {
            // A selection belongs to the listing it was made in.
            stateHolder.state
                .map { it.path to it.searchQuery.isBlank() }
                .distinctUntilChanged()
                .drop(1)
                .collect { clearSelection() }
        }
        viewModelScope.launch {
            authRepository.session.collect { session ->
                if (session == null) {
                    _viewer.value = null
                    mover.dismiss()
                    bulk.reset()
                    clearSelection()
                    thumbnailMemory.clear()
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

    /** Re-runs the current search after a network failure. */
    fun retrySearch() = stateHolder.retrySearch()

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
            bulkOperations: BulkOperations,
            annotations: AnnotationsStateHolder,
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
                    bulkOperations,
                    annotations,
                )
            }
        }
    }
}
