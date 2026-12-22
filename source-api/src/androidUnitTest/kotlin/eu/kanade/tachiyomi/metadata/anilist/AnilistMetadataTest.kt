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

package eu.kanade.tachiyomi.metadata.anilist

import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.network.HttpException
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.Call
import okhttp3.Callback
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

class AnilistMetadataTest {

    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }

    private lateinit var mockClient: OkHttpClient
    private lateinit var service: AnilistMetadataService

    @BeforeEach
    fun setup() {
        mockClient = mockk(relaxed = true)
        service = AnilistMetadataService(
            client = mockClient,
            json = json,
            searchCacheSize = 3,
            detailsCacheSize = 3,
        )
    }

    private fun mockResponse(
        body: String,
        code: Int = 200,
        headers: Map<String, String> = emptyMap(),
    ) {
        every { mockClient.newCall(any()) } answers {
            val req = firstArg<Request>()
            val call = mockk<Call>()
            val builder = Response.Builder()
                .request(req)
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message(if (code in 200..299) "OK" else "Error")
                .body(body.toResponseBody("application/json".toMediaType()))

            headers.forEach { (k, v) -> builder.addHeader(k, v) }
            val response = builder.build()

            every { call.execute() } returns response
            every { call.enqueue(any()) } answers {
                firstArg<Callback>().onResponse(call, response)
            }
            call
        }
    }

    private fun mockNetworkFailure(exception: IOException) {
        every { mockClient.newCall(any()) } answers {
            val call = mockk<Call>()
            every { call.execute() } throws exception
            every { call.enqueue(any()) } answers {
                firstArg<Callback>().onFailure(call, exception)
            }
            call
        }
    }

    // =========================================================================
    // 1. DTO Serialization & Domain Mapping Tests
    // =========================================================================

    @Test
    fun `test GraphQL request serialization with query and variables`() {
        val request = AnilistGraphQLRequest(
            query = "query (\$search: String) { Page { media(search: \$search) { id } } }",
            variables = mapOf("search" to JsonPrimitive("Bleach")),
        )
        val serialized = json.encodeToString(AnilistGraphQLRequest.serializer(), request)
        assertTrue(serialized.contains("Bleach"))
        assertTrue(serialized.contains("variables"))
    }

    @Test
    fun `test Page response parsing with multiple media items`() {
        val response = json.decodeFromString<AnilistPageResponse>(BLEACH_SEARCH_JSON)
        val mediaList = response.data?.Page?.media
        assertNotNull(mediaList)
        assertEquals(2, mediaList!!.size)

        val first = mediaList[0]
        assertEquals(269, first.id)
        assertEquals(269, first.idMal)
        assertEquals("Bleach", first.title?.english)
        assertEquals("BLEACH", first.title?.romaji)
        assertEquals(366, first.episodes)
        assertEquals(2004, first.seasonYear)
        assertEquals("FINISHED", first.status)
        assertEquals(79, first.averageScore)
    }

    @Test
    fun `test Media details response parsing`() {
        val response = json.decodeFromString<AnilistMediaResponse>(BLEACH_DETAILS_JSON)
        val media = response.data?.Media?.toDomain()
        assertNotNull(media)
        assertEquals(269, media!!.id)
        assertEquals("Bleach", media.preferredTitle)
        assertEquals("Bleach", media.englishTitle)
        assertEquals("BLEACH", media.romajiTitle)
        assertEquals(SAnime.COMPLETED, media.status)
        assertEquals(366, media.episodes)
        assertEquals(2004, media.seasonYear)
        assertEquals(
            "https://s4.anilist.co/file/anilistcdn/media/anime/cover/large/bx269-bleach.png",
            media.coverImageUrl,
        )
        assertEquals("https://s4.anilist.co/file/anilistcdn/media/anime/banner/269.jpg", media.bannerImageUrl)
        assertTrue(media.genres.contains("Action"))
        assertTrue(media.synonyms.contains("The Substitute"))
    }

    @Test
    fun `test status mapping covering all AniList states`() {
        val dtoFinished = AnilistMediaDto(id = 1, status = "FINISHED")
        assertEquals(SAnime.COMPLETED, dtoFinished.toDomain().status)

        val dtoReleasing = AnilistMediaDto(id = 2, status = "RELEASING")
        assertEquals(SAnime.ONGOING, dtoReleasing.toDomain().status)

        val dtoUpcoming = AnilistMediaDto(id = 3, status = "NOT_YET_RELEASED")
        assertEquals(SAnime.UPCOMING, dtoUpcoming.toDomain().status)

        val dtoCancelled = AnilistMediaDto(id = 4, status = "CANCELLED")
        assertEquals(SAnime.CANCELLED, dtoCancelled.toDomain().status)

        val dtoHiatus = AnilistMediaDto(id = 5, status = "HIATUS")
        assertEquals(SAnime.ON_HIATUS, dtoHiatus.toDomain().status)

        val dtoUnknown = AnilistMediaDto(id = 6, status = "SOMETHING_ELSE")
        assertEquals(SAnime.UNKNOWN, dtoUnknown.toDomain().status)
    }

    @Test
    fun `test title preference order uses english then romaji then userPreferred then native`() {
        val englishOnly = AnilistMediaDto(id = 1, title = AnilistTitleDto(english = "English Title"))
        assertEquals("English Title", englishOnly.toDomain().preferredTitle)

        val romajiFallback = AnilistMediaDto(
            id = 2,
            title = AnilistTitleDto(romaji = "Romaji Title", native = "Native Title"),
        )
        assertEquals("Romaji Title", romajiFallback.toDomain().preferredTitle)

        val userPreferredFallback = AnilistMediaDto(
            id = 3,
            title = AnilistTitleDto(userPreferred = "Preferred Title", native = "Native Title"),
        )
        assertEquals("Preferred Title", userPreferredFallback.toDomain().preferredTitle)

        val nativeFallback = AnilistMediaDto(
            id = 4,
            title = AnilistTitleDto(native = "Native Title"),
        )
        assertEquals("Native Title", nativeFallback.toDomain().preferredTitle)
    }

    @Test
    fun `test cover image preference order uses extraLarge then large then medium`() {
        val extraLarge = AnilistMediaDto(
            id = 1,
            coverImage = AnilistCoverImageDto(extraLarge = "xl.jpg", large = "l.jpg", medium = "m.jpg"),
        )
        assertEquals("xl.jpg", extraLarge.toDomain().coverImageUrl)

        val largeFallback = AnilistMediaDto(
            id = 2,
            coverImage = AnilistCoverImageDto(large = "l.jpg", medium = "m.jpg"),
        )
        assertEquals("l.jpg", largeFallback.toDomain().coverImageUrl)

        val mediumFallback = AnilistMediaDto(
            id = 3,
            coverImage = AnilistCoverImageDto(medium = "m.jpg"),
        )
        assertEquals("m.jpg", mediumFallback.toDomain().coverImageUrl)
    }

    @Test
    fun `blank artwork variants fall through to usable sources`() {
        val media = AnilistMediaDto(
            id = 1,
            coverImage = AnilistCoverImageDto(extraLarge = " ", large = "large.jpg", medium = "medium.jpg"),
        )
        assertEquals("large.jpg", media.toDomain().coverImageUrl)
        assertEquals(
            "medium.jpg",
            media.copy(
                coverImage = AnilistCoverImageDto(extraLarge = "", large = " ", medium = "medium.jpg"),
            ).toDomain().coverImageUrl,
        )
        assertNull(media.copy(coverImage = AnilistCoverImageDto(extraLarge = "", large = " ")).toDomain().coverImageUrl)
    }

    // =========================================================================
    // 2. AnilistMetadataService Operations & Caching Tests
    // =========================================================================

    @Test
    fun `test searchAnime returns mapped domain media and populates cache`() = runBlocking {
        mockResponse(BLEACH_SEARCH_JSON)

        val results = service.searchAnime("Bleach")
        assertEquals(2, results.size)
        assertEquals("Bleach", results[0].preferredTitle)
        assertEquals(269, results[0].id)

        // Verifying cache hit: second call does not invoke network
        assertTrue(service.isSearchCached("Bleach"))
        assertTrue(service.isMediaCached(269))

        val cachedResults = service.searchAnime("Bleach")
        assertEquals(2, cachedResults.size)
        verify(exactly = 1) { mockClient.newCall(any()) }
    }

    @Test
    fun `test searchAnime with blank query returns empty list without network call`() = runBlocking {
        val results = service.searchAnime("   ")
        assertTrue(results.isEmpty())
        verify(exactly = 0) { mockClient.newCall(any()) }
    }

    @Test
    fun `test getAnimeById returns mapped domain media and populates cache`() = runBlocking {
        mockResponse(BLEACH_DETAILS_JSON)

        val media = service.getAnimeById(269)
        assertNotNull(media)
        assertEquals(269, media!!.id)
        assertEquals("Bleach", media.preferredTitle)
        assertTrue(service.isMediaCached(269))

        val cached = service.getAnimeById(269)
        assertEquals(269, cached!!.id)
        verify(exactly = 1) { mockClient.newCall(any()) }
    }

    @Test
    fun `test clearCache clears both search and details caches`() = runBlocking {
        mockResponse(BLEACH_DETAILS_JSON)

        service.getAnimeById(269)
        assertTrue(service.isMediaCached(269))

        service.clearCache()
        assertFalse(service.isMediaCached(269))
    }

    @Test
    fun `test bounded LRU cache evicts oldest entry upon exceeding capacity`() {
        val cache = SimpleLruCache<Int, String>(maxSize = 2)
        cache.put(1, "one")
        cache.put(2, "two")
        assertEquals(2, cache.size)
        assertEquals("one", cache[1])

        cache.put(3, "three")
        assertEquals(2, cache.size)
        // Since key 1 was accessed, key 2 was the eldest and gets evicted
        assertNull(cache[2])
        assertEquals("one", cache[1])
        assertEquals("three", cache[3])
    }

    // =========================================================================
    // 3. Error Handling & Rate Limiting Tests
    // =========================================================================

    @Test
    fun `test GraphQL error throws AnilistGraphQLException`() {
        mockResponse(GRAPHQL_ERRORS_JSON, code = 200)

        val exception = assertThrows(AnilistGraphQLException::class.java) {
            runBlocking { service.searchAnime("invalid") }
        }
        assertEquals(1, exception.errors.size)
        assertTrue(exception.message!!.contains("Invalid query syntax"))
    }

    @Test
    fun `test HTTP 429 throws AnilistRateLimitException with retryAfterSeconds`() {
        mockResponse(RATE_LIMIT_JSON, code = 429, headers = mapOf("Retry-After" to "60"))

        val exception = assertThrows(AnilistRateLimitException::class.java) {
            runBlocking { service.searchAnime("Bleach") }
        }
        assertEquals(60L, exception.retryAfterSeconds)
        assertTrue(exception.message!!.contains("60"))
    }

    @Test
    fun `test HTTP 500 without GraphQL errors throws HttpException`() {
        mockResponse("Internal Server Error", code = 500)

        val exception = assertThrows(HttpException::class.java) {
            runBlocking { service.searchAnime("Bleach") }
        }
        assertEquals(500, exception.code)
    }

    @Test
    fun `test network failure propagates IOException`() {
        mockNetworkFailure(IOException("Connection timed out"))

        assertThrows(IOException::class.java) {
            runBlocking { service.searchAnime("Bleach") }
        }
    }

    // =========================================================================
    // 4. Safe Matching Helper Tests
    // =========================================================================

    @Test
    fun `test matching returns ExactMatch when single candidate matches normalized title`() {
        val candidate1 = AnilistMedia(
            id = 269,
            idMal = 269,
            preferredTitle = "Bleach",
            romajiTitle = "BLEACH",
            englishTitle = "Bleach",
            nativeTitle = "BLEACH",
            synonyms = emptyList(),
            description = null,
            status = SAnime.COMPLETED,
            episodes = 366,
            seasonYear = 2004,
            coverImageUrl = null,
            bannerImageUrl = null,
            genres = emptyList(),
            format = "TV",
            averageScore = 79,
        )
        val candidate2 = candidate1.copy(
            id = 1544,
            preferredTitle = "Bleach: Memories of Nobody",
            englishTitle = "Bleach the Movie: Memories of Nobody",
            romajiTitle = "Bleach: Memories of Nobody",
            nativeTitle = "劇場版 BLEACH MEMORIES OF NOBODY",
        )

        val result = AnilistMatchingHelper.findBestMatch("bleach", listOf(candidate1, candidate2))
        assertTrue(result is AnilistMatchResult.ExactMatch)
        assertEquals(269, (result as AnilistMatchResult.ExactMatch).media.id)
    }

    @Test
    fun `test matching ignores punctuation, casing, and whitespace in ExactMatch`() {
        val candidate = AnilistMedia(
            id = 100,
            idMal = null,
            preferredTitle = "Steins;Gate",
            romajiTitle = "Steins;Gate",
            englishTitle = "Steins;Gate",
            nativeTitle = null,
            synonyms = emptyList(),
            description = null,
            status = SAnime.COMPLETED,
            episodes = 24,
            seasonYear = 2011,
            coverImageUrl = null,
            bannerImageUrl = null,
            genres = emptyList(),
            format = "TV",
            averageScore = 90,
        )

        val result = AnilistMatchingHelper.findBestMatch("  steins gate!  ", listOf(candidate))
        assertTrue(result is AnilistMatchResult.ExactMatch)
        assertEquals(100, (result as AnilistMatchResult.ExactMatch).media.id)
    }

    @Test
    fun `test matching matches on candidate synonym`() {
        val candidate = AnilistMedia(
            id = 200,
            idMal = null,
            preferredTitle = "Attack on Titan",
            romajiTitle = "Shingeki no Kyojin",
            englishTitle = "Attack on Titan",
            nativeTitle = "進撃の巨人",
            synonyms = listOf("SnK", "AoT"),
            description = null,
            status = SAnime.COMPLETED,
            episodes = 25,
            seasonYear = 2013,
            coverImageUrl = null,
            bannerImageUrl = null,
            genres = emptyList(),
            format = "TV",
            averageScore = 85,
        )

        val result = AnilistMatchingHelper.findBestMatch("snk", listOf(candidate))
        assertTrue(result is AnilistMatchResult.ExactMatch)
        assertEquals(200, (result as AnilistMatchResult.ExactMatch).media.id)
    }

    @Test
    fun `test matching returns Ambiguous when multiple candidates match same title`() {
        val c1 = AnilistMedia(
            id = 1,
            idMal = null,
            preferredTitle = "Fullmetal Alchemist",
            romajiTitle = "Fullmetal Alchemist",
            englishTitle = "Fullmetal Alchemist",
            nativeTitle = null,
            synonyms = emptyList(),
            description = null,
            status = SAnime.COMPLETED,
            episodes = 51,
            seasonYear = 2003,
            coverImageUrl = null,
            bannerImageUrl = null,
            genres = emptyList(),
            format = "TV",
            averageScore = 80,
        )
        val c2 = c1.copy(id = 2, seasonYear = 2009)

        val result = AnilistMatchingHelper.findBestMatch("Fullmetal Alchemist", listOf(c1, c2))
        assertTrue(result is AnilistMatchResult.Ambiguous)
        assertEquals(2, (result as AnilistMatchResult.Ambiguous).candidates.size)
    }

    @Test
    fun `test matching returns Ambiguous when no candidate has exact title match`() {
        val candidate = AnilistMedia(
            id = 269,
            idMal = 269,
            preferredTitle = "Bleach",
            romajiTitle = "BLEACH",
            englishTitle = "Bleach",
            nativeTitle = null,
            synonyms = emptyList(),
            description = null,
            status = SAnime.COMPLETED,
            episodes = 366,
            seasonYear = 2004,
            coverImageUrl = null,
            bannerImageUrl = null,
            genres = emptyList(),
            format = "TV",
            averageScore = 79,
        )

        val result = AnilistMatchingHelper.findBestMatch("Bleach Thousand Year Blood War", listOf(candidate))
        assertTrue(result is AnilistMatchResult.Ambiguous)
        assertEquals(1, (result as AnilistMatchResult.Ambiguous).candidates.size)
    }

    @Test
    fun `test matching returns NoMatch when candidates list is empty`() {
        val result = AnilistMatchingHelper.findBestMatch("Naruto", emptyList())
        assertTrue(result is AnilistMatchResult.NoMatch)
    }

    @Test
    fun `test matching returns NoMatch when candidates exist but none has title evidence or similarity`() {
        val candidate = AnilistMedia(
            id = 269,
            idMal = 269,
            preferredTitle = "Bleach",
            romajiTitle = "BLEACH",
            englishTitle = "Bleach",
            nativeTitle = null,
            synonyms = emptyList(),
            description = null,
            status = SAnime.COMPLETED,
            episodes = 366,
            seasonYear = 2004,
            coverImageUrl = null,
            bannerImageUrl = null,
            genres = emptyList(),
            format = "TV",
            averageScore = 79,
        )

        // Query completely unrelated to Bleach
        val result = AnilistMatchingHelper.findBestMatch("Naruto Shippuuden", listOf(candidate))
        assertTrue(result is AnilistMatchResult.NoMatch)
    }

    @Test
    fun `test matching filters out irrelevant candidates in Ambiguous results`() {
        val relevantCandidate = AnilistMedia(
            id = 1544,
            idMal = 1544,
            preferredTitle = "Bleach: Memories of Nobody",
            romajiTitle = "Bleach: Memories of Nobody",
            englishTitle = "Bleach the Movie: Memories of Nobody",
            nativeTitle = null,
            synonyms = emptyList(),
            description = null,
            status = SAnime.COMPLETED,
            episodes = 1,
            seasonYear = 2006,
            coverImageUrl = null,
            bannerImageUrl = null,
            genres = emptyList(),
            format = "MOVIE",
            averageScore = 73,
        )
        val irrelevantCandidate = AnilistMedia(
            id = 9999,
            idMal = 9999,
            preferredTitle = "Cowboy Bebop",
            romajiTitle = "Cowboy Bebop",
            englishTitle = "Cowboy Bebop",
            nativeTitle = null,
            synonyms = emptyList(),
            description = null,
            status = SAnime.COMPLETED,
            episodes = 26,
            seasonYear = 1998,
            coverImageUrl = null,
            bannerImageUrl = null,
            genres = emptyList(),
            format = "TV",
            averageScore = 89,
        )

        val result = AnilistMatchingHelper.findBestMatch("Bleach", listOf(relevantCandidate, irrelevantCandidate))
        assertTrue(result is AnilistMatchResult.Ambiguous)
        val ambiguous = result as AnilistMatchResult.Ambiguous
        assertEquals(1, ambiguous.candidates.size)
        assertEquals(1544, ambiguous.candidates[0].id)
    }

    // =========================================================================
    // 5. Memo Extensions Tests
    // =========================================================================

    @Test
    fun `test JsonObject withAnilistId sets id and preserves existing keys`() {
        val initial = JsonObject(
            mapOf(
                "anidb.id" to JsonPrimitive(1234),
                "custom_key" to JsonPrimitive("preserved_value"),
            ),
        )

        val updated = initial.withAnilistId(9876)
        assertEquals(9876, updated.getAnilistId())
        assertEquals(JsonPrimitive(1234), updated["anidb.id"])
        assertEquals(JsonPrimitive("preserved_value"), updated["custom_key"])
        assertEquals(JsonPrimitive(9876), updated[ANILIST_ID_KEY])
    }

    @Test
    fun `test JsonObject getAnilistId returns null when missing or non-integer`() {
        val empty = JsonObject(emptyMap())
        assertNull(empty.getAnilistId())

        val invalid = JsonObject(mapOf(ANILIST_ID_KEY to JsonPrimitive("not_a_number")))
        assertNull(invalid.getAnilistId())
    }

    @Test
    fun `test SAnime withAnilistId sets id and getAnilistId retrieves it`() {
        val anime = SAnime.create()
        anime.memo = JsonObject(mapOf("anidb.id" to JsonPrimitive(42)))

        anime.withAnilistId(269)
        assertEquals(269, anime.getAnilistId())
        assertEquals(JsonPrimitive(42), anime.memo["anidb.id"])
    }

    // =========================================================================
    // 6. Curated Anime & Schedule Tests
    // =========================================================================

    @Test
    fun `test getCuratedAnime returns mapped domain media and populates cache`() = runBlocking {
        mockResponse(BLEACH_SEARCH_JSON)

        val curated = service.getCuratedAnime(sort = listOf("TRENDING_DESC"), page = 1, perPage = 10)

        assertEquals(2, curated.size)
        assertEquals(269, curated[0].id)
        assertEquals("Bleach", curated[0].preferredTitle)

        // Subsequent call should hit cache without network request
        val cached = service.getCuratedAnime(sort = listOf("TRENDING_DESC"), page = 1, perPage = 10)
        assertEquals(2, cached.size)
        verify(exactly = 1) { mockClient.newCall(any()) }
    }

    @Test
    fun `test getAiringSchedule returns mapped airing episodes with countdown and media`() = runBlocking {
        mockResponse(AIRING_SCHEDULE_JSON)

        val schedules = service.getAiringSchedule(airingAtGreater = 1729900000, airingAtLesser = 1730000000)

        assertEquals(1, schedules.size)
        val item = schedules[0]
        assertEquals(1001, item.id)
        assertEquals(5, item.episode)
        assertEquals(1729958400L, item.airingAtEpoch)
        assertEquals(3600L, item.timeUntilAiringSeconds)
        assertEquals(269, item.media.id)
        assertEquals("Bleach", item.media.preferredTitle)
    }

    @Test
    fun `test getAiringSchedule with empty airingSchedules returns empty list`() = runBlocking {
        mockResponse("""{"data":{"Page":{"airingSchedules":[]}}}""")

        val schedules = service.getAiringSchedule(airingAtGreater = 0, airingAtLesser = 100)
        assertTrue(schedules.isEmpty())
    }

    @Test
    fun `test GraphQL media details with v2 relations and startDate parses correctly`() {
        val jsonPayload = """
        {
          "data": {
            "Media": {
              "id": 16498,
              "title": { "romaji": "Shingeki no Kyojin", "english": "Attack on Titan" },
              "format": "TV",
              "status": "FINISHED",
              "episodes": 25,
              "seasonYear": 2013,
              "startDate": { "year": 2013, "month": 4, "day": 7 },
              "relations": {
                "edges": [
                  {
                    "relationType": "SEQUEL",
                    "node": {
                      "id": 20958,
                      "format": "TV",
                      "status": "FINISHED",
                      "episodes": 12,
                      "startDate": { "year": 2017, "month": 4, "day": 1 },
                      "title": { "english": "Attack on Titan Season 2", "romaji": "Shingeki no Kyojin Season 2" },
                      "coverImage": { "extraLarge": "https://example.com/s2.jpg" },
                      "bannerImage": "https://example.com/s2_banner.jpg"
                    }
                  },
                  {
                    "relationType": "SIDE_STORY",
                    "node": {
                      "id": 99999,
                      "format": "OVA",
                      "status": "FINISHED",
                      "episodes": 1,
                      "title": { "english": "Ilse's Notebook" }
                    }
                  }
                ]
              }
            }
          }
        }
        """.trimIndent()

        val response = json.decodeFromString<AnilistMediaResponse>(jsonPayload)
        val media = response.data?.Media?.toDomain()
        assertNotNull(media)
        assertEquals(16498, media!!.id)
        assertEquals(2013, media.startDate?.year)
        assertEquals(4, media.startDate?.month)
        assertEquals(7, media.startDate?.day)

        assertEquals(2, media.relations.size)
        val sequel = media.relations[0]
        assertEquals(20958, sequel.id)
        assertEquals("SEQUEL", sequel.relationType)
        assertEquals("TV", sequel.format)
        assertEquals("Attack on Titan Season 2", sequel.title)
        assertEquals(SAnime.COMPLETED, sequel.status)
        assertEquals(12, sequel.episodes)
        assertEquals(2017, sequel.startDate?.year)
        assertEquals("https://example.com/s2.jpg", sequel.coverImageUrl)
        assertEquals("https://example.com/s2_banner.jpg", sequel.bannerImageUrl)

        val sideStory = media.relations[1]
        assertEquals(99999, sideStory.id)
        assertEquals("SIDE_STORY", sideStory.relationType)
        assertEquals("OVA", sideStory.format)
        assertNull(sideStory.startDate)
    }

    @Test
    fun `partial catalog response cannot overwrite verified franchise details`() = runBlocking {
        mockResponse(
            """{"data":{"Media":{"id":269,"title":{"english":"Bleach"},"format":"TV","relations":{"edges":[{"relationType":"SEQUEL","node":{"id":1544,"title":{"english":"Bleach sequel"},"format":"TV"}}]}}}}""",
        )
        assertEquals(1, service.getAnimeById(269)!!.relations.size)
        mockResponse(BLEACH_SEARCH_JSON)
        service.getCuratedAnime()
        assertEquals(1, service.getAnimeById(269)!!.relations.size)
        verify(exactly = 2) { mockClient.newCall(any()) }
    }

    @Test
    fun `catalog cache does not prevent a later complete identity lookup`() = runBlocking {
        mockResponse(BLEACH_SEARCH_JSON)
        service.getCuratedAnime()
        assertFalse(service.isMediaCached(269))
        mockResponse(BLEACH_DETAILS_JSON)
        assertEquals(269, service.getAnimeById(269)!!.id)
        verify(exactly = 2) { mockClient.newCall(any()) }
    }

    @Test
    fun `manga explore queries MediaType MANGA excludes novels and preserves unknown counts`() = runBlocking {
        val payload = """
        {
          "data": {
            "Page": {
              "media": [
                {
                  "id": 30002,
                  "type": "MANGA",
                  "format": "MANGA",
                  "countryOfOrigin": "JP",
                  "status": "HIATUS",
                  "chapters": 374,
                  "volumes": 42,
                  "popularity": 250000,
                  "trending": 45,
                  "isAdult": false,
                  "averageScore": 93,
                  "genres": ["Action", "Adventure", "Dark Fantasy"],
                  "tags": [
                    {"name": "Swordplay", "category": "Theme", "rank": 90, "isGeneralSpoiler": false, "isMediaSpoiler": false, "isAdult": false},
                    {"name": "Spoiler Plot", "category": "Theme", "rank": 50, "isGeneralSpoiler": false, "isMediaSpoiler": true, "isAdult": false}
                  ],
                  "staff": {
                    "edges": [
                      {"role": "Story & Art", "node": {"id": 1868, "name": {"full": "Kentaro Miura"}}}
                    ]
                  },
                  "title": {"romaji": "Berserk", "english": "Berserk", "native": "ベルセルク"}
                },
                {
                  "id": 105398,
                  "type": "MANGA",
                  "format": "MANGA",
                  "countryOfOrigin": "KR",
                  "status": "FINISHED",
                  "chapters": 200,
                  "isAdult": false,
                  "title": {"romaji": "Na Honjaman Level Up", "english": "Solo Leveling"}
                },
                {
                  "id": 99001,
                  "type": "MANGA",
                  "format": "NOVEL",
                  "countryOfOrigin": "JP",
                  "isAdult": false,
                  "title": {"english": "Excluded Novel Entry"}
                },
                {
                  "id": 99002,
                  "type": "MANGA",
                  "format": "MANGA",
                  "countryOfOrigin": "CN",
                  "status": "RELEASING",
                  "isAdult": false,
                  "title": {"english": "Manhua Unknown Counts"}
                },
                {
                  "id": 99003,
                  "type": "MANGA",
                  "format": "MANGA",
                  "isAdult": true,
                  "title": {"english": "Blocked Adult Entry"}
                }
              ]
            }
          }
        }
        """.trimIndent()
        mockResponse(payload)

        val results = service.getExploreManga(
            sort = listOf("TRENDING_DESC"),
            genre = "Action",
            status = "RELEASING",
            countryOfOrigin = "KR",
        )
        // Novel and adult entries filtered out even if upstream payload returns them; unknown counts preserved as null.
        assertEquals(3, results.size)
        val berserk = results[0]
        assertEquals("MANGA", berserk.type)
        assertEquals(MangaRegionalClassification.MANGA, berserk.regionalClassification())
        assertEquals(374, berserk.chapters)
        assertEquals(42, berserk.volumes)
        assertEquals("Kentaro Miura", berserk.staff.single().name)
        assertEquals(listOf("Swordplay"), berserk.tags.map { it.name })

        val soloLeveling = results[1]
        assertEquals(MangaRegionalClassification.MANHWA, soloLeveling.regionalClassification())
        assertNull(soloLeveling.volumes)

        val manhua = results[2]
        assertEquals(MangaRegionalClassification.MANHUA, manhua.regionalClassification())
        assertNull(manhua.chapters)
        assertNull(manhua.volumes)

        val unclassified = berserk.copy(countryOfOrigin = null, format = "ONE_SHOT")
        assertEquals(MangaRegionalClassification.UNCLASSIFIED, unclassified.regionalClassification())

        // Cached second call does not hit network again.
        val cached = service.getExploreManga(
            sort = listOf("TRENDING_DESC"),
            genre = "Action",
            status = "RELEASING",
            countryOfOrigin = "KR",
        )
        assertEquals(results, cached)
        verify(exactly = 1) { mockClient.newCall(any()) }
    }

    @Test
    fun `searchManga and getMangaById keep separate cache from anime and block adult details`() = runBlocking {
        mockResponse(
            """{"data":{"Page":{"media":[{"id":269,"type":"MANGA","format":"MANGA","countryOfOrigin":"JP","chapters":686,"isAdult":false,"title":{"english":"Bleach Manga"}}]}}}""",
        )
        val found = service.searchManga("Bleach")
        assertEquals(1, found.size)
        assertTrue(service.isMangaSearchCached("Bleach"))
        assertTrue(service.isMangaCached(269))
        // Anime cache must remain independent.
        assertFalse(service.isMediaCached(269))

        mockResponse(
            """{"data":{"Media":{"id":8888,"type":"MANGA","isAdult":true,"title":{"english":"Adult Work"}}}}""",
        )
        assertNull(service.getMangaById(8888, includeAdult = false))
    }

    companion object {
        private const val BLEACH_SEARCH_JSON = """
{
  "data": {
    "Page": {
      "media": [
        {
          "id": 269,
          "idMal": 269,
          "title": {
            "romaji": "BLEACH",
            "english": "Bleach",
            "native": "BLEACH",
            "userPreferred": "BLEACH"
          },
          "synonyms": ["The Substitute"],
          "description": "Ichigo Kurosaki is a high schooler...",
          "status": "FINISHED",
          "episodes": 366,
          "seasonYear": 2004,
          "coverImage": {
            "extraLarge": "https://s4.anilist.co/file/anilistcdn/media/anime/cover/large/bx269-bleach.png",
            "large": "https://s4.anilist.co/file/anilistcdn/media/anime/cover/medium/bx269-bleach.png",
            "medium": "https://s4.anilist.co/file/anilistcdn/media/anime/cover/small/bx269-bleach.png"
          },
          "bannerImage": "https://s4.anilist.co/file/anilistcdn/media/anime/banner/269.jpg",
          "genres": ["Action", "Adventure", "Supernatural"],
          "format": "TV",
          "averageScore": 79
        },
        {
          "id": 1544,
          "idMal": 1544,
          "title": {
            "romaji": "Bleach: Memories of Nobody",
            "english": "Bleach the Movie: Memories of Nobody",
            "native": "劇場版 BLEACH MEMORIES OF NOBODY",
            "userPreferred": "Bleach: Memories of Nobody"
          },
          "synonyms": [],
          "description": "In Karakura Town, unidentifiable spirits...",
          "status": "FINISHED",
          "episodes": 1,
          "seasonYear": 2006,
          "coverImage": {
            "extraLarge": "https://s4.anilist.co/file/anilistcdn/media/anime/cover/large/bx1544.png",
            "large": null,
            "medium": null
          },
          "bannerImage": null,
          "genres": ["Action", "Adventure"],
          "format": "MOVIE",
          "averageScore": 73
        }
      ]
    }
  }
}
"""

        private const val BLEACH_DETAILS_JSON = """
{
  "data": {
    "Media": {
      "id": 269,
      "idMal": 269,
      "title": {
        "romaji": "BLEACH",
        "english": "Bleach",
        "native": "BLEACH",
        "userPreferred": "BLEACH"
      },
      "synonyms": ["The Substitute"],
      "description": "Ichigo Kurosaki is a high schooler...",
      "status": "FINISHED",
      "episodes": 366,
      "seasonYear": 2004,
      "coverImage": {
        "extraLarge": "https://s4.anilist.co/file/anilistcdn/media/anime/cover/large/bx269-bleach.png",
        "large": "https://s4.anilist.co/file/anilistcdn/media/anime/cover/medium/bx269-bleach.png",
        "medium": "https://s4.anilist.co/file/anilistcdn/media/anime/cover/small/bx269-bleach.png"
      },
      "bannerImage": "https://s4.anilist.co/file/anilistcdn/media/anime/banner/269.jpg",
      "genres": ["Action", "Adventure", "Supernatural"],
      "format": "TV",
      "averageScore": 79
    }
  }
}
"""

        private const val GRAPHQL_ERRORS_JSON = """
{
  "errors": [
    {
      "message": "Invalid query syntax near variable",
      "status": 400
    }
  ]
}
"""

        private const val RATE_LIMIT_JSON = """
{
  "errors": [
    {
      "message": "Too Many Requests.",
      "status": 429
    }
  ]
}
"""

        private const val AIRING_SCHEDULE_JSON = """
{
  "data": {
    "Page": {
      "airingSchedules": [
        {
          "id": 1001,
          "airingAt": 1729958400,
          "timeUntilAiring": 3600,
          "episode": 5,
          "media": {
            "id": 269,
            "idMal": 269,
            "title": {
              "romaji": "BLEACH",
              "english": "Bleach",
              "native": "BLEACH",
              "userPreferred": "BLEACH"
            },
            "synonyms": [],
            "description": "Ichigo Kurosaki...",
            "status": "RELEASING",
            "episodes": 366,
            "seasonYear": 2004,
            "coverImage": {
              "extraLarge": "https://s4.anilist.co/file/anilistcdn/media/anime/cover/large/bx269-bleach.png",
              "large": "https://s4.anilist.co/file/anilistcdn/media/anime/cover/medium/bx269-bleach.png",
              "medium": "https://s4.anilist.co/file/anilistcdn/media/anime/cover/small/bx269-bleach.png"
            },
            "bannerImage": "https://s4.anilist.co/file/anilistcdn/media/anime/banner/269.jpg",
            "genres": ["Action"],
            "format": "TV",
            "averageScore": 79
          }
        }
      ]
    }
  }
}
"""
    }
}
