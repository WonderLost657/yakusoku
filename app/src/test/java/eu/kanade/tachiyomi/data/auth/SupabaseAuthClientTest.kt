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
}
