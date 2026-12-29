package com.sonicstarsolutions.rustyfiles.shared.network

import com.sonicstarsolutions.rustyfiles.shared.core.AppError
import com.sonicstarsolutions.rustyfiles.shared.core.AppResult
import com.sonicstarsolutions.rustyfiles.shared.network.dto.HealthDto
import io.ktor.client.request.get
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException

/** Public server health and version; no token is needed. */
suspend fun ApiClient.health(serverUrl: String): AppResult<HealthDto> = try {
    val response = httpClient.get(url(serverUrl, "/api/health"))
    if (response.status.isSuccess()) {
        decodeBody(response) { json.decodeFromString<HealthDto>(it) }
    } else {
        AppResult.Failure(response.toApiError())
    }
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    AppResult.Failure(AppError.Network(e.message ?: "Health request failed"))
}
