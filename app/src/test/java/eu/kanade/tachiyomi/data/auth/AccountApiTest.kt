package eu.kanade.tachiyomi.data.auth

import eu.kanade.domain.auth.model.AuthUser
import eu.kanade.domain.auth.service.AuthPreferences
import kotlinx.coroutines.test.runTest
import okhttp3.*
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.*
import org.junit.jupiter.api.Assertions.*
import tachiyomi.core.common.preference.InMemoryPreferenceStore

class AccountApiTest {
    private val id = "00000000-0000-0000-0000-000000000001"
    private val other = "00000000-0000-0000-0000-000000000002"
    private val user = AuthUser(id, "alice", "old@example.com")
    private val requests = mutableListOf<Request>()
    private fun row(username: String = "alice", avatar: String? = null, uid: String = id) =
        """[{"id":"$uid","username":"$username","display_name":"Alice","avatar_url":${avatar?.let { "\"$it\"" } ?: "null"}}]"""
    private fun auth(password: Boolean = true, email: String = "old@example.com") =
        """{"id":"$id","email":"$email","app_metadata":{"provider":"${if (password) "email" else "google"}"},"user_metadata":{"username":"alice"}}"""
    private fun client(reply: (Request) -> Pair<Int, String>): SupabaseAuthClient {
        val http = OkHttpClient.Builder().addInterceptor { chain ->
            requests.add(chain.request())
            val (code, body) = reply(chain.request())
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(code).message("fixture")
                .body(body.toResponseBody()).build()
        }.build()
        return SupabaseAuthClient(http, AuthPreferences(InMemoryPreferenceStore()))
    }
    @BeforeEach fun setup() {
        System.setProperty("supabase.url", "https://account.example")
        System.setProperty("supabase.anon_key", "public-test-key")
    }
    @AfterEach fun cleanup() { System.clearProperty("supabase.url"); System.clearProperty("supabase.anon_key") }
    @Test fun `profile is loaded from owner scoped public profiles`() = runTest {
        val api = client { if (it.url.encodedPath == "/auth/v1/user") 200 to auth() else 200 to row() }
        assertEquals("Alice", api.loadProfile("jwt").getOrThrow().displayName)
        assertTrue(requests.last().url.toString().contains("id=eq.$id"))
        requests.forEach { assertEquals("Bearer jwt", it.header("Authorization")); assertEquals("public-test-key", it.header("apikey")) }
    }
    @Test fun `username updates patch only name fields and use server response`() = runTest {
        val api = client { 200 to row("new_name") }
        assertEquals("new_name", api.updateProfile("jwt", user, "new_name", "Alice").getOrThrow().username)
        val buffer = okio.Buffer(); requests.single().body!!.writeTo(buffer)
        assertEquals("""{"username":"new_name","display_name":"Alice"}""", buffer.readUtf8())
        assertEquals("PATCH", requests.single().method)
    }
    @Test fun `invalid usernames are rejected before a request`() = runTest {
        val api = client { error("network must not be called") }
        listOf("ab", "has space", "bad!name", "x".repeat(31)).forEach {
            assertTrue(api.updateProfile("jwt", user, it, "").isFailure)
        }
        assertTrue(requests.isEmpty())
    }
    @Test fun `server uniqueness conflict is a meaningful failure`() = runTest {
        assertTrue(client { 409 to "private body" }.updateProfile("jwt", user, "taken", "Alice").exceptionOrNull()!!.message!!.contains("already in use"))
    }
    @Test fun `profile response cannot replace another account identity`() = runTest {
        assertTrue(client { 200 to row(uid = other) }.updateProfile("jwt", user, "alice", "Alice").isFailure)
    }
    @Test fun `OAuth only accounts do not advertise password authentication`() = runTest {
        assertFalse(client { 200 to auth(false) }.getCurrentUser("jwt").getOrThrow().passwordAuth)
    }
    @Test fun `pending verified email response retains the current email`() = runTest {
        assertEquals("old@example.com", client { 200 to auth() }.changeEmail("jwt", "new@example.com").getOrThrow().email)
        assertEquals("PUT", requests.single().method)
    }
    @Test fun `invalid email does not call authentication endpoint`() = runTest {
        assertTrue(client { error("unexpected") }.changeEmail("jwt", "not an email").isFailure)
    }
    @Test fun `password update reauthenticates then uses the new session bearer`() = runTest {
        val api = client {
            if (it.url.encodedPath == "/auth/v1/token") 200 to """{"access_token":"fresh","refresh_token":"refresh","expires_in":3600,"user":${auth()}}"""
            else 200 to auth()
        }
        assertEquals("fresh", api.changePassword("old", user.email, "current", "NewPassword12345").getOrThrow().tokens.accessToken)
        assertEquals("Bearer fresh", requests.last().header("Authorization"))
        assertEquals("PUT", requests.last().method)
        assertTrue(requests.first().url.toString().contains("grant_type=password"))
    }
    @Test fun `weak password is rejected without network`() = runTest {
        assertTrue(client { error("unexpected") }.changePassword("jwt", user.email, "current", "short").isFailure)
    }
    @Test fun `avatar upload uses private owner path then saves association`() = runTest {
        var path: String? = null
        val api = client {
            if (it.method == "POST") { path = it.url.encodedPath.substringAfter("yakusoku-avatars/"); 200 to "{}" }
            else 200 to row(avatar = path)
        }
        val updated = api.saveAvatar("jwt", user, byteArrayOf(-1, -40, -1, -39)).getOrThrow()
        assertTrue(updated.avatarUrl!!.startsWith("$id/"))
        assertEquals("image/jpeg", requests.first().body!!.contentType().toString())
        assertEquals("PATCH", requests.last().method)
    }
    @Test fun `avatar removal clears association before deleting owned object`() = runTest {
        val old = "$id/00000000-0000-0000-0000-000000000003.jpg"
        assertNull(client { if (it.method == "PATCH") 200 to row() else 200 to "{}" }.saveAvatar("jwt", user.copy(avatarUrl = old), null).getOrThrow().avatarUrl)
        assertEquals(listOf("PATCH", "DELETE"), requests.map { it.method })
    }
    @Test fun `failed association cleans new upload and preserves old photo`() = runTest {
        val api = client { when (it.method) { "POST", "DELETE" -> 200 to "{}"; else -> 403 to "private secret body" } }
        assertTrue(api.saveAvatar("jwt", user, byteArrayOf(-1, -40, -1, -39)).isFailure)
        assertEquals(listOf("POST", "PATCH", "DELETE"), requests.map { it.method })
    }
    @Test fun `cross account avatar path cannot be downloaded`() = runTest {
        val api = client { error("must not request another account") }
        assertTrue(api.loadAvatar("jwt", user.copy(avatarUrl = "$other/00000000-0000-0000-0000-000000000003.jpg")).isFailure)
    }
    @Test fun `invalid and oversized uploads are rejected locally`() = runTest {
        val api = client { error("unexpected") }
        assertTrue(api.saveAvatar("jwt", user, byteArrayOf(1, 2, 3, 4)).isFailure)
        assertTrue(api.saveAvatar("jwt", user, ByteArray(1_048_577)).isFailure)
    }
    @Test fun `authorization error does not expose backend response`() = runTest {
        val error = client { 403 to "secret database details" }.updateProfile("jwt", user, "alice", "Alice").exceptionOrNull()!!
        assertFalse(error.message!!.contains("secret"))
    }
}
