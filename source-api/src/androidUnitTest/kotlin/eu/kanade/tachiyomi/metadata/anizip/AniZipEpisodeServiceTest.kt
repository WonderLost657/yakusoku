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

package eu.kanade.tachiyomi.metadata.anizip

import eu.kanade.tachiyomi.animesource.model.SEpisode
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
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

class AniZipEpisodeServiceTest {

    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }

    private lateinit var client: OkHttpClient
    private lateinit var service: AniZipEpisodeService

    @BeforeEach
    fun setUp() {
        client = mockk()
        service = AniZipEpisodeService(client, json)
    }

    private fun mockHttpResponse(request: Request, responseCode: Int, responseBody: String): Call {
        val call = mockk<Call>()
        val response = Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(responseCode)
            .message(if (responseCode == 200) "OK" else "Error")
            .body(responseBody.toResponseBody("application/json".toMediaType()))
            .build()
        every { call.execute() } returns response
        return call
    }

    @Test
    fun `scenario 18 - episode metadata is requested using active animes confirmed AniList ID against v1 episodes`() {
        val anilistId = 527 // Pokémon original series AniList ID
        val request = service.episodeListRequest(anilistId)

        assertEquals("https", request.url.scheme)
        assertEquals("api.ani.zip", request.url.host)
        assertEquals("/v1/episodes", request.url.encodedPath)
        assertEquals("527", request.url.queryParameter("anilist_id"))
        assertFalse(
            request.url.encodedPath.contains("mappings"),
            "Must never request /mappings when querying episode metadata",
        )
    }

    @Test
    fun `scenario 10 - cluster indexes cannot be passed as AniList IDs`() {
        // Zero or negative cluster indices (e.g. index 0 in an array/cluster) must be rejected
        val ex1 = assertThrows(IllegalArgumentException::class.java) {
            service.episodeListRequest(0)
        }
        assertTrue(ex1.message!!.contains("Invalid AniList ID"))

        val ex2 = assertThrows(IllegalArgumentException::class.java) {
            service.episodeListRequest(-1)
        }
        assertTrue(ex2.message!!.contains("Invalid AniList ID"))
    }

    @Test
    fun `scenario 11 - provider IDs cannot be passed as AniList IDs`() {
        val providerIdString = "animekai_watch-pokemon-123"
        val parsedId = providerIdString.removePrefix("anilist_").toIntOrNull()
        assertNull(parsedId, "Provider string IDs must not parse as valid AniList integer IDs")

        // Passing non-positive / invalid ID to getEpisodesForAnilistId returns null safely
        runBlocking {
            val result = service.getEpisodesForAnilistId(-100)
            assertNull(result)
        }
    }

    @Test
    fun `scenario 19 - AniZip failure does not prevent opening and falls back gracefully`() {
        val anilistId = 527
        val request = service.episodeListRequest(anilistId)
        val call = mockk<Call>()
        every { call.execute() } throws IOException("Network unreachable")
        every { client.newCall(any()) } returns call

        runBlocking {
            // Must return null gracefully and not throw unhandled exception
            val result = service.getEpisodesForAnilistId(anilistId)
            assertNull(result)
        }
    }

    @Test
    fun `scenario 20 - missing AniZip episode records do not generate fabricated episodes`() {
        val anilistId = 527
        val jsonPayload = """
        {
            "episodes": {
                "1": { "episode": "1", "title": { "en": "I Choose You!" }, "overview": "Ash wakes up late..." },
                "2": { "episode": "2", "title": { "en": "Pokémon Emergency!" }, "overview": "Ash arrives in Viridian..." },
                "4": { "episode": "4", "title": { "en": "Challenge of the Samurai" }, "overview": "Metapod duel..." }
            }
        }
        """.trimIndent()

        val parsedData = service.parseEpisodeData(anilistId, jsonPayload)
        assertEquals(3, parsedData.episodes.size)
        assertFalse(parsedData.episodes.containsKey("3"), "Missing record for episode 3 must remain absent")

        val sourceEpisodes = listOf(
            SEpisode.create().apply {
                episode_number = 1f
                name = "Episode 1"
            },
            SEpisode.create().apply {
                episode_number = 2f
                name = "Episode 2"
            },
            SEpisode.create().apply {
                episode_number = 4f
                name = "Episode 4"
            },
        )

        val enriched = service.enrichEpisodes(sourceEpisodes, parsedData)
        assertEquals(3, enriched.size, "Enrichment must never change the count of existing source episodes")
        assertEquals(listOf(1f, 2f, 4f), enriched.map { it.episode_number })
        assertEquals("I Choose You!", enriched[0].name)
        assertEquals("Pokémon Emergency!", enriched[1].name)
        assertEquals("Challenge of the Samurai", enriched[2].name)
    }

    @Test
    fun `scenario 21 - specials and fractional episode numbering remain intact`() {
        val anilistId = 527
        val jsonPayload = """
        {
            "episodes": {
                "1": { "episode": "1", "title": { "en": "Normal Ep 1" } },
                "6.5": { "episode": "6.5", "title": { "en": "Recap Special 1" } },
                "S1": { "episode": "S1", "title": { "en": "Pikachu Vacation" } },
                "S2": { "episode": "S2", "title": { "en": "Mewtwo Returns" } }
            }
        }
        """.trimIndent()

        val parsedData = service.parseEpisodeData(anilistId, jsonPayload)

        val ep1 = parsedData.episodes["1"]
        assertNotNull(ep1)
        assertEquals(1.0, ep1!!.episodeNumber)
        assertFalse(ep1.isSpecial)

        val epFractional = parsedData.episodes["6.5"]
        assertNotNull(epFractional)
        assertEquals(6.5, epFractional!!.episodeNumber)
        assertFalse(epFractional.isSpecial)

        val special1 = parsedData.episodes["S1"]
        assertNotNull(special1)
        assertEquals(1.0, special1!!.episodeNumber)
        assertTrue(special1.isSpecial)

        val special2 = parsedData.episodes["S2"]
        assertNotNull(special2)
        assertEquals(2.0, special2!!.episodeNumber)
        assertTrue(special2.isSpecial)
    }

    @Test
    fun `scenario 22 - episode metadata cannot leak between two different anime entries`() {
        val pokemonId = 527 // Pokémon original
        val originsId = 20159 // Pokémon Origins

        val pokemonPayload = """
        {
            "episodes": {
                "1": { "episode": "1", "title": { "en": "Pokémon Ep 1: I Choose You!" } }
            }
        }
        """.trimIndent()

        val originsPayload = """
        {
            "episodes": {
                "1": { "episode": "1", "title": { "en": "Origins Ep 1: Red" } }
            }
        }
        """.trimIndent()

        val pokemonReq = service.episodeListRequest(pokemonId)
        val originsReq = service.episodeListRequest(originsId)

        val call1 = mockHttpResponse(pokemonReq, 200, pokemonPayload)
        val call2 = mockHttpResponse(originsReq, 200, originsPayload)

        every { client.newCall(match { it.url.queryParameter("anilist_id") == "527" }) } returns call1
        every { client.newCall(match { it.url.queryParameter("anilist_id") == "20159" }) } returns call2

        runBlocking {
            val dataPokemon = service.getEpisodesForAnilistId(pokemonId)
            val dataOrigins = service.getEpisodesForAnilistId(originsId)

            assertNotNull(dataPokemon)
            assertNotNull(dataOrigins)

            assertEquals("Pokémon Ep 1: I Choose You!", dataPokemon!!.episodes["1"]?.title)
            assertEquals("Origins Ep 1: Red", dataOrigins!!.episodes["1"]?.title)

            // Verify cached responses are strictly isolated by AniList ID
            val cachedPokemon = service.getEpisodesForAnilistId(pokemonId)
            val cachedOrigins = service.getEpisodesForAnilistId(originsId)

            assertEquals("Pokémon Ep 1: I Choose You!", cachedPokemon!!.episodes["1"]?.title)
            assertEquals("Origins Ep 1: Red", cachedOrigins!!.episodes["1"]?.title)
        }
    }
}
