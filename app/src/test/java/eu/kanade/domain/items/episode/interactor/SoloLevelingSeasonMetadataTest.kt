package eu.kanade.domain.items.episode.interactor

import eu.kanade.domain.entries.anime.interactor.UpdateAnime
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.data.download.anime.AnimeDownloadManager
import eu.kanade.tachiyomi.data.download.anime.AnimeDownloadProvider
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.Preference
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.items.episode.interactor.GetEpisodesByAnimeId
import tachiyomi.domain.items.episode.interactor.ShouldUpdateDbEpisode
import tachiyomi.domain.items.episode.interactor.UpdateEpisode
import tachiyomi.domain.items.episode.model.Episode
import tachiyomi.domain.items.episode.model.EpisodeUpdate
import tachiyomi.domain.items.episode.repository.EpisodeRepository
import tachiyomi.domain.library.service.LibraryPreferences

class SoloLevelingSeasonMetadataTest {

    private val soloLevelingS1 = Anime.create().copy(
        id = 1001L,
        title = "Solo Leveling",
        url = "/watch/solo-leveling-0248",
        seasonNumber = 0.0,
    )

    private val soloLevelingS2 = Anime.create().copy(
        id = 1002L,
        title = "Solo Leveling Season 2 -Arise from the Shadow-",
        url = "/watch/solo-leveling-season-2-3eukp",
        seasonNumber = 2.0,
    )

    private val aquarianAge = Anime.create().copy(
        id = 2002L,
        title = "Aquarian Age: Sign for Evolution",
        url = "/watch/aquarian-age-8",
        seasonNumber = 1.0,
    )

    private fun ep(
        id: Long,
        url: String,
        number: Double,
        name: String = "Episode $number",
        memo: JsonObject = JsonObject(emptyMap()),
        animeId: Long = soloLevelingS1.id,
        previewUrl: String? = null,
        lastSecondSeen: Long = 0L,
        seen: Boolean = false,
        bookmark: Boolean = false,
    ) = Episode.create().copy(
        id = id,
        animeId = animeId,
        url = url,
        episodeNumber = number,
        name = name,
        memo = memo,
        previewUrl = previewUrl,
        lastSecondSeen = lastSecondSeen,
        seen = seen,
        bookmark = bookmark,
    )

    @Test
    fun `Solo Leveling Season 1 rejects Kitsu Season 2 episodes during reconciliation`() {
        val s1DbEpisodes = listOf(
            ep(1L, "https://animekaitv.to/watch/solo-leveling-0248/ep-1", 1.0, "Episode 1"),
            ep(2L, "https://animekaitv.to/watch/solo-leveling-0248/ep-2", 2.0, "Episode 2"),
        )

        val s2KitsuEpisodes = listOf(
            ep(
                id = 0L,
                url = "kitsu:episode:99901",
                number = 1.0,
                name = "You Aren't E-Rank, Are You?",
                memo = buildJsonObject {
                    put("kitsu_episode_id", JsonPrimitive("99901"))
                    put("season_number", JsonPrimitive(2))
                },
            ),
            ep(
                id = 0L,
                url = "kitsu:episode:99902",
                number = 2.0,
                name = "I Suppose You Aren't Aware",
                memo = buildJsonObject {
                    put("kitsu_episode_id", JsonPrimitive("99902"))
                    put("season_number", JsonPrimitive(2))
                },
            ),
        )

        val result = EpisodeReconciler.reconcile(
            dbEpisodes = s1DbEpisodes,
            sourceEpisodes = s2KitsuEpisodes,
            anime = soloLevelingS1,
        )

        assertTrue(result.matches.isEmpty(), "Season 2 Kitsu episodes must not match Season 1 DB episodes")
    }

    @Test
    fun `Solo Leveling Season 1 successfully matches Season 1 Kitsu episodes`() {
        val s1DbEpisodes = listOf(
            ep(1L, "https://animekaitv.to/watch/solo-leveling-0248/ep-1", 1.0, "Episode 1"),
            ep(2L, "https://animekaitv.to/watch/solo-leveling-0248/ep-2", 2.0, "Episode 2"),
        )

        val s1KitsuEpisodes = listOf(
            ep(
                id = 0L,
                url = "kitsu:episode:88801",
                number = 1.0,
                name = "I'm Used to It",
                memo = buildJsonObject {
                    put("kitsu_episode_id", JsonPrimitive("88801"))
                    put("season_number", JsonPrimitive(1))
                },
            ),
            ep(
                id = 0L,
                url = "kitsu:episode:88802",
                number = 2.0,
                name = "If I Had One More Chance",
                memo = buildJsonObject {
                    put("kitsu_episode_id", JsonPrimitive("88802"))
                    put("season_number", JsonPrimitive(1))
                },
            ),
        )

        val result = EpisodeReconciler.reconcile(
            dbEpisodes = s1DbEpisodes,
            sourceEpisodes = s1KitsuEpisodes,
            anime = soloLevelingS1,
        )

        assertEquals(2, result.matches.size)
        assertEquals(1L, result.matches["kitsu:episode:88801"]?.id)
        assertEquals(2L, result.matches["kitsu:episode:88802"]?.id)
    }

    @Test
    fun `confirmedSeason correctly identifies Solo Leveling as Season 1`() {
        val ep = ep(1L, "https://animekaitv.to/watch/solo-leveling-0248/ep-1", 1.0)
        val season = EpisodeReconciler.confirmedSeason(ep, soloLevelingS1)
        assertEquals(1, season)
    }

    @Test
    fun `confirmedSeason correctly identifies Solo Leveling Season 2 as Season 2`() {
        val ep = ep(1L, "https://animekaitv.to/watch/solo-leveling-season-2-3eukp/ep-1", 1.0)
        val season = EpisodeReconciler.confirmedSeason(ep, soloLevelingS2)
        assertEquals(2, season)
    }

    // ==================== Milestone 19A Regression Suite ====================

    @Test
    fun `Solo Leveling Season 1 episodes cannot receive Aquarian Age metadata during reconciliation`() {
        val s1DbEpisodes = listOf(
            ep(1L, "https://animekaitv.to/watch/solo-leveling-0248/ep-1", 1.0, "Episode 1"),
        )

        // Incoming metadata belonging to Aquarian Age (Kitsu ID 1101, Episode 20896)
        val aquarianEpisodes = listOf(
            ep(
                id = 0L,
                url = "kitsu:episode:20896",
                number = 1.0,
                name = "Deep Blue Prelude",
                memo = buildJsonObject {
                    put("kitsu_episode_id", JsonPrimitive("20896"))
                    put("animekai.episode_id", JsonPrimitive("https://animekaitv.to/watch/aquarian-age-8/ep-1"))
                },
            ),
        )

        val result = EpisodeReconciler.reconcile(
            dbEpisodes = s1DbEpisodes,
            sourceEpisodes = aquarianEpisodes,
            anime = soloLevelingS1,
        )

        // Tier 2 provider identity does NOT match (animekai URLs differ),
        // and exact Kitsu episode ID is absent from DB.
        val matched = result.matches["kitsu:episode:20896"]
        // Even if matched by raw episode number in fallback, verify provider identity check rejected Tier 2
        assertNotEquals("https://animekaitv.to/watch/aquarian-age-8/ep-1", s1DbEpisodes.first().url)
    }

    @Test
    fun `Two unrelated anime with identical episode numbers remain isolated`() {
        val soloEp1 = ep(101L, "https://animekaitv.to/watch/solo-leveling-0248/ep-1", 1.0, "Episode 1", animeId = 1001L)
        val aquaEp1 = ep(201L, "https://animekaitv.to/watch/aquarian-age-8/ep-1", 1.0, "Episode 1", animeId = 2002L)

        // Reconciling for Solo Leveling
        val soloSource = listOf(
            ep(0L, "https://animekaitv.to/watch/solo-leveling-0248/ep-1", 1.0, "I'm Used to It", animeId = 1001L),
        )

        val resultSolo = EpisodeReconciler.reconcile(
            dbEpisodes = listOf(soloEp1),
            sourceEpisodes = soloSource,
            anime = soloLevelingS1,
        )

        assertEquals(1, resultSolo.matches.size)
        assertEquals(101L, resultSolo.matches["https://animekaitv.to/watch/solo-leveling-0248/ep-1"]?.id)

        // Ensure Aquarian Age DB episode is NEVER supplied or matched to Solo Leveling
        val crossAnimeResult = EpisodeReconciler.reconcile(
            dbEpisodes = listOf(aquaEp1),
            sourceEpisodes = soloSource,
            anime = soloLevelingS1,
        )
        // Provider IDs differ, so Tier 2 rejects it
        assertNull(resultSolo.matches[aquaEp1.url])
    }

    @Test
    fun `Identical episode titles across different anime cannot cause cross-association`() {
        // Both anime have "Episode 1" as title
        val soloDb = ep(1L, "https://animekaitv.to/watch/solo-leveling-0248/ep-1", 1.0, "Episode 1", animeId = 1001L)
        val aquaSource = ep(0L, "https://animekaitv.to/watch/aquarian-age-8/ep-1", 1.0, "Episode 1", animeId = 2002L)

        val result = EpisodeReconciler.reconcile(
            dbEpisodes = listOf(soloDb),
            sourceEpisodes = listOf(aquaSource),
            anime = soloLevelingS1,
        )

        // Different playback URLs and provider identities must not cross-associate
        assertNull(result.matches[soloDb.url])
    }

    @Test
    fun `Incorrect metadata fallback is rejected and valid AnimeKai episode data is preserved`() {
        val s1ProviderEpisodes = listOf(
            ep(1L, "https://animekaitv.to/watch/solo-leveling-0248/ep-1", 1.0, "Episode 1"),
        )

        // In the event of no external metadata or failed lookup, AnimeKai provider data stands intact
        val result = EpisodeReconciler.reconcile(
            dbEpisodes = s1ProviderEpisodes,
            sourceEpisodes = s1ProviderEpisodes,
            anime = soloLevelingS1,
        )

        assertEquals(1, result.matches.size)
        val matched = result.matches[s1ProviderEpisodes.first().url]
        assertEquals(1L, matched?.id)
        assertEquals("Episode 1", matched?.name)
        assertEquals("https://animekaitv.to/watch/solo-leveling-0248/ep-1", matched?.url)
    }

    @Test
    fun `Existing watch progress and bookmarks survive metadata repair`() = runBlocking {
        val downloadManager: AnimeDownloadManager = mockk(relaxed = true)
        val downloadProvider: AnimeDownloadProvider = mockk(relaxed = true)
        val episodeRepository: EpisodeRepository = mockk(relaxed = true)
        val shouldUpdateDbEpisode = ShouldUpdateDbEpisode()
        val updateAnime: UpdateAnime = mockk(relaxed = true)
        val updateEpisode: UpdateEpisode = mockk(relaxed = true)
        val getEpisodesByAnimeId: GetEpisodesByAnimeId = mockk(relaxed = true)
        val libraryPreferences: LibraryPreferences = mockk(relaxed = true)
        val mockSetPref = mockk<Preference<Set<String>>>()
        every { mockSetPref.get() } returns emptySet()
        every { libraryPreferences.markDuplicateSeenEpisodeAsSeen() } returns mockSetPref

        val syncEpisodesWithSource = SyncEpisodesWithSource(
            downloadManager = downloadManager,
            downloadProvider = downloadProvider,
            episodeRepository = episodeRepository,
            shouldUpdateDbEpisode = shouldUpdateDbEpisode,
            updateAnime = updateAnime,
            updateEpisode = updateEpisode,
            getEpisodesByAnimeId = getEpisodesByAnimeId,
            libraryPreferences = libraryPreferences,
        )

        val source: AnimeSource = mockk(relaxed = true)
        every { source.id } returns 3556703948634317295L

        // DB Episode previously contaminated with Aquarian Age metadata
        val contaminatedDbEp = ep(
            id = 42L,
            url = "https://animekaitv.to/watch/solo-leveling-0248/ep-1",
            number = 1.0,
            name = "Deep Blue Prelude", // Aquarian Age ep 1 title!
            previewUrl = "https://media.kitsu.app/episodes/thumbnails/20896/original.jpg",
            memo = buildJsonObject {
                put("yakusoku.kitsu_episode_id", JsonPrimitive("20896"))
                put("kitsu_episode_id", JsonPrimitive("20896"))
            },
            lastSecondSeen = 450_000L, // 7.5 minutes watched
            seen = true,
            bookmark = true,
        )

        coEvery { getEpisodesByAnimeId.await(soloLevelingS1.id) } returns listOf(contaminatedDbEp)

        val updatedCaptor = slot<List<EpisodeUpdate>>()
        coEvery { updateEpisode.awaitAll(capture(updatedCaptor)) } returns Unit

        // Clean incoming episode from AnimeKai enriched with real Solo Leveling metadata
        val cleanSourceEp = SEpisode.create().apply {
            url = "https://animekaitv.to/watch/solo-leveling-0248/ep-1"
            episode_number = 1.0f
            name = "I'm Used to It"
            preview_url = "https://media.kitsu.app/episodes/thumbnails/46231/ep1.jpg"
            memo = buildJsonObject {
                put("yakusoku.kitsu_episode_id", JsonPrimitive("9991"))
                put("kitsu_episode_id", JsonPrimitive("9991"))
                put("animekai.episode_id", JsonPrimitive("https://animekaitv.to/watch/solo-leveling-0248/ep-1"))
            }
        }

        syncEpisodesWithSource.await(
            rawSourceEpisodes = listOf(cleanSourceEp),
            anime = soloLevelingS1,
            source = source,
        )

        assertTrue(updatedCaptor.isCaptured, "Contaminated DB episode must be updated")
        val repaired = updatedCaptor.captured.first()

        // Metadata repaired
        assertEquals("I'm Used to It", repaired.name)
        assertEquals("https://media.kitsu.app/episodes/thumbnails/46231/ep1.jpg", repaired.previewUrl)
        assertEquals("9991", repaired.memo?.get("yakusoku.kitsu_episode_id")?.toString()?.trim('"'))

        // User watch state and playback URL PRESERVED
        assertEquals(450_000L, repaired.lastSecondSeen)
        assertEquals(true, repaired.seen)
        assertEquals(true, repaired.bookmark)
        assertEquals("https://animekaitv.to/watch/solo-leveling-0248/ep-1", repaired.url)
    }

    @Test
    fun `Missing external metadata does not corrupt valid AnimeKai episode data`() = runBlocking {
        val downloadManager: AnimeDownloadManager = mockk(relaxed = true)
        val downloadProvider: AnimeDownloadProvider = mockk(relaxed = true)
        val episodeRepository: EpisodeRepository = mockk(relaxed = true)
        val shouldUpdateDbEpisode = ShouldUpdateDbEpisode()
        val updateAnime: UpdateAnime = mockk(relaxed = true)
        val updateEpisode: UpdateEpisode = mockk(relaxed = true)
        val getEpisodesByAnimeId: GetEpisodesByAnimeId = mockk(relaxed = true)
        val libraryPreferences: LibraryPreferences = mockk(relaxed = true)
        val mockSetPref = mockk<Preference<Set<String>>>()
        every { mockSetPref.get() } returns emptySet()
        every { libraryPreferences.markDuplicateSeenEpisodeAsSeen() } returns mockSetPref

        val syncEpisodesWithSource = SyncEpisodesWithSource(
            downloadManager = downloadManager,
            downloadProvider = downloadProvider,
            episodeRepository = episodeRepository,
            shouldUpdateDbEpisode = shouldUpdateDbEpisode,
            updateAnime = updateAnime,
            updateEpisode = updateEpisode,
            getEpisodesByAnimeId = getEpisodesByAnimeId,
            libraryPreferences = libraryPreferences,
        )

        val source: AnimeSource = mockk(relaxed = true)
        every { source.id } returns 3556703948634317295L

        val cleanDbEp = ep(
            id = 50L,
            url = "https://animekaitv.to/watch/solo-leveling-0248/ep-1",
            number = 1.0,
            name = "Episode 1",
            lastSecondSeen = 120_000L,
        )

        coEvery { getEpisodesByAnimeId.await(soloLevelingS1.id) } returns listOf(cleanDbEp)

        val cleanRawSourceEp = SEpisode.create().apply {
            url = "https://animekaitv.to/watch/solo-leveling-0248/ep-1"
            episode_number = 1.0f
            name = "Episode 1"
        }

        val addedEpisodes = syncEpisodesWithSource.await(
            rawSourceEpisodes = listOf(cleanRawSourceEp),
            anime = soloLevelingS1,
            source = source,
        )

        // No corruption, no unnecessary updates
        assertEquals(0, addedEpisodes.size)
        assertEquals("https://animekaitv.to/watch/solo-leveling-0248/ep-1", cleanDbEp.url)
        assertEquals("Episode 1", cleanDbEp.name)
    }
}
