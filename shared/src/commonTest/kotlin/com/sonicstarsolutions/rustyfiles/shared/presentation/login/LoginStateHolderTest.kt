package com.sonicstarsolutions.rustyfiles.shared.presentation.login

import com.sonicstarsolutions.rustyfiles.shared.FakeSettingsStore
import com.sonicstarsolutions.rustyfiles.shared.FakeTokenStore
import com.sonicstarsolutions.rustyfiles.shared.TestDispatchers
import com.sonicstarsolutions.rustyfiles.shared.auth.SESSION_REVOKED_MESSAGE
import com.sonicstarsolutions.rustyfiles.shared.auth.StoredAuthRepository
import com.sonicstarsolutions.rustyfiles.shared.auth.TokenValidator
import com.sonicstarsolutions.rustyfiles.shared.core.AppError
import com.sonicstarsolutions.rustyfiles.shared.core.AppResult
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class LoginStateHolderTest {
    @Test
    fun successfulConnectActivatesTheSession() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val dispatchers = TestDispatchers(dispatcher)
        val repository = StoredAuthRepository(
            FakeTokenStore(),
            FakeSettingsStore(),
            TokenValidator { _, _ -> AppResult.Success(Unit) },
            dispatchers,
        )
        val holder = LoginStateHolder(repository, "http://srv", dispatchers)

        holder.onTokenChange("rf_abc")
        holder.connect()
        holder.confirmInsecureConnect()
        advanceUntilIdle()

        assertFalse(holder.state.value.connecting)
        assertNull(holder.state.value.error)
        assertNotNull(repository.session.value)
        holder.clear()
    }

    @Test
    fun failedConnectExposesTheServerError() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val dispatchers = TestDispatchers(dispatcher)
        val repository = StoredAuthRepository(
            FakeTokenStore(),
            FakeSettingsStore(),
            TokenValidator { _, _ -> AppResult.Failure(AppError.Http(401, "Invalid token")) },
            dispatchers,
        )
        val holder = LoginStateHolder(repository, "http://srv", dispatchers)

        holder.onTokenChange("rf_bad")
        holder.connect()
        holder.confirmInsecureConnect()
        advanceUntilIdle()

        assertFalse(holder.state.value.connecting)
        assertEquals("Invalid token", holder.state.value.error)
        assertNull(repository.session.value)
        holder.clear()
    }

    @Test
    fun resetClearsTokenAndErrorButKeepsServerUrl() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val dispatchers = TestDispatchers(dispatcher)
        val repository = StoredAuthRepository(
            FakeTokenStore(),
            FakeSettingsStore(),
            TokenValidator { _, _ -> AppResult.Failure(AppError.Http(401, "Invalid token")) },
            dispatchers,
        )
        val holder = LoginStateHolder(repository, "http://srv", dispatchers)

        holder.onServerUrlChange("http://srv:8081")
        holder.onTokenChange("rf_secret")
        holder.connect()
        holder.confirmInsecureConnect()
        advanceUntilIdle()
        assertNotNull(holder.state.value.error)

        holder.reset()

        assertEquals("http://srv:8081", holder.state.value.serverUrl)
        assertEquals("", holder.state.value.token)
        assertNull(holder.state.value.error)
        assertFalse(holder.state.value.connecting)
        holder.clear()
    }

    @Test
    fun connectDoesNothingWithoutToken() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val dispatchers = TestDispatchers(dispatcher)
        var called = false
        val repository = StoredAuthRepository(
            FakeTokenStore(),
            FakeSettingsStore(),
            TokenValidator { _, _ ->
                called = true
                AppResult.Success(Unit)
            },
            dispatchers,
        )
        val holder = LoginStateHolder(repository, "http://srv", dispatchers)

        holder.connect()
        holder.confirmInsecureConnect()
        advanceUntilIdle()

        assertFalse(called)
        assertFalse(holder.state.value.connecting)
        holder.clear()
    }

    @Test
    fun invalidatedSessionSurfacesNoticeOnTheConnectForm() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val dispatchers = TestDispatchers(dispatcher)
        val repository = StoredAuthRepository(
            FakeTokenStore("rf_old"),
            FakeSettingsStore("http://srv"),
            TokenValidator { _, _ -> AppResult.Success(Unit) },
            dispatchers,
        )
        repository.restore()
        val holder = LoginStateHolder(repository, "http://srv", dispatchers)
        holder.onTokenChange("rf_old")
        advanceUntilIdle()

        repository.invalidate(expiredToken = "rf_old")
        advanceUntilIdle()

        assertEquals(SESSION_REVOKED_MESSAGE, holder.state.value.notice)
        assertEquals("", holder.state.value.token)
        assertNull(holder.state.value.error)
        assertNull(repository.session.value)
        holder.clear()
    }

    @Test
    fun connectingClearsTheSessionEndedNotice() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val dispatchers = TestDispatchers(dispatcher)
        val repository = StoredAuthRepository(
            FakeTokenStore("rf_old"),
            FakeSettingsStore("http://srv"),
            TokenValidator { _, _ -> AppResult.Success(Unit) },
            dispatchers,
        )
        repository.restore()
        val holder = LoginStateHolder(repository, "http://srv", dispatchers)
        repository.invalidate(expiredToken = "rf_old")
        advanceUntilIdle()
        assertNotNull(holder.state.value.notice)

        holder.onTokenChange("rf_new")
        holder.connect()
        holder.confirmInsecureConnect()
        advanceUntilIdle()
        assertNull(holder.state.value.notice)
        assertNotNull(repository.session.value)
        holder.clear()
    }

    @Test
    fun httpWaitsForConfirmation() = runTest {
        val dispatchers = TestDispatchers(StandardTestDispatcher(testScheduler))
        var calls = 0
        val repository = StoredAuthRepository(
            FakeTokenStore(),
            FakeSettingsStore(),
            TokenValidator { _, _ ->
                calls++
                AppResult.Success(Unit)
            },
            dispatchers,
        )
        val holder = LoginStateHolder(repository, "http://srv", dispatchers)
        holder.onTokenChange("rf_abc")

        holder.connect()
        advanceUntilIdle()
        assertTrue(holder.state.value.confirmInsecure)
        assertEquals(0, calls)

        holder.cancelInsecureConnect()
        holder.confirmInsecureConnect()
        advanceUntilIdle()
        assertEquals(0, calls)
        holder.clear()
    }

    @Test
    fun httpsConnectsWithoutConfirmation() = runTest {
        val dispatchers = TestDispatchers(StandardTestDispatcher(testScheduler))
        val repository = StoredAuthRepository(
            FakeTokenStore(),
            FakeSettingsStore(),
            TokenValidator { _, _ -> AppResult.Success(Unit) },
            dispatchers,
        )
        val holder = LoginStateHolder(repository, "HTTPS://srv", dispatchers)
        holder.onTokenChange("rf_abc")

        holder.connect()
        advanceUntilIdle()

        assertFalse(holder.state.value.confirmInsecure)
        assertNotNull(repository.session.value)
        holder.clear()
    }
}
