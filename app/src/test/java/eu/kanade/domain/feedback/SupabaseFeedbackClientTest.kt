package eu.kanade.domain.feedback

import eu.kanade.domain.auth.service.AuthPreferences
import eu.kanade.tachiyomi.data.feedback.SupabaseFeedbackClient
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.*
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class SupabaseFeedbackClientTest {
    private lateinit var preferences: AuthPreferences
    @BeforeEach fun setup() {
        System.setProperty("supabase.url","https://testproject.supabase.co")
        System.setProperty("supabase.anon_key","public-test-key")
        preferences=mockk(relaxed=true)
        every { preferences.authApiHost().get() } returns "https://testproject.supabase.co"
    }
    @AfterEach fun cleanup() { System.clearProperty("supabase.url"); System.clearProperty("supabase.anon_key") }
    private fun client(code:Int=200, body:String="{\"records\":[],\"models\":{}}", inspect:(Request)->Unit={}):SupabaseFeedbackClient {
        val http=OkHttpClient.Builder().addInterceptor { chain ->
            val request=chain.request(); inspect(request)
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(code).message("Test")
                .body(body.toResponseBody("application/json".toMediaType())).build()
        }.build()
        return SupabaseFeedbackClient(http,preferences)
    }
    @Test fun `RPC uses user token public anon key and serializes neutral explicitly`() = runTest {
        val target=FeedbackTarget("anilist:163142",anilistId=163142)
        val record=FeedbackRecord(target.key,target,Reaction.NEUTRAL,23,"00000000-0000-0000-0000-000000000001",pending=true)
        client(inspect={ request ->
            assertEquals("/rest/v1/rpc/sync_content_feedback",request.url.encodedPath)
            assertEquals("Bearer user-test-token",request.header("Authorization"))
            assertEquals("public-test-key",request.header("apikey"))
            val buffer=Buffer(); request.body!!.writeTo(buffer)
            val payload=Json.parseToJsonElement(buffer.readUtf8()).jsonObject
            assertEquals("NEUTRAL",payload.getValue("p_changes").jsonArray.single().jsonObject.getValue("reaction").jsonPrimitive.content)
            assertFalse("user_id" in payload)
        }).exchange("user-test-token",record.deviceId,listOf(record),null)
    }
    @Test fun `RLS failure reports status without exposing server body`() = runTest {
        val error=runCatching { client(403,"private server details").exchange("test-token","device",emptyList(),null) }.exceptionOrNull()
        assertNotNull(error); assertTrue(error!!.message!!.contains("403")); assertFalse(error.message!!.contains("private"))
    }
    @Test fun `invalid successful response is rejected rather than acknowledging outbox`() = runTest {
        assertTrue(runCatching { client(body="not json").exchange("test-token","device",emptyList(),null) }.isFailure)
    }
    @Test fun `verbose provider logging cannot capture account headers or reactions`() = runTest {
        val logs=mutableListOf<String>()
        val logger=okhttp3.logging.HttpLoggingInterceptor { logs += it }.apply { level=okhttp3.logging.HttpLoggingInterceptor.Level.BODY }
        val http=OkHttpClient.Builder().addInterceptor(logger).addNetworkInterceptor(logger).addInterceptor { chain ->
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body("{\"records\":[],\"models\":{}}".toResponseBody("application/json".toMediaType())).build()
        }.build()
        SupabaseFeedbackClient(http,preferences).exchange("private-token","test-device",emptyList(),null)
        assertTrue(logs.isEmpty())
    }

}
