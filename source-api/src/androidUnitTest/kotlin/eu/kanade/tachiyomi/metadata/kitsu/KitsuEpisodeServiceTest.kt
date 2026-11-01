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

package eu.kanade.tachiyomi.metadata.kitsu

import eu.kanade.tachiyomi.animesource.model.SAnime
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.Call
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.io.IOException

class KitsuEpisodeServiceTest {

    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }

    private lateinit var client: OkHttpClient
    private lateinit var service: KitsuEpisodeService

    @BeforeEach
    fun setUp() {
        client = mockk()
        service = KitsuEpisodeService(client, json)
    }

    private fun mockOkHttpResponse(code: Int, body: String, request: Request? = null): Response {
        val req = request ?: Request.Builder().url("https://kitsu.io/api/edge/test").build()
        return Response.Builder()
            .request(req)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message(if (code == 200) "OK" else "Error")
            .body(body.toResponseBody("application/vnd.api+json".toMediaType()))
            .build()
    }

    // =========================== Anime Search ===========================

    @Test
    fun `searchAnime parses valid response and title variants`() = runBlocking {
        val jsonBody = """
            {
              "data": [
                {
                  "id": "11",
                  "type": "anime",
                  "attributes": {
                    "canonicalTitle": "Naruto",
                    "titles": {
                      "en": "Naruto",
                      "en_jp": "Naruto",
                      "ja_jp": "ナルト"
                    },
                    "abbreviatedTitles": ["Naruto 2002"],
                    "episodeCount": 220
                  }
                }
              ]
            }
        """.trimIndent()

        val call = mockk<Call>()
        every { client.newCall(any()) } returns call
        every { call.execute() } returns mockOkHttpResponse(200, jsonBody)

        val results = service.searchAnime("Naruto")
        assertEquals(1, results.size)
        val anime = results.first()
        assertEquals("11", anime.id)
        assertEquals("Naruto", anime.attributes.canonicalTitle)
        assertTrue(anime.attributes.allTitles().contains("ナルト"))
        assertTrue(anime.attributes.allTitles().contains("Naruto 2002"))
    }

    // ======================== Episode Discovery ========================

    @Test
    fun `parseEpisodePage extracts episode details, thumbnails, synopses, and fractional numbers`() {
        val jsonBody = """
            {
              "data": [
                {
                  "id": "451",
                  "type": "episodes",
                  "attributes": {
                    "number": 1.5,
                    "seasonNumber": 1,
                    "relativeNumber": 1,
                    "canonicalTitle": "Enter: Naruto Uzumaki!",
                    "synopsis": "Naruto is a young ninja.",
                    "airdate": "2002-10-03",
                    "thumbnail": {
                      "original": "https://media.kitsu.app/episodes/thumbnails/451/original.jpeg"
                    }
                  }
                }
              ],
              "meta": { "count": 220 },
              "links": { "next": "https://kitsu.io/api/edge/anime/11/episodes?page[offset]=20" }
            }
        """.trimIndent()

        val response = mockOkHttpResponse(200, jsonBody)
        val result = service.parseEpisodePage(response)

        assertEquals(1, result.episodes.size)
        assertEquals("https://kitsu.io/api/edge/anime/11/episodes?page[offset]=20", result.nextUrl)
        assertEquals(220, result.totalCount)

        val ep = result.episodes.first()
        assertEquals("kitsu:episode:451", ep.url)
        assertEquals("Enter: Naruto Uzumaki!", ep.name)
        assertEquals(1.5f, ep.episode_number)
        assertEquals("Naruto is a young ninja.", ep.summary)
        assertEquals("https://media.kitsu.app/episodes/thumbnails/451/original.jpeg", ep.preview_url)
        assertTrue(ep.date_upload > 0L)
        assertEquals("451", ep.memo["kitsu_episode_id"]?.toString()?.trim('"'))
    }

    @Test
    fun `handles missing optional fields safely as seen in movie records`() {
        // As verified in real tests for Your Name (Kitsu ID 11614)
        val jsonBody = """
            {
              "data": [
                {
                  "id": "180838",
                  "type": "episodes",
                  "attributes": {
                    "number": 1,
                    "canonicalTitle": null,
                    "synopsis": null,
                    "thumbnail": null,
                    "airdate": null
                  }
                }
              ]
            }
        """.trimIndent()

        val response = mockOkHttpResponse(200, jsonBody)
        val result = service.parseEpisodePage(response)

        val ep = result.episodes.first()
        assertEquals("kitsu:episode:180838", ep.url)
        assertEquals("Episode 1", ep.name) // Safe fallback
        assertNull(ep.summary)
        assertNull(ep.preview_url)
        assertEquals(0L, ep.date_upload)
    }

    @Test
    fun `handles unnumbered specials with -1f number`() {
        val jsonBody = """
            {
              "data": [
                {
                  "id": "9999",
                  "type": "episodes",
                  "attributes": {
                    "number": null,
                    "relativeNumber": null,
                    "seasonNumber": 0,
                    "canonicalTitle": "Special OVA"
                  }
                }
              ]
            }
        """.trimIndent()

        val response = mockOkHttpResponse(200, jsonBody)
        val result = service.parseEpisodePage(response)
        val ep = result.episodes.first()
        assertEquals(-1f, ep.episode_number)
        assertEquals("Special OVA", ep.name)
    }

    @Test
    fun `HTTP failure throws KitsuHttpException without partial data`() {
        val call = mockk<Call>()
        every { client.newCall(any()) } returns call
        every { call.execute() } returns mockOkHttpResponse(500, "Internal Server Error")

        assertThrows(KitsuPaginationException::class.java) {
            runBlocking {
                service.getEpisodeList(11L)
            }
        }
    }

    @Test
    fun `malformed JSON throws KitsuPaginationException without partial data`() {
        val call = mockk<Call>()
        every { client.newCall(any()) } returns call
        every { call.execute() } returns mockOkHttpResponse(200, "{ invalid json ...")

        assertThrows(KitsuPaginationException::class.java) {
            runBlocking {
                service.getEpisodeList(11L)
            }
        }
    }

    @Test
    fun `CancellationException is cleanly rethrown`() {
        val call = mockk<Call>()
        every { client.newCall(any()) } returns call
        every { call.execute() } throws CancellationException("Job canceled")

        assertThrows(CancellationException::class.java) {
            runBlocking {
                service.getEpisodeList(11L)
            }
        }
    }

    // =========================== Pagination ===========================

    @Test
    fun `consumes all pagination pages sequentially before returning`() = runBlocking {
        val page1 = """
            {
              "data": [
                { "id": "1", "attributes": { "number": 1, "canonicalTitle": "Ep 1" } },
                { "id": "2", "attributes": { "number": 2, "canonicalTitle": "Ep 2" } }
              ],
              "links": { "next": "https://kitsu.io/api/edge/anime/5646/episodes?page[offset]=2" }
            }
        """.trimIndent()

        val page2 = """
            {
              "data": [
                { "id": "3", "attributes": { "number": 3, "canonicalTitle": "Ep 3" } }
              ],
              "links": { "next": null }
            }
        """.trimIndent()

        val call1 = mockk<Call>()
        val call2 = mockk<Call>()
        every { client.newCall(match { it.url.queryParameter("page[offset]") == "0" }) } returns call1
        every { client.newCall(match { it.url.queryParameter("page[offset]") == "2" }) } returns call2
        every { call1.execute() } returns mockOkHttpResponse(200, page1)
        every { call2.execute() } returns mockOkHttpResponse(200, page2)

        val episodes = service.getEpisodeList(5646L)
        assertEquals(3, episodes.size)
        assertEquals("kitsu:episode:1", episodes[0].url)
        assertEquals("kitsu:episode:2", episodes[1].url)
        assertEquals("kitsu:episode:3", episodes[2].url)
    }

    @Test
    fun `detects repeated or cyclic pagination links and throws`() {
        val pageLoop = """
            {
              "data": [ { "id": "1", "attributes": { "number": 1, "canonicalTitle": "Ep 1" } } ],
              "links": { "next": "https://kitsu.io/api/edge/anime/5646/episodes?page[limit]=20&page[offset]=0" }
            }
        """.trimIndent()

        val call = mockk<Call>()
        every { client.newCall(any()) } returns call
        every { call.execute() } returns mockOkHttpResponse(200, pageLoop)

        val ex = assertThrows(KitsuPaginationException::class.java) {
            runBlocking {
                service.getEpisodeList(5646L)
            }
        }
        assertTrue(ex.message!!.contains("Cyclic pagination detected"))
    }

    @Test
    fun `failed intermediate pagination page aborts collection without returning partial data`() {
        val page1 = """
            {
              "data": [ { "id": "1", "attributes": { "number": 1, "canonicalTitle": "Ep 1" } } ],
              "links": { "next": "https://kitsu.io/api/edge/anime/5646/episodes?page[offset]=2" }
            }
        """.trimIndent()

        val call1 = mockk<Call>()
        val call2 = mockk<Call>()
        every { client.newCall(match { it.url.queryParameter("page[offset]") == "0" }) } returns call1
        every { client.newCall(match { it.url.queryParameter("page[offset]") == "2" }) } returns call2
        every { call1.execute() } returns mockOkHttpResponse(200, page1)
        every { call2.execute() } returns mockOkHttpResponse(500, "Server Error")

        val ex = assertThrows(KitsuPaginationException::class.java) {
            runBlocking {
                service.getEpisodeList(5646L)
            }
        }
        assertTrue(ex.message!!.contains("Failed to fetch episode page 1"))
    }

    // ==================== Anime Identity Resolution ====================

    @Test
    fun `Priority 1 existing memo Kitsu ID is used directly without search`() = runBlocking {
        val anime = SAnime.create().apply {
            title = "Attack on Titan"
            withKitsuId(7442L)
        }

        val page = """
            {
              "data": [ { "id": "104938", "attributes": { "number": 1, "canonicalTitle": "To You" } } ]
            }
        """.trimIndent()

        val call = mockk<Call>()
        every { client.newCall(any()) } returns call
        every { call.execute() } returns mockOkHttpResponse(200, page)

        val episodes = service.getEpisodeListForAnime(anime)
        assertEquals(1, episodes.size)
        assertEquals("kitsu:episode:104938", episodes.first().url)
    }

    @Test
    fun `Priority 2 verified cross-reference mapping resolves without title search`() = runBlocking {
        val anime = SAnime.create().apply {
            title = "Steins;Gate"
            url = "/anime/7702" // AniDB AID 7702
        }

        val page = """
            {
              "data": [ { "id": "86680", "attributes": { "number": 1, "canonicalTitle": "Turning Point" } } ]
            }
        """.trimIndent()

        val call = mockk<Call>()
        every { client.newCall(match { it.url.encodedPath.contains("/anime/5646/episodes") }) } returns call
        every { call.execute() } returns mockOkHttpResponse(200, page)

        val episodes = service.getEpisodeListForAnime(anime)
        assertEquals(1, episodes.size)
        assertEquals(5646L, anime.getKitsuId())
    }

    @Test
    fun `Priority 3 unambiguous high-confidence title match auto-associates and persists`() = runBlocking {
        val anime = SAnime.create().apply {
            title = "Violet Evergarden"
            url = "/anime/unknown-99999"
        }

        val searchResponse = """
            {
              "data": [
                {
                  "id": "12230",
                  "attributes": {
                    "canonicalTitle": "Violet Evergarden",
                    "titles": { "en": "Violet Evergarden" }
                  }
                }
              ]
            }
        """.trimIndent()

        val epResponse = """
            {
              "data": [ { "id": "235467", "attributes": { "number": 1, "canonicalTitle": "I Love You" } } ]
            }
        """.trimIndent()

        val searchCall = mockk<Call>()
        val epCall = mockk<Call>()
        every { client.newCall(match { it.url.encodedPath.endsWith("/anime") }) } returns searchCall
        every { client.newCall(match { it.url.encodedPath.contains("/anime/12230/episodes") }) } returns epCall
        every { searchCall.execute() } returns mockOkHttpResponse(200, searchResponse)
        every { epCall.execute() } returns mockOkHttpResponse(200, epResponse)

        val episodes = service.getEpisodeListForAnime(anime)
        assertEquals(1, episodes.size)
        assertEquals(12230L, anime.getKitsuId())
    }

    @Test
    fun `ambiguous candidates reject automatic selection and throw KitsuAmbiguityException`() {
        val anime = SAnime.create().apply {
            title = "Fullmetal Alchemist"
            url = "/anime/unknown"
        }

        val searchResponse = """
            {
              "data": [
                {
                  "id": "100",
                  "attributes": { "canonicalTitle": "Fullmetal Alchemist (2003)" }
                },
                {
                  "id": "200",
                  "attributes": { "canonicalTitle": "Fullmetal Alchemist: Brotherhood" }
                }
              ]
            }
        """.trimIndent()

        val searchCall = mockk<Call>()
        every { client.newCall(any()) } returns searchCall
        every { searchCall.execute() } returns mockOkHttpResponse(200, searchResponse)

        val ex = assertThrows(KitsuAmbiguityException::class.java) {
            runBlocking {
                service.getEpisodeListForAnime(anime)
            }
        }
        assertTrue(ex.candidateTitles.any { it.contains("Fullmetal Alchemist") })
    }

    @Test
    fun `AnimeKai URL slug ending in digits does not extract AniDB ID or resolve to Aquarian Age`() = runBlocking {
        val anime = SAnime.create().apply {
            title = "Solo Leveling"
            url = "https://animekaitv.to/watch/solo-leveling#8"
        }

        val searchResponse = """
            {
              "data": [
                {
                  "id": "46231",
                  "attributes": {
                    "canonicalTitle": "Ore Dake Level Up na Ken",
                    "titles": { "en": "Solo Leveling" }
                  }
                }
              ]
            }
        """.trimIndent()

        val epResponse = """
            {
              "data": [ { "id": "9991", "attributes": { "number": 1, "canonicalTitle": "I'm Used to It." } } ]
            }
        """.trimIndent()

        val searchCall = mockk<Call>()
        val epCall = mockk<Call>()
        every { client.newCall(match { it.url.encodedPath.endsWith("/anime") }) } returns searchCall
        every { client.newCall(match { it.url.encodedPath.contains("/anime/46231/episodes") }) } returns epCall
        every { searchCall.execute() } returns mockOkHttpResponse(200, searchResponse)
        every { epCall.execute() } returns mockOkHttpResponse(200, epResponse)

        val episodes = service.getEpisodeListForAnime(anime)
        assertEquals(1, episodes.size)
        assertEquals(46231L, anime.getKitsuId())
        assertEquals("kitsu:episode:9991", episodes.first().url)
        assertEquals("I'm Used to It.", episodes.first().name)
    }

    @Test
    fun `Contaminated Kitsu ID 1101 on non-Aquarian anime is discarded and re-resolved`() = runBlocking {
        val anime = SAnime.create().apply {
            title = "Solo Leveling"
            url = "/watch/solo-leveling-0248"
            withKitsuId(1101L) // Contaminated Aquarian Age ID
        }

        val searchResponse = """
            {
              "data": [
                {
                  "id": "46231",
                  "attributes": {
                    "canonicalTitle": "Ore Dake Level Up na Ken",
                    "titles": { "en": "Solo Leveling" }
                  }
                }
              ]
            }
        """.trimIndent()

        val epResponse = """
            {
              "data": [ { "id": "9991", "attributes": { "number": 1, "canonicalTitle": "I'm Used to It." } } ]
            }
        """.trimIndent()

        val searchCall = mockk<Call>()
        val epCall = mockk<Call>()
        every { client.newCall(match { it.url.encodedPath.endsWith("/anime") }) } returns searchCall
        every { client.newCall(match { it.url.encodedPath.contains("/anime/46231/episodes") }) } returns epCall
        every { searchCall.execute() } returns mockOkHttpResponse(200, searchResponse)
        every { epCall.execute() } returns mockOkHttpResponse(200, epResponse)

        val episodes = service.getEpisodeListForAnime(anime)
        assertEquals(1, episodes.size)
        assertEquals(46231L, anime.getKitsuId())
        assertEquals("I'm Used to It.", episodes.first().name)
    }
}
