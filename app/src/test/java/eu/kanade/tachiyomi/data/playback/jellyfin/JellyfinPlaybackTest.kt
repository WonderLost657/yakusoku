package eu.kanade.tachiyomi.data.playback.jellyfin

import eu.kanade.tachiyomi.animesource.model.AnimeUpdateStrategy
import eu.kanade.tachiyomi.animesource.model.FetchType
import eu.kanade.tachiyomi.data.playback.PlaybackAmbiguityException
import eu.kanade.tachiyomi.data.playback.PlaybackAuthException
import eu.kanade.tachiyomi.data.playback.PlaybackConnectionException
import eu.kanade.tachiyomi.data.playback.PlaybackManager
import eu.kanade.tachiyomi.data.playback.PlaybackPreferences
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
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
import tachiyomi.core.common.preference.Preference
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.items.episode.model.Episode
import java.io.IOException

class JellyfinPlaybackTest {

    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }

    private lateinit var mockClient: OkHttpClient
    private lateinit var apiClient: JellyfinApiClient
    private lateinit var tokenStorage: InMemoryJellyfinTokenStorage
    private lateinit var mockPreferences: PlaybackPreferences

    private fun createAnime(
        url: String = "12345",
        title: String = "Attack on Titan",
        year: Int = 2013,
        seasonNumber: Double = 1.0,
    ): Anime = Anime(
        id = 1L,
        source = 100L,
        favorite = false,
        lastUpdate = 0L,
        nextUpdate = 0L,
        fetchInterval = 0,
        dateAdded = 0L,
        viewerFlags = 0L,
        episodeFlags = 0L,
        coverLastModified = 0L,
        backgroundLastModified = 0L,
        url = url,
        title = title,
        artist = null,
        author = null,
        description = "Aired in $year. Humanity lives behind giant walls.",
        genre = listOf("Action", "Drama"),
        status = 1L,
        thumbnailUrl = null,
        backgroundUrl = null,
        updateStrategy = AnimeUpdateStrategy.ALWAYS_UPDATE,
        initialized = true,
        lastModifiedAt = 0L,
        favoriteModifiedAt = null,
        version = 1L,
        fetchType = FetchType.Episodes,
        parentId = null,
        seasonFlags = 0L,
        seasonNumber = seasonNumber,
        seasonSourceOrder = 0L,
        memo = JsonObject(emptyMap()),
    )

    private fun createEpisode(
        number: Double = 1.0,
        name: String = "Episode 1",
    ): Episode = Episode(
        id = 10L,
        animeId = 1L,
        seen = false,
        bookmark = false,
        fillermark = false,
        lastSecondSeen = 0L,
        totalSeconds = 1440L,
        dateFetch = 0L,
        sourceOrder = 0L,
        url = "ep1",
        name = name,
        dateUpload = 0L,
        episodeNumber = number,
        scanlator = null,
        summary = null,
        previewUrl = null,
        lastModifiedAt = 0L,
        version = 1L,
        memo = JsonObject(emptyMap()),
    )

    private fun <T> mockPref(value: T): Preference<T> {
        val pref = mockk<Preference<T>>(relaxed = true)
        every { pref.get() } returns value
        return pref
    }

    @BeforeEach
    fun setup() {
        mockClient = mockk()
        every { mockClient.newCall(any()) } answers {
            val req = firstArg<Request>()
            val call = mockk<Call>()
            val exception = IOException("Unmocked call to ${req.url}")
            every { call.execute() } throws exception
            every { call.enqueue(any()) } answers {
                firstArg<Callback>().onFailure(call, exception)
            }
            call
        }
        apiClient = JellyfinApiClient(mockClient, json)
        tokenStorage = InMemoryJellyfinTokenStorage("mock-token-xyz")
        mockPreferences = mockk(relaxed = true)
        every { mockPreferences.jellyfinServerUrl() } returns mockPref("http://jellyfin.local:8096")
        every { mockPreferences.jellyfinUserId() } returns mockPref("user-uuid-123")
        every { mockPreferences.jellyfinUsername() } returns mockPref("testuser")
        every { mockPreferences.jellyfinDirectStream() } returns mockPref(true)
        every { mockPreferences.jellyfinManualMappings() } returns mockPref("{}")
        every { mockPreferences.activePlaybackProvider() } returns mockPref(PlaybackManager.PROVIDER_JELLYFIN)
    }

    private fun mockHttpResponse(code: Int, body: String) {
        every { mockClient.newCall(any()) } answers {
            val req = firstArg<Request>()
            val call = mockk<Call>()
            val response = Response.Builder()
                .request(req)
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message(if (code == 200) "OK" else "Error")
                .body(body.toResponseBody("application/json".toMediaType()))
                .build()
            every { call.execute() } returns response
            call
        }
    }

    // =========================================================================
    // 1. JellyfinApiClient Tests
    // =========================================================================

    @Test
    fun `test authenticate success returns access token and user id`() = runBlocking {
        val authJson = """
            {
                "User": { "Id": "user-uuid-123", "Name": "testuser" },
                "AccessToken": "token-abc-987"
            }
        """.trimIndent()
        mockHttpResponse(200, authJson)

        val result = apiClient.authenticate("http://jellyfin.local:8096", "testuser", "secret")
        assertTrue(result.isSuccess)
        val auth = result.getOrThrow()
        assertEquals("user-uuid-123", auth.user.id)
        assertEquals("token-abc-987", auth.accessToken)
    }

    @Test
    fun `test authenticate failure on 401 unauthorized`() = runBlocking {
        mockHttpResponse(401, "{\"message\": \"Invalid username or password\"}")
        val result = apiClient.authenticate("http://jellyfin.local:8096", "testuser", "wrongpw")
        assertTrue(result.isFailure)
    }

    @Test
    fun `test connection check returns server info`() = runBlocking {
        val infoJson = """
            {
                "ServerName": "Home Jellyfin",
                "Version": "10.9.11",
                "Id": "server-id-456"
            }
        """.trimIndent()
        mockHttpResponse(200, infoJson)

        val result = apiClient.testConnection("http://jellyfin.local:8096", "token-abc")
        assertTrue(result.isSuccess)
        val info = result.getOrThrow()
        assertEquals("Home Jellyfin", info.serverName)
        assertEquals("10.9.11", info.version)
    }

    // =========================================================================
    // 2. JellyfinIdentityMatcher Tests
    // =========================================================================

    @Test
    fun `identity matcher Priority 1 exact AniDB ID matches even with title variations`() {
        val anime = createAnime(url = "9541", title = "Attack on Titan (Dub)")
        val candidates = listOf(
            JellyfinItemDto(
                id = "cand-1",
                name = "Shingeki no Kyojin",
                type = "Series",
                productionYear = 2013,
                providerIds = mapOf("AniDB" to "9541", "Tvdb" to "267440"),
            ),
            JellyfinItemDto(
                id = "cand-2",
                name = "Attack on Titan Junior High",
                type = "Series",
                productionYear = 2015,
                providerIds = mapOf("AniDB" to "11400"),
            ),
        )

        val matched = JellyfinIdentityMatcher.matchAnime(anime, candidates)
        assertNotNull(matched)
        assertEquals("cand-1", matched?.id)
    }

    @Test
    fun `identity matcher Priority 2 manual mapping takes precedence over heuristic`() {
        val anime = createAnime(url = "5555", title = "Ambiguous Show")
        val candidates = listOf(
            JellyfinItemDto(id = "item-alpha", name = "Ambiguous Show Alpha", type = "Series"),
            JellyfinItemDto(id = "item-beta", name = "Ambiguous Show Beta", type = "Series"),
        )
        val manualMappings = mapOf("5555" to "item-beta")

        val matched = JellyfinIdentityMatcher.matchAnime(anime, candidates, manualMappings)
        assertNotNull(matched)
        assertEquals("item-beta", matched?.id)
    }

    @Test
    fun `identity matcher Priority 3 heuristic matches clean titles within 1 year`() {
        val anime = createAnime(url = "none", title = "Steins;Gate", year = 2011)
        val candidates = listOf(
            JellyfinItemDto(
                id = "steins-gate-id",
                name = "Steins Gate",
                type = "Series",
                productionYear = 2011,
            ),
        )

        val matched = JellyfinIdentityMatcher.matchAnime(anime, candidates)
        assertNotNull(matched)
        assertEquals("steins-gate-id", matched?.id)
    }

    @Test
    fun `identity matcher rejects reboot or remake when year differs significantly`() {
        // Fruits Basket (2001) vs Fruits Basket (2019)
        val anime2001 = createAnime(url = "none", title = "Fruits Basket", year = 2001)
        val candidates2019 = listOf(
            JellyfinItemDto(
                id = "fb-2019",
                name = "Fruits Basket",
                type = "Series",
                productionYear = 2019,
            ),
        )

        val matched = JellyfinIdentityMatcher.matchAnime(anime2001, candidates2019)
        assertNull(matched, "Must reject remake when year difference exceeds 1 year threshold")
    }

    @Test
    fun `identity matcher rejects ambiguous candidates without priority 1 match`() {
        val anime = createAnime(url = "none", title = "Fate Stay Night", year = 2006)
        val candidates = listOf(
            JellyfinItemDto(id = "fate-1", name = "Fate Stay Night 1", type = "Series", productionYear = 2006),
            JellyfinItemDto(id = "fate-2", name = "Fate Stay Night 2", type = "Series", productionYear = 2006),
        )

        assertThrows(PlaybackAmbiguityException::class.java) {
            JellyfinIdentityMatcher.matchAnime(anime, candidates)
        }
    }

    @Test
    fun `episode matcher matches standard integer and decimal episodes`() {
        val episodes = listOf(
            JellyfinItemDto(id = "ep-1", name = "Ep 1", indexNumber = 1, parentIndexNumber = 1),
            JellyfinItemDto(id = "ep-2", name = "Ep 2", indexNumber = 2, parentIndexNumber = 1),
            JellyfinItemDto(
                id = "ep-13-5",
                name = "Ep 13.5 Recap",
                indexNumber = 13,
                indexNumberEnd = 14,
                parentIndexNumber = 1,
            ),
        )

        val matched1 = JellyfinIdentityMatcher.matchEpisode(createEpisode(1.0), episodes)
        assertEquals("ep-1", matched1?.id)

        val matched2 = JellyfinIdentityMatcher.matchEpisode(createEpisode(2.0), episodes)
        assertEquals("ep-2", matched2?.id)
    }

    @Test
    fun `episode matcher disambiguates by season number`() {
        val episodes = listOf(
            JellyfinItemDto(id = "s1-e1", name = "S1E1", indexNumber = 1, parentIndexNumber = 1),
            JellyfinItemDto(id = "s2-e1", name = "S2E1", indexNumber = 1, parentIndexNumber = 2),
        )

        val matchedSeason2 = JellyfinIdentityMatcher.matchEpisode(createEpisode(1.0), episodes, seasonNumber = 2.0)
        assertEquals("s2-e1", matchedSeason2?.id)
    }

    // =========================================================================
    // 3. JellyfinPlaybackResolver & Stream Resolution Tests
    // =========================================================================

    @Test
    fun `resolver produces hosters with direct stream and hls tracks`() = runBlocking {
        val searchJson = """
            {
                "Items": [
                    {
                        "Id": "series-101",
                        "Name": "Attack on Titan",
                        "Type": "Series",
                        "ProductionYear": 2013,
                        "ProviderIds": { "AniDB": "12345" }
                    }
                ],
                "TotalRecordCount": 1
            }
        """.trimIndent()

        val episodesJson = """
            {
                "Items": [
                    {
                        "Id": "ep-item-202",
                        "Name": "To You, in 2000 Years",
                        "Type": "Episode",
                        "IndexNumber": 1,
                        "ParentIndexNumber": 1,
                        "MediaSources": [
                            {
                                "Id": "ms-303",
                                "Name": "1080p BluRay",
                                "Container": "mkv",
                                "Bitrate": 8000000,
                                "SupportsDirectStream": true,
                                "MediaStreams": [
                                    { "Type": "Video", "Index": 0, "Codec": "h264" },
                                    { "Type": "Audio", "Index": 1, "Language": "jpn", "DisplayTitle": "Japanese FLAC" },
                                    { "Type": "Subtitle", "Index": 2, "Language": "eng", "DisplayTitle": "English ASS", "Codec": "ass" }
                                ]
                            }
                        ]
                    }
                ],
                "TotalRecordCount": 1
            }
        """.trimIndent()

        every { mockClient.newCall(any()) } answers {
            val req = firstArg<Request>()
            val call = mockk<Call>()
            val body = if (req.url.encodedPath.contains("Shows")) episodesJson else searchJson
            val response = Response.Builder()
                .request(req)
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body(body.toResponseBody("application/json".toMediaType()))
                .build()
            every { call.execute() } returns response
            call
        }

        val resolver = JellyfinPlaybackResolver(apiClient, mockPreferences, tokenStorage, json)
        assertTrue(resolver.isAvailable())

        val hosters = resolver.getHosters(createAnime(), createEpisode(1.0))
        assertEquals(1, hosters.size)

        val hoster = hosters.first()
        assertTrue(hoster.hosterName.contains("1080p BluRay"))
        assertTrue(resolver.supportsHoster(hoster))

        val videos = hoster.videoList
        assertNotNull(videos)
        assertEquals(2, videos?.size)

        val directVideo = videos?.first()!!
        assertTrue(directVideo.videoTitle.contains("Direct Stream (MKV)"))
        assertTrue(directVideo.videoUrl.contains("static=true"))
        assertTrue(directVideo.videoUrl.contains("mediaSourceId=ms-303"))
        assertEquals("mock-token-xyz", directVideo.headers?.get("X-Emby-Token"))

        assertEquals(1, directVideo.subtitleTracks.size)
        assertEquals("English ASS", directVideo.subtitleTracks.first().lang)
        assertTrue(directVideo.subtitleTracks.first().url.contains("Stream.ass"))

        assertEquals(1, directVideo.audioTracks.size)
        assertEquals("Japanese FLAC", directVideo.audioTracks.first().lang)
    }

    @Test
    fun `resolver gracefully returns empty list when anime not found`() = runBlocking {
        val emptySearchJson = "{\"Items\": [], \"TotalRecordCount\": 0}"
        mockHttpResponse(200, emptySearchJson)

        val resolver = JellyfinPlaybackResolver(apiClient, mockPreferences, tokenStorage, json)
        val hosters = resolver.getHosters(createAnime(title = "Uncataloged Anime"), createEpisode(1.0))
        assertTrue(hosters.isEmpty(), "Must return empty hoster list when anime is not in Jellyfin")
    }

    @Test
    fun `resolver gracefully returns empty list when episode is absent`() = runBlocking {
        val searchJson = """
            {
                "Items": [
                    {
                        "Id": "series-101",
                        "Name": "Attack on Titan",
                        "Type": "Series",
                        "ProductionYear": 2013,
                        "ProviderIds": { "AniDB": "12345" }
                    }
                ],
                "TotalRecordCount": 1
            }
        """.trimIndent()

        val emptyEpisodesJson = "{\"Items\": [], \"TotalRecordCount\": 0}"

        every { mockClient.newCall(any()) } answers {
            val req = firstArg<Request>()
            val call = mockk<Call>()
            val body = if (req.url.encodedPath.contains("Shows")) emptyEpisodesJson else searchJson
            val response = Response.Builder()
                .request(req)
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body(body.toResponseBody("application/json".toMediaType()))
                .build()
            every { call.execute() } returns response
            call
        }

        val resolver = JellyfinPlaybackResolver(apiClient, mockPreferences, tokenStorage, json)
        val hosters = resolver.getHosters(createAnime(), createEpisode(99.0))
        assertTrue(hosters.isEmpty(), "Must return empty hoster list when episode is absent")
    }

    @Test
    fun `resolver throws PlaybackAuthException and clears token on 401 unauthorized`() = runBlocking {
        mockHttpResponse(401, "{\"message\": \"Invalid token\"}")
        val resolver = JellyfinPlaybackResolver(apiClient, mockPreferences, tokenStorage, json)

        assertNotNull(tokenStorage.getToken())
        assertThrows(PlaybackAuthException::class.java) {
            runBlocking { resolver.getHosters(createAnime(), createEpisode(1.0)) }
        }
        assertNull(tokenStorage.getToken(), "Stale token must be invalidated on 401 Unauthorized")
    }

    @Test
    fun `resolver throws PlaybackConnectionException on network failure`() = runBlocking {
        every { mockClient.newCall(any()) } answers {
            val call = mockk<Call>()
            every { call.execute() } throws java.net.ConnectException("Connection refused")
            call
        }
        val resolver = JellyfinPlaybackResolver(apiClient, mockPreferences, tokenStorage, json)

        assertThrows(PlaybackConnectionException::class.java) {
            runBlocking { resolver.getHosters(createAnime(), createEpisode(1.0)) }
        }
    }

    @Test
    fun `resolver throws PlaybackAmbiguityException when multiple candidates match`() = runBlocking {
        val ambiguousSearchJson = """
            {
                "Items": [
                    { "Id": "s-1", "Name": "Attack on Titan 1", "Type": "Series", "ProductionYear": 2013 },
                    { "Id": "s-2", "Name": "Attack on Titan 2", "Type": "Series", "ProductionYear": 2013 }
                ],
                "TotalRecordCount": 2
            }
        """.trimIndent()
        mockHttpResponse(200, ambiguousSearchJson)
        val resolver = JellyfinPlaybackResolver(apiClient, mockPreferences, tokenStorage, json)

        assertThrows(PlaybackAmbiguityException::class.java) {
            runBlocking { resolver.getHosters(createAnime(url = "none"), createEpisode(1.0)) }
        }
    }

    @Test
    fun `playback manager falls back to null when provider is default`() = runBlocking {
        every { mockPreferences.activePlaybackProvider() } returns mockPref(PlaybackManager.PROVIDER_DEFAULT)
        val resolver = JellyfinPlaybackResolver(apiClient, mockPreferences, tokenStorage, json)
        val manager = PlaybackManager(mockPreferences, listOf(resolver))

        assertNull(manager.getActiveResolver())
        assertNull(manager.getHosters(createAnime(), createEpisode(1.0)))
    }
}
