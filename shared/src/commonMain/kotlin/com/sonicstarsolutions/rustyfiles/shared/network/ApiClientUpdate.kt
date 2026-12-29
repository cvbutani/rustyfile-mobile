package com.sonicstarsolutions.rustyfiles.shared.network

import com.sonicstarsolutions.rustyfiles.shared.core.AppError
import com.sonicstarsolutions.rustyfiles.shared.core.AppResult
import io.ktor.client.plugins.timeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

private const val SERVER_LATEST_RELEASE_URL =
    "https://api.github.com/repos/cvbutani/RustyDrive/releases/latest"

/** Tag and release page of the latest published RustyDrive server release. */
data class ServerRelease(
    val tagName: String,
    val releaseUrl: String,
)

@Serializable
private data class LatestReleaseDto(
    @SerialName("tag_name") val tagName: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
)

/** Best-effort lookup of the latest RustyDrive server release on GitHub. */
internal suspend fun ApiClient.latestServerRelease(): AppResult<ServerRelease> = try {
    val response = httpClient.get(SERVER_LATEST_RELEASE_URL) {
        header(HttpHeaders.Accept, "application/vnd.github+json")
        header(HttpHeaders.UserAgent, "RustyDrive-Mobile")
        timeout {
            requestTimeoutMillis = 10_000
            connectTimeoutMillis = 5_000
            socketTimeoutMillis = 10_000
        }
    }
    if (response.status.isSuccess()) {
        when (val decoded = decodeBody(response) { json.decodeFromString<LatestReleaseDto>(it) }) {
            is AppResult.Failure -> decoded
            is AppResult.Success -> {
                val release = decoded.value
                if (release.tagName.isBlank()) {
                    AppResult.Failure(AppError.Unexpected("Update check returned no version"))
                } else {
                    AppResult.Success(
                        ServerRelease(
                            tagName = release.tagName.trim(),
                            releaseUrl = release.htmlUrl.trim(),
                        ),
                    )
                }
            }
        }
    } else {
        AppResult.Failure(response.toApiError())
    }
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    AppResult.Failure(AppError.Network(e.message ?: "Update check failed"))
}
