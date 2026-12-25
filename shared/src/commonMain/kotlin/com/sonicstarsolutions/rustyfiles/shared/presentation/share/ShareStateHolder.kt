package com.sonicstarsolutions.rustyfiles.shared.presentation.share

import com.sonicstarsolutions.rustyfiles.shared.core.AppError
import com.sonicstarsolutions.rustyfiles.shared.core.AppResult
import com.sonicstarsolutions.rustyfiles.shared.core.DefaultDispatcherProvider
import com.sonicstarsolutions.rustyfiles.shared.core.DispatcherProvider
import com.sonicstarsolutions.rustyfiles.shared.core.message
import com.sonicstarsolutions.rustyfiles.shared.network.dto.CreateShareBody
import com.sonicstarsolutions.rustyfiles.shared.network.dto.ShareDto
import com.sonicstarsolutions.rustyfiles.shared.network.dto.ShareListDto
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

data class ShareUiState(
    val shares: List<ShareDto> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
    val unsupported: Boolean = false,
    val creating: Boolean = false,
    val createError: String? = null,
    /** The address of the link just made, until its dialog is closed. */
    val createdLink: String? = null,
)

/** State for creating, listing and revoking share links. */
class ShareStateHolder(
    private val list: suspend () -> AppResult<ShareListDto>,
    private val add: suspend (CreateShareBody) -> AppResult<String>,
    private val remove: suspend (id: Long) -> AppResult<Unit>,
    dispatchers: DispatcherProvider = DefaultDispatcherProvider,
) {
    private val scope = CoroutineScope(SupervisorJob() + dispatchers.main)
    private var listJob: Job? = null

    private val _state = MutableStateFlow(ShareUiState())
    val state: StateFlow<ShareUiState> = _state.asStateFlow()

    fun refresh() {
        listJob?.cancel()
        _state.update { it.copy(loading = true, error = null) }
        listJob = scope.launch {
            when (val result = list()) {
                is AppResult.Success -> _state.update {
                    it.copy(shares = result.value.shares, loading = false, unsupported = false)
                }
                is AppResult.Failure -> {
                    val error = result.error
                    val missing = error is AppError.Http && error.status == 404
                    _state.update {
                        it.copy(
                            loading = false,
                            unsupported = missing,
                            error = if (missing) null else error.message(),
                        )
                    }
                }
            }
        }
    }

    /**
     * Makes a link to [path]. An empty [password], zero [expiresInHours] and a blank
     * [downloadLimit] mean none.
     */
    fun create(path: String, password: String, expiresInHours: Int, downloadLimit: String) {
        if (_state.value.creating) return
        val limit = downloadLimit.trim()
        val maxDownloads = limit.toIntOrNull()?.takeIf { it in 1..MAX_DOWNLOAD_LIMIT }
        if (limit.isNotEmpty() && maxDownloads == null) {
            _state.update { it.copy(createError = "The download limit must be a whole number of at least 1") }
            return
        }
        _state.update { it.copy(creating = true, createError = null, createdLink = null) }
        scope.launch {
            val body = CreateShareBody(
                path = path,
                password = password.ifEmpty { null },
                expiresInHours = expiresInHours.takeIf { it > 0 },
                maxDownloads = maxDownloads,
            )
            when (val result = add(body)) {
                is AppResult.Success -> {
                    _state.update { it.copy(creating = false, createdLink = result.value) }
                    refresh()
                }
                is AppResult.Failure -> _state.update {
                    it.copy(creating = false, createError = result.error.message())
                }
            }
        }
    }

    fun revoke(id: Long) {
        scope.launch {
            val result = remove(id)
            val error = (result as? AppResult.Failure)?.error
            // Already gone is what was asked for.
            if (error == null || (error is AppError.Http && error.status == 404)) {
                refresh()
            } else {
                _state.update { it.copy(error = error.message()) }
            }
        }
    }

    /** Forgets the link just made and why the last one was not. */
    fun dismissCreate() {
        _state.update { it.copy(createdLink = null, createError = null) }
    }

    /** Forgets everything loaded (sign-out, another user). */
    fun reset() {
        scope.coroutineContext.cancelChildren()
        _state.value = ShareUiState()
    }

    fun clear() {
        scope.cancel()
    }

    private companion object {
        const val MAX_DOWNLOAD_LIMIT = 1_000_000
    }
}
