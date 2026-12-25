package com.sonicstarsolutions.rustyfiles.shared.data

import com.sonicstarsolutions.rustyfiles.shared.core.AppError
import com.sonicstarsolutions.rustyfiles.shared.core.AppResult
import com.sonicstarsolutions.rustyfiles.shared.network.dto.FileEntryDto
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class ThumbnailLoaderTest {
    private val requests = mutableListOf<Pair<String, Int>>()
    private var result: AppResult<ByteArray> = AppResult.Success(ByteArray(10))
    private var active = 0
    private var peak = 0

    private fun loader(maxBytes: Int = 1_000, maxConcurrent: Int = 4) = ThumbnailLoader(
        fetch = { path, size ->
            requests += path to size
            active += 1
            peak = maxOf(peak, active)
            delay(10)
            active -= 1
            result
        },
        maxBytes = maxBytes,
        maxConcurrent = maxConcurrent,
    )

    private fun image(name: String, modified: String = "1", mime: String = "image/jpeg") =
        FileEntryDto(name, name, false, 100, modified, mime)

    @Test
    fun secondLoadComesFromTheCacheUntilTheFileChanges() = runTest {
        val loader = loader()

        assertNotNull(loader.load(image("a.jpg"), 100))
        assertNotNull(loader.load(image("a.jpg"), 100))
        assertNotNull(loader.load(image("a.jpg", modified = "2"), 100))

        assertEquals(listOf("a.jpg" to 128, "a.jpg" to 128), requests)
    }

    @Test
    fun concurrentLoadsOfOneRowShareARequestAndTotalIsBounded() = runTest {
        val loader = loader(maxConcurrent = 2)

        List(3) { async { loader.load(image("a.jpg")) } }.awaitAll()
        assertEquals(1, requests.size)

        (1..6).map { async { loader.load(image("$it.jpg")) } }.awaitAll()
        assertEquals(2, peak)
    }

    @Test
    fun leastRecentlyUsedIsEvictedWhenFull() = runTest {
        val loader = loader(maxBytes = 25)
        loader.load(image("a.jpg"))
        loader.load(image("b.jpg"))
        loader.load(image("a.jpg"))
        loader.load(image("c.jpg"))
        requests.clear()

        loader.load(image("a.jpg"))
        loader.load(image("b.jpg"))

        assertEquals(listOf("b.jpg"), requests.map { it.first })
    }

    @Test
    fun unrenderableIsRememberedButNetworkFailureIsRetried() = runTest {
        val loader = loader()
        result = AppResult.Failure(AppError.Http(500, "Thumbnail generation failed"))
        assertNull(loader.load(image("bad.jpg")))
        assertNull(loader.load(image("bad.jpg")))
        assertEquals(1, requests.size)

        result = AppResult.Failure(AppError.Network("offline"))
        assertNull(loader.load(image("b.jpg")))
        assertNull(loader.load(image("b.jpg")))
        assertEquals(3, requests.size)
    }

    @Test
    fun rateLimitIsRetried() = runTest {
        var calls = 0
        val loader = ThumbnailLoader(fetch = { _, _ ->
            if (++calls == 1) AppResult.Failure(AppError.Http(429, "slow down"))
            else AppResult.Success(ByteArray(1))
        })

        assertNotNull(loader.load(image("a.jpg")))
        assertEquals(2, calls)
    }

    @Test
    fun videosAreRequested() = runTest {
        val loader = loader()

        assertNotNull(loader.load(image("a.mp4", mime = "video/mp4")))
        assertEquals(listOf("a.mp4" to 256), requests)
    }

    @Test
    fun nonImagesAreNeverRequestedAndClearForgetsEverything() = runTest {
        val loader = loader()
        assertNull(loader.load(image("a.txt", mime = "text/plain")))
        assertNull(loader.load(image("a.svg", mime = "image/svg+xml")))
        assertEquals(0, requests.size)

        loader.load(image("a.jpg"))
        loader.clear()
        loader.load(image("a.jpg"))
        assertEquals(2, requests.size)
    }
}
