package com.sonicstarsolutions.rustyfiles.shared.auth

import com.sonicstarsolutions.rustyfiles.shared.FakeSettingsStore
import com.sonicstarsolutions.rustyfiles.shared.FakeTokenStore
import com.sonicstarsolutions.rustyfiles.shared.core.AppError
import com.sonicstarsolutions.rustyfiles.shared.core.AppResult
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AuthRepositoryTest {
    private val successValidator = TokenValidator { _, _ -> AppResult.Success(Unit) }

    @Test
    fun restoreLoadsPersistedSession() = runTest {
        val repository = StoredAuthRepository(
            FakeTokenStore("rf_stored"),
            FakeSettingsStore("http://srv:8080/"),
            successValidator,
        )

        repository.restore()

        assertEquals("http://srv:8080", repository.session.value?.serverUrl)
        assertEquals("rf_stored", repository.currentToken())
    }

    @Test
    fun restoreWithoutTokenStaysSignedOut() = runTest {
        val repository = StoredAuthRepository(
            FakeTokenStore(null),
            FakeSettingsStore("http://srv:8080"),
            successValidator,
        )

        repository.restore()

        assertNull(repository.session.value)
    }

    @Test
    fun saveSessionValidatesThenPersists() = runTest {
        var validated: Pair<String, String>? = null
        val tokenStore = FakeTokenStore()
        val settingsStore = FakeSettingsStore()
        val repository = StoredAuthRepository(
            tokenStore,
            settingsStore,
            TokenValidator { url, token ->
                validated = url to token
                AppResult.Success(Unit)
            },
        )

        val result = repository.saveSession(" http://srv:8080/ ", " rf_abc ")

        assertIs<AppResult.Success<Session>>(result)
        assertEquals("http://srv:8080" to "rf_abc", validated)
        assertEquals("rf_abc", tokenStore.token)
        assertEquals("http://srv:8080", settingsStore.serverUrl)
        assertEquals("http://srv:8080", repository.session.value?.serverUrl)
    }

    @Test
    fun failedValidationPersistsNothing() = runTest {
        val tokenStore = FakeTokenStore()
        val settingsStore = FakeSettingsStore()
        val repository = StoredAuthRepository(
            tokenStore,
            settingsStore,
            TokenValidator { _, _ -> AppResult.Failure(AppError.Http(401, "Invalid token")) },
        )

        val result = repository.saveSession("http://srv", "rf_bad")

        assertIs<AppResult.Failure>(result)
        assertNull(tokenStore.token)
        assertNull(settingsStore.serverUrl)
        assertNull(repository.session.value)
    }

    @Test
    fun blankInputIsRejectedWithoutCallingTheServer() = runTest {
        var called = false
        val repository = StoredAuthRepository(
            FakeTokenStore(),
            FakeSettingsStore(),
            TokenValidator { _, _ ->
                called = true
                AppResult.Success(Unit)
            },
        )

        assertIs<AppResult.Failure>(repository.saveSession(" ", "rf_x"))
        assertIs<AppResult.Failure>(repository.saveSession("http://srv", "  "))
        assertFalse(called)
    }

    @Test
    fun clearWipesStorageAndSession() = runTest {
        val tokenStore = FakeTokenStore("rf_stored")
        val settingsStore = FakeSettingsStore("http://srv")
        val repository = StoredAuthRepository(tokenStore, settingsStore, successValidator)
        repository.restore()
        assertTrue(repository.session.value != null)

        repository.clear()

        assertNull(tokenStore.token)
        assertNull(settingsStore.serverUrl)
        assertNull(repository.session.value)
    }
}
