package app.rustyfile.shared.network

import app.rustyfile.shared.auth.AuthRepository
import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.auth.Auth
import io.ktor.client.plugins.auth.providers.BearerTokens
import io.ktor.client.plugins.auth.providers.bearer
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.logging.LogLevel
import io.ktor.client.plugins.logging.Logging
import io.ktor.http.HttpHeaders
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

/**
 * Builds the shared Ktor [HttpClient].
 *
 * The engine is resolved from the platform artifact (OkHttp on Android, Darwin on iOS) unless one
 * is passed explicitly (tests use `MockEngine`). Auth tokens are loaded lazily from [AuthRepository]
 * and sent as `Authorization: Bearer <token>`.
 */
class HttpClientFactory(
    private val authRepository: AuthRepository,
) {
    fun create(engine: HttpClientEngine? = null): HttpClient {
        val configure: HttpClientConfig<*>.() -> Unit = {
            expectSuccess = true

            install(ContentNegotiation) {
                json(
                    Json {
                        ignoreUnknownKeys = true
                        explicitNulls = false
                    },
                )
            }

            install(Auth) {
                bearer {
                    loadTokens {
                        authRepository.currentToken()?.let { token ->
                            BearerTokens(accessToken = token, refreshToken = "")
                        }
                    }
                }
            }

            install(HttpTimeout) {
                connectTimeoutMillis = 15_000
                requestTimeoutMillis = 60_000
                socketTimeoutMillis = 60_000
            }

            install(Logging) {
                level = LogLevel.INFO
                // Never let bearer tokens reach logcat / the Xcode console.
                sanitizeHeader { header -> header.equals(HttpHeaders.Authorization, ignoreCase = true) }
            }
        }

        return if (engine == null) {
            HttpClient(configure)
        } else {
            HttpClient(engine, configure)
        }
    }
}
