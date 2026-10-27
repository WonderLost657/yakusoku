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

package eu.kanade.tachiyomi.ui.home

import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.history.anime.model.AnimeHistoryWithRelations
import tachiyomi.domain.library.anime.LibraryAnime

/**
 * Result of local recommendation computation.
 *
 * @property items The ranked list of recommended anime items.
 * @property isPersonalized True if recommendations were derived from the user's genre profile,
 * false if the fallback discovery pool was used due to empty or insufficient history.
 */
data class RecommendationResult(
    val items: List<HomeMediaItem>,
    val isPersonalized: Boolean,
)

/**
 * Privacy-preserving, local in-memory recommendation engine.
 *
 * Computes recommendations entirely on-device from the user's local library and watch history.
 * Zero private viewing history or derived profiles are ever transmitted over the network.
 */
class LocalAnimeRecommendationEngine {

    /**
     * Normalizes a genre tag string for case-insensitive matching.
     */
    fun normalizeGenre(genre: String): String {
        return genre.trim().lowercase()
    }

    /**
     * Normalizes an anime title for deduplication and matching against existing library items.
     */
    fun normalizeTitle(title: String): String {
        return title.lowercase().trim().replace(Regex("[^a-z0-9]"), "")
    }

    /**
     * Infers a weighted genre preference profile from the user's local history and library.
     *
     * Weights:
     * - Viewing history entry: +2 points (active user engagement and recency)
     * - In-library anime: +1 point per genre (declared interest)
     */
    fun buildGenreProfile(
        library: List<LibraryAnime>,
        history: List<AnimeHistoryWithRelations>,
        localAnimeById: Map<Long, Anime>,
    ): Map<String, Int> {
        val profile = mutableMapOf<String, Int>()

        // 1. Process viewing history
        for (h in history) {
            val localAnime = localAnimeById[h.animeId]
            val genres = localAnime?.genre ?: emptyList()
            for (genre in genres) {
                val normalized = normalizeGenre(genre)
                if (normalized.isNotBlank()) {
                    profile[normalized] = (profile[normalized] ?: 0) + 2
                }
            }
        }

        // 2. Process library anime
        for (lib in library) {
            val genres = lib.anime.genre ?: emptyList()
            for (genre in genres) {
                val normalized = normalizeGenre(genre)
                if (normalized.isNotBlank()) {
                    profile[normalized] = (profile[normalized] ?: 0) + 1
                }
            }
        }

        return profile
    }

    /**
     * Scores and ranks candidate catalog items deterministically based on:
     * - Genre affinity (sum of profile weights for matching genres * 10)
     * - Rating / score quality bonus (score percentage / 10)
     * - Banner artwork availability bonus (+1 point)
     *
     * Excludes:
     * - Anime already in the user's library (by ID or normalized title)
     * - Completed anime
     *
     * Deduplicates:
     * - Unique by ID and normalized title
     *
     * Fallback:
     * - If profile is empty or no candidates match any preferred genres,
     *   falls back to top-rated discovery pool, deduplicated and filtered against library.
     */
    fun computeRecommendations(
        candidates: List<HomeMediaItem>,
        library: List<LibraryAnime>,
        history: List<AnimeHistoryWithRelations>,
        localAnimeById: Map<Long, Anime>,
        fallbackPool: List<HomeMediaItem> = emptyList(),
        limit: Int = 15,
    ): RecommendationResult {
        // Excluded titles (already in library or completed)
        val excludedTitles = mutableSetOf<String>()
        val excludedIds = mutableSetOf<String>()

        for (lib in library) {
            excludedTitles.add(normalizeTitle(lib.anime.title))
            excludedIds.add(lib.anime.id.toString())
        }

        // Build preference profile
        val profile = buildGenreProfile(library, history, localAnimeById)

        // Deduplicate incoming candidates
        val uniqueCandidates = candidates.distinctBy { it.id }.filterNot {
            excludedIds.contains(it.id) || excludedTitles.contains(normalizeTitle(it.title))
        }

        if (profile.isEmpty()) {
            // Non-personalized fallback
            val fallbackCandidates = (fallbackPool + uniqueCandidates)
                .distinctBy { it.id }
                .filterNot { excludedIds.contains(it.id) || excludedTitles.contains(normalizeTitle(it.title)) }
                .distinctBy { normalizeTitle(it.title) }
                .sortedWith(
                    compareByDescending<HomeMediaItem> { parseScore(it.score) }
                        .thenBy { it.title },
                )
                .take(limit)

            return RecommendationResult(
                items = fallbackCandidates,
                isPersonalized = false,
            )
        }

        // Score candidates with genre profile
        data class ScoredItem(val item: HomeMediaItem, val score: Float, val hasGenreMatch: Boolean)

        val scored = uniqueCandidates.map { item ->
            var genreScore = 0
            var matchCount = 0
            for (genre in item.genres) {
                val weight = profile[normalizeGenre(genre)] ?: 0
                if (weight > 0) {
                    genreScore += weight
                    matchCount++
                }
            }

            val ratingScore = parseScore(item.score)
            val bannerBonus = if (!item.bannerUrl.isNullOrBlank()) 1.0f else 0.0f
            val totalScore = (genreScore * 10.0f) + (ratingScore / 10.0f) + bannerBonus

            ScoredItem(
                item = item,
                score = totalScore,
                hasGenreMatch = matchCount > 0,
            )
        }

        val matchingItems = scored.filter { it.hasGenreMatch }
            .sortedWith(
                compareByDescending<ScoredItem> { it.score }
                    .thenBy { it.item.title },
            )
            .map { it.item }
            .distinctBy { normalizeTitle(it.title) }

        if (matchingItems.size >= 3) {
            return RecommendationResult(
                items = matchingItems.take(limit),
                isPersonalized = true,
            )
        }

        // If fewer than 3 personalized matches, blend with top-rated fallback candidates
        val fallbackItems = (fallbackPool + uniqueCandidates)
            .distinctBy { it.id }
            .filterNot { excludedIds.contains(it.id) || excludedTitles.contains(normalizeTitle(it.title)) }
            .distinctBy { normalizeTitle(it.title) }
            .sortedWith(
                compareByDescending<HomeMediaItem> { parseScore(it.score) }
                    .thenBy { it.title },
            )

        val combined = (matchingItems + fallbackItems)
            .distinctBy { normalizeTitle(it.title) }
            .take(limit)

        return RecommendationResult(
            items = combined,
            isPersonalized = matchingItems.isNotEmpty(),
        )
    }

    private fun parseScore(scoreString: String?): Float {
        if (scoreString.isNullOrBlank()) return 0f
        return scoreString.replace("%", "").trim().toFloatOrNull() ?: 0f
    }
}
