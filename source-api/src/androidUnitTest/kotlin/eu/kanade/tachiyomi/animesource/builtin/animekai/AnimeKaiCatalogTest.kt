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

package eu.kanade.tachiyomi.animesource.builtin.animekai

import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.animesource.model.SAnime
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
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
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.io.IOException

class AnimeKaiCatalogTest {

    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }

    private lateinit var mockClient: OkHttpClient
    private lateinit var source: AnimeKaiSource

    @BeforeEach
    fun setup() {
        mockClient = mockk(relaxed = true)
        source = AnimeKaiSource(client = mockClient, json = json)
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
                .body(responseBody.toResponseBody("text/html".toMediaType()))
                .build()

            every { call.execute() } returns response
            every { call.clone() } returns call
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

    @Test
    fun `test AnimeKai source identity and constants`() {
        assertEquals(AnimeKaiSource.ID, source.id)
        assertEquals(1571236147208399860L, source.id)
        assertEquals("AnimeKai (Unoriginal)", source.name)
        assertEquals("https://animekaitv.to", source.baseUrl)
        assertEquals("en", source.lang)
        assertTrue(source.supportsLatest)
    }

    @Test
    fun `test popularAnimeRequest builds correct URL and headers`() {
        val request = source.popularAnimeRequest(2)
        assertEquals("https://animekaitv.to/most-viewed/?page=2", request.url.toString())
        assertEquals("https://animekaitv.to/", request.header("Referer"))
        assertNotNull(request.header("User-Agent"))
    }

    @Test
    fun `test popularAnimeParse parses listing HTML elements correctly`() {
        val html = """
            <div class="ani items">
                <div class="item">
                    <div class="poster">
                        <img data-src="https://img.animekai.to/cover1.jpg" alt="Steins;Gate" />
                    </div>
                    <a class="name" href="/watch/steinsgate-34?ep=1">Steins;Gate</a>
                </div>
                <div class="item">
                    <div class="poster">
                        <img src="https://img.animekai.to/cover2.jpg" alt="Frieren" />
                    </div>
                    <a class="name" href="/watch/sousou-no-frieren-99">Frieren</a>
                </div>
            </div>
            <nav><ul class="pagination"><li class="active"><span>1</span></li><li><a href="?page=2">2</a></li></ul></nav>
        """.trimIndent()

        val response = Response.Builder()
            .request(Request.Builder().url("https://animekaitv.to/most-viewed").build())
            .protocol(Protocol.HTTP_1_1)
            .code(200)
            .message("OK")
            .body(html.toResponseBody("text/html".toMediaType()))
            .build()

        val animesPage = source.popularAnimeParse(response)
        assertEquals(2, animesPage.animes.size)
        assertTrue(animesPage.hasNextPage)

        val first = animesPage.animes[0]
        assertEquals("Steins;Gate", first.title)
        assertEquals("/watch/steinsgate-34", first.url)
        assertEquals("https://img.animekai.to/cover1.jpg", first.thumbnail_url)

        val second = animesPage.animes[1]
        assertEquals("Frieren", second.title)
        assertEquals("/watch/sousou-no-frieren-99", second.url)
        assertEquals("https://img.animekai.to/cover2.jpg", second.thumbnail_url)
    }

    @Test
    fun `test latestUpdatesRequest builds correct URL`() {
        val request = source.latestUpdatesRequest(1)
        assertEquals("https://animekaitv.to/latest-updated/?page=1", request.url.toString())
    }

    @Test
    fun `test searchAnimeRequest encrypts VRF for non-empty query`() {
        val request = source.searchAnimeRequest(1, "Steins;Gate", AnimeFilterList())
        val url = request.url
        assertEquals("https", url.scheme)
        assertEquals("animekaitv.to", url.host)
        assertEquals("/filter", url.encodedPath)
        assertEquals("Steins;Gate", url.queryParameter("keyword"))
        val vrf = url.queryParameter("vrf")
        assertNotNull(vrf)
        assertTrue(vrf!!.isNotEmpty(), "VRF token must not be empty for non-empty keyword")
    }

    @Test
    fun `test searchAnimeRequest with filters adds query parameters correctly`() {
        val filterList = source.getFilterList()
        val genreFilter = filterList.filterIsInstance<AnimeKaiFilters.GenreFilter>().first()
        genreFilter.state.first { it.name == "Action" }.state = true

        val request = source.searchAnimeRequest(1, "Fate", filterList)
        val url = request.url
        assertEquals("1", url.queryParameter("genre[]"))
    }

    @Test
    fun `test animeDetailsParse extracts metadata fields from HTML`() {
        val html = """
            <div data-id="12345"></div>
            <h1 class="title" data-jp="シュタインズ・ゲート">Steins;Gate</h1>
            <div class="poster"><img src="https://img.animekai.to/sg.jpg" /></div>
            <div class="synopsis"><div class="shorting"><div class="content">A mad scientist invents time travel.</div></div></div>
            <div class="bmeta">
                <div class="meta">
                    <div>Type: <span>TV</span></div>
                    <div>Status: <span>Completed</span></div>
                    <div>Duration: <span>24 min</span></div>
                </div>
            </div>
            <div>Genres: <span><a>Sci-Fi</a>, <a>Thriller</a></span></div>
            <div>Studios: <span><a>White Fox</a></span></div>
        """.trimIndent()

        val response = Response.Builder()
            .request(Request.Builder().url("https://animekaitv.to/watch/steinsgate-34").build())
            .protocol(Protocol.HTTP_1_1)
            .code(200)
            .message("OK")
            .body(html.toResponseBody("text/html".toMediaType()))
            .build()

        val anime = source.animeDetailsParse(response)
        assertEquals("Steins;Gate", anime.title)
        assertEquals("/watch/steinsgate-34#12345", anime.url)
        assertEquals("Sci-Fi, Thriller", anime.genre)
        assertEquals("White Fox", anime.author)
        assertEquals(SAnime.COMPLETED, anime.status)
        assertEquals("https://img.animekai.to/sg.jpg", anime.thumbnail_url)
        assertTrue(anime.description!!.contains("A mad scientist invents time travel"))
        assertTrue(anime.description!!.contains("White Fox"))
    }

    @Test
    fun `test getHomeFeed aggregates sections concurrently`() = runBlocking {
        val popularHtml = """
            <div class="ani items">
                <div class="item">
                    <div class="poster"><img src="https://img.animekai.to/pop1.jpg" /></div>
                    <a class="name" href="/watch/pop-1">Popular Anime 1</a>
                </div>
            </div>
        """.trimIndent()

        val latestHtml = """
            <div class="ani items">
                <div class="item">
                    <div class="poster"><img src="https://img.animekai.to/latest1.jpg" /></div>
                    <a class="name" href="/watch/latest-1">Latest Anime 1</a>
                </div>
            </div>
        """.trimIndent()

        mockOkHttpResponse("/most-viewed", popularHtml)
        mockOkHttpResponse("/latest-updated", latestHtml)

        val feed = source.getHomeFeed(5)
        assertNotNull(feed)
        assertEquals(1, feed.popular.size)
        assertEquals("Popular Anime 1", feed.popular[0].title)
        assertEquals(1, feed.topAiring.size)
        assertEquals("Latest Anime 1", feed.topAiring[0].title)
        assertEquals("Popular Anime 1", feed.featured?.title)
    }

    @Test
    fun `test popularAnimeParse normalizes absolute URLs from live provider`() {
        val html = """
            <div class="ani items">
                <div class="item">
                    <div class="poster"><img src="https://cdn.example.com/solo.jpg" /></div>
                    <a class="name" href="https://animekaitv.to/watch/solo-leveling-season-2-3eukp/ep-13">Solo Leveling Season 2</a>
                </div>
            </div>
            <nav><ul class="pagination"></ul></nav>
        """.trimIndent()

        val response = Response.Builder()
            .request(Request.Builder().url("https://animekaitv.to/most-viewed").build())
            .protocol(Protocol.HTTP_1_1)
            .code(200)
            .message("OK")
            .body(html.toResponseBody("text/html".toMediaType()))
            .build()

        val page = source.popularAnimeParse(response)
        assertEquals(1, page.animes.size)
        assertEquals("/watch/solo-leveling-season-2-3eukp", page.animes[0].url)
        assertFalse(page.hasNextPage)
    }

    @Test
    fun `test animeDetailsRequest handles both relative and absolute paths safely`() {
        val relativeAnime = SAnime.create().apply { url = "/watch/solo-leveling-3eukp" }
        val relativeReq = source.animeDetailsRequest(relativeAnime)
        assertEquals("https://animekaitv.to/watch/solo-leveling-3eukp", relativeReq.url.toString())

        val absoluteAnime = SAnime.create().apply { url = "https://animekaitv.to/watch/solo-leveling-3eukp" }
        val absoluteReq = source.animeDetailsRequest(absoluteAnime)
        assertEquals("https://animekaitv.to/watch/solo-leveling-3eukp", absoluteReq.url.toString())
    }

    @Test
    fun `test relatedAnimeListParse normalizes absolute provider links`() {
        val html = """
            <section class="w-side-section">
                <div class="head"><div class="title">Recommended</div></div>
                <a class="item" href="https://animekaitv.to/watch/recommended-anime-xyz/ep-1">
                    <img src="https://cdn.example.com/rec.jpg" />
                    <div class="info"><div class="name">Recommended Anime</div></div>
                </a>
            </section>
        """.trimIndent()

        val response = Response.Builder()
            .request(Request.Builder().url("https://animekaitv.to/watch/current-anime").build())
            .protocol(Protocol.HTTP_1_1)
            .code(200)
            .message("OK")
            .body(html.toResponseBody("text/html".toMediaType()))
            .build()

        val related = source.relatedAnimeListParse(response)
        assertEquals(1, related.size)
        assertEquals("/watch/recommended-anime-xyz", related[0].url)
        assertEquals("Recommended Anime", related[0].title)
    }
}
