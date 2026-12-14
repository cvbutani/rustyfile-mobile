package app.rustyfile.shared

import app.rustyfile.shared.auth.TokenStore
import app.rustyfile.shared.core.DispatcherProvider
import app.rustyfile.shared.settings.SettingsStore
import kotlinx.coroutines.CoroutineDispatcher

internal class FakeTokenStore(var token: String? = null) : TokenStore {
    override fun read(): String? = token

    override fun save(token: String) {
        this.token = token
    }

    override fun clear() {
        token = null
    }
}

internal class FakeSettingsStore(override var serverUrl: String? = null) : SettingsStore

internal class TestDispatchers(private val dispatcher: CoroutineDispatcher) : DispatcherProvider {
    override val main: CoroutineDispatcher = dispatcher
    override val io: CoroutineDispatcher = dispatcher
    override val default: CoroutineDispatcher = dispatcher
}
