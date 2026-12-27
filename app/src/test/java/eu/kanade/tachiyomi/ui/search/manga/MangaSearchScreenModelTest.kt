package eu.kanade.tachiyomi.ui.search.manga

import cafe.adriel.voyager.navigator.Navigator
import eu.kanade.tachiyomi.metadata.anilist.AnilistMedia
import eu.kanade.tachiyomi.metadata.anilist.AnilistRateLimitException
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.ui.discovery.manga.CatalogueDetails
import eu.kanade.tachiyomi.ui.discovery.manga.MangaCatalogRepository
import eu.kanade.tachiyomi.ui.discovery.manga.MangaExploreCategory
import eu.kanade.tachiyomi.ui.discovery.manga.MangaRegionFilter
import eu.kanade.tachiyomi.ui.search.FilterCategory
import eu.kanade.tachiyomi.ui.search.SearchTab
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MangaSearchScreenModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private val mockRepository = mockk<MangaCatalogRepository>()

    private fun sampleMedia(
        id: Int,
        title: String,
        genres: List<String> = listOf("Fantasy"),
        format: String = "MANGA",
        status: Int = SManga.ONGOING,
    ) = AnilistMedia(
        id = id,
        idMal = id,
        preferredTitle = title,
        romajiTitle = title,
        englishTitle = title,
        nativeTitle = null,
        synonyms = emptyList(),
        description = "Synopsis for $title",
        status = status,
        episodes = null,
        seasonYear = 2024,
        coverImageUrl = "https://example.com/$id.jpg",
        bannerImageUrl = null,
        genres = genres,
        format = format,
        averageScore = 88,
    )

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        coEvery { mockRepository.getSectionPage(any(), any(), any(), any(), any(), any()) } returns emptyList()
        coEvery { mockRepository.browseCatalogue(any(), any(), any(), any(), any(), any()) } returns emptyList()
        coEvery { mockRepository.searchCatalogue(any(), any(), any(), any(), any(), any(), any()) } returns emptyList()
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `empty query loads trending AniList manga suggestions`() = runTest {
        val trending = listOf(sampleMedia(101, "Frieren"))
        coEvery {
            mockRepository.getSectionPage(MangaExploreCategory.TRENDING, page = 1)
        } returns trending

        val model = MangaSearchScreenModel(
            repository = mockRepository,
            ioDispatcher = testDispatcher,
            scope = this,
        )
        advanceUntilIdle()

        val state = model.state.value
        assertEquals("", state.query)
        assertFalse(state.isLoading)
        assertNull(state.error)
        assertEquals(listOf("Frieren"), state.results.map { it.title })
        assertEquals(101, state.results.single().anilistId)
    }

    @Test
    fun `search query invokes searchCatalogue and respects filters`() = runTest {
        val hits = listOf(sampleMedia(202, "Solo Leveling", genres = listOf("Action")))
        coEvery {
            mockRepository.searchCatalogue(
                query = "Solo",
                region = MangaRegionFilter.MANHWA,
                genre = "Action",
                status = "RELEASING",
                page = 1,
                sort = listOf("SCORE_DESC", "POPULARITY_DESC"),
            )
        } returns hits

        val model = MangaSearchScreenModel(
            repository = mockRepository,
            ioDispatcher = testDispatcher,
            scope = this,
        )
        model.updateQuery("Solo")
        model.applyFilters(
            MangaSearchFilterState(
                sort = "SCORE_DESC",
                region = MangaRegionFilter.MANHWA,
                status = "RELEASING",
                genre = "Action",
            ),
        )
        advanceUntilIdle()

        val state = model.state.value
        assertEquals("Solo", state.query)
        assertEquals(4, state.filters.activeFilterCount)
        assertFalse(state.isFilterSheetOpen)
        assertEquals(listOf("Solo Leveling"), state.results.map { it.title })
        coVerify {
            mockRepository.searchCatalogue(
                query = "Solo",
                region = MangaRegionFilter.MANHWA,
                genre = "Action",
                status = "RELEASING",
                page = 1,
                sort = listOf("SCORE_DESC", "POPULARITY_DESC"),
            )
        }
    }

    @Test
    fun `blank query with active filters invokes browseCatalogue and removeFilter resets cleanly`() = runTest {
        val manhwa = listOf(sampleMedia(303, "Omniscient Reader"))
        coEvery {
            mockRepository.browseCatalogue(
                region = MangaRegionFilter.MANHWA,
                genre = null,
                status = "RELEASING",
                sort = listOf("TRENDING_DESC", "POPULARITY_DESC"),
                page = 1,
            )
        } returns manhwa

        val model = MangaSearchScreenModel(
            repository = mockRepository,
            ioDispatcher = testDispatcher,
            scope = this,
        )
        advanceUntilIdle()
        model.applyFilters(MangaSearchFilterState(region = MangaRegionFilter.MANHWA, status = "RELEASING"))
        advanceUntilIdle()

        assertEquals(listOf("Omniscient Reader"), model.state.value.results.map { it.title })

        model.removeFilter(FilterCategory.TYPE, MangaRegionFilter.MANHWA.name)
        advanceUntilIdle()
        assertEquals(MangaRegionFilter.ALL, model.state.value.filters.region)
        assertEquals("RELEASING", model.state.value.filters.status)

        model.resetFilters()
        advanceUntilIdle()
        assertTrue(model.state.value.filters.isEmpty)
        coVerify(atLeast = 2) { mockRepository.getSectionPage(MangaExploreCategory.TRENDING, page = 1) }
    }

    @Test
    fun `openFiltersOnStart initializes filter sheet open and openDetails pushes CatalogueDetails`() = runTest {
        val work = sampleMedia(404, "Witch Hat Atelier")
        coEvery { mockRepository.getSectionPage(MangaExploreCategory.TRENDING, page = 1) } returns listOf(work)

        val model = MangaSearchScreenModel(
            openFiltersOnStart = true,
            repository = mockRepository,
            ioDispatcher = testDispatcher,
            scope = this,
        )
        advanceUntilIdle()

        assertTrue(model.state.value.isFilterSheetOpen)
        model.closeFilterSheet()
        assertFalse(model.state.value.isFilterSheetOpen)

        val navigator = mockk<Navigator>(relaxed = true)
        val screenSlot = slot<cafe.adriel.voyager.core.screen.Screen>()
        model.openDetails(model.state.value.results.single(), navigator)
        verify { navigator.push(capture(screenSlot)) }
        assertTrue(screenSlot.captured is CatalogueDetails)

        // Anime SearchTab default constructor remains unaffected.
        assertEquals("", SearchTab().initialQuery)
    }

    @Test
    fun `rate limit exception exposes retry-after message`() = runTest {
        coEvery {
            mockRepository.searchCatalogue(any(), any(), any(), any(), any(), any(), any())
        } throws AnilistRateLimitException(42)

        val model = MangaSearchScreenModel(
            initialQuery = "Berserk",
            repository = mockRepository,
            ioDispatcher = testDispatcher,
            scope = this,
        )
        advanceUntilIdle()

        assertFalse(model.state.value.isLoading)
        assertEquals("AniList is busy. Try again in 42s.", model.state.value.error)
    }

    @Test
    fun `SEARCH_MATCH re-ranks title matches first without dropping author matches`() = runTest {
        val authorMatch = sampleMedia(501, "Vagabond")
        val prefixMatch = sampleMedia(502, "Inoue Chronicles")
        val exactMatch = sampleMedia(503, "Inoue")
        coEvery {
            mockRepository.searchCatalogue(
                query = "Inoue",
                region = any(),
                genre = any(),
                status = any(),
                page = 1,
                sort = listOf(MangaSearchFilters.DEFAULT_SORT),
            )
        } returns listOf(authorMatch, prefixMatch, exactMatch)

        val model = MangaSearchScreenModel(
            initialQuery = "Inoue",
            repository = mockRepository,
            ioDispatcher = testDispatcher,
            scope = this,
        )
        advanceUntilIdle()

        val titles = model.state.value.results.map { it.title }
        assertEquals(listOf("Inoue", "Inoue Chronicles", "Vagabond"), titles)
    }

    @Test
    fun `search timeout surfaces clear retry error message`() = runTest {
        val stdDispatcher = StandardTestDispatcher(testScheduler)
        coEvery {
            mockRepository.searchCatalogue(any(), any(), any(), any(), any(), any(), any())
        } coAnswers {
            delay(MangaSearchScreenModel.MANGA_SEARCH_TIMEOUT_MS + 2_000L)
            emptyList()
        }

        val model = MangaSearchScreenModel(
            initialQuery = "SlowManga",
            repository = mockRepository,
            ioDispatcher = stdDispatcher,
            scope = this,
        )
        advanceTimeBy(MangaSearchScreenModel.MANGA_SEARCH_TIMEOUT_MS + 200L)

        assertFalse(model.state.value.isLoading)
        assertEquals(MangaSearchScreenModel.TIMEOUT_ERROR_MESSAGE, model.state.value.error)
    }

    @Test
    fun `submitQuery searches immediately and skips redundant repeat unless forced`() = runTest {
        val stdDispatcher = StandardTestDispatcher(testScheduler)
        val hit = sampleMedia(601, "Monster")
        coEvery {
            mockRepository.searchCatalogue(
                query = any(),
                region = any(),
                genre = any(),
                status = any(),
                page = 1,
                sort = any(),
            )
        } returns listOf(hit)

        val model = MangaSearchScreenModel(
            repository = mockRepository,
            ioDispatcher = stdDispatcher,
            scope = this,
        )
        advanceUntilIdle()

        model.submitQuery("Monster")
        advanceTimeBy(10)
        assertEquals(listOf("Monster"), model.state.value.results.map { it.title })

        // Same query (different case) skips redundant call
        model.submitQuery("monster")
        advanceTimeBy(10)
        coVerify(exactly = 1) {
            mockRepository.searchCatalogue(any(), any(), any(), any(), any(), any(), any())
        }

        // Forced retry re-executes repository call
        model.search(force = true)
        advanceTimeBy(10)
        coVerify(exactly = 2) {
            mockRepository.searchCatalogue(any(), any(), any(), any(), any(), any(), any())
        }
    }
}
