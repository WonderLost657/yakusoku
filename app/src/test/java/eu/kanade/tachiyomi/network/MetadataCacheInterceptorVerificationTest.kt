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

package eu.kanade.tachiyomi.network

import eu.kanade.tachiyomi.network.interceptor.MetadataCacheInterceptor
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import okhttp3.CacheControl
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.CancellationException

class MetadataCacheInterceptorVerificationTest {

    private val interceptor = MetadataCacheInterceptor(
        defaultMaxAgeMinutes = 10,
        defaultStaleDays = 7,
    )

    private fun createResponse(
        request: Request,
        code: Int = 200,
        headers: Map<String, String> = emptyMap(),
        body: String = "{\"data\":\"ok\"}",
    ): Response {
        val builder = Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message("OK")
            .body(body.toResponseBody("application/json".toMediaType()))

        headers.forEach { (k, v) -> builder.header(k, v) }
        return builder.build()
    }

    @Test
    fun `M31D27-P3-01 Eligible public GET request receives safe cache bounds via network interceptor`() {
        val netInterceptor = interceptor.asNetworkInterceptor()
        val request = Request.Builder()
            .url("https://media.kitsu.app/anime/poster/123.jpg")
            .get()
            .build()

        val mockChain = mockk<Interceptor.Chain>()
        every { mockChain.request() } returns request
        every { mockChain.proceed(request) } returns createResponse(request)

        val response = netInterceptor.intercept(mockChain)
        val cc = response.header("Cache-Control")
        assertNotNull(cc)
        assertTrue(cc!!.contains("public"))
        assertTrue(cc.contains("max-age=600"))
        assertTrue(cc.contains("stale-while-revalidate=86400"))
        assertTrue(cc.contains("stale-if-error=604800"))
    }

    @Test
    fun `M31D27-P3-02 Non-GET request (POST) is never augmented or cached by OkHttp`() {
        val netInterceptor = interceptor.asNetworkInterceptor()
        val body = "{\"query\":\"{ Media(id: 1) { title { romaji } } }\"}"
            .toRequestBody("application/json".toMediaType())
        val request = Request.Builder()
            .url("https://graphql.anilist.co")
            .post(body)
            .build()

        val mockChain = mockk<Interceptor.Chain>()
        every { mockChain.request() } returns request
        every { mockChain.proceed(request) } returns createResponse(request)

        val response = netInterceptor.intercept(mockChain)
        // Upstream response without Cache-Control must NOT be augmented because it's a POST
        assertNull(response.header("Cache-Control"))
    }

    @Test
    fun `M31D27-P3-03 Sensitive auth and sync requests strictly bypass caching`() {
        val authRequest = Request.Builder()
            .url("https://backend.example.com/api/v1/sync/push")
            .header("Authorization", "Bearer user_token_secret")
            .get()
            .build()

        assertTrue(interceptor.isSensitiveRequest(authRequest))

        val mockChain = mockk<Interceptor.Chain>()
        every { mockChain.request() } returns authRequest
        every { mockChain.proceed(authRequest) } returns createResponse(authRequest)

        val response = interceptor.intercept(mockChain)
        assertNull(
            response.header("Cache-Control"),
            "Sensitive sync response must not have public cache-control injected",
        )
    }

    @Test
    fun `M31D27-P3-04 Upstream private and no-store directives are strictly respected`() {
        val netInterceptor = interceptor.asNetworkInterceptor()
        val request = Request.Builder()
            .url("https://api.example.com/catalog/details/1")
            .get()
            .build()

        val privateResponse = createResponse(
            request = request,
            headers = mapOf("Cache-Control" to "private, no-cache"),
        )

        val mockChain = mockk<Interceptor.Chain>()
        every { mockChain.request() } returns request
        every { mockChain.proceed(request) } returns privateResponse

        val response = netInterceptor.intercept(mockChain)
        assertEquals(
            "private, no-cache",
            response.header("Cache-Control"),
            "Private response must never be rewritten to public",
        )
    }

    @Test
    fun `M31D27-P3-05 Upstream explicit no-store directive is never overridden`() {
        val netInterceptor = interceptor.asNetworkInterceptor()
        val request = Request.Builder()
            .url("https://api.example.com/catalog/status")
            .get()
            .build()

        val noStoreResponse = createResponse(
            request = request,
            headers = mapOf("Cache-Control" to "no-store"),
        )

        val mockChain = mockk<Interceptor.Chain>()
        every { mockChain.request() } returns request
        every { mockChain.proceed(request) } returns noStoreResponse

        val response = netInterceptor.intercept(mockChain)
        assertEquals(
            "no-store",
            response.header("Cache-Control"),
            "no-store response must never be rewritten to public",
        )
    }

    @Test
    fun `M31D27-P3-06 Explicit client refresh (no-cache) passes directly to upstream`() {
        val request = Request.Builder()
            .url("https://api.example.com/catalog/trending")
            .cacheControl(CacheControl.Builder().noCache().build())
            .get()
            .build()

        val mockChain = mockk<Interceptor.Chain>()
        every { mockChain.request() } returns request
        every { mockChain.proceed(request) } returns createResponse(request)

        val response = interceptor.intercept(mockChain)
        verify(exactly = 1) { mockChain.proceed(request) }
        assertEquals(200, response.code)
    }

    @Test
    fun `M31D27-P3-07 Offline network failure on eligible metadata attempts stale cache fallback`() {
        val request = Request.Builder()
            .url("https://media.kitsu.app/anime/poster/offline.jpg")
            .get()
            .build()

        val staleSlot = slot<Request>()
        val mockChain = mockk<Interceptor.Chain>()
        every { mockChain.request() } returns request
        // Initial network request fails
        every { mockChain.proceed(match { !it.cacheControl.onlyIfCached }) } throws IOException("Network unreachable")
        // Stale retry request succeeds from cache
        every { mockChain.proceed(and(capture(staleSlot), match { it.cacheControl.onlyIfCached })) } answers {
            createResponse(staleSlot.captured, code = 200)
        }

        val response = interceptor.intercept(mockChain)
        assertEquals(200, response.code)
        assertTrue(staleSlot.captured.cacheControl.onlyIfCached)
    }

    @Test
    fun `M31D27-P3-08 Offline network failure without cached response propagates IOException`() {
        val request = Request.Builder()
            .url("https://media.kitsu.app/anime/poster/never_seen.jpg")
            .get()
            .build()

        val mockChain = mockk<Interceptor.Chain>()
        every { mockChain.request() } returns request
        every { mockChain.proceed(any()) } throws IOException("No cached response available")

        assertThrows(IOException::class.java) {
            interceptor.intercept(mockChain)
        }
    }

    @Test
    fun cancellationDuringOfflineLookupEscapesAndServerErrorsAreNotRetried() {
        val request = Request.Builder().url("https://example.invalid/catalog/item").build()
        for (failure in listOf(UnknownHostException(), SocketTimeoutException())) {
            val chain = mockk<Interceptor.Chain>()
            every { chain.request() } returns request
            every { chain.proceed(request) } throws failure
            every { chain.proceed(match { it.cacheControl.onlyIfCached }) } throws CancellationException()
            assertThrows(CancellationException::class.java) { interceptor.intercept(chain) }
            verify(exactly = 1) { chain.proceed(request) }
            verify(exactly = 1) { chain.proceed(match { it.cacheControl.onlyIfCached }) }
        }

        for (status in listOf(429, 503)) {
            val chain = mockk<Interceptor.Chain>()
            every { chain.request() } returns request
            every { chain.proceed(request) } returns createResponse(request, status)
            interceptor.intercept(chain).use { assertEquals(status, it.code) }
            verify(exactly = 1) { chain.proceed(any()) }
        }
    }

    @Test
    fun `M31D27-P3-09 ETag conditional response is preserved without destruction`() {
        val netInterceptor = interceptor.asNetworkInterceptor()
        val request = Request.Builder()
            .url("https://api.example.com/catalog/banner.png")
            .header("If-None-Match", "\"etag-12345\"")
            .get()
            .build()

        val notModifiedResponse = createResponse(
            request = request,
            code = 304,
            headers = mapOf("ETag" to "\"etag-12345\""),
            body = "",
        )

        val mockChain = mockk<Interceptor.Chain>()
        every { mockChain.request() } returns request
        every { mockChain.proceed(request) } returns notModifiedResponse

        val response = netInterceptor.intercept(mockChain)
        assertEquals(304, response.code)
        assertEquals("\"etag-12345\"", response.header("ETag"))
    }

    @Test
    fun `M31D27-P3-10 AniList GraphQL requests are POST and rely on service LRU, not OkHttp HTTP cache`() {
        val anilistGraphqlUrl = "https://graphql.anilist.co"
        val postRequest = Request.Builder()
            .url(anilistGraphqlUrl)
            .post("{}".toRequestBody("application/json".toMediaType()))
            .build()

        val mockChain = mockk<Interceptor.Chain>()
        every { mockChain.request() } returns postRequest
        every { mockChain.proceed(postRequest) } returns createResponse(postRequest)

        val response = interceptor.intercept(mockChain)
        // OkHttp application interceptor immediately passes POST through without any cache manipulation
        verify(exactly = 1) { mockChain.proceed(postRequest) }
        assertNull(response.header("Cache-Control"))
    }
}
