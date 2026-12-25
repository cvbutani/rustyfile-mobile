package com.sonicstarsolutions.rustyfiles.shared.multiuser

import com.sonicstarsolutions.rustyfiles.shared.FakeSettingsStore
import com.sonicstarsolutions.rustyfiles.shared.FakeTokenStore
import com.sonicstarsolutions.rustyfiles.shared.auth.Account
import com.sonicstarsolutions.rustyfiles.shared.auth.SESSION_REVOKED_MESSAGE
import com.sonicstarsolutions.rustyfiles.shared.auth.StoredAuthRepository
import com.sonicstarsolutions.rustyfiles.shared.auth.TokenValidator
import com.sonicstarsolutions.rustyfiles.shared.core.AppError
import com.sonicstarsolutions.rustyfiles.shared.core.AppResult
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private val ALICE = Account(1, "alice", "admin", "2026-01-01 00:00:00")
private val BOB = Account(2, "bob", "user", "2026-02-01 00:00:00")

class AccountSwitchTest {
    private val tokens = FakeTokenStore()
    private val settings = FakeSettingsStore()
    private var account: AppResult<Account?> = AppResult.Success(ALICE)
    private var wipes = 0
    private val repository = StoredAuthRepository(
        tokens,
        settings,
        TokenValidator { _, _ -> account },
        onDataOwnerChanged = { wipes++ },
    )

    private suspend fun signInThenLoseToken() {
        repository.saveSession("http://srv", "rf_a")
        repository.invalidate(expiredToken = "rf_a")
        wipes = 0
    }

    @Test
    fun anotherUserOnTheSameServerWipesBeforeTheSessionStarts() = runTest {
        signInThenLoseToken()
        account = AppResult.Success(BOB)

        repository.saveSession("http://srv", "rf_b")

        assertEquals(1, wipes)
        assertEquals(BOB.owner, settings.dataOwner)
        assertEquals(BOB, repository.account.value)
    }

    @Test
    fun theSameUserWithANewTokenKeepsData() = runTest {
        signInThenLoseToken()
        account = AppResult.Success(ALICE.copy(username = "renamed"))

        repository.saveSession("http://srv", "rf_new")

        assertEquals(0, wipes)
    }

    @Test
    fun dataOfAnUnknownUserIsNotHandedToANamedOne() = runTest {
        account = AppResult.Success(null)
        signInThenLoseToken()
        account = AppResult.Success(BOB)

        repository.saveSession("http://srv", "rf_b")

        assertEquals(1, wipes)
    }

    @Test
    fun anOldServerKeepsDataAcrossReconnects() = runTest {
        account = AppResult.Success(null)
        signInThenLoseToken()

        repository.saveSession("http://srv", "rf_new")

        assertEquals(0, wipes)
        assertNull(repository.account.value)
    }

    @Test
    fun aRestoredSessionAdoptsUnownedData() = runTest {
        tokens.token = "rf_a"
        settings.serverUrl = "http://srv"
        repository.restore()

        repository.refreshAccount()

        assertEquals(0, wipes)
        assertEquals(ALICE.owner, settings.dataOwner)
        assertEquals(ALICE, repository.account.value)
    }

    @Test
    fun refreshFindingAnotherUserWipes() = runTest {
        repository.saveSession("http://srv", "rf_a")
        wipes = 0
        account = AppResult.Success(BOB)

        repository.refreshAccount()

        assertEquals(1, wipes)
        assertEquals(BOB.owner, settings.dataOwner)
    }

    @Test
    fun aDisabledAccountEndsTheSessionAsRevoked() = runTest {
        repository.saveSession("http://srv", "rf_a")
        account = AppResult.Failure(AppError.Http(401, "Account is disabled"))

        repository.refreshAccount()

        assertNull(repository.session.value)
        assertNull(repository.account.value)
        assertNull(tokens.token)
        assertEquals(SESSION_REVOKED_MESSAGE, repository.sessionEndedReason.value)
    }

    @Test
    fun aNetworkFailureOnRefreshChangesNothing() = runTest {
        repository.saveSession("http://srv", "rf_a")
        wipes = 0
        account = AppResult.Failure(AppError.Network("offline"))

        repository.refreshAccount()

        assertEquals("rf_a", tokens.token)
        assertEquals(0, wipes)
    }

    @Test
    fun disconnectForgetsTheOwner() = runTest {
        repository.saveSession("http://srv", "rf_a")

        repository.clear()

        assertNull(settings.dataOwner)
        assertNull(repository.account.value)
    }
}
