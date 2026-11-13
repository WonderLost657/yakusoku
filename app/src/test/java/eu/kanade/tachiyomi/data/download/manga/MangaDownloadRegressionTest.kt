package eu.kanade.tachiyomi.data.download.manga

import android.content.Context
import android.content.SharedPreferences
import eu.kanade.tachiyomi.data.download.manga.model.MangaDownload
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.source.online.HttpSource
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkConstructor
import io.mockk.mockkObject
import io.mockk.unmockkConstructor
import io.mockk.unmockkObject
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.InMemoryPreferenceStore
import tachiyomi.domain.download.service.DownloadPreferences
import tachiyomi.domain.entries.manga.interactor.GetManga
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.items.chapter.interactor.GetChapter
import tachiyomi.domain.items.chapter.model.Chapter
import tachiyomi.domain.source.manga.service.MangaSourceManager
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.addSingleton

@OptIn(ExperimentalCoroutinesApi::class)
class MangaDownloadRegressionTest {
    private val context = mockk<Context>()
    private val preferences = mockk<SharedPreferences>()
    private val editor = mockk<SharedPreferences.Editor>(relaxed = true)
    private val persisted = mutableMapOf<String, String>()
    private val source = mockk<HttpSource>()
    private val sources = mockk<MangaSourceManager>()
    private val provider = mockk<MangaDownloadProvider>()
    private val getManga = mockk<GetManga>()
    private val getChapter = mockk<GetChapter>()
    private val manga = Manga.create().copy(id = 1, source = 2, title = "Test manga")
    private val chapters = (1L..3L).map {
        Chapter.create().copy(id = it, mangaId = manga.id, name = "Chapter $it", sourceOrder = 3 - it)
    }

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        every { context.getSharedPreferences("active_downloads", Context.MODE_PRIVATE) } returns preferences
        every { preferences.all } answers { persisted.toMap() }
        every { preferences.edit() } returns editor
        every { editor.putString(any(), any()) } answers {
            persisted[firstArg()] = secondArg<String>()
            editor
        }
        every { editor.remove(any()) } answers { persisted.remove(firstArg<String>()); editor }
        every { editor.clear() } answers { persisted.clear(); editor }
        every { sources.get(manga.source) } returns source
        every { provider.findChapterDir(any(), any(), any(), source) } returns null
        coEvery { getManga.await(manga.id) } returns manga
        chapters.forEach { chapter -> coEvery { getChapter.await(chapter.id) } returns chapter }
        Injekt.addSingleton(sources)
        Injekt.addSingleton<Json>(Json)
        Injekt.addSingleton(getManga)
        Injekt.addSingleton(getChapter)
        mockkObject(MangaDownloadJob)
        every { MangaDownloadJob.start(any()) } returns Unit
        mockkConstructor(MangaDownloadNotifier::class)
        every { anyConstructed<MangaDownloadNotifier>().dismissProgress() } returns Unit
    }

    @AfterEach
    fun tearDown() {
        unmockkObject(MangaDownloadJob)
        unmockkConstructor(MangaDownloadNotifier::class)
        Dispatchers.resetMain()
    }

    private fun downloader() = MangaDownloader(
        context, provider, mockk(), sources, mockk(), DownloadPreferences(InMemoryPreferenceStore()),
        mockk(), mockk(), mockk(), mockk(),
    )

    @Test
    fun `enqueue manga chapters schedules its worker and persists queue order`() {
        val downloader = downloader()
        downloader.queueChapters(manga, chapters.reversed(), autoStart = true)
        assertEquals(chapters.map { it.id }, downloader.queueState.value.map { it.chapter.id })
        assertTrue(downloader.queueState.value.all { it.status == MangaDownload.State.QUEUE })
        assertEquals(3, persisted.size)
        verify(exactly = 1) { MangaDownloadJob.start(context) }
    }

    @Test
    fun `already downloaded and already queued chapters are skipped`() {
        every { provider.findChapterDir(chapters[0].name, null, manga.title, source) } returns mockk()
        val downloader = downloader()
        downloader.queueChapters(manga, chapters, autoStart = false)
        downloader.queueChapters(manga, chapters, autoStart = false)
        assertEquals(chapters.drop(1).map { it.id }, downloader.queueState.value.map { it.chapter.id })
        assertEquals(2, persisted.size)
        verify(exactly = 0) { MangaDownloadJob.start(any()) }
    }

    @Test
    fun `queue survives recreation and restores chapter order`() {
        val first = downloader()
        first.queueChapters(manga, chapters, autoStart = false)
        first.updateQueue(first.queueState.value.reversed())
        val restored = downloader()
        assertEquals(chapters.reversed().map { it.id }, restored.queueState.value.map { it.chapter.id })
        assertEquals(3, persisted.size)
    }

    @Test
    fun `cancel chapter resets status and preserves other queued records`() {
        val downloader = downloader()
        downloader.queueChapters(manga, chapters, autoStart = false)
        val cancelled = downloader.queueState.value[1]
        downloader.removeFromQueue(listOf(chapters[1]))
        assertEquals(MangaDownload.State.NOT_DOWNLOADED, cancelled.status)
        assertEquals(listOf(1L, 3L), downloader.queueState.value.map { it.chapter.id })
        assertEquals(setOf("1", "3"), persisted.keys)
    }

    @Test
    fun `clear queue removes pending records and dismisses manga progress notification`() {
        val downloader = downloader()
        downloader.queueChapters(manga, chapters, autoStart = false)
        downloader.clearQueue()
        assertTrue(downloader.queueState.value.isEmpty())
        assertTrue(persisted.isEmpty())
        verify(exactly = 1) { anyConstructed<MangaDownloadNotifier>().dismissProgress() }
    }

    @Test
    fun `chapter progress and completion remain observable`() = runTest {
        val download = MangaDownload(source, manga, chapters[0])
        val first = Page(0).apply { progress = 100; status = Page.State.READY }
        val second = Page(1).apply { progress = 50; status = Page.State.DOWNLOAD_IMAGE }
        download.pages = listOf(first, second)
        assertEquals(75, download.progressFlow.first())
        assertEquals(1, download.downloadedImages)
        second.progress = 100
        second.status = Page.State.READY
        download.status = MangaDownload.State.DOWNLOADED
        assertEquals(100, download.progressFlow.first())
        assertEquals(2, download.downloadedImages)
        assertEquals(MangaDownload.State.DOWNLOADED, download.statusFlow.first())
    }
}
