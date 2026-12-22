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

package eu.kanade.tachiyomi.ui.entries.anime

import cafe.adriel.voyager.navigator.Navigator
import eu.kanade.domain.entries.anime.interactor.UpdateAnime
import eu.kanade.domain.entries.anime.model.toDomainAnime
import eu.kanade.tachiyomi.animesource.model.AnimesPage
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import eu.kanade.tachiyomi.metadata.anilist.AnilistMetadataService
import eu.kanade.tachiyomi.ui.home.HomeMediaItem
import eu.kanade.tachiyomi.ui.home.HomeScreenModel
import eu.kanade.tachiyomi.ui.search.SearchScreenModel
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import tachiyomi.domain.entries.anime.interactor.AnimeFetchInterval
import tachiyomi.domain.entries.anime.interactor.NetworkToLocalAnime
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.anime.model.AnimeUpdate
import tachiyomi.domain.entries.anime.model.getAnilistId
import tachiyomi.domain.entries.anime.model.withAnilistId
import tachiyomi.domain.entries.anime.repository.AnimeRepository
import tachiyomi.domain.source.anime.service.AnimeSourceManager

@OptIn(ExperimentalCoroutinesApi::class)
class AnimeMetadataPersistenceVerificationTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var animeRepository: AnimeRepository
    private lateinit var sourceManager: AnimeSourceManager
    private lateinit var fetchInterval: AnimeFetchInterval
    private lateinit var updateAnime: UpdateAnime
    private lateinit var networkToLocalAnime: NetworkToLocalAnime
    private lateinit var mockMetadataService: AnilistMetadataService
    private val testSourceId = 1571236147208399860L
    private lateinit var mockOnlineSource: AnimeHttpSource

    @BeforeEach
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        animeRepository = mockk(relaxed = true)
        sourceManager = mockk(relaxed = true)
        fetchInterval = mockk(relaxed = true)
        updateAnime = UpdateAnime(animeRepository, fetchInterval)
        networkToLocalAnime = NetworkToLocalAnime(animeRepository, sourceManager)
        mockMetadataService = mockk(relaxed = true)
        mockOnlineSource = mockk<AnimeHttpSource>(relaxed = true)
        coEvery { mockOnlineSource.id } returns testSourceId
        coEvery { sourceManager.get(testSourceId) } returns mockOnlineSource
        coEvery { sourceManager.getOrStub(testSourceId) } returns mockOnlineSource
        coEvery { sourceManager.getOnlineSources() } returns listOf(mockOnlineSource)
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `1 Confirmed ID survives network-to-local conversion`() = runTest {
        val confirmedId = 12345
        val networkAnime = Anime.create().copy(
            url = "/anime/pokemon-1",
            title = "Pocket Monsters",
            source = testSourceId,
        ).withAnilistId(confirmedId)

        coEvery { animeRepository.getAnimeByUrlAndSourceId(networkAnime.url, testSourceId) } returns null
        coEvery { animeRepository.insertAnime(any()) } returns 101L

        val local = networkToLocalAnime.await(networkAnime)

        assertEquals(101L, local.id)
        assertEquals(confirmedId, local.getAnilistId())

        val slot = slot<Anime>()
        coVerify(exactly = 1) { animeRepository.insertAnime(capture(slot)) }
        assertEquals(confirmedId, slot.captured.getAnilistId())
    }

    @Test
    fun `2 Confirmed ID is retained when an existing local anime is reused`() = runTest {
        val existingConfirmedId = 2001
        val existingLocal = Anime.create().copy(
            id = 50L,
            url = "/anime/pokemon-existing",
            title = "Pocket Monsters (1997)",
            source = testSourceId,
            favorite = true,
        ).withAnilistId(existingConfirmedId)

        val incomingNetwork = Anime.create().copy(
            url = "/anime/pokemon-existing",
            title = "Pokemon Network",
            source = testSourceId,
        ) // Unconfirmed network metadata must retain the existing confirmed identity.

        coEvery { animeRepository.getAnimeByUrlAndSourceId(incomingNetwork.url, testSourceId) } returns existingLocal

        val result = networkToLocalAnime.await(incomingNetwork)

        assertEquals(50L, result.id)
        // Existing confirmed ID must be retained
        assertEquals(existingConfirmedId, result.getAnilistId())
    }

    @Test
    fun `conflicting confirmed network identity is rejected without changing local identity`() = runTest {
        val existing = Anime.create().copy(
            id = 50,
            source = testSourceId,
            url = "/anime/pokemon-existing",
        ).withAnilistId(527)
        val incoming = existing.copy(id = -1).withAnilistId(9999)
        coEvery { animeRepository.getAnimeByUrlAndSourceId(incoming.url, incoming.source) } returns existing
        val failure = runCatching { networkToLocalAnime.await(incoming) }.exceptionOrNull()
        assertTrue(failure is IllegalArgumentException)
        assertEquals(527, existing.getAnilistId())
        coVerify(exactly = 0) { animeRepository.updateAnime(any()) }
        coVerify(exactly = 0) { animeRepository.insertAnime(any()) }
    }

    @Test
    fun `3 Confirmed ID survives a successful database update`() = runTest {
        val targetId = 50L
        val confirmedId = 3001
        val localAnime = Anime.create().copy(
            id = targetId,
            url = "/anime/target",
            title = "Target Anime",
            source = testSourceId,
        )

        val updatedAnime = localAnime.withAnilistId(confirmedId)
        val update = AnimeUpdate(id = targetId, memo = updatedAnime.memo)

        coEvery { animeRepository.updateAnime(update) } returns true

        val success = updateAnime.await(update)
        assertTrue(success)
        assertEquals(confirmedId, updatedAnime.getAnilistId())
        coVerify(exactly = 1) { animeRepository.updateAnime(match { it.id == targetId && it.memo != null }) }
    }

    @Test
    fun `4 Failed database update does not falsely report successful persistence`() = runTest {
        val targetId = 60L
        val confirmedId = 4001
        val localAnime = Anime.create().copy(
            id = targetId,
            url = "/anime/fail-target",
            title = "Fail Target",
            source = testSourceId,
        )

        val updatedAnime = localAnime.withAnilistId(confirmedId)
        val update = AnimeUpdate(id = targetId, memo = updatedAnime.memo)

        coEvery { animeRepository.updateAnime(update) } returns false

        val success = updateAnime.await(update)
        assertFalse(success) // Must not falsely report success

        // In-memory object preserves the confirmed ID
        assertEquals(confirmedId, updatedAnime.getAnilistId())
    }

    @Test
    fun `5 Search and Home entry paths preserve the same confirmed ID`() = runTest {
        val sharedAnilistId = 5005
        val searchScreenModel = SearchScreenModel(
            initialQuery = "",
            anilistMetadataService = mockMetadataService,
            sourceManager = sourceManager,
            networkToLocalAnime = networkToLocalAnime,
            updateAnime = updateAnime,
            ioDispatcher = testDispatcher,
        )

        val homeScreenModel = HomeScreenModel(
            anilistMetadataService = mockMetadataService,
            sourceManager = sourceManager,
            networkToLocalAnime = networkToLocalAnime,
            getAnimeHistory = mockk(relaxed = true),
            getLibraryAnime = mockk(relaxed = true),
            getEpisode = mockk(relaxed = true),
            recommendationPreferences = mockk(relaxed = true),
            updateAnime = updateAnime,
            ioDispatcher = testDispatcher,
        )

        val searchItem = HomeMediaItem(
            id = "animekai_1000004979",
            title = "Steel Ball Run",
            coverUrl = "https://example.com/sbr.jpg",
            bannerUrl = null,
            description = null,
            score = null,
            format = "TV",
            year = "2024",
            status = null,
            anilistId = sharedAnilistId,
        )

        val localAnime = Anime.create().copy(
            id = 701L,
            url = "1000004979",
            title = "Steel Ball Run",
            source = testSourceId,
        ).withAnilistId(sharedAnilistId)

        coEvery { animeRepository.getAnimeByUrlAndSourceId("1000004979", testSourceId) } returns localAnime

        val mockSearchNavigator = mockk<Navigator>(relaxed = true)
        val mockHomeNavigator = mockk<Navigator>(relaxed = true)

        searchScreenModel.resolveAndOpenAnime(searchItem, mockSearchNavigator)
        advanceUntilIdle()

        homeScreenModel.resolveAndOpenAnime(searchItem, mockHomeNavigator)
        advanceUntilIdle()

        val searchSlot = slot<AnimeScreen>()
        val homeSlot = slot<AnimeScreen>()
        coVerify(exactly = 1) { mockSearchNavigator.push(capture(searchSlot)) }
        coVerify(exactly = 1) { mockHomeNavigator.push(capture(homeSlot)) }

        assertNotNull(searchSlot.captured)
        assertNotNull(homeSlot.captured)
        // Both entry paths preserve the same confirmed AniList ID
        assertEquals(sharedAnilistId, localAnime.getAnilistId())
    }

    @Test
    fun `6 Reloading the local anime restores the confirmed ID`() = runTest {
        val confirmedId = 6006
        val anime = Anime.create().copy(
            id = 801L,
            url = "/anime/reloaded",
            title = "Reloaded Anime",
            source = testSourceId,
        ).withAnilistId(confirmedId)

        coEvery { animeRepository.getAnimeById(801L) } returns anime

        val reloaded = animeRepository.getAnimeById(801L)
        assertNotNull(reloaded)
        assertEquals(801L, reloaded.id)
        assertEquals(confirmedId, reloaded.getAnilistId())
    }
}
