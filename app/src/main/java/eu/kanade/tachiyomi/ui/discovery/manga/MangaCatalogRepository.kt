package eu.kanade.tachiyomi.ui.discovery.manga

import eu.kanade.tachiyomi.metadata.anilist.AnilistMedia
import eu.kanade.tachiyomi.metadata.anilist.AnilistMetadataService
import eu.kanade.tachiyomi.metadata.anilist.AnilistRateLimitException
import eu.kanade.tachiyomi.metadata.anilist.MangaRegionalClassification
import eu.kanade.tachiyomi.metadata.anilist.isComicWork
import eu.kanade.tachiyomi.metadata.anilist.regionalClassification
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.ui.home.HomeMediaItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import tachiyomi.domain.tasterank.service.ReadingCatalogCandidate
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

data class MangaExploreFeed(
    val trending: List<AnilistMedia> = emptyList(),
    val popular: List<AnilistMedia> = emptyList(),
    val topRated: List<AnilistMedia> = emptyList(),
    val publishing: List<AnilistMedia> = emptyList(),
    val upcoming: List<AnilistMedia> = emptyList(),
    val fromCache: Boolean = false,
    val isOfflineFallback: Boolean = false,
) {
    val allDistinct: List<AnilistMedia>
        get() = (trending + popular + topRated + publishing + upcoming).distinctBy { it.id }

    val featured: AnilistMedia?
        get() = trending.firstOrNull { !it.bannerImageUrl.isNullOrBlank() }
            ?: trending.firstOrNull()
            ?: popular.firstOrNull()
}

/**
 * Shared AniList-backed manga discovery repository.
 * Reuses the single [AnilistMetadataService], deduplicates concurrent calls,
 * bounds cache size with TTL, and supports offline stale-cache fallback.
 */
class MangaCatalogRepository(
    private val anilistMetadataService: AnilistMetadataService = Injekt.get(),
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) {
    private val permits = Semaphore(2)

    @Volatile private var retryAt = 0L

    private suspend fun <T> request(block: suspend () -> T): T = permits.withPermit {
        val remaining = retryAt - clockMs()
        if (remaining > 0) throw AnilistRateLimitException(remaining / 1000 + 1)
        try {
            withTimeoutOrNull(20_000) { Result.success(block()) }?.getOrThrow()
                ?: throw java.io.IOException("AniList unavailable")
        } catch (error: AnilistRateLimitException) {
            retryAt = clockMs() + (error.retryAfterSeconds ?: 60).coerceAtLeast(1) * 1000
            throw error
        }
    }

    private suspend fun <T> awaitShared(pending: CompletableDeferred<T>, retry: suspend () -> T): T =
        try {
            pending.await()
        } catch (cancelled: CancellationException) {
            currentCoroutineContext().ensureActive()
            retry()
        }

    private val cacheMutex = Mutex()
    private val feedCache = LinkedHashMap<String, CachedFeed>(16, 0.75f, true)
    private val pageCache = LinkedHashMap<String, CachedPage>(48, 0.75f, true)
    private val inFlightFeeds = mutableMapOf<String, CompletableDeferred<MangaExploreFeed>>()
    private val inFlightPages = mutableMapOf<String, CompletableDeferred<List<AnilistMedia>>>()

    private val _candidatePool = MutableStateFlow<List<AnilistMedia>>(emptyList())
    val candidatePool: StateFlow<List<AnilistMedia>> = _candidatePool.asStateFlow()

    suspend fun getExploreFeed(
        region: MangaRegionFilter = MangaRegionFilter.ALL,
        genre: String? = null,
        forceRefresh: Boolean = false,
    ): MangaExploreFeed {
        val normGenre = genre?.trim()?.takeIf { it.isNotEmpty() }
        val key = "feed:${region.name}:${normGenre.orEmpty()}"
        val now = clockMs()

        val stale = cacheMutex.withLock {
            val hit = feedCache[key]
            if (!forceRefresh && hit != null && now - hit.fetchedAtMs < CACHE_TTL_MS) {
                return hit.feed.copy(fromCache = true, isOfflineFallback = false)
            }
            val pending = inFlightFeeds[key]
            if (pending != null) {
                return@withLock PendingOrStale.Pending(pending)
            }
            val created = CompletableDeferred<MangaExploreFeed>()
            inFlightFeeds[key] = created
            PendingOrStale.Fetch(hit?.feed, created)
        }

        if (stale is PendingOrStale.Pending) {
            return awaitShared(stale.deferred) { getExploreFeed(region, genre, forceRefresh) }
        }
        val fetch = stale as PendingOrStale.Fetch

        return try {
            val fresh = coroutineScope {
                val country = region.countryCode
                val trendingDeferred = async {
                    safeFetchPage(
                        listOf("TRENDING_DESC", "POPULARITY_DESC"),
                        normGenre,
                        null,
                        country,
                        1,
                        SECTION_PER_PAGE,
                    )
                }
                val popularDeferred = async {
                    safeFetchPage(listOf("POPULARITY_DESC"), normGenre, null, country, 1, SECTION_PER_PAGE)
                }
                val topRatedDeferred = async {
                    safeFetchPage(
                        listOf("SCORE_DESC", "POPULARITY_DESC"),
                        normGenre,
                        null,
                        country,
                        1,
                        SECTION_PER_PAGE,
                    )
                }
                val publishingDeferred = async {
                    safeFetchPage(
                        listOf("TRENDING_DESC", "POPULARITY_DESC"),
                        normGenre,
                        "RELEASING",
                        country,
                        1,
                        SECTION_PER_PAGE,
                    )
                }
                val upcomingDeferred = async {
                    safeFetchPage(
                        listOf("POPULARITY_DESC"),
                        normGenre,
                        "NOT_YET_RELEASED",
                        country,
                        1,
                        SECTION_PER_PAGE,
                    )
                }
                val feed = MangaExploreFeed(
                    trending = filterComicRegion(trendingDeferred.await(), region),
                    popular = filterComicRegion(popularDeferred.await(), region),
                    topRated = filterComicRegion(topRatedDeferred.await(), region),
                    publishing = filterComicRegion(publishingDeferred.await(), region),
                    upcoming = filterComicRegion(upcomingDeferred.await(), region),
                    fromCache = false,
                    isOfflineFallback = false,
                )
                if (feed.allDistinct.isEmpty() && fetch.stale != null) {
                    throw IllegalStateException("Empty AniList manga feed; using offline fallback")
                }
                feed
            }

            cacheMutex.withLock {
                feedCache[key] = CachedFeed(fresh, clockMs())
                trimCache(feedCache, MAX_FEED_CACHE)
                inFlightFeeds.remove(key)
            }
            addToPool(fresh.allDistinct)
            fetch.deferred.complete(fresh)
            fresh
        } catch (t: Throwable) {
            withContext(NonCancellable) { cacheMutex.withLock { inFlightFeeds.remove(key) } }
            val fallback = fetch.stale
            if (fallback != null && t is Exception && t !is CancellationException) {
                val offline = fallback.copy(fromCache = true, isOfflineFallback = true)
                fetch.deferred.complete(offline)
                return offline
            }
            fetch.deferred.completeExceptionally(t)
            throw t
        }
    }

    suspend fun getSectionPage(
        category: MangaExploreCategory,
        region: MangaRegionFilter = MangaRegionFilter.ALL,
        genre: String? = null,
        page: Int = 1,
        perPage: Int = GRID_PER_PAGE,
        forceRefresh: Boolean = false,
    ): List<AnilistMedia> {
        val sort = category.apiSort
        val status = category.apiStatus
        val normGenre = genre?.trim()?.takeIf { it.isNotEmpty() }
        val key = "sec:${category.name}:${region.name}:${normGenre.orEmpty()}:$page:$perPage"
        return fetchDedupedPage(key, forceRefresh) {
            val raw = anilistMetadataService.getExploreManga(
                sort = sort,
                genre = normGenre,
                status = status,
                countryOfOrigin = region.countryCode,
                includeNovels = false,
                includeAdult = false,
                page = page,
                perPage = perPage,
            )
            filterComicRegion(raw, region)
        }
    }

    suspend fun browseCatalogue(
        region: MangaRegionFilter = MangaRegionFilter.ALL,
        genre: String? = null,
        status: String? = null,
        sort: List<String> = listOf("TRENDING_DESC", "POPULARITY_DESC"),
        page: Int = 1,
        perPage: Int = GRID_PER_PAGE,
    ): List<AnilistMedia> {
        val normGenre = genre?.trim()?.takeIf { it.isNotEmpty() }
        val normStatus = status?.trim()?.uppercase()?.takeIf { it.isNotEmpty() }
        val key = "browse:${sort.joinToString(
            ",",
        )}:${region.name}:${normGenre.orEmpty()}:${normStatus.orEmpty()}:$page:$perPage"
        return fetchDedupedPage(key, forceRefresh = false) {
            val raw = anilistMetadataService.getExploreManga(
                sort = sort,
                genre = normGenre,
                status = normStatus,
                countryOfOrigin = region.countryCode,
                includeNovels = false,
                includeAdult = false,
                page = page,
                perPage = perPage,
            )
            filterComicRegion(raw, region)
        }
    }

    suspend fun searchCatalogue(
        query: String,
        region: MangaRegionFilter = MangaRegionFilter.ALL,
        genre: String? = null,
        status: String? = null,
        page: Int = 1,
        perPage: Int = GRID_PER_PAGE,
        sort: List<String> = listOf("SEARCH_MATCH"),
    ): List<AnilistMedia> {
        val clean = query.trim()
        if (clean.isEmpty()) return emptyList()
        val normGenre = genre?.trim()?.takeIf { it.isNotEmpty() }
        val normQuery = clean.lowercase()
        val key = "search:$sort:$normQuery:${region.name}:${normGenre.orEmpty()}:${status.orEmpty()}:$page:$perPage"
        return fetchDedupedPage(key, forceRefresh = false) {
            val raw = anilistMetadataService.searchManga(
                query = clean,
                sort = sort,
                genre = normGenre,
                status = status,
                countryOfOrigin = region.countryCode,
                includeNovels = false,
                includeAdult = false,
                page = page,
                perPage = perPage,
            )
            filterComicRegion(raw, region)
        }
    }

    suspend fun getDetails(anilistId: Int): AnilistMedia? {
        val details = request { anilistMetadataService.getMangaById(anilistId, includeAdult = false) }?.takeIf {
            it.isComicWork() &&
                !it.isAdult
        }
        if (details != null) {
            addToPool(listOf(details))
        }
        return details
    }

    private suspend fun safeFetchPage(
        sort: List<String>,
        genre: String?,
        status: String?,
        country: String?,
        page: Int,
        perPage: Int,
    ): List<AnilistMedia> {
        return request {
            anilistMetadataService.getExploreManga(
                sort = sort,
                genre = genre,
                status = status,
                countryOfOrigin = country,
                includeNovels = false,
                includeAdult = false,
                page = page,
                perPage = perPage,
            )
        }
    }

    private suspend fun fetchDedupedPage(
        key: String,
        forceRefresh: Boolean,
        fetcher: suspend () -> List<AnilistMedia>,
    ): List<AnilistMedia> {
        val now = clockMs()
        val action = cacheMutex.withLock {
            val cached = pageCache[key]
            if (!forceRefresh && cached != null && now - cached.fetchedAtMs < CACHE_TTL_MS) {
                return cached.items
            }
            val existing = inFlightPages[key]
            if (existing != null) {
                return@withLock PageAction.Wait(existing)
            }
            val created = CompletableDeferred<List<AnilistMedia>>()
            inFlightPages[key] = created
            PageAction.Fetch(cached?.items, created)
        }
        if (action is PageAction.Wait) {
            return awaitShared(action.deferred) { fetchDedupedPage(key, forceRefresh, fetcher) }
        }
        val fetch = action as PageAction.Fetch
        return try {
            val result = request { fetcher() }
            cacheMutex.withLock {
                pageCache[key] = CachedPage(result, clockMs())
                trimCache(pageCache, MAX_PAGE_CACHE)
                inFlightPages.remove(key)
            }
            addToPool(result)
            fetch.deferred.complete(result)
            result
        } catch (t: Throwable) {
            withContext(NonCancellable) { cacheMutex.withLock { inFlightPages.remove(key) } }
            val fallback = fetch.stale
            if (fallback != null && t is Exception && t !is CancellationException) {
                fetch.deferred.complete(fallback)
                return fallback
            }
            fetch.deferred.completeExceptionally(t)
            throw t
        }
    }

    private fun filterComicRegion(items: List<AnilistMedia>, region: MangaRegionFilter): List<AnilistMedia> {
        return items.filter { media ->
            !media.isAdult &&
                media.isComicWork() &&
                when (region) {
                    MangaRegionFilter.ALL -> true
                    MangaRegionFilter.MANGA -> media.regionalClassification() == MangaRegionalClassification.MANGA
                    MangaRegionFilter.MANHWA -> media.regionalClassification() == MangaRegionalClassification.MANHWA
                    MangaRegionFilter.MANHUA -> media.regionalClassification() == MangaRegionalClassification.MANHUA
                }
        }
    }

    private fun addToPool(items: List<AnilistMedia>) {
        if (items.isEmpty()) return
        _candidatePool.update { current ->
            val merged = LinkedHashMap<Int, AnilistMedia>(current.size + items.size)
            current.forEach { merged[it.id] = it }
            items.forEach { if (!it.isAdult && it.isComicWork()) merged[it.id] = it }
            merged.values.toList().takeLast(MAX_POOL_SIZE)
        }
    }

    private fun <V> trimCache(map: LinkedHashMap<String, V>, maxEntries: Int) {
        while (map.size > maxEntries) {
            val oldest = map.entries.firstOrNull()?.key ?: break
            map.remove(oldest)
        }
    }

    private data class CachedFeed(val feed: MangaExploreFeed, val fetchedAtMs: Long)
    private data class CachedPage(val items: List<AnilistMedia>, val fetchedAtMs: Long)

    private sealed interface PendingOrStale {
        data class Pending(val deferred: CompletableDeferred<MangaExploreFeed>) : PendingOrStale
        data class Fetch(
            val stale: MangaExploreFeed?,
            val deferred: CompletableDeferred<MangaExploreFeed>,
        ) : PendingOrStale
    }

    private sealed interface PageAction {
        data class Wait(val deferred: CompletableDeferred<List<AnilistMedia>>) : PageAction
        data class Fetch(
            val stale: List<AnilistMedia>?,
            val deferred: CompletableDeferred<List<AnilistMedia>>,
        ) : PageAction
    }

    companion object {
        const val CACHE_TTL_MS = 15 * 60 * 1000L
        private const val SECTION_PER_PAGE = 15
        const val GRID_PER_PAGE = 20
        private const val MAX_FEED_CACHE = 16
        private const val MAX_PAGE_CACHE = 48
        private const val MAX_POOL_SIZE = 240

        val SHARED_INSTANCE: MangaCatalogRepository by lazy {
            MangaCatalogRepository()
        }
    }
}

fun AnilistMedia.toMangaHomeItem(explanation: String? = null): HomeMediaItem {
    val regionLabel = when (regionalClassification()) {
        MangaRegionalClassification.MANGA -> "Manga"
        MangaRegionalClassification.MANHWA -> "Manhwa"
        MangaRegionalClassification.MANHUA -> "Manhua"
        MangaRegionalClassification.UNCLASSIFIED ->
            format
                ?.takeIf { it.isNotBlank() && !it.equals("NOVEL", ignoreCase = true) }
                ?.replace('_', ' ')
                ?.lowercase()
                ?.replaceFirstChar(Char::uppercase)
    }
    val statusText = when (status) {
        SManga.ONGOING -> "Publishing"
        SManga.COMPLETED -> "Completed"
        SManga.CANCELLED -> "Cancelled"
        SManga.ON_HIATUS -> "Hiatus"
        eu.kanade.tachiyomi.animesource.model.SAnime.UPCOMING -> "Upcoming"
        else -> null
    }
    val subtitlePieces = buildList {
        regionLabel?.let(::add)
        chapters?.takeIf { it > 0 }?.let { add("$it ch") }
        volumes?.takeIf { it > 0 }?.let { add("$it vol") }
        statusText?.let(::add)
    }
    val resolvedFormat = subtitlePieces.takeIf { it.isNotEmpty() }?.joinToString(" · ") ?: regionLabel
    return HomeMediaItem(
        id = "anilist_manga_$id",
        title = preferredTitle,
        coverUrl = coverImageUrl,
        bannerUrl = bannerImageUrl,
        description = description,
        score = averageScore?.let { "$it%" },
        format = resolvedFormat,
        year = (seasonYear ?: startDate?.year)?.toString(),
        status = statusText,
        genres = genres,
        explanation = explanation,
        alternateTitles = allTitles(),
        anilistId = id,
        studio = staff.firstOrNull()?.name,
        sourceId = null, // Metadata-only until a reading source is resolved on Details
    )
}

fun AnilistMedia.toReadingCatalogCandidate(
    isInLibrary: Boolean = false,
    isDismissed: Boolean = false,
): ReadingCatalogCandidate {
    val regionalFormat = when (regionalClassification()) {
        MangaRegionalClassification.MANGA -> "Manga"
        MangaRegionalClassification.MANHWA -> "Manhwa"
        MangaRegionalClassification.MANHUA -> "Manhua"
        MangaRegionalClassification.UNCLASSIFIED -> format
    }
    return ReadingCatalogCandidate(
        candidateId = "anilist_manga_$id",
        anilistId = id,
        title = preferredTitle,
        genres = genres,
        tags = tags.filter { !it.isMediaSpoiler && !it.isGeneralSpoiler && !it.isAdult }.map { it.name },
        format = regionalFormat,
        year = seasonYear ?: startDate?.year,
        isPublishing = status == SManga.ONGOING,
        isAdult = isAdult,
        synopsis = description,
        averageScore = averageScore,
        creators = staff.map { it.name },
        isInLibrary = isInLibrary,
        isDismissed = isDismissed,
    )
}
