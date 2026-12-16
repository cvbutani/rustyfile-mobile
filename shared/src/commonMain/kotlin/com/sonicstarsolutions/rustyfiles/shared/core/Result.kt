package com.sonicstarsolutions.rustyfiles.shared.core

import kotlinx.coroutines.delay

/** Result type used at the shared-module boundary instead of exceptions. */
sealed interface AppResult<out T> {
    data class Success<T>(val value: T) : AppResult<T>
    data class Failure(val error: AppError) : AppResult<Nothing>
}

sealed interface AppError {
    data class Network(val message: String) : AppError
    data class Http(val status: Int, val message: String) : AppError
    data class Unexpected(val message: String) : AppError
    data class Validation(val message: String) : AppError
}

/** True when the server rejected the credential (revoked, expired, or malformed token). */
val AppError.isUnauthorized: Boolean
    get() = this is AppError.Http && status == 401

/** True when the server's per-IP rate limiter rejected the request and it may succeed later. */
val AppError.isRateLimited: Boolean
    get() = this is AppError.Http && status == 429

/** Human-readable message for UI state. */
fun AppError.message(): String = when (this) {
    is AppError.Network -> message
    is AppError.Http -> when (status) {
        429 -> if (message.contains("try again", ignoreCase = true)) {
            message
        } else {
            "$message Try again in a moment."
        }
        else -> message
    }
    is AppError.Unexpected -> message
    is AppError.Validation -> message
}

/**
 * Retries [block] with exponential backoff while it fails with HTTP 429.
 * Rate-limited requests are rejected before the handler runs, so retrying a mutation is safe.
 */
suspend fun <T> retryOnRateLimit(
    maxAttempts: Int = 3,
    initialDelayMs: Long = 1_000L,
    delayFn: suspend (Long) -> Unit = { delay(it) },
    block: suspend () -> AppResult<T>,
): AppResult<T> {
    require(maxAttempts >= 1) { "maxAttempts must be at least 1" }
    var delayMs = initialDelayMs
    var attempt = 1
    while (true) {
        val result = block()
        if (result is AppResult.Failure && result.error.isRateLimited && attempt < maxAttempts) {
            delayFn(delayMs)
            delayMs *= 2
            attempt += 1
            continue
        }
        return result
    }
}
