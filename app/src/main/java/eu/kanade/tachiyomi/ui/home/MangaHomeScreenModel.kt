package eu.kanade.tachiyomi.ui.home

import androidx.compose.runtime.Immutable
import cafe.adriel.voyager.core.model.StateScreenModel
import cafe.adriel.voyager.core.model.screenModelScope
import eu.kanade.domain.base.BasePreferences
import eu.kanade.domain.entries.manga.model.toDomainManga
import eu.kanade.domain.source.manga.interactor.GetEnabledMangaSources
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.manga.getNameForMangaInfo
import eu.kanade.tachiyomi.source.model.FilterList
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeout
import logcat.LogPriority
import tachiyomi.core.common.util.lang.launchIO
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.entries.manga.interactor.GetLibraryManga
import tachiyomi.domain.entries.manga.interactor.GetManga
import tachiyomi.domain.entries.manga.interactor.NetworkToLocalManga
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.entries.manga.model.MangaCover
import tachiyomi.domain.entries.manga.model.asMangaCover
import tachiyomi.domain.history.manga.interactor.GetMangaHistory
import tachiyomi.domain.history.manga.interactor.GetNextChapters
import tachiyomi.domain.history.manga.model.MangaHistoryWithRelations
import tachiyomi.domain.items.chapter.interactor.GetChapter
import tachiyomi.domain.library.manga.LibraryManga
import tachiyomi.domain.source.manga.model.Pin
import tachiyomi.domain.source.manga.service.MangaSourceManager
import tachiyomi.source.local.entries.manga.LocalMangaSource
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

@Immutable
data class MangaSourceCollection(
    val sourceId: Long,
    val sourceName: String,
    val language: String,
    val supportsLatest: Boolean,
    val popularItems: ImmutableList<MangaShowcaseItem>,
    val latestItems: ImmutableList<MangaShowcaseItem>,
)

class MangaHomeScreenModel(
    private val getMangaHistory: GetMangaHistory = Injekt.get(),
    private val getNextChapters: GetNextChapters = Injekt.get(),
    private val getChapter: GetChapter = Injekt.get(),
    private val getManga: GetManga = Injekt.get(),
    private val getLibraryManga: GetLibraryManga = Injekt.get(),
    private val getEnabledMangaSources: GetEnabledMangaSources = Injekt.get(),
    private val sourceManager: MangaSourceManager = Injekt.get(),
    private val networkToLocalManga: NetworkToLocalManga = Injekt.get(),
    private val sourcePreferences: SourcePreferences = Injekt.get(),
    private val basePreferences: BasePreferences = Injekt.get(),
) : StateScreenModel<MangaHomeScreenModel.State>(State()) {

    private var onlineFetchJob: Job? = null
    private var localFetchJob: Job? = null
    private var fetchedSources = emptySet<Long>()
    private val catalogueSemaphore = Semaphore(2)

    init {
        observeIncognito()
        observeContinueReading()
        observeLibrary()
        observeSources()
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
        screenModelScope.launchIO {
            getMangaHistory.subscribe("")
                .distinctUntilChanged()
                .map { rows -> buildContinueReading(rows) }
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

    private fun observeLibrary() {
        screenModelScope.launchIO {
            getLibraryManga.subscribe()
                .distinctUntilChanged()
                .map { items ->
                    items
                        .sortedWith(
                            compareByDescending<LibraryManga> { it.lastRead }
                                .thenByDescending { it.manga.dateAdded },
                        )
                        .take(MAX_SHELF_ITEMS)
                        .toImmutableList()
                }
                .catch { error ->
                    logcat(LogPriority.ERROR, error)
                }
                .collectLatest { items ->
                    mutableState.update {
                        it.copy(
                            libraryHighlights = items,
                            hasLoadedLocalData = true,
                        )
                    }
                }
        }
    }

    private fun observeSources() {
        screenModelScope.launchIO {
            getEnabledMangaSources.subscribe()
                .distinctUntilChanged()
                .collectLatest { sources ->
                    val pinnedIds = sourcePreferences.pinnedMangaSources().get()
                    val onlineSources = sources
                        .filter { it.id != LocalMangaSource.ID }
                        .sortedWith(
                            compareBy<tachiyomi.domain.source.manga.model.Source>(
                                { !it.isUsedLast },
                                { Pin.Pinned !in it.pin && "${it.id}" !in pinnedIds },
                                { it.name.lowercase() },
                            ),
                        )

                    mutableState.update {
                        it.copy(
                            hasOnlineSources = onlineSources.isNotEmpty(),
                            enabledOnlineSourceCount = onlineSources.size,
                        )
                    }

                    refreshLocalCatalogue()

                    val ids = onlineSources.take(MAX_HOME_ONLINE_SOURCES).map { it.id }.toSet()
                    if (ids.isNotEmpty() && ids != fetchedSources) {
                        fetchedSources = ids
                        mutableState.update { it.copy(sourceCollections = persistentListOf()) }
                        fetchOnlineCatalogues(onlineSources.take(MAX_HOME_ONLINE_SOURCES))
                    } else if (onlineSources.isEmpty()) {
                        fetchedSources = emptySet()
                        onlineFetchJob?.cancel()
                        mutableState.update {
                            it.copy(
                                popular = persistentListOf(),
                                recentlyUpdated = persistentListOf(),
                                sourceCollections = persistentListOf(),
                                isLoadingCatalogues = false,
                                catalogueError = null,
                            )
                        }
                    }
                }
        }
    }

    fun refresh() {
        refreshLocalCatalogue()
        screenModelScope.launchIO {
            val sources = getEnabledMangaSources.subscribe().first()
                .filter { it.id != LocalMangaSource.ID }
            if (sources.isNotEmpty()) {
                fetchedSources = sources.take(MAX_HOME_ONLINE_SOURCES).map { it.id }.toSet()
                fetchOnlineCatalogues(sources.take(MAX_HOME_ONLINE_SOURCES), isRefresh = true)
            } else {
                mutableState.update { it.copy(isRefreshing = false, isLoadingCatalogues = false) }
            }
        }
    }

    private fun refreshLocalCatalogue() {
        localFetchJob?.cancel()
        localFetchJob = screenModelScope.launchIO {
            try {
                sourceManager.isInitialized.first { it }
                val localSource = sourceManager.get(LocalMangaSource.ID) as? CatalogueSource ?: return@launchIO
                val page = localSource.getPopularManga(1)
                val items = page.mangas.take(MAX_SHELF_ITEMS).map { sManga ->
                    val persisted = networkToLocalManga.await(sManga.toDomainManga(localSource.id))
                    MangaShowcaseItem(
                        manga = persisted,
                        sourceName = localSource.getNameForMangaInfo(),
                        sourceId = localSource.id,
                        isLocal = true,
                    )
                }
                mutableState.update { it.copy(localManga = items.toImmutableList()) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                logcat(LogPriority.WARN, e) { "Local manga home listing unavailable" }
            }
        }
    }

    private fun fetchOnlineCatalogues(
        sources: List<tachiyomi.domain.source.manga.model.Source>,
        isRefresh: Boolean = false,
    ) {
        onlineFetchJob?.cancel()
        onlineFetchJob = screenModelScope.launchIO {
            mutableState.update {
                it.copy(
                    isLoadingCatalogues = !isRefresh && it.popular.isEmpty() && it.recentlyUpdated.isEmpty(),
                    isRefreshing = isRefresh,
                    catalogueError = null,
                )
            }
            try {
                sourceManager.isInitialized.first { it }
                val results = sources.mapNotNull { domainSource ->
                    sourceManager.get(domainSource.id) as? CatalogueSource
                }.map { catalogueSource ->
                    async {
                        fetchSourceBundle(catalogueSource)
                    }
                }.awaitAll()

                val collections = results.filter { it.popularItems.isNotEmpty() || it.latestItems.isNotEmpty() }
                val popular = collections.flatMap { it.popularItems }
                    .distinctBy { it.manga.id }
                    .take(MAX_SHELF_ITEMS)
                val recentlyUpdated = collections.flatMap { it.latestItems }
                    .distinctBy { it.manga.id }
                    .take(MAX_SHELF_ITEMS)

                val anySucceeded = collections.isNotEmpty()
                val errorMessage = if (!anySucceeded && results.isEmpty() || (!anySucceeded && popular.isEmpty() && recentlyUpdated.isEmpty())) {
                    "Unable to load catalogues from enabled sources."
                } else {
                    null
                }

                mutableState.update {
                    it.copy(
                        popular = popular.toImmutableList(),
                        recentlyUpdated = recentlyUpdated.toImmutableList(),
                        sourceCollections = collections.toImmutableList(),
                        isLoadingCatalogues = false,
                        isRefreshing = false,
                        catalogueError = errorMessage,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                logcat(LogPriority.ERROR, e)
                mutableState.update {
                    it.copy(
                        isLoadingCatalogues = false,
                        isRefreshing = false,
                        catalogueError = e.message ?: "Unable to load source catalogues.",
                    )
                }
            }
        }
    }

    private suspend fun fetchSourceBundle(source: CatalogueSource): MangaSourceCollection {
        val sourceName = source.getNameForMangaInfo()
        val popularItems = try {
            catalogueSemaphore.withPermit {
                withTimeout(SOURCE_TIMEOUT_MS) {
                    source.getPopularManga(1).mangas.take(MAX_SOURCE_COLLECTION_ITEMS).map { sManga ->
                        val domain = networkToLocalManga.await(sManga.toDomainManga(source.id))
                        MangaShowcaseItem(
                            manga = domain,
                            sourceName = sourceName,
                            sourceId = source.id,
                            isLocal = false,
                        )
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            logcat(LogPriority.WARN, e) { "Popular fetch failed for ${source.name}" }
            emptyList()
        }

        val latestItems = if (source.supportsLatest) {
            try {
                catalogueSemaphore.withPermit {
                    withTimeout(SOURCE_TIMEOUT_MS) {
                        source.getLatestUpdates(1).mangas.take(MAX_SOURCE_COLLECTION_ITEMS).map { sManga ->
                            val domain = networkToLocalManga.await(sManga.toDomainManga(source.id))
                            MangaShowcaseItem(
                                manga = domain,
                                sourceName = sourceName,
                                sourceId = source.id,
                                isLocal = false,
                            )
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                logcat(LogPriority.WARN, e) { "Latest fetch failed for ${source.name}" }
                emptyList()
            }
        } else {
            emptyList()
        }

        return MangaSourceCollection(
            sourceId = source.id,
            sourceName = sourceName,
            language = source.lang,
            supportsLatest = source.supportsLatest,
            popularItems = popularItems.toImmutableList(),
            latestItems = latestItems.toImmutableList(),
        )
    }

    internal suspend fun buildContinueReading(rows: List<MangaHistoryWithRelations>): List<ContinueReadingItem> {
        if (rows.isEmpty()) return emptyList()
        val deduped = rows.distinctBy { it.mangaId }.take(MAX_CONTINUE_READING_ITEMS)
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
                isChapterInProgress = !targetChapter.read && (targetChapter.id == lastChapter?.id || targetChapter.lastPageRead > 0L),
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
        val hasOnlineSources: Boolean = false,
        val enabledOnlineSourceCount: Int = 0,
        val isLoadingCatalogues: Boolean = false,
        val isRefreshing: Boolean = false,
        val catalogueError: String? = null,
        val continueReading: ImmutableList<ContinueReadingItem> = persistentListOf(),
        val popular: ImmutableList<MangaShowcaseItem> = persistentListOf(),
        val recentlyUpdated: ImmutableList<MangaShowcaseItem> = persistentListOf(),
        val sourceCollections: ImmutableList<MangaSourceCollection> = persistentListOf(),
        val libraryHighlights: ImmutableList<LibraryManga> = persistentListOf(),
        val localManga: ImmutableList<MangaShowcaseItem> = persistentListOf(),
    ) {
        val featuredItem: MangaShowcaseItem?
            get() = popular.firstOrNull()
                ?: recentlyUpdated.firstOrNull()
                ?: continueReading.firstOrNull()?.let { item ->
                    MangaShowcaseItem(
                        manga = Manga.create().copy(
                            id = item.mangaId,
                            source = item.sourceId,
                            title = item.mangaTitle,
                            author = item.author,
                            description = item.description,
                            status = item.status,
                            thumbnailUrl = item.coverData.url,
                            coverLastModified = item.coverData.lastModified,
                            favorite = item.coverData.isMangaFavorite,
                        ),
                        sourceName = item.sourceName,
                        sourceId = item.sourceId,
                        isLocal = item.sourceId == LocalMangaSource.ID,
                    )
                }
                ?: libraryHighlights.firstOrNull()?.let { lib ->
                    MangaShowcaseItem(
                        manga = lib.manga,
                        sourceName = if (lib.manga.source == LocalMangaSource.ID) "Local manga" else "Library",
                        sourceId = lib.manga.source,
                        isLocal = lib.manga.source == LocalMangaSource.ID,
                    )
                }
                ?: localManga.firstOrNull()
    }

    companion object {
        private const val MAX_CONTINUE_READING_ITEMS = 12
        private const val MAX_SHELF_ITEMS = 16
        private const val MAX_SOURCE_COLLECTION_ITEMS = 12
        private const val MAX_HOME_ONLINE_SOURCES = 3
        private const val SOURCE_TIMEOUT_MS = 15_000L
    }
}
