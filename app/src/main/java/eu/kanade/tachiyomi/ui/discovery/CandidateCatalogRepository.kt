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

package eu.kanade.tachiyomi.ui.discovery

import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.metadata.anilist.AnilistMedia
import eu.kanade.tachiyomi.metadata.anilist.AnilistMetadataService
import eu.kanade.tachiyomi.ui.home.HomeMediaItem
import eu.kanade.tachiyomi.ui.search.AnimeSearchFilters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.source.anime.service.AnimeSourceManager
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.util.concurrent.ConcurrentHashMap

/**
 * Repository responsible for acquiring, deduplicating, caching, and serving
 * anime candidates for discovery and on-device recommendations.
 *
 * Expands Yakusoku's candidate catalog far beyond the 45-60 Home feed items
 * while keeping scoring strictly local and memory-efficient.
 */
class CandidateCatalogRepository(
    private val anilistMetadataService: AnilistMetadataService = Injekt.get(),
    private val sourceManager: AnimeSourceManager = Injekt.get(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {

    // Thread-safe candidate catalog indexed by AniList or provider entry identity
    private val candidatesPool = ConcurrentHashMap<String, HomeMediaItem>()

    // Memory cache for exploration results with TTL (15 minutes)
    private val queryCache = ConcurrentHashMap<String, CachedQueryResult>()

    companion object {
        private const val CACHE_TTL_MS = 15 * 60 * 1000L // 15 minutes
        val SHARED_INSTANCE: CandidateCatalogRepository by lazy {
            runCatching {
                CandidateCatalogRepository(
                    anilistMetadataService = Injekt.get(),
                    sourceManager = Injekt.get(),
                )
            }.getOrElse { CandidateCatalogRepository() }
        }

        fun normalizeIdentity(title: String): String {
            return title.lowercase().trim().replace(Regex("[^a-z0-9]"), "")
        }

        private fun extractScoreFromDescription(description: String?): String? {
            if (description == null) return null
            val match = Regex("""[★☆]+\s*([0-9.]+)""").find(description)
            return match?.groupValues?.get(1)
        }

        private fun extractYearFromDescription(description: String?): String? {
            if (description == null) return null
            val match = Regex("""\*\*Season:\*\*\s*([A-Za-z0-9\s]+)""").find(description)
            return match?.groupValues?.get(1)?.trim()
        }

        private fun extractTypeFromDescription(description: String?): String? {
            if (description == null) return null
            val match = Regex("""\*\*Type:\*\*\s*([A-Za-z0-9]+)""").find(description)
            return match?.groupValues?.get(1)?.trim()
        }
    }

    private data class CachedQueryResult(
        val items: List<HomeMediaItem>,
        val timestamp: Long,
        val hasNextPage: Boolean,
    )

    /**
     * Adds candidate items to the catalog pool, safely deduplicating by canonical identity.
     */
    fun addCandidates(items: List<HomeMediaItem>) {
        if (items.isEmpty()) return
        items.forEach { item ->
            val key = item.anilistId?.let { "anilist:$it" } ?: "entry:${item.id.trim()}"
            candidatesPool.compute(key) { _, existing ->
                if (existing == null) {
                    item
                } else {
                    // Merge richest metadata fields
                    existing.copy(
                        bannerUrl = existing.bannerUrl ?: item.bannerUrl,
                        description =
                        if (!existing.description.isNullOrBlank()) existing.description else item.description,
                        score = existing.score ?: item.score,
                        format = if (existing.format != null &&
                            existing.format != "Anime"
                        ) {
                            existing.format
                        } else {
                            item.format
                        },
                        year = existing.year ?: item.year,
                        genres = (existing.genres + item.genres).distinct(),
                        studio = existing.studio ?: item.studio,
                        anilistId = existing.anilistId ?: item.anilistId,
                        seriesGroup = item.seriesGroup ?: existing.seriesGroup,
                        alternateTitles = (existing.alternateTitles + item.alternateTitles).distinct(),
                    )
                }
            }
        }
    }

    /**
     * Returns all currently known catalog candidates in memory.
     */
    fun getCandidates(): List<HomeMediaItem> {
        return candidatesPool.values.toList()
    }

    /**
     * Returns total candidate count in the catalog pool.
     */
    fun getCandidatesCount(): Int = candidatesPool.size

    /**
     * Clears all in-memory candidate pools and query caches.
     */
    fun clear() {
        candidatesPool.clear()
        queryCache.clear()
    }

    /**
     * Fetches paginated anime candidates for a specific genre from AniList or AnimeKai.
     */
    suspend fun fetchGenreCandidates(
        genre: String,
        page: Int = 1,
        perPage: Int = 20,
    ): List<HomeMediaItem> = withContext(ioDispatcher) {
        val cacheKey = "genre:${genre.trim().lowercase()}:$page:$perPage"
        val cached = queryCache[cacheKey]
        val now = System.currentTimeMillis()
        if (cached != null && (now - cached.timestamp) < CACHE_TTL_MS) {
            return@withContext cached.items
        }

        try {
            // Try AniList explore query first
            val anilistResult = runCatching {
                anilistMetadataService.getExploreAnime(
                    sort = listOf("POPULARITY_DESC", "SCORE_DESC"),
                    genre = genre,
                    page = page,
                    perPage = perPage,
                )
            }
            val anilistMedia = anilistResult.getOrNull()

            val results = if (!anilistMedia.isNullOrEmpty()) {
                anilistMedia.map { it.toCandidateHomeMediaItem() }
            } else {
                val onlineItems = fetchOnlineSourceGenre(genre, page)
                if (onlineItems.isEmpty() && anilistResult.isFailure) {
                    throw anilistResult.exceptionOrNull() ?: Exception("Failed to fetch $genre anime")
                }
                onlineItems
            }

            if (results.isNotEmpty()) {
                addCandidates(results)
                queryCache[cacheKey] = CachedQueryResult(results, now, results.size >= perPage)
            }
            results
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            logcat(LogPriority.WARN, e) { "Failed to fetch genre candidates for $genre" }
            val inMemory = candidatesPool.values.filter { candidate ->
                candidate.genres.any { it.equals(genre, ignoreCase = true) }
            }
            if (inMemory.isNotEmpty()) {
                inMemory
            } else {
                throw e
            }
        }
    }

    /**
     * Fetches seasonal anime candidates (e.g. Airing, Upcoming, or specific Season & Year).
     */
    suspend fun fetchSeasonalCandidates(
        season: String? = null,
        year: Int? = null,
        page: Int = 1,
        perPage: Int = 20,
    ): List<HomeMediaItem> = withContext(ioDispatcher) {
        val cacheKey = "seasonal:${season.orEmpty().uppercase()}:${year ?: 0}:$page:$perPage"
        val cached = queryCache[cacheKey]
        val now = System.currentTimeMillis()
        if (cached != null && (now - cached.timestamp) < CACHE_TTL_MS) {
            return@withContext cached.items
        }

        try {
            val anilistMedia = runCatching {
                anilistMetadataService.getExploreAnime(
                    sort = listOf("POPULARITY_DESC"),
                    season = season,
                    seasonYear = year,
                    page = page,
                    perPage = perPage,
                )
            }.getOrNull()

            val results = if (!anilistMedia.isNullOrEmpty()) {
                anilistMedia.map { it.toCandidateHomeMediaItem() }
            } else {
                emptyList()
            }

            if (results.isNotEmpty()) {
                addCandidates(results)
                queryCache[cacheKey] = CachedQueryResult(results, now, results.size >= perPage)
            }
            results
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            logcat(LogPriority.WARN, e) { "Failed to fetch seasonal candidates" }
            emptyList()
        }
    }

    /**
     * Fetches curated collections (e.g. Trending Now, Popular All-Time, Top Rated).
     */
    suspend fun fetchCuratedCollection(
        sortType: String,
        page: Int = 1,
        perPage: Int = 20,
    ): List<HomeMediaItem> = withContext(ioDispatcher) {
        val sortList = when (sortType.uppercase()) {
            "TRENDING" -> listOf("TRENDING_DESC")
            "SCORE", "TOP_RATED" -> listOf("SCORE_DESC")
            else -> listOf("POPULARITY_DESC")
        }
        val cacheKey = "curated:${sortList.first()}:$page:$perPage"
        val cached = queryCache[cacheKey]
        val now = System.currentTimeMillis()
        if (cached != null && (now - cached.timestamp) < CACHE_TTL_MS) {
            return@withContext cached.items
        }

        try {
            val anilistMedia = runCatching {
                anilistMetadataService.getExploreAnime(
                    sort = sortList,
                    page = page,
                    perPage = perPage,
                )
            }.getOrNull() ?: anilistMetadataService.getCuratedAnime(
                sort = sortList,
                page = page,
                perPage = perPage,
            )

            val results = anilistMedia.map { it.toCandidateHomeMediaItem() }
            if (results.isNotEmpty()) {
                addCandidates(results)
                queryCache[cacheKey] = CachedQueryResult(results, now, results.size >= perPage)
            }
            results
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            logcat(LogPriority.WARN, e) { "Failed to fetch curated collection for $sortType" }
            emptyList()
        }
    }

    /**
     * Filters in-memory catalog candidates matching verified animation studio metadata.
     */
    fun getStudioCandidates(studio: String): List<HomeMediaItem> {
        val cleanStudio = studio.trim().lowercase()
        return candidatesPool.values.filter { candidate ->
            val s = candidate.studio?.lowercase()
            s != null && s.contains(cleanStudio)
        }
    }

    private suspend fun fetchOnlineSourceGenre(genreName: String, page: Int): List<HomeMediaItem> {
        val onlineSource = sourceManager.getOnlineSources().firstOrNull() ?: return emptyList()
        val filterList = AnimeFilterList(
            AnimeSearchFilters.GenreFilter().apply {
                state.find { it.name.equals(genreName, ignoreCase = true) }?.state = true
            },
        )
        val pageResult = runCatching {
            onlineSource.getSearchAnime(page, "", filterList)
        }.getOrNull() ?: return emptyList()

        return pageResult.animes.map { it.toCandidateHomeMediaItem() }
    }

    private fun AnilistMedia.toCandidateHomeMediaItem(): HomeMediaItem {
        val scoreText = averageScore?.let { "$it%" }
        val yearText = seasonYear?.toString()
        val statusText = when (status) {
            SAnime.COMPLETED -> "Completed"
            SAnime.ONGOING -> "Ongoing"
            SAnime.UPCOMING -> "Upcoming"
            else -> null
        }

        return HomeMediaItem(
            id = id.toString(),
            title = preferredTitle,
            coverUrl = coverImageUrl,
            bannerUrl = bannerImageUrl,
            description = description,
            score = scoreText,
            format = format,
            year = yearText,
            status = statusText,
            genres = genres,
            alternateTitles = allTitles(),
            anilistId = id,
        )
    }

    private fun SAnime.toCandidateHomeMediaItem(): HomeMediaItem {
        val statusText = when (status) {
            SAnime.COMPLETED -> "Completed"
            SAnime.ONGOING -> "Ongoing"
            else -> null
        }
        return HomeMediaItem(
            id = "source_${url.trim()}",
            title = title,
            coverUrl = thumbnail_url,
            bannerUrl = null,
            description = description,
            score = extractScoreFromDescription(description),
            format = extractTypeFromDescription(description) ?: "Anime",
            year = extractYearFromDescription(description),
            status = statusText,
            genres = genre?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty(),
            studio = author?.takeIf { it.isNotBlank() },
        )
    }
}
