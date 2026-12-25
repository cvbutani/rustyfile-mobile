package com.sonicstarsolutions.rustyfiles.shared

import com.sonicstarsolutions.rustyfiles.shared.auth.Account
import com.sonicstarsolutions.rustyfiles.shared.auth.AuthRepository
import com.sonicstarsolutions.rustyfiles.shared.auth.Session
import com.sonicstarsolutions.rustyfiles.shared.auth.TokenStore
import com.sonicstarsolutions.rustyfiles.shared.core.AppResult
import com.sonicstarsolutions.rustyfiles.shared.core.DispatcherProvider
import com.sonicstarsolutions.rustyfiles.shared.data.FileCache
import com.sonicstarsolutions.rustyfiles.shared.data.SyncStateStore
import com.sonicstarsolutions.rustyfiles.shared.network.dto.FileEntryDto
import com.sonicstarsolutions.rustyfiles.shared.settings.SettingsStore
import com.sonicstarsolutions.rustyfiles.shared.settings.ThemeMode
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

internal class FakeTokenStore(var token: String? = null) : TokenStore {
    override fun read(): String? = token

    override fun save(token: String) {
        this.token = token
    }

    override fun clear() {
        token = null
    }
}

internal class FakeSettingsStore(
    override var serverUrl: String? = null,
    override var themeMode: ThemeMode = ThemeMode.SYSTEM,
    override var dataServerUrl: String? = null,
    override var dataOwner: String? = null,
) : SettingsStore

internal class TestDispatchers(private val dispatcher: CoroutineDispatcher) : DispatcherProvider {
    override val main: CoroutineDispatcher = dispatcher
    override val io: CoroutineDispatcher = dispatcher
    override val default: CoroutineDispatcher = dispatcher
}

internal class FakeAuthRepository(
    serverUrl: String? = "http://srv",
    private var token: String? = "rf_test",
) : AuthRepository {
    private val _session = MutableStateFlow(serverUrl?.let(::Session))
    override val session: StateFlow<Session?> = _session

    private val _sessionEndedReason = MutableStateFlow<String?>(null)
    override val sessionEndedReason: StateFlow<String?> = _sessionEndedReason

    var invalidateCount = 0
        private set
    var lastInvalidatedToken: String? = null
        private set

    override val account: StateFlow<Account?> = MutableStateFlow(null)

    override suspend fun refreshAccount() = Unit

    override suspend fun restore() = Unit

    override suspend fun currentToken(): String? = token

    override suspend fun saveSession(serverUrl: String, token: String): AppResult<Session> {
        this.token = token
        _sessionEndedReason.value = null
        val session = Session(serverUrl)
        _session.value = session
        return AppResult.Success(session)
    }

    override suspend fun clear() {
        token = null
        _sessionEndedReason.value = null
        _session.value = null
    }

    override suspend fun invalidate(expiredToken: String?, reason: String) {
        invalidateCount += 1
        lastInvalidatedToken = expiredToken
        token = null
        _sessionEndedReason.value = reason
        _session.value = null
    }
}

internal fun parentPath(path: String): String = path.substringBeforeLast('/', "")

internal class FakeCache : FileCache, SyncStateStore {
    val nodes = linkedMapOf<String, FileEntryDto>()
    var cursorValue = 0L

    override suspend fun upsert(entry: FileEntryDto) {
        nodes[entry.path] = entry
    }

    override suspend fun upsert(entries: List<FileEntryDto>) {
        entries.forEach { nodes[it.path] = it }
    }

    override suspend fun remove(path: String) {
        nodes.keys.removeAll { it == path || it.startsWith("$path/") }
    }

    override suspend fun removeChildren(parent: String) {
        nodes.keys.removeAll { parentPath(it) == parent }
    }

    override suspend fun rename(oldPath: String, newPath: String) {
        val affected = nodes.filterKeys { it == oldPath || it.startsWith("$oldPath/") }
        affected.forEach { (path, entry) ->
            nodes.remove(path)
            val moved = newPath + path.removePrefix(oldPath)
            val name = if (path == oldPath) newPath.substringAfterLast('/') else entry.name
            nodes[moved] = entry.copy(path = moved, name = name)
        }
    }

    override suspend fun children(parent: String): List<FileEntryDto> =
        nodes.values.filter { parentPath(it.path) == parent }

    override suspend fun get(path: String): FileEntryDto? = nodes[path]

    override suspend fun clear() {
        nodes.clear()
    }

    override suspend fun count(): Long = nodes.size.toLong()

    override suspend fun cursor(): Long = cursorValue

    override suspend fun setCursor(cursor: Long) {
        cursorValue = cursor
    }

    val walkedFolders = mutableMapOf<String, String>()

    override suspend fun walked(path: String): String? = walkedFolders[path]

    override suspend fun setWalked(path: String, modified: String) {
        walkedFolders[path] = modified
    }

    override suspend fun clearState() {
        walkedFolders.clear()
        cursorValue = 0
    }
}

