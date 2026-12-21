package eu.kanade.tachiyomi.ui.stats

import eu.kanade.presentation.more.stats.StatsScreenState
import eu.kanade.presentation.more.stats.data.StatsData
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.data.download.anime.AnimeDownloadManager
import eu.kanade.tachiyomi.data.download.manga.MangaDownloadManager
import eu.kanade.tachiyomi.data.track.AnimeTracker
import eu.kanade.tachiyomi.data.track.BaseTracker
import eu.kanade.tachiyomi.data.track.MangaTracker
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.ui.stats.anime.AnimeStatsScreenModel
import eu.kanade.tachiyomi.ui.stats.manga.MangaStatsScreenModel
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import tachiyomi.domain.entries.anime.interactor.GetLibraryAnime
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.manga.interactor.GetLibraryManga
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.history.manga.interactor.GetTotalReadDuration
import tachiyomi.domain.items.episode.interactor.GetEpisodesByAnimeId
import tachiyomi.domain.items.episode.model.Episode
import tachiyomi.domain.library.anime.LibraryAnime
import tachiyomi.domain.library.manga.LibraryManga
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.domain.track.anime.interactor.GetAnimeTracks
import tachiyomi.domain.track.anime.model.AnimeTrack
import tachiyomi.domain.track.manga.interactor.GetMangaTracks
import tachiyomi.domain.track.manga.model.MangaTrack

class StatsScreenModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    // -------------------------------------------------------------------------
    // StatsCalculator unit tests
    // -------------------------------------------------------------------------

    @Test
    fun `formatDuration formats minutes hours and days human-readably`() {
        assertEquals("0m", StatsCalculator.formatDuration(0L))
        assertEquals("0m", StatsCalculator.formatDuration(-5_000L))
        assertEquals("<1m", StatsCalculator.formatDuration(30_000L))
        assertEquals("45m", StatsCalculator.formatDuration(45 * 60_000L))
        assertEquals("2h", StatsCalculator.formatDuration(2 * 60 * 60_000L))
        assertEquals("14h 15m", StatsCalculator.formatDuration((14 * 60 + 15) * 60_000L))
        assertEquals("1d 18h", StatsCalculator.formatDuration((42 * 60 + 15) * 60_000L))
        assertEquals("3d", StatsCalculator.formatDuration(3 * 24 * 60 * 60_000L))
        assertEquals("3d 6h", StatsCalculator.formatDuration((3 * 24 + 6) * 60 * 60_000L))
    }

    @Test
    fun `formatCount formats integers with commas`() {
        assertEquals("0", StatsCalculator.formatCount(0))
        assertEquals("42", StatsCalculator.formatCount(42))
        assertEquals("1,234", StatsCalculator.formatCount(1_234))
        assertEquals("105,000", StatsCalculator.formatCount(105_000))
    }

    @Test
    fun `formatMeanScore returns em dash when unrated or invalid`() {
        assertEquals("—", StatsCalculator.formatMeanScore(Double.NaN, trackedTitleCount = 0))
        assertEquals("—", StatsCalculator.formatMeanScore(8.5, trackedTitleCount = 0))
        assertEquals("—", StatsCalculator.formatMeanScore(Double.NaN, trackedTitleCount = 3))
        assertEquals("—", StatsCalculator.formatMeanScore(0.0, trackedTitleCount = 3))
        assertEquals("8.42", StatsCalculator.formatMeanScore(8.424, trackedTitleCount = 3))
    }

    @Test
    fun `computeCompletion handles empty partial full and clamped counts`() {
        assertEquals(0f to 0, StatsCalculator.computeCompletion(0, 0))
        assertEquals(0.5f to 50, StatsCalculator.computeCompletion(10, 20))
        assertEquals(1f to 100, StatsCalculator.computeCompletion(12, 12))
        assertEquals(1f to 100, StatsCalculator.computeCompletion(15, 12))
    }

    @Test
    fun `computeTopGenres deduplicates within title merges case and ranks top limit`() {
        val genres = StatsCalculator.computeTopGenres(
            genreLists = listOf(
                listOf("Action", "action", "Drama", "  Sci-Fi  "),
                listOf("action", "Comedy", "Mystery", "Fantasy", "Slice of Life"),
                listOf("Drama", "Adventure", "Horror"),
                null,
                emptyList(),
            ),
            limit = 6,
        )
        assertEquals(6, genres.size)
        assertEquals("Action", genres[0].name)
        assertEquals(2, genres[0].count)
        assertEquals(1f, genres[0].fraction)
        assertEquals("Drama", genres[1].name)
        assertEquals(2, genres[1].count)
        assertEquals(1f, genres[1].fraction)
        assertEquals(1, genres[2].count)
        assertEquals(0.5f, genres[2].fraction)
    }

    @Test
    fun `computeBreakdown returns empty when total is zero and fractions sum to one`() {
        assertTrue(StatsCalculator.computeBreakdown(0, 0, 0).isEmpty())
        val buckets = StatsCalculator.computeBreakdown(completed = 2, inProgress = 1, notStarted = 1)
        assertEquals(3, buckets.size)
        assertEquals(0.5f, buckets[0].fraction)
        assertEquals(0.25f, buckets[1].fraction)
        assertEquals(0.25f, buckets[2].fraction)
    }

    // -------------------------------------------------------------------------
    // AnimeStatsScreenModel tests
    // -------------------------------------------------------------------------

    @Test
    fun `AnimeStatsScreenModel handles empty library gracefully`() = runTest(testDispatcher) {
        val prefs = mockPreferences()
        val model = AnimeStatsScreenModel(
            downloadManager = mockk { every { getDownloadCount() } returns 0 },
            getAnimelibAnime = mockk { coEvery { await() } returns emptyList() },
            getEpisodesByAnimeId = mockk { coEvery { await(any()) } returns emptyList() },
            getTracks = mockk { coEvery { await(any()) } returns emptyList() },
            preferences = prefs,
            trackerManager = mockk { every { loggedInTrackers() } returns emptyList() },
            ioDispatcher = testDispatcher,
            defaultDispatcher = testDispatcher,
        )

        advanceUntilIdle()

        val state = model.state.value as StatsScreenState.SuccessAnime
        assertTrue(state.isEmpty)
        assertEquals("0m", state.overview.formattedWatchDuration)
        assertEquals(0, state.overview.completionPercent)
        assertEquals("—", state.trackers.formattedMeanScore)
        assertTrue(state.breakdown.isEmpty())
        assertTrue(state.topGenres.isEmpty())
    }

    @Test
    fun `AnimeStatsScreenModel aggregates watch time completion genres and trackers`() = runTest(testDispatcher) {
        val prefs = mockPreferences()
        val completedAnime = LibraryAnime(
            anime = Anime.create().copy(
                id = 1L,
                title = "Cowboy Bebop",
                status = SAnime.COMPLETED.toLong(),
                genre = listOf("Action", "Sci-Fi"),
            ),
            category = 0L,
            totalCount = 2L,
            seenCount = 2L,
            bookmarkCount = 0L,
            fillermarkCount = 0L,
            latestUpload = 0L,
            episodeFetchedAt = 0L,
            lastSeen = 0L,
        )
        val inProgressAnime = LibraryAnime(
            anime = Anime.create().copy(
                id = 2L,
                title = "Monster",
                status = SAnime.COMPLETED.toLong(),
                genre = listOf("Mystery", "Action"),
            ),
            category = 0L,
            totalCount = 4L,
            seenCount = 1L,
            bookmarkCount = 0L,
            fillermarkCount = 0L,
            latestUpload = 0L,
            episodeFetchedAt = 0L,
            lastSeen = 0L,
        )
        val notStartedAnime = LibraryAnime(
            anime = Anime.create().copy(
                id = 3L,
                title = "Frieren",
                status = SAnime.COMPLETED.toLong(),
                genre = listOf("Fantasy"),
            ),
            category = 0L,
            totalCount = 0L,
            seenCount = 0L,
            bookmarkCount = 0L,
            fillermarkCount = 0L,
            latestUpload = 0L,
            episodeFetchedAt = 0L,
            lastSeen = 0L,
        )

        val aniList = mockk<BaseAnimeTracker> {
            every { id } returns 2L
            every { name } returns "AniList"
            every { animeService } returns this
            every { get10PointScore(any()) } answers {
                firstArg<AnimeTrack>().score
            }
        }

        val getEpisodes = mockk<GetEpisodesByAnimeId>()
        coEvery { getEpisodes.await(1L) } returns listOf(
            Episode.create().copy(id = 11L, animeId = 1L, seen = true, totalSeconds = 24 * 60_000L),
            Episode.create().copy(id = 12L, animeId = 1L, seen = true, totalSeconds = 24 * 60_000L),
        )
        coEvery { getEpisodes.await(2L) } returns listOf(
            Episode.create().copy(id = 21L, animeId = 2L, seen = true, totalSeconds = 22 * 60_000L),
            Episode.create().copy(id = 22L, animeId = 2L, seen = false, lastSecondSeen = 10 * 60_000L, totalSeconds = 22 * 60_000L),
        )
        coEvery { getEpisodes.await(3L) } returns emptyList()

        val getTracks = mockk<GetAnimeTracks>()
        coEvery { getTracks.await(1L) } returns listOf(animeTrack(animeId = 1L, trackerId = 2L, score = 9.0))
        coEvery { getTracks.await(2L) } returns listOf(animeTrack(animeId = 2L, trackerId = 2L, score = 8.0))
        coEvery { getTracks.await(3L) } returns emptyList()

        val trackerManager = mockk<TrackerManager> {
            every { loggedInTrackers() } returns listOf(aniList)
            every { get(2L) } returns aniList
        }

        val model = AnimeStatsScreenModel(
            downloadManager = mockk { every { getDownloadCount() } returns 7 },
            getAnimelibAnime = mockk { coEvery { await() } returns listOf(completedAnime, inProgressAnime, notStartedAnime) },
            getEpisodesByAnimeId = getEpisodes,
            getTracks = getTracks,
            preferences = prefs,
            trackerManager = trackerManager,
            ioDispatcher = testDispatcher,
            defaultDispatcher = testDispatcher,
        )

        advanceUntilIdle()

        val state = model.state.value as StatsScreenState.SuccessAnime
        assertFalse(state.isEmpty)
        assertEquals(3, state.overview.libraryAnimeCount)
        assertEquals(1, state.overview.completedAnimeCount)
        assertEquals(80 * 60_000L, state.overview.totalSeenDuration)
        assertEquals("1h 20m", state.overview.formattedWatchDuration)
        assertEquals(3, state.episodes.readEpisodeCount)
        assertEquals(6, state.episodes.totalEpisodeCount)
        assertEquals(50, state.overview.completionPercent)
        assertEquals(7, state.episodes.downloadCount)
        assertEquals(2, state.trackers.trackedTitleCount)
        assertEquals("8.50", state.trackers.formattedMeanScore)
        assertEquals(listOf("AniList"), state.trackers.trackerNames)
        assertEquals("Action", state.topGenres.first().name)
        assertEquals(2, state.topGenres.first().count)
        assertEquals(1, state.breakdown.first { it.kind == StatsData.BreakdownKind.COMPLETED }.count)
        assertEquals(1, state.breakdown.first { it.kind == StatsData.BreakdownKind.IN_PROGRESS }.count)
        assertEquals(1, state.breakdown.first { it.kind == StatsData.BreakdownKind.NOT_STARTED }.count)
    }

    // -------------------------------------------------------------------------
    // MangaStatsScreenModel tests
    // -------------------------------------------------------------------------

    @Test
    fun `MangaStatsScreenModel handles empty library gracefully without blank state`() = runTest(testDispatcher) {
        val prefs = mockPreferences()
        val model = MangaStatsScreenModel(
            downloadManager = mockk { every { getDownloadCount() } returns 0 },
            getLibraryManga = mockk { coEvery { await() } returns emptyList() },
            getTotalReadDuration = mockk { coEvery { await() } returns 0L },
            getTracks = mockk { coEvery { await(any()) } returns emptyList() },
            preferences = prefs,
            trackerManager = mockk { every { loggedInTrackers() } returns emptyList() },
            ioDispatcher = testDispatcher,
            defaultDispatcher = testDispatcher,
        )

        advanceUntilIdle()

        val state = model.state.value as StatsScreenState.SuccessManga
        assertTrue(state.isEmpty)
        assertEquals("0", state.chapters.formattedReadCount)
        assertEquals("", state.overview.formattedReadDuration)
        assertEquals("—", state.trackers.formattedMeanScore)
        assertTrue(state.breakdown.isEmpty())
        assertTrue(state.topGenres.isEmpty())
    }

    @Test
    fun `MangaStatsScreenModel aggregates chapters read duration genres and trackers`() = runTest(testDispatcher) {
        val prefs = mockPreferences()
        val completedManga = LibraryManga(
            manga = Manga.create().copy(
                id = 10L,
                title = "Berserk",
                status = SManga.COMPLETED.toLong(),
                genre = listOf("Seinen", "Action"),
            ),
            category = 0L,
            totalChapters = 1_000L,
            readCount = 1_000L,
            bookmarkCount = 0L,
            latestUpload = 0L,
            chapterFetchedAt = 0L,
            lastRead = 0L,
        )
        val inProgressManga = LibraryManga(
            manga = Manga.create().copy(
                id = 20L,
                title = "Vagabond",
                status = SManga.ONGOING.toLong(),
                genre = listOf("Action", "Historical"),
            ),
            category = 0L,
            totalChapters = 1_000L,
            readCount = 234L,
            bookmarkCount = 0L,
            latestUpload = 0L,
            chapterFetchedAt = 0L,
            lastRead = 0L,
        )
        val unreadManga = LibraryManga(
            manga = Manga.create().copy(
                id = 30L,
                title = "Vinland Saga",
                status = SManga.ONGOING.toLong(),
                genre = listOf("Historical"),
            ),
            category = 0L,
            totalChapters = 200L,
            readCount = 0L,
            bookmarkCount = 0L,
            latestUpload = 0L,
            chapterFetchedAt = 0L,
            lastRead = 0L,
        )

        val mal = mockk<BaseMangaTracker> {
            every { id } returns 1L
            every { name } returns "MyAnimeList"
            every { mangaService } returns this
            every { get10PointScore(any()) } answers {
                firstArg<MangaTrack>().score
            }
        }

        val getTracks = mockk<GetMangaTracks>()
        coEvery { getTracks.await(10L) } returns listOf(mangaTrack(mangaId = 10L, trackerId = 1L, score = 9.5))
        coEvery { getTracks.await(20L) } returns listOf(mangaTrack(mangaId = 20L, trackerId = 1L, score = 0.0)) // unrated
        coEvery { getTracks.await(30L) } returns emptyList()

        val trackerManager = mockk<TrackerManager> {
            every { loggedInTrackers() } returns listOf(mal)
            every { get(1L) } returns mal
        }

        val model = MangaStatsScreenModel(
            downloadManager = mockk { every { getDownloadCount() } returns 15 },
            getLibraryManga = mockk { coEvery { await() } returns listOf(completedManga, inProgressManga, unreadManga) },
            getTotalReadDuration = mockk { coEvery { await() } returns (2 * 24 + 5) * 60 * 60_000L },
            getTracks = getTracks,
            preferences = prefs,
            trackerManager = trackerManager,
            ioDispatcher = testDispatcher,
            defaultDispatcher = testDispatcher,
        )

        advanceUntilIdle()

        val state = model.state.value as StatsScreenState.SuccessManga
        assertFalse(state.isEmpty)
        assertEquals(3, state.overview.libraryMangaCount)
        assertEquals(1, state.overview.completedMangaCount)
        assertEquals("1,234", state.chapters.formattedReadCount)
        assertEquals("2,200", state.chapters.formattedTotalCount)
        assertEquals(56, state.overview.completionPercent)
        assertEquals("2d 5h", state.overview.formattedReadDuration)
        assertEquals(15, state.chapters.downloadCount)
        assertEquals(2, state.trackers.trackedTitleCount)
        assertEquals("9.50", state.trackers.formattedMeanScore)
        assertEquals(listOf("MyAnimeList"), state.trackers.trackerNames)
        assertEquals("Action", state.topGenres.first().name)
        assertEquals(2, state.topGenres.first().count)
        assertEquals(1, state.breakdown.first { it.kind == StatsData.BreakdownKind.COMPLETED }.count)
        assertEquals(1, state.breakdown.first { it.kind == StatsData.BreakdownKind.IN_PROGRESS }.count)
        assertEquals(1, state.breakdown.first { it.kind == StatsData.BreakdownKind.NOT_STARTED }.count)
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private abstract class BaseAnimeTracker(id: Long, name: String) : BaseTracker(id, name), AnimeTracker

    private abstract class BaseMangaTracker(id: Long, name: String) : BaseTracker(id, name), MangaTracker

    private fun mockPreferences(): LibraryPreferences = mockk {
        every { animeUpdateCategories() } returns mockk { every { get() } returns emptySet() }
        every { animeUpdateCategoriesExclude() } returns mockk { every { get() } returns emptySet() }
        every { mangaUpdateCategories() } returns mockk { every { get() } returns emptySet() }
        every { mangaUpdateCategoriesExclude() } returns mockk { every { get() } returns emptySet() }
        every { autoUpdateItemRestrictions() } returns mockk { every { get() } returns emptySet() }
    }

    private fun animeTrack(animeId: Long, trackerId: Long, score: Double) = AnimeTrack(
        id = animeId,
        animeId = animeId,
        trackerId = trackerId,
        remoteId = animeId,
        libraryId = null,
        title = "Title $animeId",
        lastEpisodeSeen = 1.0,
        totalEpisodes = 12L,
        status = 1L,
        score = score,
        remoteUrl = "",
        startDate = 0L,
        finishDate = 0L,
        private = false,
    )

    private fun mangaTrack(mangaId: Long, trackerId: Long, score: Double) = MangaTrack(
        id = mangaId,
        mangaId = mangaId,
        trackerId = trackerId,
        remoteId = mangaId,
        libraryId = null,
        title = "Title $mangaId",
        lastChapterRead = 1.0,
        totalChapters = 100L,
        status = 1L,
        score = score,
        remoteUrl = "",
        startDate = 0L,
        finishDate = 0L,
        private = false,
    )
}
