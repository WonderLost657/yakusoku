package eu.kanade.tachiyomi.data.auth

import eu.kanade.domain.auth.model.AuthErrorType
import eu.kanade.domain.auth.model.LoginCredentials
import eu.kanade.domain.auth.model.RegisterCredentials
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class AuthClientTest {

    private val authHost = "http://192.168.29.165:8000"

    private fun createClient(responseBuilder: (okhttp3.Request) -> Response): NetworkAuthClient {
        val testInterceptor = Interceptor { chain ->
            responseBuilder(chain.request())
        }
        val okHttpClient = OkHttpClient.Builder()
            .addInterceptor(testInterceptor)
            .build()
        return NetworkAuthClient(
            okHttpClient = okHttpClient,
            authHostProvider = { authHost },
        )
    }

    @Test
    fun `login sends proper request and parses AuthResponse`() = runTest {
        var capturedPath = ""
        var capturedMethod = ""

        val client = createClient { request ->
            capturedPath = request.url.encodedPath
            capturedMethod = request.method
            Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body(
                    """
                    {
                        "user": {
                            "id": "usr_100",
                            "username": "testuser",
                            "email": "test@yakusoku.org",
                            "avatarUrl": null,
                            "createdAt": 1700000000000
                        },
                        "tokens": {
                            "accessToken": "acc_xyz",
                            "refreshToken": "ref_abc",
                            "expiresAt": 1700003600000
                        }
                    }
                    """.trimIndent().toResponseBody("application/json".toMediaType()),
                )
                .build()
        }

        val result = client.login(LoginCredentials("testuser", "password123"))
        assertTrue(result.isSuccess)
        val response = result.getOrNull()
        assertNotNull(response)
        assertEquals("testuser", response?.user?.username)
        assertEquals("acc_xyz", response?.tokens?.accessToken)
        assertEquals("/api/v1/auth/login", capturedPath)
        assertEquals("POST", capturedMethod)
    }

    @Test
    fun `register handles 409 conflict as USER_ALREADY_EXISTS`() = runTest {
        val client = createClient { request ->
            Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(409)
                .message("Conflict")
                .body("""{"detail":"User with this email already exists."}""".toResponseBody("application/json".toMediaType()))
                .build()
        }

        val result = client.register(RegisterCredentials("existing", "exist@yakusoku.org", "pass12345"))
        assertTrue(result.isFailure)
        val ex = result.exceptionOrNull() as AuthException
        assertEquals(AuthErrorType.USER_ALREADY_EXISTS, ex.errorType)
        assertEquals("User with this email already exists.", ex.message)
    }

    @Test
    fun `refresh handles 409 conflict as CONCURRENT_REFRESH`() = runTest {
        val client = createClient { request ->
            Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(409)
                .message("Conflict")
                .body("""{"detail":"Token recently rotated. Concurrent refresh request detected; please use latest credentials."}""".toResponseBody("application/json".toMediaType()))
                .build()
        }

        val result = client.refresh("some_rotated_token")
        assertTrue(result.isFailure)
        val ex = result.exceptionOrNull() as AuthException
        assertEquals(AuthErrorType.CONCURRENT_REFRESH, ex.errorType)
        assertEquals("Token recently rotated. Concurrent refresh request detected; please use latest credentials.", ex.message)
    }

    @Test
    fun `getCurrentUser sends Bearer authorization and parses AuthUser`() = runTest {
        var authHeader = ""
        val client = createClient { request ->
            authHeader = request.header("Authorization").orEmpty()
            Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body(
                    """
                    {
                        "id": "usr_200",
                        "username": "asuna",
                        "email": "asuna@yakusoku.org",
                        "avatarUrl": "https://img.com/avatar.jpg",
                        "createdAt": 1700000000000
                    }
                    """.trimIndent().toResponseBody("application/json".toMediaType()),
                )
                .build()
        }

        val result = client.getCurrentUser("valid_access_token")
        assertTrue(result.isSuccess)
        val user = result.getOrNull()
        assertNotNull(user)
        assertEquals("asuna", user?.username)
        assertEquals("Bearer valid_access_token", authHeader)
    }

    @Test
    fun `checkHealth returns true on 200 OK and false on server failure`() = runTest {
        val healthyClient = createClient { request ->
            Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body("""{"status":"healthy","database":"connected"}""".toResponseBody("application/json".toMediaType()))
                .build()
        }

        assertTrue(healthyClient.checkHealth().getOrDefault(false))

        val unhealthyClient = createClient { request ->
            Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(503)
                .message("Service Unavailable")
                .body("""{"status":"unhealthy"}""".toResponseBody("application/json".toMediaType()))
                .build()
        }

        assertFalse(unhealthyClient.checkHealth().getOrDefault(false))
    }
}
