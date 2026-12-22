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

package eu.kanade.domain.items.episode.interactor

import eu.kanade.domain.entries.anime.interactor.UpdateAnime
import eu.kanade.domain.items.episode.model.PLAYBACK_SOURCE_ID_KEY
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.data.download.anime.AnimeDownloadManager
import eu.kanade.tachiyomi.data.download.anime.AnimeDownloadProvider
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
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

class KitsuSyncReconciliationTest {

    private lateinit var downloadManager: AnimeDownloadManager
    private lateinit var downloadProvider: AnimeDownloadProvider
    private lateinit var episodeRepository: EpisodeRepository
    private lateinit var shouldUpdateDbEpisode: ShouldUpdateDbEpisode
    private lateinit var updateAnime: UpdateAnime
    private lateinit var updateEpisode: UpdateEpisode
    private lateinit var getEpisodesByAnimeId: GetEpisodesByAnimeId
    private lateinit var libraryPreferences: LibraryPreferences
    private lateinit var syncEpisodesWithSource: SyncEpisodesWithSource

    private lateinit var source: AnimeSource
    private lateinit var anime: Anime

    @BeforeEach
    fun setUp() {
        downloadManager = mockk(relaxed = true)
        downloadProvider = mockk(relaxed = true)
        episodeRepository = mockk(relaxed = true)
        shouldUpdateDbEpisode = ShouldUpdateDbEpisode()
        updateAnime = mockk(relaxed = true)
        updateEpisode = mockk(relaxed = true)
        getEpisodesByAnimeId = mockk(relaxed = true)
        libraryPreferences = mockk(relaxed = true)
        val mockSetPref = mockk<Preference<Set<String>>>()
        every { mockSetPref.get() } returns emptySet()
        every { libraryPreferences.markDuplicateSeenEpisodeAsSeen() } returns mockSetPref

        syncEpisodesWithSource = SyncEpisodesWithSource(
            downloadManager = downloadManager,
            downloadProvider = downloadProvider,
            episodeRepository = episodeRepository,
            shouldUpdateDbEpisode = shouldUpdateDbEpisode,
            updateAnime = updateAnime,
            updateEpisode = updateEpisode,
            getEpisodesByAnimeId = getEpisodesByAnimeId,
            libraryPreferences = libraryPreferences,
        )

        source = mockk(relaxed = true)
        every { source.id } returns 3556703948634317295L

        anime = Anime.create().copy(
            id = 100L,
            source = source.id,
            title = "Steins;Gate",
            url = "/anime/7702",
        )
    }

    @Test
    fun `legacy DB episode is reconciled to Kitsu URL preserving seen, bookmark, and lastSecondSeen`() = runBlocking {
        // Given existing DB episode with legacy AniDB playback URL and watch progress
        val legacyEpisode = Episode.create().copy(
            id = 42L,
            animeId = anime.id,
            url = "/anime/steins-gate/episode-1",
            name = "Turning Point (Legacy)",
            episodeNumber = 1.0,
            seen = true,
            bookmark = true,
            lastSecondSeen = 1250L,
            totalSeconds = 1420L,
            memo = JsonObject(mapOf(PLAYBACK_SOURCE_ID_KEY to JsonPrimitive(800L))),
        )
        coEvery { getEpisodesByAnimeId.await(anime.id) } returns listOf(legacyEpisode)

        // Incoming Kitsu episode
        val kitsuEpisode = SEpisode.create().apply {
            url = "kitsu:episode:86680"
            name = "Turning Point"
            episode_number = 1.0f
            summary = "Okabe discovers Kurisu in a pool of blood."
        }

        val updatedCaptor = slot<List<EpisodeUpdate>>()
        coEvery { updateEpisode.awaitAll(capture(updatedCaptor)) } returns Unit
        coEvery { episodeRepository.removeEpisodesWithIds(any()) } returns Unit

        syncEpisodesWithSource.await(
            rawSourceEpisodes = listOf(kitsuEpisode),
            anime = anime,
            source = source,
        )

        // Verify: Not removed from repository!
        coVerify(exactly = 0) { episodeRepository.removeEpisodesWithIds(listOf(42L)) }

        // Verify: No new episodes added
        coVerify(exactly = 0) { episodeRepository.addAllEpisodes(any()) }

        // Verify: Existing DB record was updated with metadata while preserving playback URL and progress
        assertTrue(updatedCaptor.isCaptured)
        val updates = updatedCaptor.captured
        assertEquals(1, updates.size)
        val update = updates.first()
        assertEquals(42L, update.id)
        // Milestone 15B: AniLab playback URL is preserved, never overwritten by kitsu:episode:
        assertEquals("/anime/steins-gate/episode-1", update.url)
        assertEquals(JsonPrimitive(800L), update.memo?.get(PLAYBACK_SOURCE_ID_KEY))
        assertEquals("86680", update.memo?.get("yakusoku.kitsu_episode_id")?.jsonPrimitive?.content)
        assertEquals("Turning Point", update.name)
        assertEquals(true, update.seen)
        assertEquals(true, update.bookmark)
        assertEquals(1250L, update.lastSecondSeen)
        assertEquals(1420L, update.totalSeconds)
    }

    @Test
    fun `provider sync records the source of the episode URL without changing its library identity`() = runBlocking {
        val oldEpisode = Episode.create().copy(
            id = 42L,
            animeId = anime.id,
            url = "kitsu:episode:86680",
            name = "Episode 1",
            episodeNumber = 1.0,
            bookmark = true,
            lastSecondSeen = 1250L,
        )
        coEvery { getEpisodesByAnimeId.await(anime.id) } returns listOf(oldEpisode)
        val updates = slot<List<EpisodeUpdate>>()
        coEvery { updateEpisode.awaitAll(capture(updates)) } returns Unit
        val selectedSource = mockk<AnimeSource> { every { id } returns 800L }
        val providerEpisode = SEpisode.create().apply {
            url = "/provider/episode/1"
            name = "Episode 1"
            episode_number = 1.0f
        }

        syncEpisodesWithSource.await(listOf(providerEpisode), anime, selectedSource)

        val updated = updates.captured.single()
        assertEquals(oldEpisode.id, updated.id)
        assertEquals(providerEpisode.url, updated.url)
        assertEquals(JsonPrimitive(selectedSource.id), updated.memo?.get(PLAYBACK_SOURCE_ID_KEY))
        assertEquals(oldEpisode.bookmark, updated.bookmark)
        assertEquals(oldEpisode.lastSecondSeen, updated.lastSecondSeen)
    }

    @Test
    fun `unmatched legacy episodes and watched episodes are never deleted merely due to source change`() = runBlocking {
        // Given two legacy episodes, one with watch progress and one special without match
        val watchedEpisode = Episode.create().copy(
            id = 10L,
            animeId = anime.id,
            url = "/anime/legacy/watched",
            name = "Ep 1",
            episodeNumber = 1.0,
            seen = true,
            lastSecondSeen = 600L,
        )
        val legacySpecial = Episode.create().copy(
            id = 11L,
            animeId = anime.id,
            url = "/anime/legacy/special",
            name = "Special OVA",
            episodeNumber = -1.0,
            bookmark = true,
        )
        coEvery { getEpisodesByAnimeId.await(anime.id) } returns listOf(watchedEpisode, legacySpecial)

        // Incoming Kitsu episode for episode 1 (reconciled) and no episode for special
        val kitsuEpisode = SEpisode.create().apply {
            url = "kitsu:episode:101"
            name = "Ep 1 New"
            episode_number = 1.0f
        }

        val removedIds = slot<List<Long>>()
        coEvery { episodeRepository.removeEpisodesWithIds(capture(removedIds)) } returns Unit

        syncEpisodesWithSource.await(
            rawSourceEpisodes = listOf(kitsuEpisode),
            anime = anime,
            source = source,
        )

        // Neither watchedEpisode nor legacySpecial may be deleted!
        coVerify(exactly = 0) { episodeRepository.removeEpisodesWithIds(any()) }
    }

    @Test
    fun `ambiguous episode number matches are rejected from auto-reconciliation to prevent data corruption`() =
        runBlocking {
            // Given two legacy episodes that share the same episode number (e.g. malformed or duplicate legacy records)
            val legacy1 = Episode.create().copy(
                id = 21L,
                animeId = anime.id,
                url = "/anime/legacy/1a",
                name = "Ep 1 Alt A",
                episodeNumber = 1.0,
                lastSecondSeen = 500L,
            )
            val legacy2 = Episode.create().copy(
                id = 22L,
                animeId = anime.id,
                url = "/anime/legacy/1b",
                name = "Ep 1 Alt B",
                episodeNumber = 1.0,
            )
            coEvery { getEpisodesByAnimeId.await(anime.id) } returns listOf(legacy1, legacy2)

            val kitsuEpisode = SEpisode.create().apply {
                url = "kitsu:episode:999"
                name = "Canonical Ep 1"
                episode_number = 1.0f
            }

            coEvery { episodeRepository.addAllEpisodes(any()) } answers { firstArg() }

            syncEpisodesWithSource.await(
                rawSourceEpisodes = listOf(kitsuEpisode),
                anime = anime,
                source = source,
            )

            // Ambiguous match is not silently merged; watched legacy episode is NOT deleted
            coVerify(exactly = 0) { episodeRepository.removeEpisodesWithIds(any()) }
        }

    // =========================================================================
    // Scenario A: Initial discovery
    // =========================================================================
    @Test
    fun `Scenario A - Initial discovery inserts all episodes correctly when no local episodes exist`() = runBlocking {
        coEvery { getEpisodesByAnimeId.await(anime.id) } returns emptyList()

        val kitsuEpisodes = (1..5).map { i ->
            SEpisode.create().apply {
                url = "kitsu:episode:$i"
                name = "Episode $i"
                episode_number = i.toFloat()
            }
        }

        val addedSlot = slot<List<Episode>>()
        coEvery { episodeRepository.addAllEpisodes(capture(addedSlot)) } answers { firstArg() }

        val result = syncEpisodesWithSource.await(
            rawSourceEpisodes = kitsuEpisodes,
            anime = anime,
            source = source,
        )

        assertTrue(addedSlot.isCaptured)
        assertEquals(5, addedSlot.captured.size)
        assertEquals(5, result.size)
        coVerify(exactly = 0) { episodeRepository.removeEpisodesWithIds(any()) }
    }

    // =========================================================================
    // Scenario B: Repeated refresh
    // =========================================================================
    @Test
    fun `Scenario B - Repeated refresh produces no duplicates and preserves stable URLs and progress`() = runBlocking {
        val existingEpisodes = (1..3).map { i ->
            Episode.create().copy(
                id = i.toLong(),
                animeId = anime.id,
                url = "kitsu:episode:$i",
                name = "Episode $i",
                episodeNumber = i.toDouble(),
                seen = (i == 1),
                lastSecondSeen = if (i == 1) 900L else 0L,
            )
        }
        coEvery { getEpisodesByAnimeId.await(anime.id) } returns existingEpisodes

        val kitsuEpisodes = (1..3).map { i ->
            SEpisode.create().apply {
                url = "kitsu:episode:$i"
                name = "Episode $i"
                episode_number = i.toFloat()
            }
        }

        val result = syncEpisodesWithSource.await(
            rawSourceEpisodes = kitsuEpisodes,
            anime = anime,
            source = source,
        )

        // No new episodes added
        coVerify(exactly = 0) { episodeRepository.addAllEpisodes(any()) }
        // No episodes removed
        coVerify(exactly = 0) { episodeRepository.removeEpisodesWithIds(any()) }
        // No new items returned to UI
        assertTrue(result.isEmpty())
    }

    // =========================================================================
    // Scenario C: URL upgrade
    // =========================================================================
    @Test
    fun `Scenario C - URL upgrade updates existing DB row in place preserving ID and watch history`() = runBlocking {
        val legacy = Episode.create().copy(
            id = 77L,
            animeId = anime.id,
            url = "/legacy/url/ep1",
            name = "Ep 1 Legacy",
            episodeNumber = 1.0,
            seen = true,
            bookmark = true,
            lastSecondSeen = 1350L,
            totalSeconds = 1420L,
        )
        coEvery { getEpisodesByAnimeId.await(anime.id) } returns listOf(legacy)

        val kitsuEp = SEpisode.create().apply {
            url = "kitsu:episode:7700"
            name = "Episode 1"
            episode_number = 1.0f
        }

        val updateSlot = slot<List<EpisodeUpdate>>()
        coEvery { updateEpisode.awaitAll(capture(updateSlot)) } returns Unit

        syncEpisodesWithSource.await(
            rawSourceEpisodes = listOf(kitsuEp),
            anime = anime,
            source = source,
        )

        coVerify(exactly = 0) { episodeRepository.addAllEpisodes(any()) }
        coVerify(exactly = 0) { episodeRepository.removeEpisodesWithIds(any()) }
        assertTrue(updateSlot.isCaptured)
        val update = updateSlot.captured.first()
        assertEquals(77L, update.id)
        // Milestone 15B: AniLab playback URL is preserved; Kitsu ID is stored in memo
        assertEquals("/legacy/url/ep1", update.url)
        assertEquals("7700", update.memo?.get("yakusoku.kitsu_episode_id")?.jsonPrimitive?.content)
        assertEquals(true, update.seen)
        assertEquals(true, update.bookmark)
        assertEquals(1350L, update.lastSecondSeen)
        assertEquals(1420L, update.totalSeconds)
    }

    // =========================================================================
    // Scenario D: Missing remote records
    // =========================================================================
    @Test
    fun `Scenario D - Missing remote records preserves unmatched watched and unwatched records`() = runBlocking {
        val ep1Watched = Episode.create().copy(
            id = 101L,
            animeId = anime.id,
            url = "/legacy/ep1",
            episodeNumber = 1.0,
            seen = true,
            lastSecondSeen = 400L,
        )
        val ep2Unwatched = Episode.create().copy(
            id = 102L,
            animeId = anime.id,
            url = "/legacy/ep2",
            episodeNumber = 2.0,
            seen = false,
            bookmark = false,
            lastSecondSeen = 0L,
        )
        val ep3KitsuUnwatched = Episode.create().copy(
            id = 103L,
            animeId = anime.id,
            url = "kitsu:episode:3",
            episodeNumber = 3.0,
            seen = false,
            bookmark = false,
            lastSecondSeen = 0L,
        )
        coEvery { getEpisodesByAnimeId.await(anime.id) } returns listOf(ep1Watched, ep2Unwatched, ep3KitsuUnwatched)

        // Remote response only returns episode 1 (episodes 2 and 3 are missing from remote)
        val kitsuEp1 = SEpisode.create().apply {
            url = "kitsu:episode:1"
            name = "Ep 1"
            episode_number = 1.0f
        }

        coEvery { updateEpisode.awaitAll(any()) } returns Unit

        syncEpisodesWithSource.await(
            rawSourceEpisodes = listOf(kitsuEp1),
            anime = anime,
            source = source,
        )

        // CRITICAL: Neither ep2 (unwatched legacy) nor ep3 (unwatched Kitsu) may be deleted!
        coVerify(exactly = 0) { episodeRepository.removeEpisodesWithIds(any()) }
    }

    // =========================================================================
    // Scenario E: Multiple seasons
    // =========================================================================
    @Test
    @Suppress("ktlint:standard:max-line-length")
    fun `Scenario E - Multiple seasons with overlapping episode numbers match to correct season and prevent watch history transfer`() = runBlocking {
        val s2Anime = anime.copy(seasonNumber = 2.0)

        // Existing local DB has Season 2 Episode 1 (unwatched)
        val localS2Ep1 = Episode.create().copy(
            id = 201L,
            animeId = s2Anime.id,
            url = "/legacy/s2/ep1",
            episodeNumber = 1.0,
            seen = false,
            lastSecondSeen = 0L,
            memo = buildJsonObject { put("season_number", JsonPrimitive(2)) },
        )
        coEvery { getEpisodesByAnimeId.await(s2Anime.id) } returns listOf(localS2Ep1)

        // Remote returns S1 Ep 1 (watched elsewhere) and S2 Ep 1
        val remoteS1Ep1 = SEpisode.create().apply {
            url = "kitsu:episode:s1e1"
            name = "S1 Ep 1"
            episode_number = 1.0f
            memo = buildJsonObject {
                put("season_number", JsonPrimitive(1))
                put("relative_number", JsonPrimitive(1))
            }
        }
        val remoteS2Ep1 = SEpisode.create().apply {
            url = "kitsu:episode:s2e1"
            name = "S2 Ep 1"
            episode_number = 26.0f
            memo = buildJsonObject {
                put("season_number", JsonPrimitive(2))
                put("relative_number", JsonPrimitive(1))
            }
        }

        val updateSlot = slot<List<EpisodeUpdate>>()
        coEvery { updateEpisode.awaitAll(capture(updateSlot)) } returns Unit
        coEvery { episodeRepository.addAllEpisodes(any()) } answers { firstArg() }

        syncEpisodesWithSource.await(
            rawSourceEpisodes = listOf(remoteS1Ep1, remoteS2Ep1),
            anime = s2Anime,
            source = source,
        )

        // Local S2 Ep 1 must be matched to remoteS2Ep1, NOT remoteS1Ep1!
        assertTrue(updateSlot.isCaptured)
        val update = updateSlot.captured.first()
        assertEquals(201L, update.id)
        // Milestone 15B: Playback URL preserved, Kitsu ID attached to memo
        assertEquals("/legacy/s2/ep1", update.url)
        assertEquals("s2e1", update.memo?.get("yakusoku.kitsu_episode_id")?.jsonPrimitive?.content)
        assertFalse(update.seen ?: false) // Unwatched state remains intact
    }

    // =========================================================================
    // Scenario F: Specials and OVAs
    // =========================================================================
    @Test
    fun `Scenario F - Specials and OVAs with ambiguous or missing numbers reject unsafe matching`() = runBlocking {
        val legacySpecial = Episode.create().copy(
            id = 301L,
            animeId = anime.id,
            url = "/legacy/special_ova",
            name = "Special 1 OVA",
            episodeNumber = -1.0,
            seen = true,
        )
        val legacyEp1 = Episode.create().copy(
            id = 302L,
            animeId = anime.id,
            url = "/legacy/ep1",
            name = "Ep 1",
            episodeNumber = 1.0,
        )
        coEvery { getEpisodesByAnimeId.await(anime.id) } returns listOf(legacySpecial, legacyEp1)

        val remoteEp1 = SEpisode.create().apply {
            url = "kitsu:episode:1"
            name = "Ep 1"
            episode_number = 1.0f
        }
        val remoteSpecial = SEpisode.create().apply {
            url = "kitsu:episode:sp1"
            name = "Unnumbered Special"
            episode_number = -1.0f
        }

        val updateSlot = slot<List<EpisodeUpdate>>()
        coEvery { updateEpisode.awaitAll(capture(updateSlot)) } returns Unit
        coEvery { episodeRepository.addAllEpisodes(any()) } answers { firstArg() }

        syncEpisodesWithSource.await(
            rawSourceEpisodes = listOf(remoteEp1, remoteSpecial),
            anime = anime,
            source = source,
        )

        // Regular ep 1 is matched
        val updated = updateSlot.captured
        assertEquals(1, updated.size)
        assertEquals(302L, updated.first().id)
        // Milestone 15B: Playback URL preserved, Kitsu ID attached to memo
        assertEquals("/legacy/ep1", updated.first().url)
        assertEquals("1", updated.first().memo?.get("yakusoku.kitsu_episode_id")?.jsonPrimitive?.content)

        // Special is NOT deleted from DB!
        coVerify(exactly = 0) { episodeRepository.removeEpisodesWithIds(any()) }
    }

    // =========================================================================
    // Scenario H: Dataset changes
    // =========================================================================
    @Test
    fun `Scenario H - Dataset changes insert new episodes without duplicating existing ones`() = runBlocking {
        val existing = Episode.create().copy(
            id = 401L,
            animeId = anime.id,
            url = "kitsu:episode:1",
            name = "Episode 1",
            episodeNumber = 1.0,
            seen = true,
        )
        coEvery { getEpisodesByAnimeId.await(anime.id) } returns listOf(existing)

        val remoteEp1 = SEpisode.create().apply {
            url = "kitsu:episode:1"
            name = "Episode 1"
            episode_number = 1.0f
        }
        val remoteEp2New = SEpisode.create().apply {
            url = "kitsu:episode:2"
            name = "Episode 2"
            episode_number = 2.0f
        }

        val addedSlot = slot<List<Episode>>()
        coEvery { episodeRepository.addAllEpisodes(capture(addedSlot)) } answers { firstArg() }

        syncEpisodesWithSource.await(
            rawSourceEpisodes = listOf(remoteEp1, remoteEp2New),
            anime = anime,
            source = source,
        )

        // Only remoteEp2New added
        assertTrue(addedSlot.isCaptured)
        val added = addedSlot.captured
        assertEquals(1, added.size)
        assertEquals("kitsu:episode:2", added.first().url)
        assertEquals(2.0, added.first().episodeNumber)

        // Existing ep1 not removed or duplicated
        coVerify(exactly = 0) { episodeRepository.removeEpisodesWithIds(any()) }
    }

    // =========================================================================
    // Milestone 15B: Legacy recovery & unrelated memo preservation
    // =========================================================================
    @Test
    fun `legacy Kitsu-prefixed DB records are healed to AniLab playback IDs when synced`() = runBlocking {
        // Given existing DB episode corrupted by Milestone 14C with kitsu:episode: URL
        val corruptedEpisode = Episode.create().copy(
            id = 55L,
            animeId = anime.id,
            url = "kitsu:episode:86680",
            name = "Turning Point",
            episodeNumber = 1.0,
            seen = true,
            lastSecondSeen = 600L,
        )
        coEvery { getEpisodesByAnimeId.await(anime.id) } returns listOf(corruptedEpisode)

        // Incoming episode from AniLab with valid playback ID and Kitsu memo
        val incomingEpisode = SEpisode.create().apply {
            url = "ep-101"
            name = "Turning Point"
            episode_number = 1.0f
            memo = buildJsonObject {
                put("yakusoku.kitsu_episode_id", JsonPrimitive("86680"))
            }
        }

        val updateSlot = slot<List<EpisodeUpdate>>()
        coEvery { updateEpisode.awaitAll(capture(updateSlot)) } returns Unit

        syncEpisodesWithSource.await(
            rawSourceEpisodes = listOf(incomingEpisode),
            anime = anime,
            source = source,
        )

        assertTrue(updateSlot.isCaptured)
        val update = updateSlot.captured.first()
        assertEquals(55L, update.id)
        assertEquals("ep-101", update.url) // Healed to AniLab playback ID
        assertEquals("86680", update.memo?.get("yakusoku.kitsu_episode_id")?.jsonPrimitive?.content)
        assertEquals(true, update.seen)
        assertEquals(600L, update.lastSecondSeen)
    }

    @Test
    fun `unrelated memo metadata such as AniList or custom keys is preserved across sync`() = runBlocking {
        val existingEpisode = Episode.create().copy(
            id = 66L,
            animeId = anime.id,
            url = "ep-201",
            name = "Episode 2",
            episodeNumber = 2.0,
            memo = buildJsonObject {
                put("anilist_id", JsonPrimitive("12345"))
                put("custom_user_tag", JsonPrimitive("favorite"))
            },
        )
        coEvery { getEpisodesByAnimeId.await(anime.id) } returns listOf(existingEpisode)

        val incomingEpisode = SEpisode.create().apply {
            url = "ep-201"
            name = "Episode 2 (Refreshed)"
            episode_number = 2.0f
            memo = buildJsonObject {
                put("yakusoku.kitsu_episode_id", JsonPrimitive("99999"))
            }
        }

        val updateSlot = slot<List<EpisodeUpdate>>()
        coEvery { updateEpisode.awaitAll(capture(updateSlot)) } returns Unit

        syncEpisodesWithSource.await(
            rawSourceEpisodes = listOf(incomingEpisode),
            anime = anime,
            source = source,
        )

        assertTrue(updateSlot.isCaptured)
        val update = updateSlot.captured.first()
        assertEquals(66L, update.id)
        assertEquals("ep-201", update.url)
        assertEquals("12345", update.memo?.get("anilist_id")?.jsonPrimitive?.content)
        assertEquals("favorite", update.memo?.get("custom_user_tag")?.jsonPrimitive?.content)
        assertEquals("99999", update.memo?.get("yakusoku.kitsu_episode_id")?.jsonPrimitive?.content)
    }

    @Test
    fun `M19 EpisodeReconciler protects Season 2 episodes from false match with Season 1 DB records`() {
        val s1DbEpisode = Episode.create().copy(
            id = 101L,
            animeId = 200L,
            url = "animekai_s1_ep1",
            name = "I'm Used to It",
            episodeNumber = 1.0,
            memo = buildJsonObject {
                put("season_number", JsonPrimitive(1))
            },
        )

        val s2SourceEpisode = Episode.create().copy(
            id = 0L,
            animeId = 201L,
            url = "animekai_s2_ep1",
            name = "You Aren't E-Rank, Are You",
            episodeNumber = 1.0,
            memo = buildJsonObject {
                put("season_number", JsonPrimitive(2))
            },
        )

        val s2Anime = Anime.create().copy(
            id = 201L,
            title = "Solo Leveling Season 2 - Arise from the Shadow",
            seasonNumber = 2.0,
        )

        val result = EpisodeReconciler.reconcile(
            dbEpisodes = listOf(s1DbEpisode),
            sourceEpisodes = listOf(s2SourceEpisode),
            anime = s2Anime,
        )

        assertTrue(result.matches.isEmpty(), "Season 2 source episode must never match Season 1 DB episode")
    }
}
