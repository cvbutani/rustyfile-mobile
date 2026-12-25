package com.sonicstarsolutions.rustyfiles.shared.annotations

import com.sonicstarsolutions.rustyfiles.shared.TestDispatchers
import com.sonicstarsolutions.rustyfiles.shared.domain.ActivityWording
import com.sonicstarsolutions.rustyfiles.shared.network.ApiClient
import com.sonicstarsolutions.rustyfiles.shared.network.HttpClientFactory
import com.sonicstarsolutions.rustyfiles.shared.network.dto.ActivityEntryDto
import com.sonicstarsolutions.rustyfiles.shared.presentation.annotations.AnnotationsStateHolder
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private val JSON = headersOf(HttpHeaders.ContentType, "application/json")

@OptIn(ExperimentalCoroutinesApi::class)
class AnnotationsTest {
    private val requests = mutableListOf<String>()

    private val api = ApiClient(
        HttpClientFactory().create(
            MockEngine(
                MockEngineConfig().apply {
                    // Handle each request on its caller: `requests` is not thread-safe.
                    dispatcher = Dispatchers.Unconfined
                    addHandler { request ->
                        val path = request.url.encodedPath
                        requests += "${request.method.value} $path"
                        val body = when {
                            path == "/api/tags" -> """{"tags":[{"id":1,"name":"Keep","color":"#112233","can_edit":true}]}"""
                            path == "/api/tags/assignments" ->
                                """{"items":[{"path":"docs/a b.txt","is_dir":false,"tag_ids":[1]}]}"""
                            request.method == HttpMethod.Get ->
                                """{"comments":[{"id":5,"username":"bob","body":"hi","created_at":1,
                                    "updated_at":null,"can_edit":true,"can_delete":true}]}"""
                            else -> "{}"
                        }
                        respond(body, HttpStatusCode.OK, JSON)
                    }
                },
            ),
        ),
    )

    @Test
    fun opensAnItemAndFiltersByTag() = runTest {
        val holder = AnnotationsStateHolder(
            { api },
            { "http://srv" to "rf_x" },
            TestDispatchers(StandardTestDispatcher(testScheduler)),
        )

        // The mock engine answers on its own dispatcher, so wait for the state itself.
        holder.open("docs/a b.txt")
        holder.setFilter(1)
        val state = holder.state.first { it.tagged.isNotEmpty() && it.comments != null }
        assertEquals(setOf(1L), state.tagIdsOf("/docs/a b.txt"))
        assertEquals(listOf("hi"), state.comments?.map { it.body })
        assertEquals(setOf("docs/a b.txt"), state.filteredPaths)
        assertTrue("GET /api/comments/files/docs/a%20b.txt" in requests, requests.toString())

        holder.setTagged(1, false)
        holder.state.first { !it.busy }

        assertTrue("DELETE /api/tags/1/files/docs/a%20b.txt" in requests, requests.toString())
    }

    @Test
    fun activityNamesTagAndCommentActions() {
        fun describe(action: String, path: String?) =
            ActivityWording.describe(ActivityEntryDto(1, 0, "bob", action, path, null, "web"))

        assertEquals("commented on a.txt", describe("comment", "a.txt"))
        assertEquals("created a tag", describe("create_tag", null))
    }
}
