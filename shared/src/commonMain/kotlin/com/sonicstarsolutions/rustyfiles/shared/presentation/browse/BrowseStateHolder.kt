package com.sonicstarsolutions.rustyfiles.shared.presentation.browse

import com.sonicstarsolutions.rustyfiles.shared.core.AppResult
import com.sonicstarsolutions.rustyfiles.shared.core.DefaultDispatcherProvider
import com.sonicstarsolutions.rustyfiles.shared.core.DispatcherProvider
import com.sonicstarsolutions.rustyfiles.shared.core.message
import com.sonicstarsolutions.rustyfiles.shared.data.FileRepository
import com.sonicstarsolutions.rustyfiles.shared.domain.FileSort
import com.sonicstarsolutions.rustyfiles.shared.domain.SearchScope
import com.sonicstarsolutions.rustyfiles.shared.domain.sortEntries
import com.sonicstarsolutions.rustyfiles.shared.network.dto.FileEntryDto
import com.sonicstarsolutions.rustyfiles.shared.network.dto.SearchHitDto
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class Breadcrumb(val name: String, val path: String)

data class BrowseUiState(
    val path: String = "",
    val items: List<FileEntryDto> = emptyList(),
    val breadcrumbs: List<Breadcrumb> = listOf(Breadcrumb("Root", "")),
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    val nextCursor: String? = null,
    val error: String? = null,
    val searchQuery: String = "",
    val searching: Boolean = false,
    /** `null` when not in search mode; otherwise the current results. */
    val searchResults: List<SearchHitDto>? = null,
    val searchTotal: Int = 0,
    val sort: FileSort = FileSort(),
    val searchScope: SearchScope = SearchScope.NAMES,
    /** Paths (without a leading slash) the listing is limited to; `null` shows everything. */
    val onlyPaths: Set<String>? = null,
) {
    /** The entries of [items] the listing shows. */
    val visibleItems: List<FileEntryDto>
        get() = onlyPaths?.let { only -> items.filter { it.path.trimStart('/') in only } } ?: items

    val isSearching: Boolean get() = searchResults != null
}

/**
 * Directory browsing and search shared by both platforms. UIs observe [state] and call the
 * intent functions; no UI framework types leak into this class.
 */
@OptIn(FlowPreview::class)
class BrowseStateHolder(
    private val repository: FileRepository,
    dispatchers: DispatcherProvider = DefaultDispatcherProvider,
    /** Entries per page; `null` lists a whole folder at once. */
    private val pageSize: Int? = null,
) {
    private val scope = CoroutineScope(SupervisorJob() + dispatchers.main)
    private val search = MutableStateFlow(SearchRequest())
    private var listingJob: Job? = null
    private var pageJob: Job? = null

    private val _state = MutableStateFlow(BrowseUiState())
    val state: StateFlow<BrowseUiState> = _state.asStateFlow()

    init {
        refresh()
        scope.launch {
            search
                // Clearing is immediate, so a search in flight is cancelled at once.
                .debounce { if (it.query.isBlank()) 0L else SEARCH_DEBOUNCE_MS }
                .distinctUntilChanged()
                .collectLatest { (query, scope, _) ->
                    if (query.isBlank()) {
                        _state.update {
                            it.copy(searching = false, searchResults = null, searchTotal = 0)
                        }
                    } else {
                        runSearch(query, scope)
                    }
                }
        }
    }

    /** Navigates into a directory. */
    fun open(path: String) {
        _state.update {
            it.copy(path = path, items = emptyList(), nextCursor = null, error = null)
        }
        refresh()
    }

    /** Navigates to the parent directory. */
    fun up() {
        val current = _state.value.path
        if (current.isBlank()) return
        open(current.substringBeforeLast('/', ""))
    }

    /** Re-lists the current folder in [sort] order, from the first page. */
    fun setSort(sort: FileSort) {
        if (sort == _state.value.sort) return
        _state.update { it.copy(sort = sort, items = emptyList(), nextCursor = null) }
        refresh()
    }

    /** Limits the listing to [paths], or lifts the limit with `null`. */
    fun showOnly(paths: Set<String>?) {
        _state.update { it.copy(onlyPaths = paths) }
    }

    fun refresh() {
        listingJob?.cancel()
        // A page of the previous listing must not be appended to this one.
        pageJob?.cancel()
        _state.update { it.copy(loadingMore = false) }
        val path = _state.value.path
        val sort = _state.value.sort
        listingJob = scope.launch {
            _state.update { it.copy(loading = true, error = null) }
            when (val result = repository.list(path, sort = sort, limit = pageSize)) {
                is AppResult.Success -> _state.update {
                    it.copy(
                        loading = false,
                        items = result.value.items,
                        nextCursor = result.value.nextCursor,
                        breadcrumbs = breadcrumbsFor(path),
                    )
                }
                is AppResult.Failure -> _state.update {
                    val cached = sortEntries(repository.cachedListing(path), sort)
                    it.copy(
                        loading = false,
                        items = cached,
                        nextCursor = null,
                        breadcrumbs = breadcrumbsFor(path),
                        error = if (cached.isEmpty()) {
                            result.error.message()
                        } else {
                            "${result.error.message()} (showing cached files)"
                        },
                    )
                }
            }
        }
    }

    fun loadMore() {
        val current = _state.value
        val cursor = current.nextCursor ?: return
        if (current.loading || current.loadingMore) return

        _state.update { it.copy(loadingMore = true) }
        pageJob = scope.launch {
            when (val result = repository.list(current.path, cursor, current.sort, pageSize)) {
                is AppResult.Success -> _state.update {
                    it.copy(
                        loadingMore = false,
                        items = it.items + result.value.items,
                        nextCursor = result.value.nextCursor,
                    )
                }
                is AppResult.Failure -> _state.update {
                    it.copy(loadingMore = false, error = result.error.message())
                }
            }
        }
    }

    fun onSearchQueryChange(query: String) {
        _state.update { it.copy(searchQuery = query) }
        search.update { it.copy(query = query) }
    }

    /** Chooses what search matches, and re-runs the current query. */
    fun setSearchScope(scope: SearchScope) {
        _state.update { it.copy(searchScope = scope) }
        search.update { it.copy(scope = scope) }
    }

    /** Runs the current query again, e.g. after it failed. Does nothing without a query. */
    fun retrySearch() {
        // A new value, so that distinctUntilChanged lets the same query through.
        search.update { if (it.query.isBlank()) it else it.copy(attempt = it.attempt + 1) }
    }

    /**
     * Re-lists the folder and re-runs the active search. Call after changing files outside this
     * holder (move, copy, delete, restore).
     */
    fun onFilesChanged() {
        refresh()
        retrySearch()
    }

    /** Creates a directory relative to the current path, then reloads. */
    fun createDirectory(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        val target = if (_state.value.path.isBlank()) trimmed else "${_state.value.path}/$trimmed"
        mutate { repository.createDirectory(target) }
    }

    /** Renames [path] to a sibling name (or a full destination path). */
    fun rename(path: String, destination: String) {
        val trimmed = destination.trim()
        if (trimmed.isEmpty()) return
        mutate { repository.rename(path, trimmed) }
    }

    /** Moves [path] to the trash. */
    fun delete(path: String) {
        mutate { repository.delete(path) }
    }

    /** Extracts an archive on the server, then reloads the directory. */
    fun extractArchive(path: String) {
        mutate { repository.extractArchive(path) }
    }

    private fun mutate(block: suspend () -> AppResult<Unit>) {
        scope.launch {
            _state.update { it.copy(error = null) }
            when (val result = block()) {
                is AppResult.Failure ->
                    _state.update { it.copy(error = result.error.message()) }
                is AppResult.Success -> onFilesChanged()
            }
        }
    }

    fun clearSearch() {
        search.update { it.copy(query = "") }
        _state.update {
            it.copy(searchQuery = "", searching = false, searchResults = null, searchTotal = 0)
        }
    }

    private suspend fun runSearch(query: String, scope: SearchScope) {
        _state.update { it.copy(searching = true, error = null) }
        when (val result = repository.search(query, scope)) {
            is AppResult.Success -> _state.update {
                it.copy(
                    searching = false,
                    searchResults = result.value.results,
                    searchTotal = result.value.total,
                )
            }
            is AppResult.Failure -> _state.update {
                it.copy(searching = false, error = result.error.message())
            }
        }
    }

    /** Forgets everything listed or searched (sign-out, another user). */
    fun reset() {
        listingJob?.cancel()
        pageJob?.cancel()
        search.value = SearchRequest()
        _state.update { BrowseUiState(sort = it.sort) }
    }

    fun clear() {
        scope.cancel()
    }

    private fun breadcrumbsFor(path: String): List<Breadcrumb> {
        val crumbs = mutableListOf(Breadcrumb("Root", ""))
        if (path.isBlank()) return crumbs

        var accumulated = ""
        for (segment in path.split('/').filter { it.isNotBlank() }) {
            accumulated = if (accumulated.isEmpty()) segment else "$accumulated/$segment"
            crumbs += Breadcrumb(segment, accumulated)
        }
        return crumbs
    }

    private data class SearchRequest(
        val query: String = "",
        val scope: SearchScope = SearchScope.NAMES,
        val attempt: Int = 0,
    )

    private companion object {
        const val SEARCH_DEBOUNCE_MS = 300L
    }
}
