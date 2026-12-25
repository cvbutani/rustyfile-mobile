package com.sonicstarsolutions.rustyfiles.shared.presentation.annotations

import com.sonicstarsolutions.rustyfiles.shared.core.AppError
import com.sonicstarsolutions.rustyfiles.shared.core.AppResult
import com.sonicstarsolutions.rustyfiles.shared.core.DefaultDispatcherProvider
import com.sonicstarsolutions.rustyfiles.shared.core.DispatcherProvider
import com.sonicstarsolutions.rustyfiles.shared.core.message
import com.sonicstarsolutions.rustyfiles.shared.network.ApiClient
import com.sonicstarsolutions.rustyfiles.shared.network.addComment
import com.sonicstarsolutions.rustyfiles.shared.network.createTag
import com.sonicstarsolutions.rustyfiles.shared.network.deleteComment
import com.sonicstarsolutions.rustyfiles.shared.network.dto.CommentDto
import com.sonicstarsolutions.rustyfiles.shared.network.dto.TagDto
import com.sonicstarsolutions.rustyfiles.shared.network.dto.TaggedItemDto
import com.sonicstarsolutions.rustyfiles.shared.network.editComment
import com.sonicstarsolutions.rustyfiles.shared.network.listComments
import com.sonicstarsolutions.rustyfiles.shared.network.listTagged
import com.sonicstarsolutions.rustyfiles.shared.network.listTags
import com.sonicstarsolutions.rustyfiles.shared.network.setTag
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AnnotationsUiState(
    val tags: List<TagDto> = emptyList(),
    val tagged: List<TaggedItemDto> = emptyList(),
    /** The tag the listing is limited to, or `null`. */
    val filter: Long? = null,
    /** The item whose details are open, or `null`. */
    val path: String? = null,
    /** `null` until the open item's comments are loaded. */
    val comments: List<CommentDto>? = null,
    val busy: Boolean = false,
    val error: String? = null,
    /** The server has no tags or comments. */
    val unsupported: Boolean = false,
) {
    /** Ids of the tags on [path]. */
    fun tagIdsOf(path: String): Set<Long> =
        tagged.firstOrNull { it.path.trimStart('/') == path.trimStart('/') }?.tagIds?.toSet().orEmpty()

    /** Paths (without a leading slash) carrying [filter]; `null` when there is no filter. */
    val filteredPaths: Set<String>?
        get() = filter?.let { id ->
            tagged.filter { id in it.tagIds }.mapTo(mutableSetOf()) { it.path.trimStart('/') }
        }
}

/** Tags of the drive and the comments of one item, for both platforms. */
class AnnotationsStateHolder(
    private val api: () -> ApiClient,
    /** Server URL and token, or `null` while signed out. */
    private val connection: suspend () -> Pair<String, String>?,
    dispatchers: DispatcherProvider = DefaultDispatcherProvider,
) {
    private val scope = CoroutineScope(SupervisorJob() + dispatchers.main)
    private var tagsJob: Job? = null
    private var commentsJob: Job? = null

    private val _state = MutableStateFlow(AnnotationsUiState())
    val state: StateFlow<AnnotationsUiState> = _state.asStateFlow()

    /** Reloads the tags and which items carry them. */
    fun refresh() {
        tagsJob?.cancel()
        tagsJob = scope.launch { loadTags() }
    }

    /** Shows the details of [path]. */
    fun open(path: String) {
        _state.update { it.copy(path = path, comments = null, error = null) }
        refresh()
        reloadComments(path)
    }

    fun close() {
        commentsJob?.cancel()
        _state.update { it.copy(path = null, comments = null, error = null) }
    }

    fun setFilter(tagId: Long?) {
        _state.update { it.copy(filter = tagId) }
        refresh()
    }

    fun setTagged(tagId: Long, on: Boolean) = change { server, token, path ->
        api().setTag(server, token, tagId, path, on)
    }

    /** Creates a tag and puts it on the open item. */
    fun createTag(name: String, color: String) = change { server, token, path ->
        when (val result = api().createTag(server, token, name.trim(), color)) {
            is AppResult.Failure -> result
            is AppResult.Success -> api().setTag(server, token, result.value.id, path, true)
        }
    }

    fun addComment(body: String) = change { server, token, path ->
        api().addComment(server, token, path, body)
    }

    fun editComment(id: Long, body: String) = change { server, token, _ ->
        api().editComment(server, token, id, body)
    }

    fun deleteComment(id: Long) = change { server, token, _ ->
        api().deleteComment(server, token, id)
    }

    /** Forgets everything loaded (sign-out, another user). */
    fun reset() {
        scope.coroutineContext.cancelChildren()
        _state.value = AnnotationsUiState()
    }

    fun clear() {
        scope.cancel()
    }

    /** Runs a change on the open item, then reloads what it may have altered. */
    private fun change(request: suspend (server: String, token: String, path: String) -> AppResult<Unit>) {
        val path = _state.value.path ?: return
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, error = null) }
        scope.launch {
            val (server, token) = connection() ?: run {
                _state.update { it.copy(busy = false, error = "Not connected") }
                return@launch
            }
            val result = request(server, token, path)
            loadTags()
            if (_state.value.path == path) reloadComments(path)
            _state.update {
                it.copy(
                    busy = false,
                    error = (result as? AppResult.Failure)?.error?.message() ?: it.error,
                )
            }
        }
    }

    private suspend fun loadTags() {
        val (server, token) = connection() ?: return
        val tags = when (val result = api().listTags(server, token)) {
            is AppResult.Failure -> return fail(result.error)
            is AppResult.Success -> result.value.tags
        }
        val tagged = when (val result = api().listTagged(server, token)) {
            is AppResult.Failure -> return fail(result.error)
            is AppResult.Success -> result.value.items
        }
        _state.update {
            // A deleted tag must not keep the listing filtered.
            val filter = it.filter?.takeIf { id -> tags.any { tag -> tag.id == id } }
            it.copy(tags = tags, tagged = tagged, filter = filter, unsupported = false)
        }
    }

    private fun reloadComments(path: String) {
        commentsJob?.cancel()
        commentsJob = scope.launch {
            val (server, token) = connection() ?: return@launch
            when (val result = api().listComments(server, token, path)) {
                is AppResult.Failure -> fail(result.error)
                is AppResult.Success -> _state.update {
                    if (it.path == path) it.copy(comments = result.value.comments) else it
                }
            }
        }
    }

    private fun fail(error: AppError) {
        _state.update {
            // An old server answers 404 to the tag list itself.
            if (error is AppError.Http && error.status == 404 && it.tags.isEmpty()) {
                it.copy(unsupported = true, error = "This server is too old for tags and comments.")
            } else {
                it.copy(error = error.message())
            }
        }
    }
}
