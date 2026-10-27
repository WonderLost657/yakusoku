/*
 * Copyright 2024-2026 Yuzono / Aniyomi Contributors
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

package eu.kanade.tachiyomi.animesource.builtin.anidb

import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.animesource.model.SAnime
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Headers
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.io.IOException

class AniDbCatalogTest {

    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }

    private lateinit var mockClient: OkHttpClient
    private lateinit var catalogService: AniDbCatalogService
    private lateinit var source: AniDbSource

    @BeforeEach
    fun setup() {
        mockClient = mockk(relaxed = true)
        catalogService = AniDbCatalogService(
            client = mockClient,
            json = json,
            baseUrl = AniDbCatalogService.DEFAULT_BASE_URL,
            headers = Headers.Builder().build(),
        )
        source = AniDbSource(client = mockClient, json = json)
    }

    private fun mockOkHttpResponse(urlSubstring: String, responseBody: String, code: Int = 200) {
        every { mockClient.newCall(match { it.url.toString().contains(urlSubstring) }) } answers {
            val req = firstArg<Request>()
            val call = mockk<Call>()
            val response = Response.Builder()
                .request(req)
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message(if (code == 200) "OK" else "Error")
                .body(responseBody.toResponseBody("application/json".toMediaType()))
                .build()

            every { call.execute() } returns response
            every { call.enqueue(any()) } answers {
                val callback = firstArg<Callback>()
                if (code in 200..299) {
                    callback.onResponse(call, response)
                } else {
                    callback.onFailure(call, IOException("HTTP error $code"))
                }
            }
            call
        }
    }

    private fun mockOkHttpFailure(urlSubstring: String, exception: IOException) {
        every { mockClient.newCall(match { it.url.toString().contains(urlSubstring) }) } answers {
            val call = mockk<Call>()
            every { call.execute() } throws exception
            every { call.enqueue(any()) } answers {
                firstArg<Callback>().onFailure(call, exception)
            }
            call
        }
    }

    // =========================================================================
    // 1. DTO Parsing Tests
    // =========================================================================

    @Test
    fun `test HomeDto parsing with sections and post items`() {
        val payload = """
            {
                "sections": [
                    {
                        "name": "Most Popular",
                        "posts": [
                            {"id": 1001},
                            {"id": 1002}
                        ]
                    },
                    {
                        "name": "Trending",
                        "posts": [
                            {"id": 2001}
                        ]
                    }
                ]
            }
        """.trimIndent()

        val homeDto = json.decodeFromString<HomeDto>(payload)
        assertEquals(2, homeDto.sections.size)
        assertEquals("Most Popular", homeDto.sections[0].name)
        assertEquals(2, homeDto.sections[0].posts.size)
        assertEquals(1001L, homeDto.sections[0].posts[0].id)
    }

    @Test
    fun `test PostListDto parsing for latest updates and search`() {
        val payload = """
            {
                "posts": [
                    {"id": 5001},
                    {"id": 5002},
                    {"id": 5003}
                ]
            }
        """.trimIndent()

        val postListDto = json.decodeFromString<PostListDto>(payload)
        assertEquals(3, postListDto.posts.size)
        assertEquals(5001L, postListDto.posts[0].id)
    }

    @Test
    fun `test PostDto parsing and toSAnime conversion`() {
        val payload = """
            {
                "id": 1000000042,
                "title": "Frieren: Beyond Journey's End",
                "type": "TV",
                "poster": "https://img.anidb.app/poster/42.jpg",
                "overview": "An elf mage embarks on a journey of discovery.",
                "status": "Finished Airing",
                "runtime": "24 min",
                "premiered": "Fall 2023",
                "age": "PG-13",
                "score": "9.3",
                "genres": "Adventure, Drama, Fantasy"
            }
        """.trimIndent()

        val postDto = json.decodeFromString<PostDto>(payload)
        assertEquals(1000000042L, postDto.id)
        assertEquals("Frieren: Beyond Journey's End", postDto.title)

        val anime = postDto.toSAnime()
        assertEquals("1000000042", anime.url)
        assertEquals("Frieren: Beyond Journey's End", anime.title)
        assertEquals("https://img.anidb.app/poster/42.jpg", anime.thumbnail_url)
        assertEquals("Adventure, Drama, Fantasy", anime.genre)
        assertEquals(SAnime.COMPLETED, anime.status)

        // Description should include formatted stars, synopsis, and metadata tags
        val desc = anime.description.orEmpty()
        assertTrue(desc.contains("★"), "Description should contain rating stars: $desc")
        assertTrue(desc.contains("9.3"), "Description should contain raw score")
        assertTrue(desc.contains("An elf mage embarks on a journey"), "Description should contain synopsis")
        assertTrue(desc.contains("**Type:** TV"), "Description should contain Type")
        assertTrue(desc.contains("**Season:** Fall 2023"), "Description should contain Season")
        assertTrue(desc.contains("**Duration:** 24 min"), "Description should contain Duration")
        assertTrue(desc.contains("**Rating:** PG-13"), "Description should contain Age Rating")
    }

    @Test
    fun `test PostDto status parsing for ongoing and unknown`() {
        val ongoingJson = """{"id": 1, "title": "Ongoing Anime", "status": "Currently Airing"}"""
        val ongoingAnime = json.decodeFromString<PostDto>(ongoingJson).toSAnime()
        assertEquals(SAnime.ONGOING, ongoingAnime.status)

        val unknownJson = """{"id": 2, "title": "Unknown Anime", "status": "Not Yet Aired"}"""
        val unknownAnime = json.decodeFromString<PostDto>(unknownJson).toSAnime()
        assertEquals(SAnime.UNKNOWN, unknownAnime.status)
    }

    // =========================================================================
    // 2. Filter Construction Tests
    // =========================================================================

    @Test
    fun `test filter list entries and defaults`() {
        val filters = source.getFilterList()
        val sectionFilter = filters.filterIsInstance<AniDbFilters.SectionFilter>().first()
        val genreFilter = filters.filterIsInstance<AniDbFilters.GenreFilter>().first()
        val themeFilter = filters.filterIsInstance<AniDbFilters.ThemeFilter>().first()

        assertTrue(sectionFilter.isDefault())
        assertEquals("", sectionFilter.toUriPart())

        assertTrue(genreFilter.isDefault())
        assertEquals("", genreFilter.toUriPart())

        assertTrue(themeFilter.isDefault())
        assertEquals("", themeFilter.toUriPart())
    }

    @Test
    fun `test searchAnimeRequest URL construction for text query`() {
        val filters = source.getFilterList()
        val req = catalogService.searchAnimeRequest(page = 1, query = "attack on titan", filters = filters)

        val url = req.url.toString()
        assertTrue(url.contains("/api/search"))
        assertTrue(url.contains("query=attack+on+titan") || url.contains("query=attack%20on%20titan"))
        assertTrue(url.contains("page=1"))
    }

    @Test
    fun `test searchAnimeRequest URL construction for genre filter`() {
        val filters = source.getFilterList()
        val genreFilter = filters.filterIsInstance<AniDbFilters.GenreFilter>().first()
        // Index 1 is Action (id = 1)
        genreFilter.state = 1

        val req = catalogService.searchAnimeRequest(page = 2, query = "", filters = filters)
        val url = req.url.toString()
        assertTrue(url.contains("/api/category?id=1&page=2"), "Expected category URL but got: $url")
    }

    @Test
    fun `test searchAnimeRequest URL construction for theme filter`() {
        val filters = source.getFilterList()
        val themeFilter = filters.filterIsInstance<AniDbFilters.ThemeFilter>().first()
        // Index 18 is Isekai (id = 90000)
        themeFilter.state = 18

        val req = catalogService.searchAnimeRequest(page = 3, query = "", filters = filters)
        val url = req.url.toString()
        assertTrue(url.contains("/api/category?id=90000&page=3"), "Expected theme URL but got: $url")
    }

    @Test
    fun `test searchAnimeRequest fallback to latest when no filters active`() {
        val filters = source.getFilterList()
        val req = catalogService.searchAnimeRequest(page = 1, query = "", filters = filters)
        val url = req.url.toString()
        assertTrue(url.contains("/api/latest?page=1"), "Expected latest URL fallback: $url")
    }

    // =========================================================================
    // 3. Empty Results & Edge Cases
    // =========================================================================

    @Test
    fun `test empty HomeDto sections returns empty page`() = runBlocking {
        mockOkHttpResponse("/api/home", """{"sections": []}""")
        val page = catalogService.getPopularAnime(1)

        assertTrue(page.animes.isEmpty())
        assertFalse(page.hasNextPage)
    }

    @Test
    fun `test section not found returns empty page`() = runBlocking {
        mockOkHttpResponse(
            "/api/home",
            """{"sections": [{"name": "Different Section", "posts": [{"id": 101}]}]}""",
        )
        val page = catalogService.getSectionAnime("NonExistentSection")

        assertTrue(page.animes.isEmpty())
        assertFalse(page.hasNextPage)
    }

    @Test
    fun `test empty latest updates returns empty page`() = runBlocking {
        mockOkHttpResponse("/api/latest", """{"posts": []}""")
        val page = catalogService.getLatestUpdates(1)

        assertTrue(page.animes.isEmpty())
        assertFalse(page.hasNextPage)
    }

    @Test
    fun `test post ID normalization with old slug format and direct ID`() {
        with(catalogService) {
            assertEquals(1000000042L, "1000000042".toPostId())
            assertEquals(1000000042L, "/anime/frieren-42".toPostId())
            assertEquals(1000000042L, "/anime/frieren-42/".toPostId())
        }
    }

    // =========================================================================
    // 4. Malformed Responses
    // =========================================================================

    @Test
    fun `test malformed JSON throws SerializationException`() {
        assertThrows(SerializationException::class.java) {
            json.decodeFromString<HomeDto>("{ malformed json }")
        }

        assertThrows(SerializationException::class.java) {
            json.decodeFromString<PostDto>("""{"id": "not-a-number", "title": "Test"}""")
        }
    }

    @Test
    fun `test invalid anime URL throws IllegalArgumentException`() {
        with(catalogService) {
            assertThrows(IllegalArgumentException::class.java) {
                "invalid-url-without-id".toPostId()
            }
        }
    }

    // =========================================================================
    // 5. Network Failures & Integration Mocking
    // =========================================================================

    @Test
    fun `test network failure propagates IOException`() {
        mockOkHttpFailure("/api/home", IOException("Connection timeout"))

        assertThrows(IOException::class.java) {
            runBlocking {
                catalogService.getPopularAnime(1)
            }
        }
    }

    @Test
    fun `test full popular anime flow with post resolution and LRU caching`() = runBlocking {
        mockOkHttpResponse(
            "/api/home",
            """
            {
                "sections": [
                    {
                        "name": "Most Popular",
                        "posts": [
                            {"id": 1000000010},
                            {"id": 1000000020}
                        ]
                    }
                ]
            }
            """.trimIndent(),
        )

        mockOkHttpResponse(
            "/api/post?id=1000000010",
            """{"id": 1000000010, "title": "Anime Ten", "status": "Finished Airing"}""",
        )
        mockOkHttpResponse(
            "/api/post?id=1000000020",
            """{"id": 1000000020, "title": "Anime Twenty", "status": "Currently Airing"}""",
        )

        val page = source.getPopularAnime(1)
        assertEquals(2, page.animes.size)
        assertEquals("Anime Ten", page.animes[0].title)
        assertEquals(SAnime.COMPLETED, page.animes[0].status)
        assertEquals("Anime Twenty", page.animes[1].title)
        assertEquals(SAnime.ONGOING, page.animes[1].status)

        // Cache test: calling fetchPost again should return cached result without new network call
        val cachedPost = catalogService.fetchPost(1000000010L)
        assertEquals("Anime Ten", cachedPost.title)
    }

    @Test
    fun `test getHomeFeed parses featured and resolves sections with deduplicated caching`() = runBlocking {
        mockOkHttpResponse(
            "/api/home",
            """
            {
                "featured": {
                    "id": 1000004979,
                    "title": "Featured JoJo",
                    "status": "Currently Airing",
                    "poster": "https://example.com/jojo.jpg"
                },
                "sections": [
                    {
                        "name": "Spotlight",
                        "posts": [
                            {"id": 1000004979},
                            {"id": 1000006378}
                        ]
                    },
                    {
                        "name": "Trending",
                        "posts": [
                            {"id": 1000006378}
                        ]
                    },
                    {
                        "name": "Most Popular",
                        "posts": [
                            {"id": 1000004979}
                        ]
                    },
                    {
                        "name": "Top Airing",
                        "posts": [
                            {"id": 1000006550}
                        ]
                    }
                ]
            }
            """.trimIndent(),
        )

        mockOkHttpResponse(
            "/api/post?id=1000006378",
            """{"id": 1000006378, "title": "Bleach TYBW", "status": "Currently Airing"}""",
        )
        mockOkHttpResponse(
            "/api/post?id=1000006550",
            """{"id": 1000006550, "title": "Chainsaw Man", "status": "Finished Airing"}""",
        )

        val feed = source.getHomeFeed(limitPerSection = 5)

        assertNotNull(feed.featured)
        assertEquals("Featured JoJo", feed.featured?.title)
        assertEquals("1000004979", feed.featured?.url)

        // Spotlight contains both the featured JoJo (from cache) and Bleach
        assertEquals(2, feed.spotlight.size)
        assertEquals("Featured JoJo", feed.spotlight[0].title)
        assertEquals("Bleach TYBW", feed.spotlight[1].title)

        // Trending has Bleach
        assertEquals(1, feed.trending.size)
        assertEquals("Bleach TYBW", feed.trending[0].title)

        // Most Popular has JoJo
        assertEquals(1, feed.popular.size)
        assertEquals("Featured JoJo", feed.popular[0].title)

        // Top Airing has Chainsaw Man
        assertEquals(1, feed.topAiring.size)
        assertEquals("Chainsaw Man", feed.topAiring[0].title)
    }

    // =========================================================================
    // 6. Source Identity and Registration
    // =========================================================================

    @Test
    fun `test source identity and ID constancy`() {
        assertEquals("AniDB", source.name)
        assertEquals("en", source.lang)
        assertTrue(source.supportsLatest)
        assertEquals(3556703948634317295L, source.id)
        assertEquals(AniDbSource.ID, source.id)
    }
}
