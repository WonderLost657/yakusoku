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

import eu.kanade.tachiyomi.data.ytie.YtiePreferences
import eu.kanade.tachiyomi.metadata.anilist.AnilistRecommendation
import eu.kanade.tachiyomi.ui.home.LocalAnimeRecommendationEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import tachiyomi.domain.entries.anime.interactor.GetLibraryAnime
import tachiyomi.domain.entries.manga.interactor.GetLibraryManga
import tachiyomi.domain.history.anime.interactor.GetAnimeHistory
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.util.Locale
import kotlin.math.roundToInt

data class RankedRecommendation(
    val item: AnilistRecommendation,
    val blendedScore: Double,
    val matchPercent: Int? = null,
)

/**
 * Pure, local-only ranker that blends AniList recommendation ratings with the user's
 * local YTIE genre affinities. Falls back cleanly to AniList rating order on cold start
 * or when YTIE is disabled.
 */
object MoreLikeThisRanker {

    const val DEFAULT_LIMIT = 12
    private const val RATING_WEIGHT = 0.65
    private const val AFFINITY_WEIGHT = 0.35

    fun rank(
        sourceMediaId: Int,
        type: String,
        candidates: List<AnilistRecommendation>,
        genreAffinities: Map<String, Double>,
        ytieEnabled: Boolean,
        limit: Int = DEFAULT_LIMIT,
    ): List<RankedRecommendation> {
        if (candidates.isEmpty() || limit <= 0) return emptyList()
        val isManga = type.equals("MANGA", ignoreCase = true)

        val deduped = LinkedHashMap<Int, AnilistRecommendation>()
        for (candidate in candidates) {
            if (candidate.isAdult) continue
            if (candidate.id == sourceMediaId) continue
            if (isManga && candidate.format.equals("NOVEL", ignoreCase = true)) continue
            val existing = deduped[candidate.id]
            if (existing == null || candidate.rating > existing.rating) {
                deduped[candidate.id] = candidate
            }
        }
        if (deduped.isEmpty()) return emptyList()

        val cleaned = deduped.values.toList()
        val positiveAffinities = if (ytieEnabled) {
            genreAffinities.entries
                .mapNotNull { (key, value) ->
                    val norm = key.trim().lowercase(Locale.ENGLISH)
                    if (norm.isNotEmpty() && value > 0.0 && value.isFinite()) norm to value else null
                }
                .groupBy({ it.first }, { it.second })
                .mapValues { (_, values) -> values.sum() }
        } else {
            emptyMap()
        }

        if (positiveAffinities.isEmpty()) {
            return cleaned
                .sortedWith(
                    compareByDescending<AnilistRecommendation> { it.rating }
                        .thenByDescending { it.averageScore ?: 0 },
                )
                .take(limit)
                .map { item ->
                    RankedRecommendation(
                        item = item,
                        blendedScore = item.rating.toDouble(),
                        matchPercent = null,
                    )
                }
        }

        val maxRating = cleaned.maxOf { it.rating.coerceAtLeast(0) }.toDouble()
        val maxAffinity = positiveAffinities.values.maxOrNull() ?: 1.0

        return cleaned.map { item ->
            val normRating = if (maxRating > 0.0) {
                item.rating.coerceAtLeast(0).toDouble() / maxRating
            } else {
                ((item.averageScore ?: 0).coerceIn(0, 100)) / 100.0
            }

            val genreMatches = item.genres
                .map { it.trim().lowercase(Locale.ENGLISH) }
                .distinct()
                .mapNotNull { positiveAffinities[it] }
            val rawAffinity = if (genreMatches.isNotEmpty()) genreMatches.average() else 0.0
            val normAffinity = (rawAffinity / maxAffinity).coerceIn(0.0, 1.0)

            val blended = RATING_WEIGHT * normRating + AFFINITY_WEIGHT * normAffinity
            val matchPercent = if (normAffinity > 0.0) {
                (blended * 100.0).roundToInt().coerceIn(1, 99)
            } else {
                null
            }
            RankedRecommendation(
                item = item,
                blendedScore = blended,
                matchPercent = matchPercent,
            )
        }
            .sortedWith(
                compareByDescending<RankedRecommendation> { it.blendedScore }
                    .thenByDescending { it.item.rating }
                    .thenByDescending { it.item.averageScore ?: 0 },
            )
            .take(limit)
    }

    /**
     * Reads local genre affinities across Anime & Manga libraries and watch history.
     * Returns empty map immediately if YTIE recording is disabled.
     */
    suspend fun loadLocalGenreAffinities(): Map<String, Double> = withContext(Dispatchers.Default) {
        val ytieEnabled = runCatching { Injekt.get<YtiePreferences>().enabled().get() }.getOrDefault(false)
        if (!ytieEnabled) return@withContext emptyMap()

        val weights = LinkedHashMap<String, Double>()
        runCatching {
            val libraryAnime = Injekt.get<GetLibraryAnime>().await().distinctBy { it.id }
            val history = Injekt.get<GetAnimeHistory>().subscribe("").first()
            val taste = LocalAnimeRecommendationEngine().buildTasteProfile(
                library = libraryAnime,
                history = history,
                localAnimeById = libraryAnime.associate { it.id to it.anime },
            )
            taste.positiveGenreWeights.forEach { (genre, weight) ->
                if (weight > 0.0) {
                    val key = genre.trim().lowercase(Locale.ENGLISH)
                    if (key.isNotEmpty()) weights[key] = (weights[key] ?: 0.0) + weight
                }
            }
        }
        runCatching {
            val libraryManga = Injekt.get<GetLibraryManga>().await().distinctBy { it.id }
            libraryManga.forEach { entry ->
                val boost = if (entry.readCount > 0L) 1.5 else 1.0
                entry.manga.genre.orEmpty().forEach { genre ->
                    val key = genre.trim().lowercase(Locale.ENGLISH)
                    if (key.isNotEmpty()) weights[key] = (weights[key] ?: 0.0) + boost
                }
            }
        }
        weights
    }
}
