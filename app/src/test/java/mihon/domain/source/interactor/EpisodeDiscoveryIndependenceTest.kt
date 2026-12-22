package mihon.domain.source.interactor

import eu.kanade.domain.entries.anime.interactor.SyncSeasonsWithSource
import eu.kanade.domain.items.episode.interactor.SyncEpisodesWithSource
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.model.AnimeUpdateStrategy
import eu.kanade.tachiyomi.animesource.model.FetchType
import eu.kanade.tachiyomi.animesource.model.Hoster
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import eu.kanade.tachiyomi.data.cache.AnimeBackgroundCache
import eu.kanade.tachiyomi.data.cache.AnimeCoverCache
import eu.kanade.tachiyomi.data.download.anime.AnimeDownloadManager
import eu.kanade.tachiyomi.data.playback.PlaybackConnectionException
import eu.kanade.tachiyomi.data.playback.PlaybackManager
import eu.kanade.tachiyomi.data.playback.PlaybackPreferences
import eu.kanade.tachiyomi.data.playback.PlaybackResolver
import eu.kanade.tachiyomi.ui.player.loader.EpisodeLoader
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import okhttp3.Headers
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.InMemoryPreferenceStore
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.anime.model.AnimeUpdate
import tachiyomi.domain.entries.anime.repository.AnimeRepository
import tachiyomi.domain.items.episode.model.Episode
import tachiyomi.domain.items.episode.model.NoEpisodesException
import tachiyomi.domain.items.episode.repository.EpisodeRepository
import tachiyomi.domain.source.anime.service.AnimeSourceManager
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.addFactory
import uy.kohesive.injekt.api.addSingleton
import java.io.IOException

class EpisodeDiscoveryIndependenceTest {

    private val testSourceId = 1571236147208399860L

    private lateinit var animeRepository: AnimeRepository
    private lateinit var episodeRepository: EpisodeRepository
    private lateinit var syncEpisodesWithSource: SyncEpisodesWithSource
    private lateinit var syncSeasonsWithSource: SyncSeasonsWithSource
    private lateinit var sourceManager: AnimeSourceManager
    private lateinit var coverCache: AnimeCoverCache
    private lateinit var backgroundCache: AnimeBackgroundCache
    private lateinit var updateAnimeFromRemote: UpdateAnimeFromRemote

    private lateinit var preferenceStore: InMemoryPreferenceStore
    private lateinit var playbackPreferences: PlaybackPreferences
    private lateinit var mockResolver: PlaybackResolver
    private lateinit var mockDownloadManager: AnimeDownloadManager

    companion object {
        private var currentPlaybackManager: PlaybackManager? = null

        @JvmStatic
        @BeforeAll
        fun initInjekt() {
            Injekt.addFactory<PlaybackManager> { currentPlaybackManager!! }
        }
    }

    @BeforeEach
    fun setUp() {
        animeRepository = mockk(relaxed = true)
        episodeRepository = mockk(relaxed = true)
        syncEpisodesWithSource = mockk(relaxed = true)
        syncSeasonsWithSource = mockk(relaxed = true)
        sourceManager = mockk(relaxed = true)
        coverCache = mockk(relaxed = true)
        backgroundCache = mockk(relaxed = true)

        updateAnimeFromRemote = UpdateAnimeFromRemote(
            sourceManager = sourceManager,
            episodeRepository = episodeRepository,
            animeRepository = animeRepository,
            syncEpisodesWithSource = syncEpisodesWithSource,
            syncSeasonsWithSource = syncSeasonsWithSource,
            coverCache = coverCache,
            backgroundCache = backgroundCache,
        )

        preferenceStore = InMemoryPreferenceStore()
        playbackPreferences = PlaybackPreferences(preferenceStore)

        mockResolver = mockk(relaxed = true)
        every { mockResolver.providerId } returns PlaybackManager.PROVIDER_JELLYFIN
        every { mockResolver.displayName } returns "Jellyfin"
        coEvery { mockResolver.isAvailable() } returns true

        mockDownloadManager = mockk(relaxed = true)
        every { mockDownloadManager.isEpisodeDownloaded(any(), any(), any(), any(), any()) } returns false
        Injekt.addSingleton<AnimeDownloadManager>(mockDownloadManager)

        currentPlaybackManager = PlaybackManager(playbackPreferences, listOf(mockResolver))
    }

    private fun createDomainAnime(
        id: Long = 42L,
        title: String = "Initial Title",
        url: String = "42",
        initialized: Boolean = false,
    ): Anime = Anime(
        id = id,
        source = testSourceId,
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
        description = "Initial description",
        genre = listOf("Action"),
        status = 1L,
        thumbnailUrl = "https://example.com/poster.jpg",
        backgroundUrl = null,
        updateStrategy = AnimeUpdateStrategy.ALWAYS_UPDATE,
        initialized = initialized,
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

    private fun createDomainEpisode(
        id: Long = 101L,
        animeId: Long = 42L,
        number: Double = 1.0,
        name: String = "Episode 1",
    ): Episode = Episode(
        id = id,
        animeId = animeId,
        seen = false,
        bookmark = false,
        fillermark = false,
        lastSecondSeen = 0L,
        totalSeconds = 1420L,
        dateFetch = 0L,
        sourceOrder = 0L,
        url = "ep-101",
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

    // =========================================================================
    // 1. Anime detail metadata loads independently of playback availability
    // =========================================================================

    @Test
    fun `Anime detail metadata loads independently of playback availability`() = runBlocking {
        val initialAnime = createDomainAnime(title = "Old Title", initialized = false)
        val remoteAnime = SAnime.create().apply {
            title = "Frieren: Beyond Journey's End"
            description = "Elven mage journey"
            status = SAnime.COMPLETED
            thumbnail_url = "https://example.com/frieren.jpg"
        }

        val mockSource = mockk<AnimeSource>()
        coEvery { mockSource.getAnimeDetails(any()) } returns remoteAnime
        coEvery { mockSource.getEpisodeList(any()) } throws
            IOException("DNS resolution failed: play.anidb.app unreachable")

        var savedUpdate: AnimeUpdate? = null
        coEvery { animeRepository.updateAnime(any()) } answers {
            savedUpdate = firstArg()
            true
        }
        val updatedDomainAnime = initialAnime.copy(title = "Frieren: Beyond Journey's End", initialized = true)
        coEvery { animeRepository.getAnimeById(initialAnime.id) } returns updatedDomainAnime

        val result = updateAnimeFromRemote.awaitEpisodesUpdate(
            source = mockSource,
            anime = initialAnime,
            fetchDetails = true,
            fetchEpisodes = true,
        )

        // Metadata update succeeded and was saved to repository
        assertNotNull(savedUpdate)
        assertEquals("Frieren: Beyond Journey's End", savedUpdate?.title)
        assertTrue(savedUpdate?.initialized == true)

        // Episode discovery failed with network error, distinguishing failure from empty
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is IOException)
    }

    // =========================================================================
    // 2. Episode discovery does not call play anidb app
    // =========================================================================

    @Test
    fun `Episode discovery does not call play anidb app`() {
        val mockHttpSource = TestAnimeHttpSource()
        val sAnime = SAnime.create().apply {
            url = "/watch/test-anime-42"
            title = "Test Anime"
        }

        val request = mockHttpSource.requestFor(sAnime)

        assertFalse(request.url.toString().contains("play.anidb.app"))
        assertEquals("https://example.com/watch/test-anime-42", request.url.toString())
    }

    private class TestAnimeHttpSource : AnimeHttpSource() {
        override val name = "Test"
        override val baseUrl = "https://example.com"
        override val lang = "en"
        override val supportsLatest = true

        override fun headersBuilder() = Headers.Builder()

        fun requestFor(anime: SAnime) = episodeListRequest(anime)
    }

    // =========================================================================
    // 3. A valid catalog episode response produces visible episodes
    // =========================================================================

    @Test
    fun `A valid catalog episode response produces visible episodes`() = runBlocking {
        val anime = createDomainAnime(initialized = true)
        val sEpisodes = listOf(
            SEpisode.create().apply {
                url = "ep-1"
                name = "Episode 1"
                episode_number = 1f
            },
            SEpisode.create().apply {
                url = "ep-2"
                name = "Episode 2"
                episode_number = 2f
            },
        )
        val domainEpisodes = listOf(
            createDomainEpisode(id = 1L, number = 1.0, name = "Episode 1"),
            createDomainEpisode(id = 2L, number = 2.0, name = "Episode 2"),
        )

        val mockSource = mockk<AnimeSource>()
        coEvery { mockSource.getEpisodeList(any()) } returns sEpisodes
        coEvery { syncEpisodesWithSource.await(any(), any(), any(), any(), any()) } returns domainEpisodes
        coEvery { animeRepository.getAnimeById(anime.id) } returns anime

        val result = updateAnimeFromRemote.awaitEpisodesUpdate(
            source = mockSource,
            anime = anime,
            fetchDetails = false,
            fetchEpisodes = true,
        )

        assertTrue(result.isSuccess)
        val update = result.getOrNull()
        assertNotNull(update)
        assertEquals(2, update?.newEpisodes?.size)
        assertEquals("Episode 1", update?.newEpisodes?.get(0)?.name)
    }

    // =========================================================================
    // 4. A confirmed empty response produces an empty state
    // =========================================================================

    @Test
    fun `A confirmed empty response produces an empty state`() = runBlocking {
        val anime = createDomainAnime(initialized = true)

        val mockSource = mockk<AnimeSource>()
        coEvery { mockSource.getEpisodeList(any()) } returns emptyList()
        coEvery { syncEpisodesWithSource.await(emptyList(), any(), any(), any(), any()) } throws NoEpisodesException()
        coEvery { animeRepository.getAnimeById(anime.id) } returns anime

        val result = updateAnimeFromRemote.awaitEpisodesUpdate(
            source = mockSource,
            anime = anime,
            fetchDetails = false,
            fetchEpisodes = true,
        )

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is NoEpisodesException)
    }

    // =========================================================================
    // 5. Network failure is distinguishable from a confirmed empty response
    // =========================================================================

    @Test
    fun `Network failure is distinguishable from a confirmed empty response`() = runBlocking {
        val anime = createDomainAnime(initialized = true)
        val networkException = IOException("HTTP 502 Bad Gateway from catalog host")

        val mockSource = mockk<AnimeSource>()
        coEvery { mockSource.getEpisodeList(any()) } throws networkException
        coEvery { animeRepository.getAnimeById(anime.id) } returns anime

        val result = updateAnimeFromRemote.awaitEpisodesUpdate(
            source = mockSource,
            anime = anime,
            fetchDetails = false,
            fetchEpisodes = true,
        )

        assertTrue(result.isFailure)
        val error = result.exceptionOrNull()
        assertTrue(error is IOException)
        assertFalse(error is NoEpisodesException)
        assertEquals("HTTP 502 Bad Gateway from catalog host", error?.message)
    }

    // =========================================================================
    // 6. CancellationException propagates
    // =========================================================================

    @Test
    fun `CancellationException propagates`() {
        val anime = createDomainAnime(initialized = true)
        val cancelException = CancellationException("Scope cancelled by screen exit")

        val mockSource = mockk<AnimeSource>()
        coEvery { mockSource.getEpisodeList(any()) } throws cancelException

        assertThrows(CancellationException::class.java) {
            runBlocking {
                updateAnimeFromRemote.awaitEpisodesUpdate(
                    source = mockSource,
                    anime = anime,
                    fetchDetails = false,
                    fetchEpisodes = true,
                )
            }
        }
    }

    // =========================================================================
    // 7. Jellyfin playback still resolves discovered episodes through PlaybackManager
    // =========================================================================

    @Test
    fun `Jellyfin playback still resolves discovered episodes through PlaybackManager`() = runBlocking {
        playbackPreferences.activePlaybackProvider().set(PlaybackManager.PROVIDER_JELLYFIN)
        val discoveredEpisode = createDomainEpisode(id = 200L, number = 1.0, name = "Episode 1")
        val anime = createDomainAnime(id = 42L, title = "Steins;Gate")

        val expectedHosters = listOf(
            Hoster(
                hosterName = "Jellyfin [Direct]",
                hosterUrl = "http://jellyfin.local:8096/stream/200",
                internalData = "jellyfin:item-200:media-200",
            ),
        )
        coEvery { mockResolver.getHosters(any(), any()) } returns expectedHosters

        val mockSource = mockk<AnimeSource>(relaxed = true)
        val hosters = EpisodeLoader.getHosters(discoveredEpisode, anime, mockSource)

        assertEquals(1, hosters.size)
        assertEquals("Jellyfin [Direct]", hosters[0].hosterName)
        coVerify(exactly = 1) { mockResolver.getHosters(any(), any()) }
    }

    // =========================================================================
    // 8. A playback failure does not erase the discovered episode list
    // =========================================================================

    @Test
    fun `A playback failure does not erase the discovered episode list`() = runBlocking {
        playbackPreferences.activePlaybackProvider().set(PlaybackManager.PROVIDER_JELLYFIN)
        val discoveredEpisode = createDomainEpisode(id = 200L, number = 1.0, name = "Episode 1")
        val anime = createDomainAnime(id = 42L, title = "Steins;Gate")

        coEvery { mockResolver.getHosters(any(), any()) } throws PlaybackConnectionException(
            "Jellyfin server unreachable",
        )

        val mockSource = mockk<AnimeSource>(relaxed = true)

        assertThrows(PlaybackConnectionException::class.java) {
            runBlocking {
                EpisodeLoader.getHosters(discoveredEpisode, anime, mockSource)
            }
        }

        // Verify database episodes were not deleted or modified by playback failure
        coVerify(exactly = 0) { episodeRepository.removeEpisodesWithIds(any()) }
        coVerify(exactly = 0) { episodeRepository.updateEpisode(any()) }
        coVerify(exactly = 0) { episodeRepository.updateAllEpisodes(any()) }
    }
}
