package eu.kanade.tachiyomi.data.auth

import eu.kanade.domain.auth.model.*
import eu.kanade.domain.auth.service.AuthPreferences
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.junit.jupiter.api.*
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable
import tachiyomi.core.common.preference.InMemoryPreferenceStore

/** Explicit opt-in only: all writes are limited to the supplied dedicated test account. */
@EnabledIfEnvironmentVariable(named = "YAKUSOKU_ACCOUNT_TEST_SECRET_FILE", matches = ".+")
class LiveAccountPersistenceTest {
    private val config by lazy { Json.parseToJsonElement(java.io.File(requireNotNull(System.getenv("YAKUSOKU_ACCOUNT_TEST_SECRET_FILE"))).readText()).jsonObject }
    private fun value(key: String) = config.getValue(key).jsonPrimitive.content
    private val http = OkHttpClient()
    private fun client() = SupabaseAuthClient(http, AuthPreferences(InMemoryPreferenceStore()))
    @BeforeEach fun setup() {
        System.setProperty("supabase.url", value("supabase_url"))
        System.setProperty("supabase.anon_key", value("anon_key"))
    }
    @AfterEach fun clear() { System.clearProperty("supabase.url"); System.clearProperty("supabase.anon_key") }
    private suspend fun login(password: String = value("test_password")) =
        client().login(LoginCredentials(value("test_email"), password)).getOrThrow()
    private fun jpeg(color: Int): ByteArray = requireNotNull(javaClass.getResourceAsStream(
        if (color == 0x5D5FEF) "/account-avatar-indigo.jpg" else "/account-avatar-lavender.jpg",
    )).use { it.readBytes() }
    @Test fun `dedicated profile and avatar persist across new clients and are restored after verification`() = runBlocking {
        val api = client()
        val session = login()
        val token = session.tokens.accessToken
        val original = api.loadProfile(token).getOrThrow()
        Assumptions.assumeTrue(runCatching { ProfileValidation.names(original.username, original.displayName.orEmpty()) }.isSuccess)
        val oldPhoto = original.avatarUrl?.let { api.loadAvatar(token, original).getOrNull() }
        var current = original
        try {
            val temporaryName = "test_" + java.util.UUID.randomUUID().toString().take(12).replace('-', '_')
            current = api.updateProfile(token, original, temporaryName, "Dedicated profile check").getOrThrow()
            assertTrue(client().loadProfile(token).getOrThrow().username == temporaryName, "Profile must survive a new client")
            val firstPhoto = jpeg(0x5D5FEF)
            current = api.saveAvatar(token, current, firstPhoto).getOrThrow()
            assertTrue(api.loadAvatar(token, current).getOrThrow().contentEquals(firstPhoto), "Stored photo must match upload")
            val firstPath = current.avatarUrl
            current = api.saveAvatar(token, current, jpeg(0xA99BFF)).getOrThrow()
            assertTrue(current.avatarUrl != firstPath, "Replacement must use a fresh owned object")
            assertTrue(client().loadProfile(token).getOrThrow().avatarUrl == current.avatarUrl, "Avatar association must persist")
            current = api.saveAvatar(token, current, null).getOrThrow()
            assertTrue(client().loadProfile(token).getOrThrow().avatarUrl == null, "Removal must persist")
        } finally {
            current = api.updateProfile(token, current, original.username, original.displayName.orEmpty()).getOrThrow()
            if (current.avatarUrl != null && current.avatarUrl != original.avatarUrl) current = api.saveAvatar(token, current, null).getOrThrow()
            if (oldPhoto != null) api.saveAvatar(token, current, oldPhoto).getOrThrow()
            else {
                // Restore a legacy external avatar pointer without touching the external object.
                val payload = buildJsonObject { put("avatar_url", original.avatarUrl?.let(::JsonPrimitive) ?: JsonNull) }
                val request = Request.Builder().url(value("supabase_url").trimEnd('/') + "/rest/v1/profiles?id=eq.${original.id}")
                    .header("apikey", value("anon_key")).header("Authorization", "Bearer $token")
                    .patch(payload.toString().toRequestBody("application/json".toMediaType())).build()
                http.newCall(request).execute().use { assertTrue(it.isSuccessful, "Dedicated profile cleanup must succeed") }
            }
        }
    }
    @Test fun `dedicated password changes use real reauthentication and restore the original password`() = runBlocking {
        val originalPassword = value("test_password")
        Assumptions.assumeTrue(runCatching { ProfileValidation.password(originalPassword) }.isSuccess,
            "Do not change a dedicated account password that cannot be restored through the same client policy")
        val session = login()
        Assumptions.assumeTrue(session.user.passwordAuth)
        val temporary = "YkTest123-" + java.util.UUID.randomUUID()
        try {
            client().changePassword(session.tokens.accessToken, session.user.email, originalPassword, temporary).getOrThrow()
            assertTrue(login(temporary).user.id == session.user.id, "Changed password must authenticate the same dedicated account")
        } finally {
            val active = runCatching { login(temporary) }.getOrNull()
            if (active != null) {
                client().changePassword(active.tokens.accessToken, active.user.email, temporary, originalPassword).getOrThrow()
            }
            assertTrue(login(originalPassword).user.id == session.user.id, "Original dedicated credential must be restored")
        }
    }
}
