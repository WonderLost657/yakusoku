package eu.kanade.tachiyomi.ui.home

import androidx.compose.runtime.Immutable
import cafe.adriel.voyager.core.model.StateScreenModel
import cafe.adriel.voyager.core.model.screenModelScope
import eu.kanade.domain.base.BasePreferences
import eu.kanade.tachiyomi.source.manga.getNameForMangaInfo
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import logcat.LogPriority
import tachiyomi.core.common.util.lang.launchIO
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.entries.manga.interactor.GetManga
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.entries.manga.model.MangaCover
import tachiyomi.domain.history.manga.interactor.GetMangaHistory
import tachiyomi.domain.history.manga.interactor.GetNextChapters
import tachiyomi.domain.history.manga.model.MangaHistoryWithRelations
import tachiyomi.domain.items.chapter.interactor.GetChapter
import tachiyomi.domain.source.manga.service.MangaSourceManager
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

@Immutable
data class ContinueReadingItem(
    val mangaId: Long,
    val mangaTitle: String,
    val coverData: MangaCover,
    val chapterId: Long,
    val chapterName: String,
    val chapterNumber: Double,
    val scanlator: String?,
    val lastPageRead: Long,
    val isChapterInProgress: Boolean,
    val sourceId: Long,
    val sourceName: String,
    val author: String? = null,
    val description: String? = null,
    val status: Long = 0L,
)

@Immutable
data class MangaShowcaseItem(
    val manga: Manga,
    val sourceName: String,
    val sourceId: Long,
    val isLocal: Boolean,
    val reason: String? = null,
)

/**
 * Local user-state ScreenModel for Manga Home.
 * Discovery content is loaded exclusively from AniList via [eu.kanade.tachiyomi.ui.discovery.manga.MangaExploreModel];
 * this model never scrapes installed extensions.
 */
class MangaHomeScreenModel(
    private val getMangaHistory: GetMangaHistory = Injekt.get(),
    private val getNextChapters: GetNextChapters = Injekt.get(),
    private val getChapter: GetChapter = Injekt.get(),
    private val getManga: GetManga = Injekt.get(),
    private val sourceManager: MangaSourceManager = Injekt.get(),
    private val basePreferences: BasePreferences = Injekt.get(),
) : StateScreenModel<MangaHomeScreenModel.State>(State()) {

    @Volatile
    private var currentHistory: List<MangaHistoryWithRelations> = emptyList()

    init {
        observeIncognito()
        observeContinueReading()
    }

    private fun observeIncognito() {
        screenModelScope.launch {
            basePreferences.incognitoMode().changes()
                .distinctUntilChanged()
                .collectLatest { incognito ->
                    mutableState.update { it.copy(incognitoMode = incognito) }
                }
        }
    }

    private fun observeContinueReading() {
        val dismissedFlow = basePreferences.dismissedContinueReading().changes()
            .map(BasePreferences::decodeDismissedTimestamps)
            .distinctUntilChanged()

        screenModelScope.launchIO {
            combine(
                getMangaHistory.subscribe("").distinctUntilChanged(),
                dismissedFlow,
            ) { rows, dismissed ->
                currentHistory = rows
                buildContinueReading(rows, dismissed)
            }
                .catch { error ->
                    logcat(LogPriority.ERROR, error)
                }
                .flowOn(Dispatchers.IO)
                .collectLatest { items ->
                    mutableState.update { current ->
                        current.copy(
                            continueReading = items.toImmutableList(),
                            hasLoadedLocalData = true,
                        )
                    }
                }
        }
    }

    fun dismissContinueReading(item: ContinueReadingItem) {
        val latestReadAtUtcMs = currentHistory
            .filter { it.mangaId == item.mangaId }
            .maxOfOrNull { runCatching { it.readAt?.time }.getOrNull() ?: 0L }
            ?: 0L
        val dismissedAtUtcMs = maxOf(System.currentTimeMillis(), latestReadAtUtcMs)
        mutableState.update { current ->
            current.copy(
                continueReading = current.continueReading.filterNot { it.mangaId == item.mangaId }.toImmutableList(),
            )
        }
        runCatching {
            BasePreferences.recordDismissedTimestamp(
                basePreferences.dismissedContinueReading(),
                item.mangaId,
                dismissedAtUtcMs,
            )
        }.onFailure { error ->
            logcat(LogPriority.ERROR, error)
        }
    }

    fun refresh() {
        screenModelScope.launchIO {
            mutableState.update { it.copy(isRefreshing = true) }
            try {
                val rows = getMangaHistory.subscribe("").first()
                currentHistory = rows
                val dismissed = BasePreferences.decodeDismissedTimestamps(
                    basePreferences.dismissedContinueReading().get(),
                )
                val items = buildContinueReading(rows, dismissed)
                mutableState.update { current ->
                    current.copy(
                        continueReading = items.toImmutableList(),
                        hasLoadedLocalData = true,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                logcat(LogPriority.ERROR, e)
            } finally {
                mutableState.update { it.copy(isRefreshing = false) }
            }
        }
    }

    internal suspend fun buildContinueReading(
        rows: List<MangaHistoryWithRelations>,
        dismissed: Map<Long, Long> = emptyMap(),
    ): List<ContinueReadingItem> {
        if (rows.isEmpty()) return emptyList()
        val filteredRows = if (dismissed.isEmpty()) {
            rows
        } else {
            rows.filterNot { row ->
                val dismissedAt = dismissed[row.mangaId] ?: return@filterNot false
                val readAt = runCatching { row.readAt?.time }.getOrNull() ?: 0L
                readAt <= dismissedAt
            }
        }
        if (filteredRows.isEmpty()) return emptyList()
        val deduped = filteredRows.distinctBy { it.mangaId }.take(MAX_CONTINUE_READING_ITEMS)
        val result = ArrayList<ContinueReadingItem>(deduped.size)
        for (row in deduped) {
            val manga = getManga.await(row.mangaId) ?: continue
            val lastChapter = getChapter.await(row.chapterId)
            val targetChapter = when {
                lastChapter != null && !lastChapter.read -> lastChapter
                else -> getNextChapters.await(row.mangaId, row.chapterId, onlyUnread = true).firstOrNull()
            } ?: continue

            val sourceName = sourceManager.getOrStub(manga.source).getNameForMangaInfo()
            result += ContinueReadingItem(
                mangaId = manga.id,
                mangaTitle = manga.title,
                coverData = row.coverData,
                chapterId = targetChapter.id,
                chapterName = targetChapter.name,
                chapterNumber = targetChapter.chapterNumber,
                scanlator = targetChapter.scanlator?.takeIf { it.isNotBlank() },
                lastPageRead = targetChapter.lastPageRead.coerceAtLeast(0L),
                isChapterInProgress =
                !targetChapter.read && (targetChapter.id == lastChapter?.id || targetChapter.lastPageRead > 0L),
                sourceId = manga.source,
                sourceName = sourceName,
                author = manga.author,
                description = manga.description,
                status = manga.status,
            )
        }
        return result
    }

    @Immutable
    data class State(
        val hasLoadedLocalData: Boolean = false,
        val incognitoMode: Boolean = false,
        val isRefreshing: Boolean = false,
        val continueReading: ImmutableList<ContinueReadingItem> = persistentListOf(),
    )

    companion object {
        private const val MAX_CONTINUE_READING_ITEMS = 12
    }
}
