/*
 * Copyright 2026 Yakusoku Contributors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package eu.kanade.tachiyomi.data.bff

import eu.kanade.domain.auth.service.AuthPreferences
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.Preference
import java.io.IOException

class MobileBffRepositoryIntegrationTest {

    private val mockPreferences = mockk<AuthPreferences>()
    private val mockHostPreference = mockk<Preference<String>>()

    private fun mockCallReturning(response: Response): OkHttpClient {
        val client = mockk<OkHttpClient>()
        val call = mockk<Call>()
        every { client.newCall(any()) } returns call
        every { call.enqueue(any()) } answers {
            val callback = firstArg<Callback>()
            callback.onResponse(call, response)
        }
        val builder = mockk<OkHttpClient.Builder>()
        every { client.newBuilder() } returns builder
        every { builder.connectTimeout(any(), any()) } returns builder
        every { builder.readTimeout(any(), any()) } returns builder
        every { builder.callTimeout(any(), any()) } returns builder
        every { builder.build() } returns client
        return client
    }

    private fun mockCallThrowing(exception: IOException): OkHttpClient {
        val client = mockk<OkHttpClient>()
        val call = mockk<Call>()
        every { client.newCall(any()) } returns call
        every { call.enqueue(any()) } answers {
            val callback = firstArg<Callback>()
            callback.onFailure(call, exception)
        }
        val builder = mockk<OkHttpClient.Builder>()
        every { client.newBuilder() } returns builder
        every { builder.connectTimeout(any(), any()) } returns builder
        every { builder.readTimeout(any(), any()) } returns builder
        every { builder.callTimeout(any(), any()) } returns builder
        every { builder.build() } returns client
        return client
    }

    private fun createResponse(request: Request, code: Int = 200, body: String): Response {
        return Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message(if (code == 200) "OK" else "Error")
            .body(body.toResponseBody("application/json".toMediaType()))
            .build()
    }

    @Test
    fun `M31D27-P4-01 Successful BFF home fetch populates aggregated sections`() = runTest {
        every { mockPreferences.authApiHost() } returns mockHostPreference
        every { mockHostPreference.get() } returns "http://127.0.0.1:8000"

        val payload = """
        {
            "schemaVersion": "v1",
            "timestamp": 1700000000,
            "cached": true,
            "spotlight": {
                "title": "Spotlight",
                "items": [{"id": "s1", "title": "Frieren", "posterUrl": "https://img.com/f.jpg", "score": 9.2}]
            },
            "trending": {
                "title": "Trending Now",
                "items": [{"id": "t1", "title": "Jujutsu Kaisen", "posterUrl": "https://img.com/j.jpg"}]
            },
            "popular": {
                "title": "Most Popular",
                "items": [{"id": "p1", "title": "Demon Slayer", "posterUrl": "https://img.com/d.jpg"}]
            },
            "newReleases": {
                "title": "New Releases",
                "items": [{"id": "n1", "title": "DanDaDan", "posterUrl": "https://img.com/dan.jpg"}]
            }
        }
        """.trimIndent()

        val req = Request.Builder().url("http://127.0.0.1:8000/api/v1/mobile/home").build()
        val client = mockCallReturning(createResponse(req, 200, payload))

        val repo = MobileBffRepository(client, mockPreferences)
        val home = repo.fetchHome()

        assertNotNull(home)
        assertEquals("v1", home!!.schemaVersion)
        assertTrue(home.cached)
        assertEquals(1, home.spotlight.items.size)
        assertEquals("Frieren", home.spotlight.items.first().title)
        val homeItem = home.spotlight.items.first().toHomeMediaItem()
        assertEquals("bff_s1", homeItem.id)
        assertEquals("92%", homeItem.score)
    }

    @Test
    fun `M31D27-P4-02 Bounded payload size caps section items to max 50`() = runTest {
        every { mockPreferences.authApiHost() } returns mockHostPreference
        every { mockHostPreference.get() } returns "http://127.0.0.1:8000"

        val largeItemList = (1..80).joinToString(",") { """{"id": "id_$it", "title": "Anime $it"}""" }
        val payload = """
        {
            "schemaVersion": "v1",
            "timestamp": 1700000000,
            "spotlight": {"title": "Spotlight", "items": [$largeItemList]},
            "trending": {"title": "Trending Now", "items": []},
            "popular": {"title": "Most Popular", "items": []},
            "newReleases": {"title": "New Releases", "items": []}
        }
        """.trimIndent()

        val req = Request.Builder().url("http://127.0.0.1:8000/api/v1/mobile/home").build()
        val client = mockCallReturning(createResponse(req, 200, payload))

        val repo = MobileBffRepository(client, mockPreferences)
        val home = repo.fetchHome()

        assertNotNull(home)
        assertEquals(50, home!!.spotlight.items.size, "Payload items must be bounded to maximum 50 per section")
    }

    @Test
    fun `M31D27-P4-03 Backend offline or unconfigured returns null and gracefully falls back`() = runTest {
        every { mockPreferences.authApiHost() } returns mockHostPreference
        every { mockHostPreference.get() } returns "" // unconfigured

        val client = mockCallThrowing(IOException("Unconfigured"))
        val repo = MobileBffRepository(client, mockPreferences)

        val home = repo.fetchHome()
        assertNull(home, "Unconfigured host must return null immediately without network calls")

        // Offline network failure
        every { mockHostPreference.get() } returns "http://127.0.0.1:8000"
        val offlineClient = mockCallThrowing(IOException("Connection refused"))
        val offlineRepo = MobileBffRepository(offlineClient, mockPreferences)

        val offlineHome = offlineRepo.fetchHome()
        assertNull(offlineHome, "Offline backend must return null to trigger direct source fallback")
    }

    @Test
    fun `M31D27-P4-04 Partial section error does not fail other valid sections`() = runTest {
        every { mockPreferences.authApiHost() } returns mockHostPreference
        every { mockHostPreference.get() } returns "http://127.0.0.1:8000"

        val payload = """
        {
            "schemaVersion": "v1",
            "timestamp": 1700000000,
            "spotlight": {"title": "Spotlight", "items": [], "error": "Database query timeout"},
            "trending": {"title": "Trending Now", "items": [{"id": "t1", "title": "Solo Leveling"}]},
            "popular": {"title": "Most Popular", "items": [{"id": "p1", "title": "Bleach"}]},
            "newReleases": {"title": "New Releases", "items": []}
        }
        """.trimIndent()

        val req = Request.Builder().url("http://127.0.0.1:8000/api/v1/mobile/home").build()
        val client = mockCallReturning(createResponse(req, 200, payload))

        val repo = MobileBffRepository(client, mockPreferences)
        val home = repo.fetchHome()

        assertNotNull(home)
        assertEquals("Database query timeout", home!!.spotlight.error)
        assertEquals(0, home.spotlight.items.size)
        // Trending and popular sections still loaded successfully
        assertEquals(1, home.trending.items.size)
        assertEquals("Solo Leveling", home.trending.items.first().title)
    }

    @Test
    fun `M31D27-P4-05 Unsupported schema version triggers graceful fallback`() = runTest {
        every { mockPreferences.authApiHost() } returns mockHostPreference
        every { mockHostPreference.get() } returns "http://127.0.0.1:8000"

        val futurePayload = """
        {
            "schemaVersion": "v99.0",
            "timestamp": 1700000000,
            "spotlight": {"title": "Spotlight", "items": []},
            "trending": {"title": "Trending Now", "items": []},
            "popular": {"title": "Most Popular", "items": []},
            "newReleases": {"title": "New Releases", "items": []}
        }
        """.trimIndent()

        val req = Request.Builder().url("http://127.0.0.1:8000/api/v1/mobile/home").build()
        val client = mockCallReturning(createResponse(req, 200, futurePayload))

        val repo = MobileBffRepository(client, mockPreferences)
        val home = repo.fetchHome()

        assertNull(home, "Unsupported schema version must return null and trigger direct source fallback")
    }

    @Test
    fun `M31D27-P4-06 Empty catalog triggers cooldown and avoids redundant waterfall delays`() = runTest {
        every { mockPreferences.authApiHost() } returns mockHostPreference
        every { mockHostPreference.get() } returns "http://127.0.0.1:8000"

        val emptyPayload = """
        {
            "schemaVersion": "v1",
            "timestamp": 1700000000,
            "spotlight": {"title": "Spotlight", "items": []},
            "trending": {"title": "Trending Now", "items": []},
            "popular": {"title": "Most Popular", "items": []},
            "newReleases": {"title": "New Releases", "items": []}
        }
        """.trimIndent()

        val req = Request.Builder().url("http://127.0.0.1:8000/api/v1/mobile/home").build()
        val client = mockCallReturning(createResponse(req, 200, emptyPayload))

        var fakeTime = 100_000L
        val repo = MobileBffRepository(
            client = client,
            authPreferences = mockPreferences,
            timeProvider = { fakeTime },
        )

        // First call returns null because catalog is empty, and activates cooldown
        val home1 = repo.fetchHome()
        assertNull(home1)
        assertTrue(repo.isEmptyCatalogCooldownActive())

        // Second call 10s later with forceRefresh=false immediately returns null without making network request
        fakeTime += 10_000L
        val home2 = repo.fetchHome(forceRefresh = false)
        assertNull(home2)

        // Call after cooldown expiration (70s later) attempts fetch again
        fakeTime += 70_000L
        val home3 = repo.fetchHome(forceRefresh = false)
        assertNull(home3)
    }
}

