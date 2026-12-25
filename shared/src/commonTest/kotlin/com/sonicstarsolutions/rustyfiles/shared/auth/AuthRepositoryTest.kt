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
    private val successValidator = TokenValidator { _, _ -> AppResult.Success(null) }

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
                AppResult.Success(null)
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
                AppResult.Success(null)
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
        assertNull(repository.sessionEndedReason.value)
    }

    @Test
    fun invalidateWipesStorageAndPublishesReason() = runTest {
        val tokenStore = FakeTokenStore("rf_stored")
        val settingsStore = FakeSettingsStore("http://srv")
        val repository = StoredAuthRepository(tokenStore, settingsStore, successValidator)
        repository.restore()

        repository.invalidate(expiredToken = "rf_stored")

        assertNull(tokenStore.token)
        assertNull(settingsStore.serverUrl)
        assertNull(repository.session.value)
        assertEquals(SESSION_REVOKED_MESSAGE, repository.sessionEndedReason.value)
    }

    @Test
    fun invalidateIgnoresStaleRejectionForAnOlderToken() = runTest {
        val tokenStore = FakeTokenStore("rf_new")
        val settingsStore = FakeSettingsStore("http://srv")
        val repository = StoredAuthRepository(tokenStore, settingsStore, successValidator)
        repository.restore()

        repository.invalidate(expiredToken = "rf_old")

        assertEquals("rf_new", tokenStore.token)
        assertEquals("http://srv", settingsStore.serverUrl)
        assertTrue(repository.session.value != null)
        assertNull(repository.sessionEndedReason.value)
    }

    @Test
    fun invalidateIgnoredAfterManualClearDoesNotShowAnEndedNotice() = runTest {
        val tokenStore = FakeTokenStore("rf_old")
        val settingsStore = FakeSettingsStore("http://srv")
        val repository = StoredAuthRepository(tokenStore, settingsStore, successValidator)
        repository.restore()
        repository.clear()

        repository.invalidate(expiredToken = "rf_old")

        assertNull(repository.session.value)
        assertNull(repository.sessionEndedReason.value)
    }

    @Test
    fun saveSessionClearsAnEarlierEndedNotice() = runTest {
        val tokenStore = FakeTokenStore("rf_old")
        val settingsStore = FakeSettingsStore("http://srv")
        val repository = StoredAuthRepository(tokenStore, settingsStore, successValidator)
        repository.restore()
        repository.invalidate(expiredToken = "rf_old")
        assertTrue(repository.sessionEndedReason.value != null)

        val result = repository.saveSession("http://srv", "rf_new")

        assertIs<AppResult.Success<Session>>(result)
        assertNull(repository.sessionEndedReason.value)
    }

    @Test
    fun reconnectingToTheSameServerAfterExpiryKeepsLocalData() = runTest {
        var wipes = 0
        val repository = StoredAuthRepository(
            FakeTokenStore("rf_old"),
            FakeSettingsStore("http://srv"),
            successValidator,
            onDataOwnerChanged = { wipes++ },
        )
        repository.restore()
        repository.invalidate(expiredToken = "rf_old")

        repository.saveSession("http://srv/", "rf_new")

        assertEquals(0, wipes)
    }

    @Test
    fun connectingToAnotherServerAfterExpiryWipesLocalDataFirst() = runTest {
        val tokenStore = FakeTokenStore("rf_old")
        val tokensDuringWipe = mutableListOf<String?>()
        val repository = StoredAuthRepository(
            tokenStore,
            FakeSettingsStore("http://srv"),
            successValidator,
            onDataOwnerChanged = { tokensDuringWipe += tokenStore.token },
        )
        repository.restore()
        repository.invalidate(expiredToken = "rf_old")

        repository.saveSession("http://other", "rf_new")

        // Wiped once, before the new credentials were stored.
        assertEquals(listOf<String?>(null), tokensDuringWipe)
    }

    @Test
    fun failedValidationForAnotherServerKeepsLocalData() = runTest {
        var wipes = 0
        val repository = StoredAuthRepository(
            FakeTokenStore(),
            FakeSettingsStore(dataServerUrl = "http://srv"),
            TokenValidator { _, _ -> AppResult.Failure(AppError.Http(401, "Invalid token")) },
            onDataOwnerChanged = { wipes++ },
        )

        repository.saveSession("http://other", "rf_bad")

        assertEquals(0, wipes)
    }
}
