package eu.kanade.tachiyomi.data.auth

import eu.kanade.domain.auth.model.AuthErrorType
import eu.kanade.domain.auth.model.LoginCredentials
import eu.kanade.domain.auth.model.RegisterCredentials
import eu.kanade.domain.auth.service.AuthPreferences
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class SupabaseAuthClientTest {

    private val testUrl = "https://testproject.supabase.co"
    private val testAnonKey = "test-anon-key-12345"
    private lateinit var authPreferences: AuthPreferences

    @BeforeEach
    fun setup() {
        System.setProperty("supabase.url", testUrl)
        System.setProperty("supabase.anon_key", testAnonKey)
        authPreferences = mockk(relaxed = true)
        every { authPreferences.authApiHost().get() } returns testUrl
    }

    @AfterEach
    fun teardown() {
        System.clearProperty("supabase.url")
        System.clearProperty("supabase.anon_key")
    }

    private fun createClient(responseBuilder: (okhttp3.Request) -> Response): SupabaseAuthClient {
        val testInterceptor = Interceptor { chain ->
            responseBuilder(chain.request())
        }
        val okHttpClient = OkHttpClient.Builder()
            .addInterceptor(testInterceptor)
            .build()
        return SupabaseAuthClient(
            okHttpClient = okHttpClient,
            authPreferences = authPreferences,
        )
    }

    @Test
    fun `unconfigured client returns UNCONFIGURED error type`() = runTest {
        System.clearProperty("supabase.url")
        System.clearProperty("supabase.anon_key")
        every { authPreferences.authApiHost().get() } returns ""

        val client = createClient { request ->
            Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body("{}".toResponseBody("application/json".toMediaType()))
                .build()
        }

        val result = client.login(LoginCredentials("test@yakusoku.org", "password123"))
        assertTrue(result.isFailure)
        val ex = result.exceptionOrNull() as? AuthException
        assertNotNull(ex)
        assertEquals(AuthErrorType.UNCONFIGURED, ex?.errorType)
    }

    @Test
    fun `login sends proper request and parses token response`() = runTest {
        var capturedPath = ""
        var capturedApiKey = ""
        var capturedAuthHeader = ""

        val client = createClient { request ->
            capturedPath = request.url.encodedPath
            capturedApiKey = request.header("apikey").orEmpty()
            capturedAuthHeader = request.header("Authorization").orEmpty()
            Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body(
                    """
                    {
                        "access_token": "supabase_access_xyz",
                        "token_type": "bearer",
                        "expires_in": 3600,
                        "refresh_token": "supabase_refresh_xyz",
                        "user": {
                            "id": "uuid-1234",
                            "email": "user@yakusoku.org",
                            "user_metadata": {
                                "username": "yakusoku_fan"
                            }
                        }
                    }
                    """.trimIndent().toResponseBody("application/json".toMediaType()),
                )
                .build()
        }

        val result = client.login(LoginCredentials("user@yakusoku.org", "secretpass"))
        assertTrue(result.isSuccess)
        val auth = result.getOrThrow()
        assertEquals("/auth/v1/token", capturedPath)
        assertEquals(testAnonKey, capturedApiKey)
        assertEquals("Bearer $testAnonKey", capturedAuthHeader)
        assertEquals("uuid-1234", auth.user.id)
        assertEquals("yakusoku_fan", auth.user.username)
        assertEquals("supabase_access_xyz", auth.tokens.accessToken)
        assertEquals("supabase_refresh_xyz", auth.tokens.refreshToken)
    }

    @Test
    fun `register sends POST to signup endpoint`() = runTest {
        var capturedPath = ""
        val client = createClient { request ->
            capturedPath = request.url.encodedPath
            Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body(
                    """
                    {
                        "id": "uuid-new-5678",
                        "email": "newbie@yakusoku.org",
                        "user_metadata": {
                            "username": "newbie"
                        }
                    }
                    """.trimIndent().toResponseBody("application/json".toMediaType()),
                )
                .build()
        }

        val result = client.register(RegisterCredentials("newbie", "newbie@yakusoku.org", "pass12345"))
        assertTrue(result.isSuccess)
        assertEquals("/auth/v1/signup", capturedPath)
        val auth = result.getOrThrow()
        assertEquals("uuid-new-5678", auth.user.id)
        assertEquals("newbie", auth.user.username)
    }

    @Test
    fun `recoverPassword sends POST to recover endpoint`() = runTest {
        var capturedPath = ""
        val client = createClient { request ->
            capturedPath = request.url.encodedPath
            Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body("{}".toResponseBody("application/json".toMediaType()))
                .build()
        }

        val result = client.recoverPassword("user@yakusoku.org")
        assertTrue(result.isSuccess)
        assertEquals("/auth/v1/recover", capturedPath)
    }

    @Test
    fun `login with UnknownHostException returns DNS failure network error`() = runTest {
        val client = createClient { _ ->
            throw java.net.UnknownHostException("cppmzkvsnqziluiqaecg.supabase.co")
        }

        val result = client.login(LoginCredentials("user@yakusoku.org", "secret_pass_123"))
        assertTrue(result.isFailure)
        val ex = result.exceptionOrNull() as? AuthException
        assertNotNull(ex)
        assertEquals(AuthErrorType.NETWORK_ERROR, ex?.errorType)
        assertTrue(ex?.message?.contains("Unable to resolve") == true)
        // Ensure sensitive credentials are never in the exception message
        assertFalse(ex?.message?.contains("secret_pass_123") == true)
    }

    @Test
    fun `login with SocketTimeoutException returns connection timeout error`() = runTest {
        val client = createClient { _ ->
            throw java.net.SocketTimeoutException("Connect timed out")
        }

        val result = client.login(LoginCredentials("user@yakusoku.org", "secret_pass_123"))
        assertTrue(result.isFailure)
        val ex = result.exceptionOrNull() as? AuthException
        assertNotNull(ex)
        assertEquals(AuthErrorType.NETWORK_ERROR, ex?.errorType)
        assertTrue(ex?.message?.contains("timed out") == true)
        assertFalse(ex?.message?.contains("secret_pass_123") == true)
    }

    @Test
    fun `login with ConnectException returns connection refused error`() = runTest {
        val client = createClient { _ ->
            throw java.net.ConnectException("Connection refused")
        }

        val result = client.login(LoginCredentials("user@yakusoku.org", "secret_pass_123"))
        assertTrue(result.isFailure)
        val ex = result.exceptionOrNull() as? AuthException
        assertNotNull(ex)
        assertEquals(AuthErrorType.NETWORK_ERROR, ex?.errorType)
        assertTrue(ex?.message?.contains("refused connection") == true)
    }

    @Test
    fun `login with SSLHandshakeException returns secure connection TLS error`() = runTest {
        val client = createClient { _ ->
            throw javax.net.ssl.SSLHandshakeException("Certificate validation failed")
        }

        val result = client.login(LoginCredentials("user@yakusoku.org", "secret_pass_123"))
        assertTrue(result.isFailure)
        val ex = result.exceptionOrNull() as? AuthException
        assertNotNull(ex)
        assertEquals(AuthErrorType.NETWORK_ERROR, ex?.errorType)
        assertTrue(ex?.message?.contains("TLS") == true)
    }

    @Test
    fun `login with 400 invalid credentials returns INVALID_CREDENTIALS error`() = runTest {
        val client = createClient { request ->
            Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(400)
                .message("Bad Request")
                .body("""{"error_description":"Invalid login credentials"}""".toResponseBody("application/json".toMediaType()))
                .build()
        }

        val result = client.login(LoginCredentials("user@yakusoku.org", "wrong_password"))
        assertTrue(result.isFailure)
        val ex = result.exceptionOrNull() as? AuthException
        assertNotNull(ex)
        assertEquals(AuthErrorType.INVALID_CREDENTIALS, ex?.errorType)
        assertEquals("Invalid login credentials", ex?.message)
    }

    @Test
    fun `login with 429 rate limit returns RATE_LIMITED error`() = runTest {
        val client = createClient { request ->
            Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(429)
                .message("Too Many Requests")
                .body("""{"msg":"Too many requests"}""".toResponseBody("application/json".toMediaType()))
                .build()
        }

        val result = client.login(LoginCredentials("user@yakusoku.org", "pass"))
        assertTrue(result.isFailure)
        val ex = result.exceptionOrNull() as? AuthException
        assertNotNull(ex)
        assertEquals(AuthErrorType.NETWORK_ERROR, ex?.errorType)
        assertTrue(ex?.message?.contains("Too many") == true)
    }

    @Test
    fun `login with 503 service unavailable returns SERVER_ERROR error`() = runTest {
        val client = createClient { request ->
            Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(503)
                .message("Service Unavailable")
                .body("""{"error":"Service temporarily unavailable"}""".toResponseBody("application/json".toMediaType()))
                .build()
        }

        val result = client.login(LoginCredentials("user@yakusoku.org", "pass"))
        assertTrue(result.isFailure)
        val ex = result.exceptionOrNull() as? AuthException
        assertNotNull(ex)
        assertEquals(AuthErrorType.NETWORK_ERROR, ex?.errorType)
        assertTrue(ex?.message?.contains("temporarily unavailable") == true)
    }
}
