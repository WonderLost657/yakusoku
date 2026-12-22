package mihon.domain.items.chapter.interactor

import android.content.SharedPreferences
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.AndroidPreferenceStore
import tachiyomi.core.common.preference.InMemoryPreferenceStore
import tachiyomi.domain.category.manga.interactor.GetMangaCategories
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.download.service.DownloadPreferences
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.items.chapter.interactor.GetChaptersByMangaId
import tachiyomi.domain.items.chapter.model.Chapter
import tachiyomi.domain.library.service.LibraryPreferences

class FilterChaptersForDownloadTest {
    private val store = InMemoryPreferenceStore()
    private val preferences = DownloadPreferences(store)
    private val getChapters = mockk<GetChaptersByMangaId>()
    private val getCategories = mockk<GetMangaCategories>()
    private val filter = FilterChaptersForDownload(getChapters, preferences, getCategories)
    private val manga = Manga.create().copy(id = 1, favorite = true)
    private val chapters = (1L..3L).map {
        Chapter.create().copy(id = it, mangaId = manga.id, chapterNumber = it.toDouble())
    }

    init {
        preferences.downloadNewChapters().set(true)
        coEvery { getCategories.await(manga.id) } returns emptyList()
    }

    @Test
    fun `new manga chapters still qualify for automatic downloading`() = runTest {
        assertEquals(chapters, filter.await(manga, chapters))
    }

    @Test
    fun `disabled automatic downloading returns no chapters`() = runTest {
        preferences.downloadNewChapters().set(false)
        assertTrue(filter.await(manga, chapters).isEmpty())
    }

    @Test
    fun `non library manga does not automatically download`() = runTest {
        assertTrue(filter.await(manga.copy(favorite = false), chapters).isEmpty())
    }

    @Test
    fun `excluded category wins over included category`() = runTest {
        coEvery { getCategories.await(manga.id) } returns listOf(Category(2, "Manga", 0, 0, false))
        preferences.downloadNewChapterCategories().set(setOf("2"))
        preferences.downloadNewChapterCategoriesExclude().set(setOf("2"))
        assertTrue(filter.await(manga, chapters).isEmpty())
    }

    @Test
    fun `uncategorized manga uses category zero for inclusion`() = runTest {
        preferences.downloadNewChapterCategories().set(setOf("0"))
        assertEquals(chapters, filter.await(manga, chapters))
        preferences.downloadNewChapterCategories().set(setOf("2"))
        assertTrue(filter.await(manga, chapters).isEmpty())
    }

    @Test
    fun `already read chapter numbers are excluded only when requested`() = runTest {
        preferences.downloadNewUnreadChaptersOnly().set(true)
        coEvery { getChapters.await(manga.id) } returns listOf(chapters[0].copy(read = true))
        assertEquals(chapters.drop(1), filter.await(manga, chapters))
        preferences.downloadNewUnreadChaptersOnly().set(false)
        assertEquals(chapters, filter.await(manga, chapters))
    }

    @Test
    fun `obsolete anime preferences cannot enable or suppress manga downloads`() = runTest {
        store.getBoolean("download_new_episode").set(true)
        store.getInt("auto_download_while_watching").set(10)
        store.getStringSet("download_new_anime_categories_exclude").set(setOf("0"))
        assertEquals(chapters, filter.await(manga, chapters))
    }

    @Test
    fun `saved episode download swipe falls back to supported actions`() {
        val savedPreferences = mockk<SharedPreferences>(relaxed = true)
        every { savedPreferences.getString(any(), any()) } returns "Download"
        val library = LibraryPreferences(AndroidPreferenceStore(mockk(), savedPreferences))
        assertEquals(LibraryPreferences.EpisodeSwipeAction.ToggleSeen, library.swipeEpisodeStartAction().get())
        assertEquals(LibraryPreferences.EpisodeSwipeAction.ToggleBookmark, library.swipeEpisodeEndAction().get())
    }
}
