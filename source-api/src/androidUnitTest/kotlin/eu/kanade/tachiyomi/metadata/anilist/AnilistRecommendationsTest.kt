package eu.kanade.tachiyomi.metadata.anilist

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.concurrent.atomic.AtomicInteger

class AnilistRecommendationsTest {

    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }

    private fun fakeClient(body: String, callCounter: AtomicInteger): OkHttpClient {
        return OkHttpClient.Builder()
            .addInterceptor { chain ->
                callCounter.incrementAndGet()
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(body.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()
    }

    @Test
    fun `getRecommendations filters adult self and manga novels and caches results`() = runBlocking {
        val calls = AtomicInteger(0)
        val body = """
            {
              "data": {
                "Media": {
                  "id": 10,
                  "recommendations": {
                    "nodes": [
                      {
                        "rating": 50,
                        "mediaRecommendation": {
                          "id": 10,
                          "type": "MANGA",
                          "format": "MANGA",
                          "isAdult": false,
                          "title": { "english": "Self Entry" },
                          "genres": ["Action"]
                        }
                      },
                      {
                        "rating": 90,
                        "mediaRecommendation": {
                          "id": 20,
                          "type": "MANGA",
                          "format": "MANGA",
                          "isAdult": true,
                          "title": { "english": "Adult Entry" },
                          "genres": ["Drama"]
                        }
                      },
                      {
                        "rating": 80,
                        "mediaRecommendation": {
                          "id": 30,
                          "type": "MANGA",
                          "format": "NOVEL",
                          "isAdult": false,
                          "title": { "english": "Light Novel Entry" },
                          "genres": ["Fantasy"]
                        }
                      },
                      {
                        "rating": 70,
                        "mediaRecommendation": null
                      },
                      {
                        "rating": 60,
                        "mediaRecommendation": {
                          "id": 40,
                          "type": "MANGA",
                          "format": "MANGA",
                          "isAdult": false,
                          "averageScore": 84,
                          "seasonYear": 2016,
                          "title": { "english": "Valid Manga" },
                          "coverImage": { "large": "https://example.com/40.jpg" },
                          "genres": ["Action", "Fantasy"]
                        }
                      }
                    ]
                  }
                }
              }
            }
        """.trimIndent()

        val service = AnilistMetadataService(
            client = fakeClient(body, calls),
            json = json,
        )

        val first = service.getRecommendations(mediaId = 10, type = "MANGA", limit = 16)
        val second = service.getRecommendations(mediaId = 10, type = "MANGA", limit = 16)

        assertEquals(1, first.size)
        assertEquals(40, first.first().id)
        assertEquals("Valid Manga", first.first().preferredTitle)
        assertEquals(60, first.first().rating)
        assertEquals(84, first.first().averageScore)
        assertEquals(2016, first.first().seasonYear)
        assertEquals(first, second)
        assertEquals(1, calls.get(), "Expected cached second lookup")
    }

    @Test
    fun `getRecommendations rejects invalid mediaId or type`() = runBlocking {
        val calls = AtomicInteger(0)
        val service = AnilistMetadataService(
            client = fakeClient("{}", calls),
            json = json,
        )
        assertTrue(service.getRecommendations(0, "ANIME").isEmpty())
        assertTrue(service.getRecommendations(12, "UNKNOWN").isEmpty())
        assertEquals(0, calls.get())
    }
}
