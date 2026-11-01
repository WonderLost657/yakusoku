package eu.kanade.tachiyomi.data.auth

import eu.kanade.domain.auth.model.AuthTokens
import eu.kanade.tachiyomi.data.auth.storage.InMemoryTokenStorage
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class AuthInterceptorTest {

    private lateinit var tokenStorage: InMemoryTokenStorage
    private val authHost = "https://api.yakusoku.app"
    private lateinit var interceptor: AuthInterceptor

    @BeforeEach
    fun setup() {
        tokenStorage = InMemoryTokenStorage()
        interceptor = AuthInterceptor(
            tokenStorage = tokenStorage,
            authHostProvider = { authHost },
        )
    }

    @Test
    fun `attaches Bearer token when host matches auth host`() {
        val tokens = AuthTokens(
            accessToken = "valid_secret_token",
            expiresAt = System.currentTimeMillis() + 3600000,
        )
        tokenStorage.saveTokens(tokens)

        val request = Request.Builder()
            .url("https://api.yakusoku.app/api/v1/auth/me")
            .build()

        val capturedRequest = executeThroughInterceptor(request)

        assertEquals("Bearer valid_secret_token", capturedRequest.header("Authorization"))
    }

    @Test
    fun `does not attach Bearer token when request is for AniList`() {
        val tokens = AuthTokens(
            accessToken = "valid_secret_token",
            expiresAt = System.currentTimeMillis() + 3600000,
        )
        tokenStorage.saveTokens(tokens)

        val request = Request.Builder()
            .url("https://graphql.anilist.co")
            .build()

        val capturedRequest = executeThroughInterceptor(request)

        assertNull(capturedRequest.header("Authorization"))
    }

    @Test
    fun `does not attach Bearer token when request is for AniDB or media CDN`() {
        val tokens = AuthTokens(
            accessToken = "valid_secret_token",
            expiresAt = System.currentTimeMillis() + 3600000,
        )
        tokenStorage.saveTokens(tokens)

        val anidbRequest = Request.Builder()
            .url("https://anidb.net/anime/1234")
            .build()
        val cdnRequest = Request.Builder()
            .url("https://stream.hls.example.com/playlist.m3u8")
            .build()

        assertNull(executeThroughInterceptor(anidbRequest).header("Authorization"))
        assertNull(executeThroughInterceptor(cdnRequest).header("Authorization"))
    }

    @Test
    fun `does not attach Bearer token when in Guest mode`() {
        tokenStorage.clearTokens()

        val request = Request.Builder()
            .url("https://api.yakusoku.app/api/v1/auth/me")
            .build()

        val capturedRequest = executeThroughInterceptor(request)

        assertNull(capturedRequest.header("Authorization"))
    }

    @Test
    fun `does not attach Bearer token when token is expired`() {
        val expiredTokens = AuthTokens(
            accessToken = "expired_token",
            expiresAt = System.currentTimeMillis() - 10000,
        )
        tokenStorage.saveTokens(expiredTokens)

        val request = Request.Builder()
            .url("https://api.yakusoku.app/api/v1/auth/me")
            .build()

        val capturedRequest = executeThroughInterceptor(request)

        assertNull(capturedRequest.header("Authorization"))
    }

    @Test
    fun `does not overwrite existing Authorization header`() {
        val tokens = AuthTokens(
            accessToken = "my_token",
            expiresAt = System.currentTimeMillis() + 3600000,
        )
        tokenStorage.saveTokens(tokens)

        val request = Request.Builder()
            .url("https://api.yakusoku.app/api/v1/auth/me")
            .header("Authorization", "CustomAuth token123")
            .build()

        val capturedRequest = executeThroughInterceptor(request)

        assertEquals("CustomAuth token123", capturedRequest.header("Authorization"))
    }

    @Test
    fun `enforces HTTPS scheme for production and rejects HTTP token injection`() {
        val tokens = AuthTokens(
            accessToken = "prod_token",
            expiresAt = System.currentTimeMillis() + 3600000,
        )
        tokenStorage.saveTokens(tokens)

        // Attempt plain HTTP request against production domain
        val request = Request.Builder()
            .url("http://api.yakusoku.app/api/v1/auth/me")
            .build()

        val capturedRequest = executeThroughInterceptor(request)

        assertNull(capturedRequest.header("Authorization"))
    }

    @Test
    fun `permits HTTP scheme only for explicitly approved development LAN hosts`() {
        val devInterceptor = AuthInterceptor(
            tokenStorage = tokenStorage,
            authHostProvider = { "http://192.168.29.165:8000" },
        )
        val tokens = AuthTokens(
            accessToken = "dev_lan_token",
            expiresAt = System.currentTimeMillis() + 3600000,
        )
        tokenStorage.saveTokens(tokens)

        val devRequest = Request.Builder()
            .url("http://192.168.29.165:8000/api/v1/auth/me")
            .build()

        val chain = mockk<okhttp3.Interceptor.Chain>()
        val requestSlot = slot<Request>()
        every { chain.request() } returns devRequest
        every { chain.proceed(capture(requestSlot)) } answers {
            Response.Builder()
                .request(requestSlot.captured)
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body("{}".toResponseBody("application/json".toMediaType()))
                .build()
        }

        devInterceptor.intercept(chain)

        assertEquals("Bearer dev_lan_token", requestSlot.captured.header("Authorization"))
    }

    @Test
    fun `rejects token injection when port does not match auth host`() {
        val devInterceptor = AuthInterceptor(
            tokenStorage = tokenStorage,
            authHostProvider = { "http://192.168.29.165:8000" },
        )
        val tokens = AuthTokens(
            accessToken = "dev_lan_token",
            expiresAt = System.currentTimeMillis() + 3600000,
        )
        tokenStorage.saveTokens(tokens)

        // Same LAN IP, but different port (9000 instead of 8000)
        val mismatchedPortRequest = Request.Builder()
            .url("http://192.168.29.165:9000/api/v1/auth/me")
            .build()

        val chain = mockk<okhttp3.Interceptor.Chain>()
        val requestSlot = slot<Request>()
        every { chain.request() } returns mismatchedPortRequest
        every { chain.proceed(capture(requestSlot)) } answers {
            Response.Builder()
                .request(requestSlot.captured)
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body("{}".toResponseBody("application/json".toMediaType()))
                .build()
        }

        devInterceptor.intercept(chain)

        assertNull(requestSlot.captured.header("Authorization"))
    }

    @Test
    fun `does not attach token when production request uses custom non-matching port`() {
        val tokens = AuthTokens(
            accessToken = "prod_token",
            expiresAt = System.currentTimeMillis() + 3600000,
        )
        tokenStorage.saveTokens(tokens)

        // Production host is 443; request uses 8443
        val customPortRequest = Request.Builder()
            .url("https://api.yakusoku.app:8443/api/v1/auth/me")
            .build()

        val capturedRequest = executeThroughInterceptor(customPortRequest)

        assertNull(capturedRequest.header("Authorization"))
    }

    @Test
    fun `does not inject token into external redirect destinations`() {
        val tokens = AuthTokens(
            accessToken = "prod_token",
            expiresAt = System.currentTimeMillis() + 3600000,
        )
        tokenStorage.saveTokens(tokens)

        // Simulating redirect target URL to an external service or tracking site
        val redirectRequest = Request.Builder()
            .url("https://auth.malicious-site.com/callback")
            .build()

        val capturedRequest = executeThroughInterceptor(redirectRequest)

        assertNull(capturedRequest.header("Authorization"))
    }

    @Test
    fun `does not inject token into insecure redirect destinations`() {
        val tokens = AuthTokens(
            accessToken = "prod_token",
            expiresAt = System.currentTimeMillis() + 3600000,
        )
        tokenStorage.saveTokens(tokens)

        // Redirected to insecure HTTP on production host
        val insecureRedirectRequest = Request.Builder()
            .url("http://api.yakusoku.app/callback")
            .build()

        val capturedRequest = executeThroughInterceptor(insecureRedirectRequest)

        assertNull(capturedRequest.header("Authorization"))
    }

    @Test
    fun `does not attach token when access token is blank`() {
        val blankToken = AuthTokens(
            accessToken = "",
            expiresAt = System.currentTimeMillis() + 3600000,
        )
        tokenStorage.saveTokens(blankToken)

        val request = Request.Builder()
            .url("https://api.yakusoku.app/api/v1/auth/me")
            .build()

        val capturedRequest = executeThroughInterceptor(request)

        assertNull(capturedRequest.header("Authorization"))
    }

    private fun executeThroughInterceptor(request: Request): Request {
        val chain = mockk<okhttp3.Interceptor.Chain>()
        val requestSlot = slot<Request>()
        every { chain.request() } returns request
        every { chain.proceed(capture(requestSlot)) } answers {
            Response.Builder()
                .request(requestSlot.captured)
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body("{}".toResponseBody("application/json".toMediaType()))
                .build()
        }

        interceptor.intercept(chain)
        return requestSlot.captured
    }
}
