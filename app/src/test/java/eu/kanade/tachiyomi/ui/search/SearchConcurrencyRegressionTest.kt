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

import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.animesource.model.AnimesPage
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import eu.kanade.tachiyomi.metadata.anilist.AnilistMedia
import eu.kanade.tachiyomi.metadata.anilist.AnilistMetadataService
import eu.kanade.tachiyomi.metadata.anilist.withAnilistId
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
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
import java.util.concurrent.atomic.AtomicInteger

@OptIn(ExperimentalCoroutinesApi::class)
class SearchConcurrencyRegressionTest {

    private val testDispatcher = StandardTestDispatcher()
    private val testScope = TestScope(testDispatcher)

    private val mockMetadataService = mockk<AnilistMetadataService>()
    private val mockSourceManager = mockk<AnimeSourceManager>()
    private val mockOnlineSource = mockk<AnimeHttpSource>()
    private val mockNetworkToLocalAnime = mockk<NetworkToLocalAnime>(relaxed = true)

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        every { mockOnlineSource.id } returns 12345L
        every { mockSourceManager.getOnlineSources() } returns listOf(mockOnlineSource)
        every { mockSourceManager.get(any()) } returns mockOnlineSource
        every { mockOnlineSource.getFilterList() } returns AnimeFilterList()
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createMockAnime(url: String, title: String, anilistId: Long): SAnime {
        return SAnime.create().apply {
            this.url = url
            this.title = title
            this.description = "[anilist:$anilistId] An epic anime"
            this.withAnilistId(anilistId.toInt())
        }
    }

    private fun createMedia(id: Int, title: String): AnilistMedia {
        return AnilistMedia(
            id = id,
            idMal = id,
            preferredTitle = title,
            romajiTitle = title,
            englishTitle = title,
            nativeTitle = title,
            synonyms = emptyList(),
            description = "Description for $title",
            status = SAnime.COMPLETED,
            episodes = 12,
            seasonYear = 2024,
            coverImageUrl = "https://example.com/$id.jpg",
            bannerImageUrl = null,
            genres = listOf("Action"),
            format = "TV",
            averageScore = 85,
        )
    }

    @Test
    fun `M31D27-P2-01 AniList enrichment bounds maximum concurrency to 4`() = runTest(testDispatcher) {
        val animeList = (1..12).map { i ->
            createMockAnime("/anime/$i", "Action Anime $i", (1000 + i).toLong())
        }

        coEvery { mockOnlineSource.getSearchAnime(1, "action", any()) } returns AnimesPage(animeList, false)
        coEvery { mockMetadataService.searchAnime("action", page = 1, perPage = 20) } returns emptyList()

        val activeConcurrency = AtomicInteger(0)
        val maxObservedConcurrency = AtomicInteger(0)

        coEvery { mockMetadataService.getAnimeById(any()) } coAnswers {
            val current = activeConcurrency.incrementAndGet()
            maxObservedConcurrency.updateAndGet { prev -> maxOf(prev, current) }
            delay(50) // simulate network latency
            val id = firstArg<Int>()
            activeConcurrency.decrementAndGet()
            createMedia(id, "Resolved Title $id")
        }

        val model = SearchScreenModel(
            initialQuery = "action",
            anilistMetadataService = mockMetadataService,
            sourceManager = mockSourceManager,
            networkToLocalAnime = mockNetworkToLocalAnime,
            ioDispatcher = testDispatcher,
            scope = testScope,
        )

        advanceUntilIdle()

        assertTrue(
            maxObservedConcurrency.get() <= 4,
            "Concurrency must be bounded to maximum 4, but observed ${maxObservedConcurrency.get()}",
        )
        assertEquals(0, activeConcurrency.get(), "All enrichment permits must be released")
        val state = model.state.value
        assertFalse(state.isLoading)
        assertEquals(12, state.results.size)
    }

    @Test
    fun `M31D27-P2-02 Duplicate AniList IDs in missingIds are deduplicated`() = runTest(testDispatcher) {
        // 6 anime returning only 2 distinct AniList IDs
        val animeList = listOf(
            createMockAnime("/anime/1", "Dup Show 1", 5001L),
            createMockAnime("/anime/2", "Dup Show 1 Alt", 5001L),
            createMockAnime("/anime/3", "Dup Show 1 Dub", 5001L),
            createMockAnime("/anime/4", "Dup Show 2", 5002L),
            createMockAnime("/anime/5", "Dup Show 2 Alt", 5002L),
            createMockAnime("/anime/6", "Dup Show 2 Dub", 5002L),
        )

        coEvery { mockOnlineSource.getSearchAnime(1, "dup", any()) } returns AnimesPage(animeList, false)
        coEvery { mockMetadataService.searchAnime("dup", page = 1, perPage = 20) } returns emptyList()

        val requestCount = AtomicInteger(0)
        coEvery { mockMetadataService.getAnimeById(any()) } coAnswers {
            requestCount.incrementAndGet()
            val id = firstArg<Int>()
            createMedia(id, "Deduplicated Title $id")
        }

        val model = SearchScreenModel(
            initialQuery = "dup",
            anilistMetadataService = mockMetadataService,
            sourceManager = mockSourceManager,
            networkToLocalAnime = mockNetworkToLocalAnime,
            ioDispatcher = testDispatcher,
            scope = testScope,
        )

        advanceUntilIdle()

        assertEquals(2, requestCount.get(), "Only 2 unique AniList IDs should trigger network fetch")
    }

    @Test
    fun `M31D27-P2-03 Individual recoverable failure does not abort remaining enrichment`() = runTest(testDispatcher) {
        val animeList = listOf(
            createMockAnime("/anime/1", "Partial Good Show 1", 6001L),
            createMockAnime("/anime/2", "Partial Failing Show", 6002L),
            createMockAnime("/anime/3", "Partial Good Show 2", 6003L),
        )

        coEvery { mockOnlineSource.getSearchAnime(1, "partial", any()) } returns AnimesPage(animeList, false)
        coEvery { mockMetadataService.searchAnime("partial", page = 1, perPage = 20) } returns emptyList()

        coEvery { mockMetadataService.getAnimeById(6001) } returns createMedia(6001, "Partial Good Show 1")
        coEvery { mockMetadataService.getAnimeById(6002) } throws IOException("404 Not Found on AniList")
        coEvery { mockMetadataService.getAnimeById(6003) } returns createMedia(6003, "Partial Good Show 2")

        val model = SearchScreenModel(
            initialQuery = "partial",
            anilistMetadataService = mockMetadataService,
            sourceManager = mockSourceManager,
            networkToLocalAnime = mockNetworkToLocalAnime,
            ioDispatcher = testDispatcher,
            scope = testScope,
        )

        advanceUntilIdle()

        val state = model.state.value
        assertFalse(state.isLoading)
        assertNull(state.error, "Search should not fail completely due to one enrichment failure")
        assertEquals(3, state.results.size)
        // 6001 and 6003 have their AniList metadata populated, 6002 falls back to AnimeKai data
        assertNotNull(state.results.find { it.anilistId == 6001 })
        assertNotNull(state.results.find { it.anilistId == 6003 })
        assertNull(state.results.find { it.id == "source_/anime/2" }?.anilistId)
    }

    @Test
    fun `M31D27-P2-04 Query change cancels in-flight enrichment and avoids stale result overwrite`() = runTest(
        testDispatcher,
    ) {
        val animeQuery1 = listOf(createMockAnime("/anime/slow", "Slow Old Query", 7001L))
        val animeQuery2 = listOf(createMockAnime("/anime/fast", "Fast New Query", 7002L))

        val enrichmentBlocker = CompletableDeferred<Unit>()

        coEvery { mockOnlineSource.getSearchAnime(1, "query1", any()) } returns AnimesPage(animeQuery1, false)
        coEvery { mockMetadataService.searchAnime("query1", page = 1, perPage = 20) } returns emptyList()
        coEvery { mockMetadataService.getAnimeById(7001) } coAnswers {
            enrichmentBlocker.await() // block until query2 finishes
            createMedia(7001, "Old Title")
        }

        coEvery { mockOnlineSource.getSearchAnime(1, "query2", any()) } returns AnimesPage(animeQuery2, false)
        coEvery { mockMetadataService.searchAnime("query2", page = 1, perPage = 20) } returns emptyList()
        coEvery { mockMetadataService.getAnimeById(7002) } returns createMedia(7002, "New Title")

        val model = SearchScreenModel(
            initialQuery = "query1",
            anilistMetadataService = mockMetadataService,
            sourceManager = mockSourceManager,
            networkToLocalAnime = mockNetworkToLocalAnime,
            ioDispatcher = testDispatcher,
            scope = testScope,
        )

        // Advance to let query1 start and enter enrichment
        advanceTimeBy(400)

        // User types a new query
        model.updateQuery("query2")

        // Advance debounce and process query2
        advanceTimeBy(400)
        advanceUntilIdle()

        // Now release query1's blocker (even if it completes later)
        enrichmentBlocker.complete(Unit)
        advanceUntilIdle()

        val finalState = model.state.value
        assertEquals("query2", finalState.query)
        assertEquals(1, finalState.results.size)
        assertEquals("Fast New Query", finalState.results.first().title)
        assertFalse(
            finalState.results.any {
                it.title.contains("Old")
            },
            "Old query results must not overwrite newer query",
        )
    }
}
