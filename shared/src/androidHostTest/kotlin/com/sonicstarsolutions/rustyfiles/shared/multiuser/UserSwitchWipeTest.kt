package com.sonicstarsolutions.rustyfiles.shared.multiuser

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.sonicstarsolutions.rustyfiles.shared.AppContainer
import com.sonicstarsolutions.rustyfiles.shared.FakeSettingsStore
import com.sonicstarsolutions.rustyfiles.shared.FakeTokenStore
import com.sonicstarsolutions.rustyfiles.shared.TestDispatchers
import com.sonicstarsolutions.rustyfiles.shared.core.AppResult
import com.sonicstarsolutions.rustyfiles.shared.data.UploadTask
import com.sonicstarsolutions.rustyfiles.shared.db.DatabaseDriverFactory
import com.sonicstarsolutions.rustyfiles.shared.db.RustyFileDatabase
import com.sonicstarsolutions.rustyfiles.shared.network.dto.FileEntryDto
import java.net.ServerSocket
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

/** Just enough HTTP to answer `/api/auth/me` with whoever [userId] is. */
private class FakeServer : AutoCloseable {
    private val socket = ServerSocket(0)
    var userId = 1
    val url = "http://127.0.0.1:${socket.localPort}"

    init {
        thread(isDaemon = true) {
            while (!socket.isClosed) {
                runCatching {
                    socket.accept().use { client ->
                        val request = client.getInputStream().bufferedReader()
                        val line = request.readLine().orEmpty()
                        while (!request.readLine().isNullOrEmpty()) Unit
                        val body = if (line.contains("/api/auth/me")) {
                            """{"user":{"id":$userId,"username":"u$userId","role":"user","created_at":"c"}}"""
                        } else {
                            """{"path":"","items":[],"num_dirs":0,"num_files":0}"""
                        }
                        client.getOutputStream().write(
                            (
                                "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\n" +
                                    "Content-Length: ${body.length}\r\nConnection: close\r\n\r\n$body"
                                ).toByteArray(),
                        )
                    }
                }
            }
        }
    }

    override fun close() = socket.close()
}

class UserSwitchWipeTest {
    private val driverFactory = object : DatabaseDriverFactory {
        override fun createDriver(): SqlDriver =
            JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY).also { RustyFileDatabase.Schema.create(it) }
    }

    @Test
    fun anotherUserOnTheSameServerGetsNoneOfTheFirstUsersData() = runBlocking {
        FakeServer().use { server ->
            val container = AppContainer(
                tokenStore = FakeTokenStore(),
                settingsStore = FakeSettingsStore(),
                databaseDriverFactory = driverFactory,
                dispatchers = TestDispatchers(Dispatchers.Unconfined),
            )
            var platformWipes = 0
            container.beforeWipe = { platformWipes++ }
            suspend fun signIn(token: String) =
                assertIs<AppResult.Success<*>>(container.authRepository.saveSession(server.url, token))

            signIn("rf_alice")
            container.fileCache.upsert(
                FileEntryDto("secret.txt", "secret.txt", false, 1, "2026-01-01T00:00:00Z", null, "txt"),
            )
            container.fileCache.setCursor(42)
            container.uploadQueue.upsert(
                UploadTask(id = "1", localPath = "/nowhere", destination = "", filename = "a", totalBytes = 1),
            )
            container.downloadManager.enqueue("secret.txt", "/nowhere/secret.txt", "secret.txt", "Downloads")

            // The same user with a new token keeps everything.
            container.authRepository.invalidate(expiredToken = "rf_alice")
            signIn("rf_alice_2")
            assertEquals(1, container.fileCache.count())
            assertEquals(1, container.uploadQueue.all().size)

            container.authRepository.invalidate(expiredToken = "rf_alice_2")
            platformWipes = 0
            server.userId = 2
            signIn("rf_bob")

            assertEquals(1, platformWipes)
            assertEquals(0, container.fileCache.count())
            assertEquals(0L, container.fileCache.cursor())
            assertEquals(0, container.uploadQueue.all().size)
            assertEquals(0, container.downloadQueue.all().size)
            assertEquals(emptyList(), container.browseStateHolder.state.value.items)
            container.close()
        }
    }
}
