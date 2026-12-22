package eu.kanade.tachiyomi.data.download.manga

import android.content.Context
import eu.kanade.tachiyomi.data.download.manga.model.MangaDownload
import eu.kanade.tachiyomi.source.MangaSource
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.util.size
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import tachiyomi.domain.category.manga.interactor.GetMangaCategories
import tachiyomi.domain.download.service.DownloadPreferences
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.items.chapter.model.Chapter
import tachiyomi.domain.source.manga.service.MangaSourceManager
import tachiyomi.domain.storage.service.StorageManager
import tachiyomi.source.local.entries.manga.LocalMangaSource
import tachiyomi.source.local.io.ArchiveManga
import tachiyomi.source.local.io.manga.LocalMangaSourceFileSystem
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * No-op compatibility stub retained for legacy DI, reader, and sync call sites.
 * Manga downloading and background download workers have been removed from Yakusoku.
 */
class MangaDownloadManager(
    private val context: Context,
    private val storageManager: StorageManager = Injekt.get(),
    private val provider: MangaDownloadProvider = Injekt.get(),
    private val cache: MangaDownloadCache = Injekt.get(),
    private val getCategories: GetMangaCategories = Injekt.get(),
    private val sourceManager: MangaSourceManager = Injekt.get(),
    private val downloadPreferences: DownloadPreferences = Injekt.get(),
) {

    val isRunning: Boolean = false

    val queueState: StateFlow<List<MangaDownload>> = MutableStateFlow(emptyList())

    fun downloaderStart(): Boolean = false
    fun downloaderStop(reason: String? = null) = Unit

    val isDownloaderRunning: Flow<Boolean> = emptyFlow()

    fun startDownloads() {
        MangaDownloadJob.stop(context)
    }

    fun pauseDownloads() = Unit

    fun clearQueue() = Unit

    fun getQueuedDownloadOrNull(chapterId: Long): MangaDownload? = null

    fun startDownloadNow(chapterId: Long) = Unit

    fun reorderQueue(downloads: List<MangaDownload>) = Unit

    fun downloadChapters(manga: Manga, chapters: List<Chapter>, autoStart: Boolean = true) = Unit

    fun addDownloadsToStartOfQueue(downloads: List<MangaDownload>) = Unit

    fun buildPageList(source: MangaSource, manga: Manga, chapter: Chapter): List<Page> = emptyList()

    fun isChapterDownloaded(
        chapterName: String,
        chapterScanlator: String?,
        mangaTitle: String,
        sourceId: Long,
        skipCache: Boolean = false,
    ): Boolean = false

    fun getDownloadCount(): Int = 0

    fun getDownloadCount(manga: Manga): Int {
        return if (manga.source == LocalMangaSource.ID) {
            LocalMangaSourceFileSystem(storageManager).getFilesInMangaDirectory(manga.url)
                .count { it.isDirectory || ArchiveManga.isSupported(it) }
        } else {
            0
        }
    }

    fun getDownloadSize(): Long = 0L

    fun getDownloadSize(manga: Manga): Long {
        return if (manga.source == LocalMangaSource.ID) {
            LocalMangaSourceFileSystem(storageManager).getMangaDirectory(manga.url)
                ?.size() ?: 0L
        } else {
            0L
        }
    }

    fun cancelQueuedDownloads(downloads: List<MangaDownload>) = Unit

    fun deleteChapters(chapters: List<Chapter>, manga: Manga, source: MangaSource) = Unit

    fun deleteManga(manga: Manga, source: MangaSource, removeQueued: Boolean = true) = Unit

    suspend fun enqueueChaptersToDelete(chapters: List<Chapter>, manga: Manga) = Unit

    fun deletePendingChapters() = Unit

    fun renameSource(oldSource: MangaSource, newSource: MangaSource) = Unit

    suspend fun renameChapter(
        source: MangaSource,
        manga: Manga,
        oldChapter: Chapter,
        newChapter: Chapter,
    ) = Unit

    fun statusFlow(): Flow<MangaDownload> = emptyFlow()

    fun progressFlow(): Flow<MangaDownload> = emptyFlow()
}
