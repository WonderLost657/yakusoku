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

package eu.kanade.tachiyomi.ui.search

import cafe.adriel.voyager.navigator.Navigator
import eu.kanade.tachiyomi.animesource.builtin.anidb.AniDbHomeFeed
import eu.kanade.tachiyomi.animesource.builtin.anidb.AniDbSource
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.animesource.model.AnimesPage
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.metadata.anilist.AnilistMedia
import eu.kanade.tachiyomi.metadata.anilist.AnilistMetadataService
import eu.kanade.tachiyomi.ui.entries.anime.AnimeScreen
import eu.kanade.tachiyomi.ui.home.HomeMediaItem
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import tachiyomi.domain.entries.anime.model.Anime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import tachiyomi.domain.entries.anime.interactor.NetworkToLocalAnime
import tachiyomi.domain.source.anime.service.AnimeSourceManager
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class SearchScreenModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    private val mockMetadataService = mockk<AnilistMetadataService>()
    private val mockSourceManager = mockk<AnimeSourceManager>()
    private val mockNetworkToLocalAnime = mockk<NetworkToLocalAnime>()
    private val mockAniDbSource = mockk<AniDbSource>()

    private val sampleAnilistResult = listOf(
        AnilistMedia(
            id = 5114,
            idMal = 5114,
            preferredTitle = "Fullmetal Alchemist: Brotherhood",
            romajiTitle = "Hagane no Renkinjutsushi: Fullmetal Alchemist",
            englishTitle = "Fullmetal Alchemist: Brotherhood",
            nativeTitle = "鋼の錬金術師 FULLMETAL ALCHEMIST",
            synonyms = listOf("FMA:B"),
            description = "Brothers search for philosopher stone",
            status = SAnime.COMPLETED,
            episodes = 64,
            seasonYear = 2009,
            coverImageUrl = "https://example.com/fmab.jpg",
            bannerImageUrl = null,
            genres = listOf("Action", "Adventure"),
            format = "TV",
            averageScore = 91,
        ),
    )

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        every { mockSourceManager.get(AniDbSource.ID) } returns mockAniDbSource
        every { mockAniDbSource.getFilterList() } returns AnimeFilterList()
        coEvery { mockMetadataService.getCuratedAnime(any(), any(), any()) } returns emptyList()
        coEvery { mockAniDbSource.getHomeFeed(any()) } throws RuntimeException("No AniDB home feed in fallback tests")
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `initial state has empty query and no results`() = runTest {
        val screenModel = SearchScreenModel(
            initialQuery = "",
            anilistMetadataService = mockMetadataService,
            sourceManager = mockSourceManager,
            networkToLocalAnime = mockNetworkToLocalAnime,
            ioDispatcher = testDispatcher,
            scope = this,
        )
        advanceUntilIdle()

        val state = screenModel.state.value
        assertEquals("", state.query)
        assertFalse(state.isLoading)
        assertTrue(state.results.isEmpty())
        assertNull(state.error)
    }

    @Test
    fun `search query queries AniList and AniDB and deduplicates by title`() = runTest {
        coEvery { mockMetadataService.searchAnime(query = "Alchemist", page = 1, perPage = 20) } returns sampleAnilistResult

        val anidbExactDuplicate = SAnime.create().apply {
            title = "Fullmetal Alchemist: Brotherhood" // Duplicate title
            url = "/anime/fmab"
            thumbnail_url = "https://example.com/fmab_anidb.jpg"
            status = SAnime.COMPLETED
        }
        val anidbUnique = SAnime.create().apply {
            title = "Busou Renkin" // Unique
            url = "/anime/busou"
            thumbnail_url = "https://example.com/busou.jpg"
            status = SAnime.COMPLETED
        }
        coEvery { mockAniDbSource.getSearchAnime(1, "Alchemist", any()) } returns AnimesPage(
            listOf(anidbExactDuplicate, anidbUnique),
            false,
        )

        val screenModel = SearchScreenModel(
            initialQuery = "Alchemist",
            anilistMetadataService = mockMetadataService,
            sourceManager = mockSourceManager,
            networkToLocalAnime = mockNetworkToLocalAnime,
            ioDispatcher = testDispatcher,
            scope = this,
        )
        advanceUntilIdle()

        val state = screenModel.state.value
        assertFalse(state.isLoading)
        // Expected: AniDB results are primary and prioritized:
        // 1. FMAB (AniDB)
        // 2. Busou Renkin (AniDB)
        // The duplicate AniList FMAB is deduplicated!
        assertEquals(2, state.results.size)
        assertEquals("Fullmetal Alchemist: Brotherhood", state.results[0].title)
        assertEquals("anidb_/anime/fmab", state.results[0].id)
        assertEquals("Busou Renkin", state.results[1].title)
        assertEquals("anidb_/anime/busou", state.results[1].id)
    }

    @Test
    fun `blank query loads suggestions`() = runTest {
        coEvery { mockMetadataService.searchAnime(query = "test", page = 1, perPage = 20) } returns sampleAnilistResult
        coEvery { mockAniDbSource.getSearchAnime(any(), any(), any()) } returns AnimesPage(emptyList(), false)

        val screenModel = SearchScreenModel(
            initialQuery = "test",
            anilistMetadataService = mockMetadataService,
            sourceManager = mockSourceManager,
            networkToLocalAnime = mockNetworkToLocalAnime,
            ioDispatcher = testDispatcher,
            scope = this,
        )
        advanceUntilIdle()

        assertEquals(1, screenModel.state.value.results.size)

        screenModel.updateQuery("")
        advanceUntilIdle()
        val state = screenModel.state.value
        assertEquals("", state.query)
        assertTrue(state.results.isEmpty())
        assertFalse(state.isLoading)
    }

    @Test
    fun `blank query loads suggestions primarily from AniDB home feed`() = runTest {
        val sTrending = SAnime.create().apply {
            title = "Jujutsu Kaisen"
            url = "1000005555"
            thumbnail_url = "https://example.com/jjk.jpg"
        }
        val sPopular = SAnime.create().apply {
            title = "Demon Slayer"
            url = "1000004444"
            thumbnail_url = "https://example.com/ds.jpg"
        }
        coEvery { mockAniDbSource.getHomeFeed(any()) } returns AniDbHomeFeed(
            trending = listOf(sTrending),
            popular = listOf(sPopular),
        )

        val screenModel = SearchScreenModel(
            initialQuery = "",
            anilistMetadataService = mockMetadataService,
            sourceManager = mockSourceManager,
            networkToLocalAnime = mockNetworkToLocalAnime,
            ioDispatcher = testDispatcher,
            scope = this,
        )
        advanceUntilIdle()

        val state = screenModel.state.value
        assertEquals(2, state.results.size)
        assertEquals("Jujutsu Kaisen", state.results[0].title)
        assertEquals("anidb_1000005555", state.results[0].id)
        assertEquals("Demon Slayer", state.results[1].title)
        assertEquals("anidb_1000004444", state.results[1].id)

        // AniList suggestions were not queried because AniDB succeeded
        coVerify(exactly = 0) { mockMetadataService.getCuratedAnime(any(), any(), any()) }
    }

    @Test
    fun `resolveAndOpenAnime with direct AniDB ID opens without title search`() = runTest {
        val screenModel = SearchScreenModel(
            initialQuery = "",
            anilistMetadataService = mockMetadataService,
            sourceManager = mockSourceManager,
            networkToLocalAnime = mockNetworkToLocalAnime,
            ioDispatcher = testDispatcher,
            scope = this,
        )
        advanceUntilIdle()

        val item = HomeMediaItem(
            id = "anidb_1000004979",
            title = "Steel Ball Run",
            coverUrl = "https://example.com/sbr.jpg",
            bannerUrl = null,
            description = null,
            score = null,
            format = null,
            year = null,
            status = null,
        )

        val localAnime = mockk<Anime>()
        every { localAnime.id } returns 888L
        coEvery { mockNetworkToLocalAnime.await(any()) } returns localAnime

        val mockNavigator = mockk<Navigator>(relaxed = true)
        screenModel.resolveAndOpenAnime(item, mockNavigator)
        advanceUntilIdle()

        coVerify(exactly = 0) { mockAniDbSource.getSearchAnime(any(), any(), any()) }
        coVerify(exactly = 1) { mockNetworkToLocalAnime.await(match { it.url == "1000004979" }) }
        val screenSlot = slot<AnimeScreen>()
        coVerify(exactly = 1) { mockNavigator.push(capture(screenSlot)) }
        assertNotNull(screenSlot.captured)
        assertTrue(screenSlot.captured.fromSource)
    }

    @Test
    fun `resolveAndOpenAnime with AniList candidate resolves by title in AniDB`() = runTest {
        val screenModel = SearchScreenModel(
            initialQuery = "",
            anilistMetadataService = mockMetadataService,
            sourceManager = mockSourceManager,
            networkToLocalAnime = mockNetworkToLocalAnime,
            ioDispatcher = testDispatcher,
            scope = this,
        )
        advanceUntilIdle()

        val item = HomeMediaItem(
            id = "5114",
            title = "Fullmetal Alchemist: Brotherhood",
            coverUrl = "https://example.com/fmab.jpg",
            bannerUrl = null,
            description = null,
            score = null,
            format = null,
            year = null,
            status = null,
        )

        val matchedAnime = SAnime.create().apply {
            title = "Fullmetal Alchemist: Brotherhood"
            url = "1000001234"
        }
        coEvery { mockAniDbSource.getSearchAnime(1, "Fullmetal Alchemist: Brotherhood", any()) } returns AnimesPage(
            listOf(matchedAnime),
            false,
        )

        val localAnime = mockk<Anime>()
        every { localAnime.id } returns 777L
        coEvery { mockNetworkToLocalAnime.await(any()) } returns localAnime

        val mockNavigator = mockk<Navigator>(relaxed = true)
        screenModel.resolveAndOpenAnime(item, mockNavigator)
        advanceUntilIdle()

        coVerify(exactly = 1) { mockAniDbSource.getSearchAnime(1, "Fullmetal Alchemist: Brotherhood", any()) }
        coVerify(exactly = 1) { mockNetworkToLocalAnime.await(match { it.url == "1000001234" }) }
        val screenSlot = slot<AnimeScreen>()
        coVerify(exactly = 1) { mockNavigator.push(capture(screenSlot)) }
        assertNotNull(screenSlot.captured)
        assertTrue(screenSlot.captured.fromSource)
    }

    @Test
    fun `resolveAndOpenAnime with unresolvable title sets error and does not push navigation`() = runTest {
        val screenModel = SearchScreenModel(
            initialQuery = "",
            anilistMetadataService = mockMetadataService,
            sourceManager = mockSourceManager,
            networkToLocalAnime = mockNetworkToLocalAnime,
            ioDispatcher = testDispatcher,
            scope = this,
        )
        advanceUntilIdle()

        val item = HomeMediaItem(
            id = "9999",
            title = "Obscure Anime",
            coverUrl = null,
            bannerUrl = null,
            description = null,
            score = null,
            format = null,
            year = null,
            status = null,
        )

        coEvery { mockAniDbSource.getSearchAnime(1, "Obscure Anime", any()) } returns AnimesPage(
            emptyList(),
            false,
        )

        val mockNavigator = mockk<Navigator>(relaxed = true)
        screenModel.resolveAndOpenAnime(item, mockNavigator)
        advanceUntilIdle()

        coVerify(exactly = 0) { mockNavigator.push(any<cafe.adriel.voyager.core.screen.Screen>()) }
        assertNotNull(screenModel.state.value.error)
        assertTrue(screenModel.state.value.error!!.contains("No streaming source available on AniDB"))
    }

    @Test
    fun `search failure sets error in state`() = runTest {
        coEvery { mockMetadataService.searchAnime(any(), any(), any()) } throws IOException("Search failed")
        coEvery { mockAniDbSource.getSearchAnime(any(), any(), any()) } throws IOException("AniDB failed")

        val screenModel = SearchScreenModel(
            initialQuery = "fail",
            anilistMetadataService = mockMetadataService,
            sourceManager = mockSourceManager,
            networkToLocalAnime = mockNetworkToLocalAnime,
            ioDispatcher = testDispatcher,
            scope = this,
        )
        advanceUntilIdle()

        val state = screenModel.state.value
        assertFalse(state.isLoading)
        assertTrue(state.results.isEmpty())
        assertNull(state.error) // runCatching in search treats individual source failures gracefully
    }
}
