package eu.kanade.tachiyomi.data.ytie.tracker

import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.data.track.anilist.ALTasteCollectionData
import eu.kanade.tachiyomi.data.track.anilist.ALTasteCollectionResult
import eu.kanade.tachiyomi.data.track.anilist.ALTasteMedia
import eu.kanade.tachiyomi.data.track.anilist.ALTasteMediaListCollection
import eu.kanade.tachiyomi.data.track.anilist.ALTasteMediaListEntry
import eu.kanade.tachiyomi.data.track.anilist.ALTasteMediaListGroup
import eu.kanade.tachiyomi.data.track.anilist.ALTasteStudioNode
import eu.kanade.tachiyomi.data.track.anilist.ALTasteStudios
import eu.kanade.tachiyomi.data.track.anilist.ALTasteTag
import eu.kanade.tachiyomi.data.track.anilist.ALTasteTitle
import eu.kanade.tachiyomi.data.track.anilist.Anilist
import eu.kanade.tachiyomi.data.track.anilist.AnilistApi
import eu.kanade.tachiyomi.data.track.kitsu.Kitsu
import eu.kanade.tachiyomi.data.track.myanimelist.MALTasteListItem
import eu.kanade.tachiyomi.data.track.myanimelist.MALTasteListNode
import eu.kanade.tachiyomi.data.track.myanimelist.MALTasteListPage
import eu.kanade.tachiyomi.data.track.myanimelist.MALTasteListStatus
import eu.kanade.tachiyomi.data.track.myanimelist.MALTasteNamedItem
import eu.kanade.tachiyomi.data.track.myanimelist.MyAnimeList
import eu.kanade.tachiyomi.data.track.myanimelist.MyAnimeListApi
import eu.kanade.tachiyomi.data.ytie.YtiePreferences
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import tachiyomi.core.common.preference.InMemoryPreferenceStore
import tachiyomi.domain.entries.anime.interactor.GetLibraryAnime
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.manga.interactor.GetLibraryManga
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.library.anime.LibraryAnime
import tachiyomi.domain.library.manga.LibraryManga
import tachiyomi.domain.track.anime.interactor.GetAnimeTracks
import tachiyomi.domain.track.anime.model.AnimeTrack
import tachiyomi.domain.track.manga.interactor.GetMangaTracks
import tachiyomi.domain.track.manga.model.MangaTrack
import java.io.File
import java.io.IOException
import java.nio.file.Files

class TrackerTasteSyncServiceTest {

    private lateinit var tempDir: File
    private lateinit var snapshotStore: TrackerTasteSnapshotStore
    private lateinit var prefs: YtiePreferences
    private lateinit var trackerManager: TrackerManager
    private lateinit var getLibraryAnime: GetLibraryAnime
    private lateinit var getLibraryManga: GetLibraryManga
    private lateinit var getAnimeTracks: GetAnimeTracks
    private lateinit var getMangaTracks: GetMangaTracks

    @Before
    fun setUp() {
        tempDir = Files.createTempDirectory("tracker_taste_test").toFile()
        snapshotStore = TrackerTasteSnapshotStore(tempDir)
        prefs = YtiePreferences(InMemoryPreferenceStore())
        trackerManager = mockk()
        getLibraryAnime = mockk()
        getLibraryManga = mockk()
        getAnimeTracks = mockk()
        getMangaTracks = mockk()
        coEvery { getLibraryAnime.await() } returns emptyList()
        coEvery { getLibraryManga.await() } returns emptyList()
    }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    private fun createService(
        nowMs: Long = 1_700_000_000_000L,
        onPostSyncRefresh: (suspend () -> Unit)? = null,
    ): TrackerTasteSyncService {
        return TrackerTasteSyncService(
            trackerManager = trackerManager,
            ytiePreferences = prefs,
            snapshotStore = snapshotStore,
            getLibraryAnime = getLibraryAnime,
            getLibraryManga = getLibraryManga,
            getAnimeTracks = getAnimeTracks,
            getMangaTracks = getMangaTracks,
            nowUtcMs = { nowMs },
            onPostSyncRefresh = onPostSyncRefresh,
        )
    }

    @Test
    fun `anilist parser normalizes score filters spoiler and low-rank tags and deduplicates`() {
        val raw = ALTasteCollectionResult(
            data = ALTasteCollectionData(
                mediaListCollection = ALTasteMediaListCollection(
                    lists = listOf(
                        ALTasteMediaListGroup(
                            entries = listOf(
                                ALTasteMediaListEntry(
                                    status = "COMPLETED",
                                    score = 85.0,
                                    progress = 12,
                                    repeat = 1,
                                    updatedAt = 1_700_000_100L,
                                    media = ALTasteMedia(
                                        id = 1001L,
                                        idMal = 5001L,
                                        title = ALTasteTitle(
                                            english = "Test Show",
                                            romaji = "Test Bangumi",
                                            userPreferred = "Test Show",
                                        ),
                                        format = "TV",
                                        episodes = 12,
                                        genres = listOf("Sci-Fi", "Thriller"),
                                        tags = listOf(
                                            ALTasteTag("Time Travel", rank = 90),
                                            ALTasteTag("Twist Ending", rank = 95, isMediaSpoiler = true),
                                            ALTasteTag("Major Death", rank = 88, isGeneralSpoiler = true),
                                            ALTasteTag("Niche Tag", rank = 55),
                                            ALTasteTag("Psychological", rank = 60),
                                        ),
                                        studios = ALTasteStudios(listOf(ALTasteStudioNode("Studio A"))),
                                    ),
                                ),
                                // Older duplicate in a custom list should be ignored
                                ALTasteMediaListEntry(
                                    status = "CURRENT",
                                    score = 0.0,
                                    progress = 5,
                                    updatedAt = 1_700_000_000L,
                                    media = ALTasteMedia(
                                        id = 1001L,
                                        idMal = 5001L,
                                        title = ALTasteTitle(userPreferred = "Test Show"),
                                    ),
                                ),
                                // Unrated entry (score 0 -> null)
                                ALTasteMediaListEntry(
                                    status = "PLANNING",
                                    score = 0.0,
                                    progress = 0,
                                    media = ALTasteMedia(
                                        id = 1002L,
                                        idMal = 5002L,
                                        title = ALTasteTitle(romaji = "Unrated Anime"),
                                    ),
                                ),
                            ),
                        ),
                    ),
                ),
            ),
        )

        val entries = AnilistApi.parseUserTasteCollection(raw, TrackerMediaType.ANIME)
        assertEquals(2, entries.size)

        val first = entries.first { it.remoteId == 1001L }
        assertEquals(85.0, first.normalizedScore!!, 0.001)
        assertEquals(TrackerTasteStatus.COMPLETED, first.status)
        assertEquals(listOf("Time Travel", "Psychological"), first.tags)
        assertEquals(listOf("Studio A"), first.studiosOrAuthors)
        assertEquals(1_700_000_100_000L, first.updatedAtUtcMs)

        val second = entries.first { it.remoteId == 1002L }
        assertNull(second.normalizedScore)
        assertEquals(TrackerTasteStatus.PLANNING, second.status)
        assertEquals("Unrated Anime", second.title)
    }

    @Test
    fun `mal parser normalizes scores and maps repeating and statuses`() {
        assertNull(MyAnimeListApi.normalizeMalScore(0))
        assertEquals(80.0, MyAnimeListApi.normalizeMalScore(8)!!, 0.001)
        assertEquals(100.0, MyAnimeListApi.normalizeMalScore(10)!!, 0.001)

        val animePage = MALTasteListPage(
            data = listOf(
                MALTasteListItem(
                    node = MALTasteListNode(
                        id = 5001L,
                        title = "Test Show",
                        mediaType = "tv",
                        numEpisodes = 12,
                        genres = listOf(MALTasteNamedItem("Sci-Fi"), MALTasteNamedItem("Drama")),
                        studios = listOf(MALTasteNamedItem("Studio A")),
                    ),
                    listStatus = MALTasteListStatus(
                        status = "watching",
                        score = 8,
                        numEpisodesWatched = 6,
                        isRewatching = true,
                        updatedAt = "2024-01-01T00:00:00+00:00",
                    ),
                ),
                MALTasteListItem(
                    node = MALTasteListNode(id = 5002L, title = "Unrated"),
                    listStatus = MALTasteListStatus(status = "on_hold", score = 0),
                ),
            ),
        )
        val animeEntries = MyAnimeListApi.parseTasteListPage(animePage, TrackerMediaType.ANIME, trackerId = 1L)
        assertEquals(2, animeEntries.size)
        assertEquals(TrackerTasteStatus.REPEATING, animeEntries[0].status)
        assertEquals(80.0, animeEntries[0].normalizedScore!!, 0.001)
        assertEquals(5001L, animeEntries[0].malId)
        assertEquals("TV", animeEntries[0].format)
        assertNotNull(animeEntries[0].updatedAtUtcMs)
        assertEquals(TrackerTasteStatus.PAUSED, animeEntries[1].status)
        assertNull(animeEntries[1].normalizedScore)

        val mangaPage = MALTasteListPage(
            data = listOf(
                MALTasteListItem(
                    node = MALTasteListNode(id = 7001L, title = "Test Manga", mediaType = "manga", numChapters = 50),
                    listStatus = MALTasteListStatus(
                        status = "reading",
                        score = 9,
                        numChaptersRead = 20,
                        isRereading = true,
                    ),
                ),
            ),
        )
        val mangaEntries = MyAnimeListApi.parseTasteListPage(mangaPage, TrackerMediaType.MANGA, trackerId = 1L)
        assertEquals(TrackerTasteStatus.REPEATING, mangaEntries[0].status)
        assertEquals(90.0, mangaEntries[0].normalizedScore!!, 0.001)
        assertEquals(20, mangaEntries[0].progress)
        assertEquals(50, mangaEntries[0].totalUnits)
    }

    @Test
    fun `deduplicates overlapping anilist and mal entries by malId merging metadata`() {
        val anilistEntry = TrackerTasteEntry(
            trackerId = TrackerManager.ANILIST,
            trackerName = "AniList",
            mediaType = TrackerMediaType.ANIME,
            remoteId = 1001L,
            anilistId = 1001L,
            malId = 5001L,
            title = "Steins;Gate",
            status = TrackerTasteStatus.COMPLETED,
            normalizedScore = 85.0,
            progress = 24,
            totalUnits = 24,
            genres = listOf("Sci-Fi"),
            tags = listOf("Time Travel"),
            studiosOrAuthors = listOf("White Fox"),
            format = "TV",
            updatedAtUtcMs = 1_000L,
        )
        val malEntry = TrackerTasteEntry(
            trackerId = 1L,
            trackerName = "MyAnimeList",
            mediaType = TrackerMediaType.ANIME,
            remoteId = 5001L,
            anilistId = null,
            malId = 5001L,
            title = "Steins;Gate",
            status = TrackerTasteStatus.COMPLETED,
            normalizedScore = 80.0,
            progress = 24,
            totalUnits = 24,
            genres = listOf("sci-fi", "Thriller"),
            tags = emptyList(),
            studiosOrAuthors = listOf("White Fox"),
            format = "TV",
            updatedAtUtcMs = 2_000L,
        )

        val dedupedForward = TrackerTasteSyncService.deduplicateEntries(listOf(anilistEntry, malEntry))
        assertEquals(1, dedupedForward.size)
        assertEquals(1001L, dedupedForward[0].anilistId)
        assertEquals(5001L, dedupedForward[0].malId)
        assertEquals(85.0, dedupedForward[0].normalizedScore!!, 0.001)
        assertEquals(listOf("Sci-Fi", "Thriller"), dedupedForward[0].genres)
        assertEquals(listOf("Time Travel"), dedupedForward[0].tags)

        val dedupedReverse = TrackerTasteSyncService.deduplicateEntries(listOf(malEntry, anilistEntry))
        assertEquals(1, dedupedReverse.size)
        assertEquals(1001L, dedupedReverse[0].anilistId)
        assertEquals(5001L, dedupedReverse[0].malId)
        assertEquals(85.0, dedupedReverse[0].normalizedScore!!, 0.001)
        assertEquals(listOf("Time Travel"), dedupedReverse[0].tags)
    }

    @Test
    fun `partial failure keeps healthy tracker and falls back to local tracks for failing tracker`() = runTest {
        val anilist = mockk<Anilist>()
        val mal = mockk<MyAnimeList>()
        every { anilist.id } returns TrackerManager.ANILIST
        every { anilist.name } returns "AniList"
        every { mal.id } returns 1L
        every { mal.name } returns "MyAnimeList"
        every { trackerManager.loggedInTrackers() } returns listOf(anilist, mal)

        coEvery { anilist.fetchTasteEntries() } throws IOException("Network down")
        coEvery { mal.fetchTasteEntries() } returns (
            listOf(
                TrackerTasteEntry(
                    trackerId = 1L,
                    trackerName = "MyAnimeList",
                    mediaType = TrackerMediaType.ANIME,
                    remoteId = 5001L,
                    malId = 5001L,
                    title = "MAL Anime",
                    status = TrackerTasteStatus.COMPLETED,
                    normalizedScore = 80.0,
                ),
            ) to listOf(
                TrackerTasteEntry(
                    trackerId = 1L,
                    trackerName = "MyAnimeList",
                    mediaType = TrackerMediaType.MANGA,
                    remoteId = 6001L,
                    malId = 6001L,
                    title = "MAL Manga",
                    status = TrackerTasteStatus.CURRENT,
                    normalizedScore = 90.0,
                ),
            )
            )

        val fallbackAnime = mockk<Anime>(relaxed = true) {
            every { title } returns "Fallback Anime"
            every { genre } returns listOf("Action")
            every { author } returns null
            every { artist } returns null
            every { memo } returns kotlinx.serialization.json.JsonObject(emptyMap())
        }
        val fallbackLibraryAnime = mockk<LibraryAnime> {
            every { id } returns 42L
            every { anime } returns fallbackAnime
            every { lastSeen } returns 1_699_000_000_000L
        }
        val fallbackTrack = AnimeTrack(
            id = 1L,
            animeId = 42L,
            trackerId = TrackerManager.ANILIST,
            remoteId = 999L,
            libraryId = 10L,
            title = "Fallback Anime",
            lastEpisodeSeen = 10.0,
            totalEpisodes = 12L,
            status = Anilist.WATCHING,
            score = 85.0,
            remoteUrl = "",
            startDate = 0L,
            finishDate = 0L,
            private = false,
        )
        every { anilist.get10PointScore(fallbackTrack) } returns 8.5
        coEvery { getLibraryAnime.await() } returns listOf(fallbackLibraryAnime)
        coEvery { getAnimeTracks.await(42L) } returns listOf(fallbackTrack)

        val service = createService(nowMs = 1_700_000_500_000L)
        val result = service.syncConnectedTrackers()

        assertTrue(result is TrackerTasteSyncResult.Success)
        val success = result as TrackerTasteSyncResult.Success
        assertEquals(listOf(1L), success.syncedTrackerIds)
        assertEquals(listOf(TrackerManager.ANILIST), success.failedTrackerIds)
        assertEquals(2, success.snapshot.animeEntries.size)
        assertEquals(1, success.snapshot.mangaEntries.size)
        val fallbackEntry = success.snapshot.animeEntries.first { it.remoteId == 999L }
        assertEquals(85.0, fallbackEntry.normalizedScore!!, 0.001)
        assertEquals(listOf("Action"), fallbackEntry.genres)
        assertEquals(1_700_000_500_000L, prefs.lastTrackerTasteSyncUtcMs().get())
        assertNotNull(snapshotStore.load())
    }

    @Test
    fun `disabled preference skips sync`() = runTest {
        prefs.useTrackerTaste().set(false)
        val result = createService().syncConnectedTrackers()
        assertEquals(TrackerTasteSyncResult.Skipped, result)
        assertNull(snapshotStore.load())
    }

    @Test
    fun `local extraction supports non-anilist-mal trackers for anime and manga`() = runTest {
        val kitsu = mockk<Kitsu>()
        every { kitsu.id } returns TrackerManager.KITSU
        every { kitsu.name } returns "Kitsu"
        every { trackerManager.loggedInTrackers() } returns listOf(kitsu)

        val anime = mockk<Anime>(relaxed = true) {
            every { title } returns "Kitsu Anime"
            every { genre } returns listOf("Fantasy")
            every { author } returns null
            every { artist } returns null
            every { memo } returns kotlinx.serialization.json.JsonObject(emptyMap())
        }
        val libAnime = mockk<LibraryAnime> {
            every { id } returns 1L
            every { this@mockk.anime } returns anime
            every { lastSeen } returns 1_000L
        }
        val animeTrack = AnimeTrack(
            id = 1L,
            animeId = 1L,
            trackerId = TrackerManager.KITSU,
            remoteId = 300L,
            libraryId = 1L,
            title = "Kitsu Anime",
            lastEpisodeSeen = 5.0,
            totalEpisodes = 12L,
            status = Kitsu.WATCHING,
            score = 7.5,
            remoteUrl = "",
            startDate = 0L,
            finishDate = 0L,
            private = false,
        )
        every { kitsu.get10PointScore(animeTrack) } returns 7.5

        val manga = mockk<Manga>(relaxed = true) {
            every { title } returns "Kitsu Manga"
            every { genre } returns listOf("Drama")
            every { author } returns "Author X"
            every { artist } returns null
        }
        val libManga = mockk<LibraryManga> {
            every { id } returns 2L
            every { this@mockk.manga } returns manga
            every { lastRead } returns 2_000L
        }
        val mangaTrack = MangaTrack(
            id = 2L,
            mangaId = 2L,
            trackerId = TrackerManager.KITSU,
            remoteId = 400L,
            libraryId = 2L,
            title = "Kitsu Manga",
            lastChapterRead = 10.0,
            totalChapters = 20L,
            status = Kitsu.COMPLETED,
            score = 0.0,
            remoteUrl = "",
            startDate = 0L,
            finishDate = 0L,
            private = false,
        )
        every { kitsu.get10PointScore(mangaTrack) } returns 0.0

        coEvery { getLibraryAnime.await() } returns listOf(libAnime)
        coEvery { getAnimeTracks.await(1L) } returns listOf(animeTrack)
        coEvery { getLibraryManga.await() } returns listOf(libManga)
        coEvery { getMangaTracks.await(2L) } returns listOf(mangaTrack)

        val result = createService().syncConnectedTrackers() as TrackerTasteSyncResult.Success
        assertEquals(1, result.snapshot.animeEntries.size)
        assertEquals(75.0, result.snapshot.animeEntries[0].normalizedScore!!, 0.001)
        assertEquals(TrackerTasteStatus.CURRENT, result.snapshot.animeEntries[0].status)

        assertEquals(1, result.snapshot.mangaEntries.size)
        assertNull(result.snapshot.mangaEntries[0].normalizedScore)
        assertEquals(TrackerTasteStatus.COMPLETED, result.snapshot.mangaEntries[0].status)
        assertEquals(listOf("Author X"), result.snapshot.mangaEntries[0].studiosOrAuthors)
    }

    @Test
    fun `snapshot store round-trips removes tracker clears and handles corrupt file`() {
        val snapshot = TrackerTasteSnapshot(
            syncedAtUtcMs = 1_700_000_000_000L,
            connectedTrackerIds = listOf(1L, 2L),
            animeEntries = listOf(
                TrackerTasteEntry(
                    trackerId = 1L,
                    trackerName = "MyAnimeList",
                    mediaType = TrackerMediaType.ANIME,
                    remoteId = 10L,
                    malId = 10L,
                    title = "MAL Entry",
                    status = TrackerTasteStatus.COMPLETED,
                    normalizedScore = 80.0,
                ),
                TrackerTasteEntry(
                    trackerId = 2L,
                    trackerName = "AniList",
                    mediaType = TrackerMediaType.ANIME,
                    remoteId = 20L,
                    anilistId = 20L,
                    title = "AL Entry",
                    status = TrackerTasteStatus.CURRENT,
                    normalizedScore = 85.0,
                ),
            ),
            mangaEntries = listOf(
                TrackerTasteEntry(
                    trackerId = 2L,
                    trackerName = "AniList",
                    mediaType = TrackerMediaType.MANGA,
                    remoteId = 30L,
                    anilistId = 30L,
                    title = "AL Manga",
                    status = TrackerTasteStatus.PLANNING,
                ),
            ),
        )

        assertTrue(snapshotStore.save(snapshot))
        assertEquals(snapshot, snapshotStore.load())
        assertTrue(File(tempDir, "ytie/tracker_taste_snapshot.json").exists())

        val afterRemove = snapshotStore.removeTracker(2L)
        assertNotNull(afterRemove)
        assertEquals(listOf(1L), afterRemove!!.connectedTrackerIds)
        assertEquals(1, afterRemove.animeEntries.size)
        assertEquals(1L, afterRemove.animeEntries[0].trackerId)
        assertTrue(afterRemove.mangaEntries.isEmpty())
        assertEquals(afterRemove, snapshotStore.load())

        // Corrupt JSON safety
        File(tempDir, "ytie/tracker_taste_snapshot.json").writeText("{not valid json")
        assertNull(snapshotStore.load())

        snapshotStore.clear()
        assertNull(snapshotStore.load())
    }

    @Test
    fun `ttl skips network when fresh and connected tracker ids match`() = runTest {
        val baseNow = 1_700_000_000_000L
        val anilist = mockk<Anilist>()
        every { anilist.id } returns TrackerManager.ANILIST
        every { anilist.name } returns "AniList"
        every { trackerManager.loggedInTrackers() } returns listOf(anilist)
        coEvery { anilist.fetchTasteEntries() } returns (emptyList<TrackerTasteEntry>() to emptyList())

        var refreshCount = 0
        val service = createService(nowMs = baseNow) { refreshCount++ }

        val first = service.syncConnectedTrackers(force = false, nowUtcMs = baseNow)
        assertTrue(first is TrackerTasteSyncResult.Success)
        assertEquals(1, refreshCount)
        coVerify(exactly = 1) { anilist.fetchTasteEntries() }

        // Within 24h TTL and identical connected IDs -> skipped without network or refresh
        val skipped = service.syncConnectedTrackers(
            force = false,
            nowUtcMs = baseNow + TrackerTasteSyncService.SYNC_TTL_MS - 1_000L,
        )
        assertEquals(TrackerTasteSyncResult.Skipped, skipped)
        assertEquals(1, refreshCount)
        coVerify(exactly = 1) { anilist.fetchTasteEntries() }

        // force = true bypasses TTL
        val forced = service.syncConnectedTrackers(
            force = true,
            nowUtcMs = baseNow + 60_000L,
        )
        assertTrue(forced is TrackerTasteSyncResult.Success)
        assertEquals(2, refreshCount)
        coVerify(exactly = 2) { anilist.fetchTasteEntries() }
    }

    @Test
    fun `force false resyncs when tracker added removed or ttl expired`() = runTest {
        val baseNow = 1_700_000_000_000L
        val anilist = mockk<Anilist>()
        val mal = mockk<MyAnimeList>()
        every { anilist.id } returns TrackerManager.ANILIST
        every { anilist.name } returns "AniList"
        every { mal.id } returns 1L
        every { mal.name } returns "MyAnimeList"
        coEvery { anilist.fetchTasteEntries() } returns (emptyList<TrackerTasteEntry>() to emptyList())
        coEvery { mal.fetchTasteEntries() } returns (emptyList<TrackerTasteEntry>() to emptyList())

        var refreshCount = 0
        val service = createService(nowMs = baseNow) { refreshCount++ }

        // Initial sync with AniList only
        every { trackerManager.loggedInTrackers() } returns listOf(anilist)
        assertTrue(service.syncConnectedTrackers(force = false, nowUtcMs = baseNow) is TrackerTasteSyncResult.Success)
        assertEquals(1, refreshCount)

        // Adding MAL invalidates TTL match even 1 minute later
        every { trackerManager.loggedInTrackers() } returns listOf(anilist, mal)
        val afterAdd = service.syncConnectedTrackers(force = false, nowUtcMs = baseNow + 60_000L)
        assertTrue(afterAdd is TrackerTasteSyncResult.Success)
        assertEquals(2, refreshCount)

        // Removing MAL invalidates TTL match
        every { trackerManager.loggedInTrackers() } returns listOf(anilist)
        val afterRemove = service.syncConnectedTrackers(force = false, nowUtcMs = baseNow + 120_000L)
        assertTrue(afterRemove is TrackerTasteSyncResult.Success)
        assertEquals(3, refreshCount)

        // After 24h TTL expires, same tracker list re-syncs
        val afterExpiry = service.syncConnectedTrackers(
            force = false,
            nowUtcMs = baseNow + 120_000L + TrackerTasteSyncService.SYNC_TTL_MS,
        )
        assertTrue(afterExpiry is TrackerTasteSyncResult.Success)
        assertEquals(4, refreshCount)

        // When all trackers disconnect, snapshot and timestamp clear and refresh fires
        every { trackerManager.loggedInTrackers() } returns emptyList()
        val afterDisconnect = service.syncConnectedTrackers(
            force = false,
            nowUtcMs = baseNow + 200_000L + TrackerTasteSyncService.SYNC_TTL_MS,
        )
        assertTrue(afterDisconnect is TrackerTasteSyncResult.Success)
        assertNull(snapshotStore.load())
        assertEquals(0L, prefs.lastTrackerTasteSyncUtcMs().get())
        assertEquals(5, refreshCount)
    }

    @Test
    fun `removeTrackerAndRefresh purges entries clears timestamp when empty and refreshes`() = runTest {
        val syncedAt = 1_700_000_000_000L
        snapshotStore.save(
            TrackerTasteSnapshot(
                syncedAtUtcMs = syncedAt,
                connectedTrackerIds = listOf(1L, 2L),
                animeEntries = listOf(
                    TrackerTasteEntry(
                        trackerId = 1L,
                        trackerName = "MyAnimeList",
                        mediaType = TrackerMediaType.ANIME,
                        remoteId = 10L,
                        malId = 10L,
                        title = "MAL Anime",
                        status = TrackerTasteStatus.COMPLETED,
                        normalizedScore = 80.0,
                    ),
                    TrackerTasteEntry(
                        trackerId = 2L,
                        trackerName = "AniList",
                        mediaType = TrackerMediaType.ANIME,
                        remoteId = 20L,
                        anilistId = 20L,
                        title = "AL Anime",
                        status = TrackerTasteStatus.CURRENT,
                        normalizedScore = 85.0,
                    ),
                ),
                mangaEntries = emptyList(),
            ),
        )
        prefs.lastTrackerTasteSyncUtcMs().set(syncedAt)

        var refreshCount = 0
        val service = createService { refreshCount++ }

        service.removeTrackerAndRefresh(2L)
        assertEquals(1, refreshCount)
        val mid = snapshotStore.load()
        assertNotNull(mid)
        assertEquals(listOf(1L), mid!!.connectedTrackerIds)
        assertEquals(1, mid.animeEntries.size)
        assertEquals(1L, mid.animeEntries[0].trackerId)
        assertEquals(syncedAt, prefs.lastTrackerTasteSyncUtcMs().get())

        service.removeTrackerAndRefresh(1L)
        assertEquals(2, refreshCount)
        assertNull(snapshotStore.load())
        assertEquals(0L, prefs.lastTrackerTasteSyncUtcMs().get())
    }

    @Test
    fun `snapshot store caches in memory stays coherent on writes and invalidates on external change or trim`() {
        val snapshot = TrackerTasteSnapshot(
            syncedAtUtcMs = 1_700_000_000_000L,
            connectedTrackerIds = listOf(1L, 2L),
            animeEntries = listOf(
                TrackerTasteEntry(
                    trackerId = 1L,
                    trackerName = "MyAnimeList",
                    mediaType = TrackerMediaType.ANIME,
                    remoteId = 10L,
                    malId = 10L,
                    title = "MAL Entry",
                    status = TrackerTasteStatus.COMPLETED,
                    normalizedScore = 80.0,
                ),
                TrackerTasteEntry(
                    trackerId = 2L,
                    trackerName = "AniList",
                    mediaType = TrackerMediaType.ANIME,
                    remoteId = 20L,
                    anilistId = 20L,
                    title = "AL Entry",
                    status = TrackerTasteStatus.CURRENT,
                    normalizedScore = 85.0,
                ),
            ),
            mangaEntries = emptyList(),
        )

        // save() populates memory cache; repeated load() calls return exact same instance
        assertTrue(snapshotStore.save(snapshot))
        val firstLoad = snapshotStore.load()
        val secondLoad = snapshotStore.load()
        assertSame(snapshot, firstLoad)
        assertSame(firstLoad, secondLoad)

        // invalidateMemoryCache() forces reload from disk (new instance, equal content)
        snapshotStore.invalidateMemoryCache()
        val reloaded = snapshotStore.load()
        assertEquals(snapshot, reloaded)
        assertNotSame(firstLoad, reloaded)
        assertSame(reloaded, snapshotStore.load())

        // removeTracker() updates cache atomically
        val afterRemove = snapshotStore.removeTracker(2L)
        assertNotNull(afterRemove)
        assertSame(afterRemove, snapshotStore.load())
        assertEquals(listOf(1L), afterRemove!!.connectedTrackerIds)

        // External file modification invalidates cache
        val file = File(tempDir, "ytie/tracker_taste_snapshot.json")
        val prevModified = file.lastModified()
        val externalSnapshot = afterRemove.copy(syncedAtUtcMs = 1_700_000_999_999L, mangaEntries = emptyList())
        val encoded = kotlinx.serialization.json.Json.encodeToString(
            TrackerTasteSnapshot.serializer(),
            externalSnapshot,
        )
        file.writeText(encoded, Charsets.UTF_8)
        file.setLastModified(prevModified + 2_000L)
        val afterExternalWrite = snapshotStore.load()
        assertEquals(externalSnapshot, afterExternalWrite)
        assertNotSame(afterRemove, afterExternalWrite)

        // clear() updates cache so subsequent load() returns null immediately
        snapshotStore.clear()
        assertNull(snapshotStore.load())
    }
}
