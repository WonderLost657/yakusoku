package eu.kanade.tachiyomi.data.playback

import eu.kanade.tachiyomi.animesource.model.AnimeUpdateStrategy
import eu.kanade.tachiyomi.animesource.model.FetchType
import eu.kanade.tachiyomi.animesource.model.Hoster
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import eu.kanade.tachiyomi.data.download.anime.AnimeDownloadManager
import eu.kanade.tachiyomi.ui.player.controls.components.sheets.HosterState
import eu.kanade.tachiyomi.ui.player.loader.EpisodeLoader
import eu.kanade.tachiyomi.ui.player.loader.HosterLoader
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import okhttp3.Request
import okhttp3.Response
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.InMemoryPreferenceStore
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.items.episode.model.Episode
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.addFactory
import uy.kohesive.injekt.api.addSingleton

class PlaybackRoutingRegressionTest {

    @Test
    fun `selection keeps deferred videos and skips initialized videos with blank URLs`() {
        val invalid = Video(videoUrl = " ", preferred = true, initialized = true)
        val deferred = Video(videoUrl = "", internalData = "episode-key", initialized = false)
        val ready = HosterState.Ready("Fixture", listOf(invalid, deferred), List(2) { Video.State.QUEUE })

        assertEquals(0 to 1, HosterLoader.selectBestVideo(listOf(ready)))
        val failed = ready.copy(videoState = listOf(Video.State.QUEUE, Video.State.ERROR))
        assertEquals(-1 to -1, HosterLoader.selectBestVideo(listOf(failed)))
    }

    private lateinit var preferenceStore: InMemoryPreferenceStore
    private lateinit var preferences: PlaybackPreferences
    private lateinit var mockResolver: PlaybackResolver
    private lateinit var mockDownloadManager: AnimeDownloadManager
    private lateinit var mockAniDbSource: FakeAniDbHttpSource

    companion object {
        private var currentPlaybackManager: PlaybackManager? = null

        @JvmStatic
        @BeforeAll
        fun initInjekt() {
            Injekt.addFactory<PlaybackManager> { currentPlaybackManager!! }
        }
    }

    private fun createAnime(
        title: String = "Steins;Gate",
    ): Anime = Anime(
        id = 100L,
        source = 3556703948634317295L,
        favorite = false,
        lastUpdate = 0L,
        nextUpdate = 0L,
        fetchInterval = 0,
        dateAdded = 0L,
        viewerFlags = 0L,
        episodeFlags = 0L,
        coverLastModified = 0L,
        backgroundLastModified = 0L,
        url = "anime/100",
        title = title,
        artist = null,
        author = null,
        description = "Time travel sci-fi",
        genre = listOf("Sci-Fi", "Thriller"),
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
        seasonNumber = 1.0,
        seasonSourceOrder = 0L,
        memo = JsonObject(emptyMap()),
    )

    private fun createEpisode(
        number: Double = 1.0,
        name: String = "Prologue of the Beginning and the End",
    ): Episode = Episode(
        id = 200L,
        animeId = 100L,
        seen = false,
        bookmark = false,
        fillermark = false,
        lastSecondSeen = 0L,
        totalSeconds = 1420L,
        dateFetch = 0L,
        sourceOrder = 0L,
        url = "ep-200",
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

    open class FakeAniDbHttpSource : AnimeHttpSource() {
        override val name: String = "AniDB"
        override val baseUrl: String = "https://play.anidb.app"
        override val lang: String = "en"
        override val supportsLatest: Boolean = true
        override val id: Long = 3556703948634317295L

        var getHosterListCallCount = 0
        var getVideoListCallCount = 0

        override suspend fun getHosterList(episode: eu.kanade.tachiyomi.animesource.model.SEpisode): List<Hoster> {
            getHosterListCallCount++
            throw java.net.UnknownHostException(
                "Unable to resolve host \"play.anidb.app\": No address associated with hostname",
            )
        }

        override suspend fun getVideoList(hoster: Hoster): List<Video> {
            getVideoListCallCount++
            throw java.net.UnknownHostException(
                "Unable to resolve host \"play.anidb.app\": No address associated with hostname",
            )
        }

        override fun popularAnimeRequest(page: Int): Request = throw UnsupportedOperationException()
        override fun popularAnimeParse(response: Response) = throw UnsupportedOperationException()
        override fun latestUpdatesRequest(page: Int): Request = throw UnsupportedOperationException()
        override fun latestUpdatesParse(response: Response) = throw UnsupportedOperationException()
        override fun searchAnimeRequest(
            page: Int,
            query: String,
            filters: eu.kanade.tachiyomi.animesource.model.AnimeFilterList,
        ): Request = throw UnsupportedOperationException()
        override fun searchAnimeParse(response: Response) = throw UnsupportedOperationException()
        override fun animeDetailsParse(response: Response) = throw UnsupportedOperationException()
        override fun episodeListParse(response: Response) = throw UnsupportedOperationException()
    }

    @BeforeEach
    fun setUp() {
        preferenceStore = InMemoryPreferenceStore()
        preferences = PlaybackPreferences(preferenceStore)

        mockResolver = mockk(relaxed = true)
        every { mockResolver.providerId } returns PlaybackManager.PROVIDER_JELLYFIN
        every { mockResolver.displayName } returns "Jellyfin"
        coEvery { mockResolver.isAvailable() } returns true

        mockDownloadManager = mockk(relaxed = true)
        every { mockDownloadManager.isEpisodeDownloaded(any(), any(), any(), any(), any()) } returns false
        Injekt.addSingleton<AnimeDownloadManager>(mockDownloadManager)

        mockAniDbSource = FakeAniDbHttpSource()

        currentPlaybackManager = PlaybackManager(preferences, listOf(mockResolver))
    }

    @Test
    fun `Jellyfin selected - Jellyfin resolver invoked`() = runBlocking {
        preferences.activePlaybackProvider().set(PlaybackManager.PROVIDER_JELLYFIN)
        val expectedHosters = listOf(
            Hoster(
                hosterName = "Jellyfin [Direct]",
                hosterUrl = "http://jellyfin.local:8096/stream",
                internalData = "jellyfin:item-1:media-1",
            ),
        )
        coEvery { mockResolver.getHosters(any(), any()) } returns expectedHosters

        val hosters = EpisodeLoader.getHosters(createEpisode(), createAnime(), mockAniDbSource)

        assertEquals(expectedHosters, hosters)
        coVerify(exactly = 1) { mockResolver.getHosters(any(), any()) }
        assertEquals(0, mockAniDbSource.getHosterListCallCount, "Legacy AniDB hoster list must never be called")
    }

    @Test
    fun `Jellyfin selected - AniDB playback service never invoked`() = runBlocking {
        preferences.activePlaybackProvider().set(PlaybackManager.PROVIDER_JELLYFIN)
        val expectedVideos = listOf(
            Video("http://jellyfin.local:8096/stream.mkv", "1080p Direct"),
        )
        val jellyfinHoster = Hoster(
            hosterName = "Jellyfin [Direct]",
            hosterUrl = "http://jellyfin.local:8096/stream",
            videoList = expectedVideos,
            internalData = "jellyfin:item-1:media-1",
        )
        coEvery { mockResolver.getHosters(any(), any()) } returns listOf(jellyfinHoster)
        coEvery { mockResolver.getVideos(jellyfinHoster) } returns expectedVideos
        every { mockResolver.supportsHoster(jellyfinHoster) } returns true

        val hosters = EpisodeLoader.getHosters(createEpisode(), createAnime(), mockAniDbSource)
        assertEquals(1, hosters.size)

        val hosterState = EpisodeLoader.loadHosterVideos(mockAniDbSource, hosters[0], force = true)
        assertTrue(hosterState is eu.kanade.tachiyomi.ui.player.controls.components.sheets.HosterState.Ready)

        assertEquals(0, mockAniDbSource.getHosterListCallCount, "AniDB getHosterList must NEVER be called")
        assertEquals(0, mockAniDbSource.getVideoListCallCount, "AniDB getVideoList must NEVER be called")
    }

    @Test
    fun `Jellyfin unavailable - clear error, no silent fallback on connection failure`() = runBlocking {
        preferences.activePlaybackProvider().set(PlaybackManager.PROVIDER_JELLYFIN)
        coEvery { mockResolver.getHosters(any(), any()) } throws PlaybackConnectionException(
            "Unable to reach Jellyfin server at http://jellyfin.local:8096: connection refused",
        )

        val error = assertThrows(PlaybackConnectionException::class.java) {
            runBlocking {
                EpisodeLoader.getHosters(createEpisode(), createAnime(), mockAniDbSource)
            }
        }

        assertTrue(error.message!!.contains("Unable to reach Jellyfin server"))
        assertEquals(
            0,
            mockAniDbSource.getHosterListCallCount,
            "Must not silently fall back to AniDB on connection failure",
        )
    }

    @Test
    fun `Jellyfin unavailable - clear error, no silent fallback on auth failure`() = runBlocking {
        preferences.activePlaybackProvider().set(PlaybackManager.PROVIDER_JELLYFIN)
        coEvery { mockResolver.getHosters(any(), any()) } throws PlaybackAuthException(
            "Jellyfin authentication rejected (HTTP 401). Token expired or credentials invalid.",
        )

        val error = assertThrows(PlaybackAuthException::class.java) {
            runBlocking {
                EpisodeLoader.getHosters(createEpisode(), createAnime(), mockAniDbSource)
            }
        }

        assertTrue(error.message!!.contains("authentication rejected"))
        assertEquals(0, mockAniDbSource.getHosterListCallCount, "Must not silently fall back to AniDB on auth failure")
    }

    @Test
    fun `Jellyfin unavailable - clear error, no silent fallback when media not found`() = runBlocking {
        preferences.activePlaybackProvider().set(PlaybackManager.PROVIDER_JELLYFIN)
        coEvery { mockResolver.getHosters(any(), any()) } returns emptyList()

        val error = assertThrows(PlaybackNotFoundException::class.java) {
            runBlocking {
                EpisodeLoader.getHosters(createEpisode(), createAnime(), mockAniDbSource)
            }
        }

        assertTrue(error.message!!.contains("No matching media found on Jellyfin"))
        assertEquals(
            0,
            mockAniDbSource.getHosterListCallCount,
            "Must not silently fall back to AniDB when media is missing",
        )
    }

    @Test
    fun `Jellyfin not configured - actionable configuration error`() = runBlocking {
        preferences.activePlaybackProvider().set(PlaybackManager.PROVIDER_JELLYFIN)
        coEvery { mockResolver.isAvailable() } returns false

        val error = assertThrows(PlaybackConfigurationException::class.java) {
            runBlocking {
                EpisodeLoader.getHosters(createEpisode(), createAnime(), mockAniDbSource)
            }
        }

        assertTrue(error.message!!.contains("not configured"), "Error must indicate unconfigured state")
        assertTrue(
            error.message!!.contains("Settings > Player > Playback Providers"),
            "Error must point user to Settings",
        )
        assertEquals(
            0,
            mockAniDbSource.getHosterListCallCount,
            "Must not attempt legacy AniDB endpoint when Jellyfin is unconfigured",
        )
    }

    open class FakeExtensionSource : AnimeHttpSource() {
        override val name: String = "TestExtension"
        override val baseUrl: String = "https://test.example.com"
        override val lang: String = "en"
        override val supportsLatest: Boolean = true
        override val id: Long = 8888L

        var getHosterListCalled = false

        override suspend fun getHosterList(episode: eu.kanade.tachiyomi.animesource.model.SEpisode): List<Hoster> {
            getHosterListCalled = true
            return listOf(Hoster(hosterName = "Mirror", hosterUrl = "http://example.com/stream"))
        }

        override fun popularAnimeRequest(page: Int): Request = throw UnsupportedOperationException()
        override fun popularAnimeParse(response: Response) = throw UnsupportedOperationException()
        override fun latestUpdatesRequest(page: Int): Request = throw UnsupportedOperationException()
        override fun latestUpdatesParse(response: Response) = throw UnsupportedOperationException()
        override fun searchAnimeRequest(
            page: Int,
            query: String,
            filters: eu.kanade.tachiyomi.animesource.model.AnimeFilterList,
        ): Request = throw UnsupportedOperationException()
        override fun searchAnimeParse(response: Response) = throw UnsupportedOperationException()
        override fun animeDetailsParse(response: Response) = throw UnsupportedOperationException()
        override fun episodeListParse(response: Response) = throw UnsupportedOperationException()
    }

    @Test
    fun `Default provider behavior is explicit and predictable`() = runBlocking {
        preferences.activePlaybackProvider().set(PlaybackManager.PROVIDER_DEFAULT)

        val playbackManager = currentPlaybackManager!!
        assertNull(playbackManager.getActiveResolver())
        assertFalse(playbackManager.isCustomResolverActive())
        assertNull(playbackManager.getHosters(createAnime(), createEpisode()))

        val customSource = FakeExtensionSource()
        val hosters = EpisodeLoader.getHosters(createEpisode(), createAnime(), customSource)

        assertEquals(1, hosters.size)
        assertEquals("Mirror", hosters[0].hosterName)
        assertTrue(customSource.getHosterListCalled)
        coVerify(exactly = 0) { mockResolver.getHosters(any(), any()) }
    }

    open class FakeAnimeKaiSource(
        private val shouldFail: Boolean = false,
    ) : AnimeHttpSource() {
        override val name: String = "AnimeKai"
        override val baseUrl: String = "https://animekaitv.to"
        override val lang: String = "en"
        override val supportsLatest: Boolean = true
        override val id: Long = 1571236147208399860L

        var getHosterListCalled = false
        var getVideoListCalled = false

        override suspend fun getHosterList(episode: eu.kanade.tachiyomi.animesource.model.SEpisode): List<Hoster> {
            getHosterListCalled = true
            if (shouldFail) {
                throw java.io.IOException("AnimeKai upstream network timeout (HTTP 504)")
            }
            return listOf(
                Hoster(
                    hosterName = "MegaPlay",
                    hosterUrl = "https://megaplay.buzz/stream/s-2/131394/sub",
                    internalData = "",
                ),
            )
        }

        override suspend fun getVideoList(hoster: Hoster): List<Video> {
            getVideoListCalled = true
            return listOf(
                Video(
                    videoUrl = "https://mewcdn.online/master.m3u8",
                    videoTitle = "1080p (MegaPlay)",
                ),
            )
        }

        override fun popularAnimeRequest(page: Int): Request = throw UnsupportedOperationException()
        override fun popularAnimeParse(response: Response) = throw UnsupportedOperationException()
        override fun latestUpdatesRequest(page: Int): Request = throw UnsupportedOperationException()
        override fun latestUpdatesParse(response: Response) = throw UnsupportedOperationException()
        override fun searchAnimeRequest(
            page: Int,
            query: String,
            filters: eu.kanade.tachiyomi.animesource.model.AnimeFilterList,
        ): Request = throw UnsupportedOperationException()
        override fun searchAnimeParse(response: Response) = throw UnsupportedOperationException()
        override fun animeDetailsParse(response: Response) = throw UnsupportedOperationException()
        override fun episodeListParse(response: Response) = throw UnsupportedOperationException()
    }

    @Test
    fun `AnimeKai episode selects the correct playback route out of the box`() = runBlocking {
        val animeKaiSource = FakeAnimeKaiSource()
        val anime = createAnime(title = "Solo Leveling").copy(source = animeKaiSource.id)
        val episode = createEpisode(number = 1.0, name = "Episode 1")

        val hosters = EpisodeLoader.getHosters(episode, anime, animeKaiSource)

        assertEquals(1, hosters.size)
        assertEquals("MegaPlay", hosters[0].hosterName)
        assertTrue(animeKaiSource.getHosterListCalled)
        coVerify(exactly = 0) { mockResolver.getHosters(any(), any()) }

        val hosterState = EpisodeLoader.loadHosterVideos(animeKaiSource, hosters[0], force = true)
        assertTrue(hosterState is eu.kanade.tachiyomi.ui.player.controls.components.sheets.HosterState.Ready)
        val readyState = hosterState as eu.kanade.tachiyomi.ui.player.controls.components.sheets.HosterState.Ready
        assertEquals(1, readyState.videoList.size)
        assertEquals("https://mewcdn.online/master.m3u8", readyState.videoList[0].videoUrl)
        assertTrue(animeKaiSource.getVideoListCalled)
    }

    @Test
    fun `An unconfigured Jellyfin provider does not block native AnimeKai playback`() = runBlocking {
        coEvery { mockResolver.isAvailable() } returns false

        val animeKaiSource = FakeAnimeKaiSource()
        val anime = createAnime(title = "Solo Leveling").copy(source = animeKaiSource.id)
        val episode = createEpisode(number = 1.0, name = "Episode 1")

        val hosters = EpisodeLoader.getHosters(episode, anime, animeKaiSource)

        assertEquals(1, hosters.size)
        assertEquals("MegaPlay", hosters[0].hosterName)
        assertTrue(animeKaiSource.getHosterListCalled)
        coVerify(exactly = 0) { mockResolver.getHosters(any(), any()) }
    }

    @Test
    fun `Explicit Jellyfin selection still behaves correctly with AnimeKai entry`() = runBlocking {
        preferences.activePlaybackProvider().set(PlaybackManager.PROVIDER_JELLYFIN)
        coEvery { mockResolver.isAvailable() } returns true
        val jellyfinHosters = listOf(
            Hoster(
                hosterName = "Jellyfin [Direct]",
                hosterUrl = "http://jellyfin.local:8096/stream",
                internalData = "jellyfin:item-1:media-1",
            ),
        )
        coEvery { mockResolver.getHosters(any(), any()) } returns jellyfinHosters

        val animeKaiSource = FakeAnimeKaiSource()
        val anime = createAnime(title = "Solo Leveling").copy(source = animeKaiSource.id)
        val episode = createEpisode(number = 1.0, name = "Episode 1")

        val hosters = EpisodeLoader.getHosters(episode, anime, animeKaiSource)

        assertEquals(jellyfinHosters, hosters)
        coVerify(exactly = 1) { mockResolver.getHosters(any(), any()) }
        assertFalse(animeKaiSource.getHosterListCalled)
    }

    @Test
    fun `extension hoster failure surfaces without exposing provider details`() = runBlocking {
        val failingSource = FakeAnimeKaiSource(shouldFail = true)
        val anime = createAnime(title = "Solo Leveling").copy(source = failingSource.id)
        val episode = createEpisode(number = 1.0, name = "Episode 1")

        val error = assertThrows(PlaybackException::class.java) {
            runBlocking {
                EpisodeLoader.getHosters(episode, anime, failingSource)
            }
        }

        assertEquals("The playback extension could not reach the provider.", error.message)
        assertNull(error.cause)
        assertTrue(failingSource.getHosterListCalled)
        coVerify(exactly = 0) { mockResolver.getHosters(any(), any()) }
    }

    @Test
    fun `Episode progress and bookmarks remain intact during AnimeKai playback resolution`() = runBlocking {
        val animeKaiSource = FakeAnimeKaiSource()
        val anime = createAnime(title = "Solo Leveling").copy(source = animeKaiSource.id)
        val episode = createEpisode(number = 1.0, name = "Episode 1").copy(
            seen = true,
            bookmark = true,
            lastSecondSeen = 480L,
            totalSeconds = 1420L,
        )

        val hosters = EpisodeLoader.getHosters(episode, anime, animeKaiSource)

        assertEquals(1, hosters.size)
        assertTrue(episode.seen)
        assertTrue(episode.bookmark)
        assertEquals(480L, episode.lastSecondSeen)
        assertEquals(1420L, episode.totalSeconds)
    }

    @Test
    fun `Provider selection persists across app restarts`() {
        val initialStore = InMemoryPreferenceStore()
        val prefs1 = PlaybackPreferences(initialStore)

        assertEquals(PlaybackManager.PROVIDER_DEFAULT, prefs1.activePlaybackProvider().get())

        prefs1.activePlaybackProvider().set(PlaybackManager.PROVIDER_JELLYFIN)
        assertEquals(PlaybackManager.PROVIDER_JELLYFIN, prefs1.activePlaybackProvider().get())

        val prefsAfterRestart1 = PlaybackPreferences(initialStore)
        assertEquals(PlaybackManager.PROVIDER_JELLYFIN, prefsAfterRestart1.activePlaybackProvider().get())

        prefsAfterRestart1.activePlaybackProvider().set(PlaybackManager.PROVIDER_DEFAULT)
        assertEquals(PlaybackManager.PROVIDER_DEFAULT, prefsAfterRestart1.activePlaybackProvider().get())

        val prefsAfterRestart2 = PlaybackPreferences(initialStore)
        assertEquals(PlaybackManager.PROVIDER_DEFAULT, prefsAfterRestart2.activePlaybackProvider().get())
    }
}
