package com.sonicstarsolutions.rustyfiles.shared.core

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class ResultTest {
    @Test
    fun retryOnRateLimitRetriesWithExponentialBackoffUntilSuccess() = runTest {
        val delays = mutableListOf<Long>()
        var calls = 0
        val result = retryOnRateLimit(
            maxAttempts = 3,
            initialDelayMs = 100L,
            delayFn = { delays += it },
        ) {
            calls++
            if (calls < 3) {
                AppResult.Failure(AppError.Http(429, "Rate limit exceeded"))
            } else {
                AppResult.Success("ok")
            }
        }

        assertEquals(AppResult.Success("ok"), result)
        assertEquals(3, calls)
        assertEquals(listOf(100L, 200L), delays)
    }

    @Test
    fun retryOnRateLimitReturnsTheLastRateLimitFailureAfterExhaustingAttempts() = runTest {
        val delays = mutableListOf<Long>()
        var calls = 0
        val result = retryOnRateLimit(
            maxAttempts = 3,
            initialDelayMs = 10L,
            delayFn = { delays += it },
        ) {
            calls++
            AppResult.Failure(AppError.Http(429, "Rate limit exceeded"))
        }

        val failure = assertIs<AppResult.Failure>(result)
        assertTrue(failure.error.isRateLimited)
        assertEquals(3, calls)
        assertEquals(listOf(10L, 20L), delays)
    }

    @Test
    fun retryOnRateLimitDoesNotRetryOtherErrors() = runTest {
        var calls = 0
        val result = retryOnRateLimit(delayFn = {}) {
            calls++
            AppResult.Failure(AppError.Http(401, "Invalid token"))
        }

        val failure = assertIs<AppResult.Failure>(result)
        assertTrue(failure.error.isUnauthorized)
        assertEquals(1, calls)
    }

    @Test
    fun rateLimitedMessageAddsRetryGuidanceOnce() {
        val first = AppError.Http(429, "Rate limit exceeded. Please slow down.").message()
        assertTrue(first.contains("Try again"))
        val already = AppError.Http(429, "Please slow down and try again.").message()
        assertEquals("Please slow down and try again.", already)
    }
}
