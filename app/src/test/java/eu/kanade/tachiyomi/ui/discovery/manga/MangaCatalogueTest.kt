package eu.kanade.tachiyomi.ui.discovery.manga

import eu.kanade.tachiyomi.metadata.anilist.AnilistDateDto
import eu.kanade.tachiyomi.metadata.anilist.AnilistMediaDto
import eu.kanade.tachiyomi.metadata.anilist.AnilistMetadataService
import eu.kanade.tachiyomi.metadata.anilist.AnilistRateLimitException
import eu.kanade.tachiyomi.metadata.anilist.AnilistStaffCredit
import eu.kanade.tachiyomi.metadata.anilist.AnilistTitleDto
import eu.kanade.tachiyomi.metadata.anilist.toDomain
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.model.FilterList
import eu.kanade.tachiyomi.source.model.MangasPage
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.source.model.SMangaUpdate
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger

class MangaCatalogueTest {
    private val work = AnilistMediaDto(
        id = 42,
        type = "MANGA",
        format = "MANGA",
        countryOfOrigin = "KR",
        title = AnilistTitleDto(english = "Aster"),
        status = "NOT_YET_RELEASED",
        isAdult = false,
    ).toDomain()

    @Test fun independentFeedAndStaleFallback() = runBlocking {
        var time = 0L
        val calls = AtomicInteger()
        val api = mockk<AnilistMetadataService>()
        coEvery { api.getExploreManga(any(), any(), any(), any(), false, false, 1, 15) } coAnswers {
            calls.incrementAndGet()
            delay(5)
            if (time > 0) throw IOException()
            listOf(work, work.copy(isAdult = true), work.copy(format = "NOVEL"))
        }
        val repository = MangaCatalogRepository(api) { time }
        val feeds = List(2) { async { repository.getExploreFeed() } }.awaitAll()
        assertEquals(5, calls.get())
        assertEquals(work, feeds.first().allDistinct.single())
        assertEquals("Upcoming", work.toMangaHomeItem().status)
        assertNull(work.toMangaHomeItem().sourceId)
        assertNull(work.chapters)
        assertTrue(repository.getExploreFeed().fromCache)
        time = MangaCatalogRepository.CACHE_TTL_MS
        assertTrue(repository.getExploreFeed().isOfflineFallback)
        coVerify { api.getExploreManga(listOf("POPULARITY_DESC"), null, "NOT_YET_RELEASED", null, false, false, 1, 15) }
    }

    @Test fun searchSeparatesPagesAndHonorsRegionAndRetryAfter() = runBlocking {
        val api = mockk<AnilistMetadataService>()
        coEvery { api.searchManga("Aster", "Drama", null, "KR", false, false, any(), 20, any()) } answers {
            val page = arg<Int>(6)
            if (page == 3) throw AnilistRateLimitException(30)
            listOf(work.copy(id = page), work.copy(countryOfOrigin = "JP"))
        }
        val repository = MangaCatalogRepository(api)
        suspend fun page(n: Int) = repository.searchCatalogue(" Aster ", MangaRegionFilter.MANHWA, "Drama", page = n)
        assertEquals(1, page(1).single().id)
        assertEquals(2, page(2).single().id)
        assertEquals(2, page(2).single().id)
        for (n in 3..4) assertTrue(runCatching { page(n) }.exceptionOrNull() is AnilistRateLimitException)
        coVerify(exactly = 3) { api.searchManga(any(), any(), any(), any(), any(), any(), any(), any(), any()) }
    }

    @Test fun rejectAmbiguityAndResolveWithoutWritingChapters() = runBlocking {
        val source = mockk<CatalogueSource>()
        val manga = SManga.create().apply {
            title = "Aster"
            url = "/one"
        }
        every { source.getFilterList() } returns FilterList()
        coEvery { source.getSearchManga(1, "Aster", any()) } returnsMany listOf(
            MangasPage(listOf(manga, manga.copy().apply { url = "/two" }), false),
            MangasPage(listOf(manga), false),
        )
        coEvery { source.getMangaUpdate(manga, emptyList(), true, false) } returns SMangaUpdate(manga, emptyList())
        assertNull(matchCatalogueWork(work, source))
        assertEquals("/one", matchCatalogueWork(work, source)?.url)
        coVerify(exactly = 1) { source.getMangaUpdate(any(), any(), true, false) }
    }

    @Test fun hydratesSingleUnmatchedCandidateAndMatchesOnAuthorAltTitleAndYear() = runBlocking {
        val richWork = work.copy(
            preferredTitle = "Frieren: Beyond Journey's End",
            englishTitle = "Frieren: Beyond Journey's End",
            romajiTitle = "Sousou no Frieren",
            nativeTitle = "葬送のフリーレン",
            startDate = AnilistDateDto(year = 2020),
            staff = listOf(
                AnilistStaffCredit(id = 1, name = "Kanehito Yamada", role = "Original Creator"),
            ),
        )
        val card = SManga.create().apply {
            url = "/series/elf"
            title = "Elf Mage Tale"
        }
        val hydrated = SManga.create().apply {
            url = ""
            title = ""
            author = "Yamada, Kanehito (Story)"
            description = "Alternative: Sousou no Frieren / 葬送のフリーレン\nYear: 2020"
        }
        val source = mockk<CatalogueSource>()
        every { source.id } returns 12L
        every { source.name } returns "ScanSrc"
        every { source.getFilterList() } returns FilterList()
        coEvery { source.getSearchManga(1, any(), any()) } returns MangasPage(listOf(card), false)
        coEvery { source.getMangaUpdate(card, emptyList(), true, false) } returns SMangaUpdate(hydrated, emptyList())

        val result = matchCatalogueWorkOutcome(richWork, source)
        assertTrue(result is CatalogueMatchResult.Matched)
        val matched = (result as CatalogueMatchResult.Matched).manga
        assertEquals("/series/elf", matched.url)
        assertEquals("Elf Mage Tale", matched.title)
        coVerify(exactly = 1) { source.getMangaUpdate(card, emptyList(), true, false) }
    }

    @Test fun hydratedLastFirstAuthorPassesVerifyDetailsCompatible() = runBlocking {
        val richWork = work.copy(
            preferredTitle = "Berserk",
            englishTitle = "Berserk",
            staff = listOf(
                AnilistStaffCredit(id = 2, name = "Kentaro Miura", role = "Original Story"),
            ),
        )
        val card = SManga.create().apply {
            url = "/series/berserk"
            title = "Berserk"
        }
        val hydrated = SManga.create().apply {
            url = "/series/berserk"
            title = "Berserk"
            author = "Miura, Kentaro"
        }
        val source = mockk<CatalogueSource>()
        every { source.id } returns 13L
        every { source.name } returns "ScanSrc"
        every { source.getFilterList() } returns FilterList()
        coEvery { source.getSearchManga(1, any(), any()) } returns MangasPage(listOf(card), false)
        coEvery { source.getMangaUpdate(card, emptyList(), true, false) } returns SMangaUpdate(hydrated, emptyList())

        val result = matchCatalogueWorkOutcome(richWork, source)
        assertTrue(result is CatalogueMatchResult.Matched)
        assertEquals("/series/berserk", (result as CatalogueMatchResult.Matched).manga.url)
    }

    @Test fun rateLimitedSearchDoesNotHydrateFallbackCandidates() = runBlocking {
        val source = mockk<CatalogueSource>()
        every { source.id } returns 14L
        every { source.name } returns "LimitedSrc"
        every { source.getFilterList() } returns FilterList()
        coEvery { source.getSearchManga(1, any(), any()) } throws eu.kanade.tachiyomi.network.HttpException(429)

        val result = matchCatalogueWorkOutcome(work, source)
        assertTrue(result is CatalogueMatchResult.Unmatched)
        coVerify(exactly = 0) { source.getMangaUpdate(any(), any(), true, false) }
    }

    @Test fun selectionStatsCapAt64EntriesAndIgnoreInvalidIds() {
        val input = (1L..80L).associate { it to (it to it * 10L) } + mapOf(0L to (99L to 1L), -1L to (99L to 1L))
        val encoded = eu.kanade.domain.source.service.SourcePreferences.encodeSelectionStats(input)
        val decoded = eu.kanade.domain.source.service.SourcePreferences.decodeSelectionStats(encoded)
        assertEquals(64, decoded.size)
        assertTrue(decoded.containsKey(80L))
        assertTrue(!decoded.containsKey(1L))
        assertTrue(!decoded.containsKey(0L))
        assertTrue(!decoded.containsKey(-1L))
        assertEquals(80L to 800L, decoded[80L])
        assertTrue(eu.kanade.domain.source.service.SourcePreferences.decodeSelectionStats("not-json").isEmpty())
    }
}
