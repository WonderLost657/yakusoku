package eu.kanade.tachiyomi.ui.discovery.manga

import eu.kanade.tachiyomi.metadata.anilist.AnilistMediaDto
import eu.kanade.tachiyomi.metadata.anilist.AnilistMetadataService
import eu.kanade.tachiyomi.metadata.anilist.AnilistRateLimitException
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
}
