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

import eu.kanade.domain.feedback.FeedbackRecord
import eu.kanade.domain.feedback.FeedbackTarget
import eu.kanade.domain.feedback.Reaction
import eu.kanade.domain.feedback.TasteSnapshot
import eu.kanade.domain.feedback.tasteWeights
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.data.ytie.tracker.TrackerTasteEntry
import eu.kanade.tachiyomi.data.ytie.tracker.TrackerTasteMapper
import eu.kanade.tachiyomi.data.ytie.tracker.TrackerTasteStatus
import eu.kanade.tachiyomi.ui.search.AnimeSeriesGrouper
import eu.kanade.tachiyomi.ui.stats.EraBucket
import eu.kanade.tachiyomi.ui.stats.WrappedInput
import eu.kanade.tachiyomi.ui.stats.YakusokuWrappedCalculator
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.anime.model.getAnilistId
import tachiyomi.domain.history.anime.model.AnimeHistoryWithRelations
import tachiyomi.domain.library.anime.LibraryAnime
import kotlin.math.min

/**
 * Result of local recommendation computation.
 *
 * @property items The ranked list of recommended anime items.
 * @property isPersonalized True if recommendations were derived from the user's taste profile,
 * false if the fallback discovery pool was used due to empty or insufficient history.
 * @property explanations Map of candidate ID to human-readable recommendation explanation.
 */
data class RecommendationResult(
    val items: List<HomeMediaItem>,
    val isPersonalized: Boolean,
    val explanations: Map<String, String> = emptyMap(),
)

/**
 * Encapsulates the user's local taste profile derived from positive and negative engagement signals.
 */
data class UserTasteProfile(
    val explicitFeatures: Map<String, Map<String, Double>> = emptyMap(),
    val dislikedKeys: Set<String> = emptySet(),
    val positiveGenreWeights: Map<String, Double> = emptyMap(),
    val negativeGenreWeights: Map<String, Double> = emptyMap(),
    val preferredFormats: Map<String, Double> = emptyMap(),
    val eraAffinities: Map<EraBucket, Double> = emptyMap(),
    val dominantEra: EraBucket? = null,
    val completedTitles: Set<String> = emptySet(),
    val completedAnimeIds: Set<Long> = emptySet(),
    val libraryTitles: Set<String> = emptySet(),
    val libraryAnimeIds: Set<Long> = emptySet(),
    val completedGenres: Set<String> = emptySet(),
    val favoritedGenres: Set<String> = emptySet(),
    val rewatchedGenres: Set<String> = emptySet(),
    val dismissedIds: Set<String> = emptySet(),
    val negativeAnimeIds: Set<Long> = emptySet(),
    val excludedAnilistIds: Set<Long> = emptySet(),
    val excludedMalIds: Set<Long> = emptySet(),
    val totalPositiveEngagement: Double = 0.0,
) {
    val isEmpty: Boolean
        get() = explicitFeatures.isEmpty() &&
            positiveGenreWeights.isEmpty() &&
            negativeGenreWeights.isEmpty() &&
            totalPositiveEngagement <= 0.0
}

/**
 * Scoring breakdown for a candidate anime against a user taste profile.
 */
data class CandidateScore(
    val item: HomeMediaItem,
    val tasteSimilarity: Double,
    val genreThemeMatch: Double,
    val behaviorAffinity: Double,
    val freshness: Double,
    val discovery: Double,
    val totalScore: Double,
    val explanation: String,
)

/**
 * Privacy-preserving, on-device local recommendation engine for Yakusoku.
 *
 * Architectural stages:
 * 1. Candidate collection and deduplication.
 * 2. User taste-profile construction from positive and negative engagement signals.
 * 3. Candidate feature extraction and weighted scoring:
 *    score(a, u) = 0.40 * tasteSimilarity + 0.25 * genreThemeMatch + 0.15 * behaviorAffinity + 0.10 * freshness + 0.10 * discovery
 * 4. Eligibility filtering (excluding dismissed, negative, and completed entries).
 * 5. Deterministic tie-breaking and franchise diversity selection.
 * 6. Evidence-based recommendation explanations.
 */
class LocalAnimeRecommendationEngine {

    companion object {
        const val WEIGHT_TASTE_SIMILARITY = 0.40
        const val WEIGHT_GENRE_THEME = 0.25
        const val WEIGHT_BEHAVIOR_AFFINITY = 0.15
        const val WEIGHT_FRESHNESS = 0.10
        const val WEIGHT_DISCOVERY = 0.10

        // Bounding limits to prevent a single long-running franchise from dominating the taste profile
        const val MAX_ANIME_GENRE_CONTRIBUTION = 5.0
        const val MAX_FRANCHISE_GENRE_CONTRIBUTION = 10.0
        const val MAX_ERA_BOOST = 0.06

        // Reference current year for freshness calculations
        const val REFERENCE_YEAR = 2026

        private val nonTitleCharacter = Regex("[^a-z0-9]")
        private val movieSuffix = Regex("""(?i)\s+(the\s+)?(movie|film|ova|special).*""")
        private val seasonSuffix = Regex("""(?i)\s+(season|part|cour|act)\s+\d+.*""")
        private val romanSuffix = Regex("""(?i)\s+(ii|iii|iv|v|vi|vii|viii|ix|x)$""")
        private val ordinalSuffix = Regex("""(?i)\s+\d+(st|nd|rd|th)\s+season.*""")
        private val trailingDigits = Regex("""\d+$""")
        private val scoreNumber = Regex("""\d+(\.\d+)?""")
        private val releaseYear = Regex("""\b(19\d{2}|20\d{2})\b""")
    }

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
        return title.lowercase().trim().replace(nonTitleCharacter, "")
    }

    /**
     * Extracts the root franchise identifier for diversity grouping.
     * E.g. "Naruto: Shippuden" -> "naruto", "Attack on Titan Season 3" -> "attack on titan", "Naruto the Movie" -> "naruto".
     */
    fun extractFranchiseRoot(title: String): String {
        val lower = title.lowercase().trim()
        val withoutSubtitles = lower.split(":", " - ", " – ").first().trim()
        val withoutMovieOrSeason = withoutSubtitles
            .replace(movieSuffix, "")
            .replace(seasonSuffix, "")
            .replace(romanSuffix, "")
            .replace(ordinalSuffix, "")
            .trim()

        val normalized = normalizeTitle(withoutMovieOrSeason)
        return if (normalized.isNotBlank()) normalized else normalizeTitle(title)
    }

    /**
     * Checks if a candidate anime item matches any stored dismissal tokens (ID variations, local IDs, or normalized title tokens).
     */
    fun isItemDismissed(item: HomeMediaItem, dismissedTokens: Set<String>): Boolean {
        if (dismissedTokens.isEmpty()) return false
        val trimmedId = item.id.trim()
        if (dismissedTokens.contains(trimmedId)) return true

        val raw = trimmedId.removePrefix("anidb_").trim().trimStart('/')
        if (raw.isNotEmpty()) {
            if (dismissedTokens.contains(raw)) return true
            if (dismissedTokens.contains("anidb_$raw")) return true
        }
        val num = trailingDigits.find(raw)?.value
        if (num != null) {
            if (dismissedTokens.contains(num)) return true
            if (dismissedTokens.contains("anidb_$num")) return true
        }

        val localId = item.localAnimeId
        if (localId != null) {
            val localStr = localId.toString()
            if (dismissedTokens.contains(localStr) || dismissedTokens.contains("anidb_$localStr")) {
                return true
            }
        }

        val normTitle = normalizeTitle(item.title)
        if (normTitle.isNotEmpty() && dismissedTokens.contains("title:$normTitle")) {
            return true
        }

        return false
    }

    /**
     * Parses numeric scores from diverse string representations ("85%", "8.5", "★4.2").
     * Normalized to range [0.0, 100.0].
     */
    fun parseScore(scoreString: String?): Float {
        if (scoreString.isNullOrBlank()) return 0f
        val clean = scoreString.replace("%", "").trim()
        val numMatch = scoreNumber.find(clean)?.value
        val num = numMatch?.toFloatOrNull() ?: return 0f
        return if (num in 0.0f..10.0f) {
            num * 10.0f
        } else {
            num.coerceIn(0.0f, 100.0f)
        }
    }

    /**
     * Parses release year from year strings, season descriptors, or descriptions.
     */
    fun parseYear(yearString: String?): Int? {
        if (yearString.isNullOrBlank()) return null
        val match = releaseYear.find(yearString)
        return match?.groupValues?.get(1)?.toIntOrNull()
    }

    /**
     * Legacy profile builder returning Map<String, Int> for backward compatibility with existing tests.
     */
    fun buildGenreProfile(
        library: List<LibraryAnime>,
        history: List<AnimeHistoryWithRelations>,
        localAnimeById: Map<Long, Anime>,
    ): Map<String, Int> {
        val profile = buildTasteProfile(library, history, localAnimeById)
        return profile.positiveGenreWeights.mapValues { it.value.toInt() }
    }

    /**
     * Constructs the local user taste profile from verified positive and negative signals.
     */
    fun buildTasteProfile(
        library: List<LibraryAnime>,
        history: List<AnimeHistoryWithRelations>,
        localAnimeById: Map<Long, Anime>,
        userRatings: Map<Long, Double> = emptyMap(),
        dismissedIds: Set<String> = emptySet(),
        feedback: Collection<FeedbackRecord> = emptyList(),
        remoteModels: Collection<TasteSnapshot> = emptyList(),
        trackerAnimeEntries: List<TrackerTasteEntry> = emptyList(),
        yearByLocalAnimeId: Map<Long, Int> = emptyMap(),
        yearByAnilistId: Map<Long, Int> = emptyMap(),
    ): UserTasteProfile {
        val positiveGenreMap = mutableMapOf<String, Double>()
        val negativeGenreMap = mutableMapOf<String, Double>()
        val formatCounts = mutableMapOf<String, Double>()
        val franchiseGenreCounts = mutableMapOf<Pair<String, String>, Double>()

        val completedTitles = mutableSetOf<String>()
        val completedAnimeIds = mutableSetOf<Long>()
        val libraryTitles = mutableSetOf<String>()
        val libraryAnimeIds = mutableSetOf<Long>()
        val completedGenres = mutableSetOf<String>()
        val favoritedGenres = mutableSetOf<String>()
        val rewatchedGenres = mutableSetOf<String>()
        val negativeAnimeIds = mutableSetOf<Long>()

        var totalPositiveEngagement = 0.0

        // 1. Process Library Entries
        for (lib in library) {
            val anime = lib.anime
            val normalizedTitle = normalizeTitle(anime.title)
            libraryTitles.add(normalizedTitle)
            libraryAnimeIds.add(anime.id)

            val isCompleted = (lib.totalCount > 0 && lib.seenCount >= lib.totalCount) ||
                (anime.status == SAnime.COMPLETED.toLong() && lib.seenCount > 0 && lib.seenCount >= lib.totalCount)

            if (isCompleted) {
                completedTitles.add(normalizedTitle)
                completedAnimeIds.add(anime.id)
            }

            val genres = anime.genre?.map { normalizeGenre(it) }?.filter { it.isNotBlank() }.orEmpty()
            val userScore = userRatings[anime.id]

            if (userScore != null && userScore <= 4.0) {
                // Explicit negative rating: register exclusion and negative genre weights,
                // do NOT count as positive engagement, completed affinity, or positive taste.
                negativeAnimeIds.add(anime.id)
                for (genre in genres) {
                    negativeGenreMap[genre] = (negativeGenreMap[genre] ?: 0.0) + 3.5
                }
                continue
            }

            if (isCompleted) {
                completedGenres.addAll(genres)
            }
            if (anime.favorite) {
                favoritedGenres.addAll(genres)
            }

            // Calculate positive signal weight for this library item
            var animeWeight = 1.0 // Base library addition
            if (anime.favorite) animeWeight += 2.0 // Explicit favorite
            if (isCompleted) animeWeight += 3.0 // Completed anime

            // Watch progress: positive engagement (incomplete is NOT dislike!)
            if (lib.seenCount > 0) {
                animeWeight += min(2.0, lib.seenCount * 0.2)
            }

            // Explicit user rating signal if available
            if (userScore != null) {
                if (userScore >= 7.0) {
                    animeWeight += 3.0
                } else if (userScore in 5.0..<7.0) {
                    animeWeight += 1.0
                }
            }

            // Bound per-anime and per-franchise contributions
            val cappedAnimeWeight = min(animeWeight, MAX_ANIME_GENRE_CONTRIBUTION)
            totalPositiveEngagement += cappedAnimeWeight

            val franchiseRoot = extractFranchiseRoot(anime.title)
            for (genre in genres) {
                val franchiseKey = franchiseRoot to genre
                val currentFranchiseWeight = franchiseGenreCounts[franchiseKey] ?: 0.0
                val allowedFranchiseWeight = (MAX_FRANCHISE_GENRE_CONTRIBUTION - currentFranchiseWeight).coerceAtLeast(
                    0.0,
                )
                val effectiveContribution = min(cappedAnimeWeight, allowedFranchiseWeight)

                if (effectiveContribution > 0.0) {
                    positiveGenreMap[genre] = (positiveGenreMap[genre] ?: 0.0) + effectiveContribution
                    franchiseGenreCounts[franchiseKey] = currentFranchiseWeight + effectiveContribution
                }
            }
        }

        // 2. Process Viewing History
        val historyCountByAnime = history.groupingBy { it.animeId }.eachCount()
        for ((animeId, count) in historyCountByAnime) {
            val localAnime = localAnimeById[animeId]
            val genres = localAnime?.genre?.map { normalizeGenre(it) }?.filter { it.isNotBlank() }.orEmpty()

            val isRewatched = count > 1
            if (isRewatched) {
                rewatchedGenres.addAll(genres)
            }

            // History watch weight: +1.5 for first watch, +1.0 per additional re-watch event
            val historyWeight = 1.5 + ((count - 1) * 1.0)
            val cappedHistoryWeight = min(historyWeight, MAX_ANIME_GENRE_CONTRIBUTION)
            totalPositiveEngagement += cappedHistoryWeight

            val franchiseRoot = localAnime?.let { extractFranchiseRoot(it.title) } ?: "unknown"
            for (genre in genres) {
                val franchiseKey = franchiseRoot to genre
                val currentFranchiseWeight = franchiseGenreCounts[franchiseKey] ?: 0.0
                val allowedFranchiseWeight = (MAX_FRANCHISE_GENRE_CONTRIBUTION - currentFranchiseWeight).coerceAtLeast(
                    0.0,
                )
                val effectiveContribution = min(cappedHistoryWeight, allowedFranchiseWeight)

                if (effectiveContribution > 0.0) {
                    positiveGenreMap[genre] = (positiveGenreMap[genre] ?: 0.0) + effectiveContribution
                    franchiseGenreCounts[franchiseKey] = currentFranchiseWeight + effectiveContribution
                }
            }
        }

        // Max across devices avoids counting synced watch history multiple times.
        remoteModels.forEach { model ->
            model.positiveGenres.forEach { (key, weight) ->
                positiveGenreMap[key] =
                    maxOf(positiveGenreMap[key] ?: 0.0, weight)
            }
            model.negativeGenres.forEach { (key, weight) ->
                negativeGenreMap[key] =
                    maxOf(negativeGenreMap[key] ?: 0.0, weight)
            }
            model.formats.forEach { (key, weight) -> formatCounts[key] = maxOf(formatCounts[key] ?: 0.0, weight) }
        }
        val animeFeedback = feedback.filterNot { it.target.isManga }
        val explicit = animeFeedback.tasteWeights()
        explicit["genres"].orEmpty().forEach { (key, weight) ->
            if (weight > 0) {
                positiveGenreMap[key] = (positiveGenreMap[key] ?: 0.0) + weight
            } else {
                negativeGenreMap[key] = (negativeGenreMap[key] ?: 0.0) - weight
            }
        }

        val trackerExclusion = TrackerTasteMapper.buildExclusionSet(trackerAnimeEntries)
        completedTitles.addAll(trackerExclusion.normalizedTitles)

        val trackerStudioWeights = mutableMapOf<String, Double>()
        if (trackerAnimeEntries.isNotEmpty()) {
            val localAnilistIds = library.mapNotNull {
                runCatching { it.anime.getAnilistId()?.toLong() }.getOrNull()
            }.toSet()
            val localNegativeTitles = library.filter { it.anime.id in negativeAnimeIds }
                .map { normalizeTitle(it.anime.title) }
                .toSet()
            val calibratedTracker = TrackerTasteMapper.calibrateScores(
                trackerAnimeEntries,
                TrackerTasteMapper::canonicalAnimeKey,
            )

            for (entry in trackerAnimeEntries) {
                val key = TrackerTasteMapper.canonicalAnimeKey(entry)
                val calibrated = calibratedTracker[key]
                if (entry.status == TrackerTasteStatus.PLANNING && calibrated == null) continue

                val normTitle = normalizeTitle(entry.title)
                val inLocalLibrary = normTitle in libraryTitles ||
                    (entry.anilistId != null && entry.anilistId in localAnilistIds)
                if (inLocalLibrary || normTitle in localNegativeTitles) continue

                val isNegative = entry.status == TrackerTasteStatus.DROPPED ||
                    (calibrated != null && calibrated <= TrackerTasteMapper.DISLIKE_SCORE_THRESHOLD)
                val genres = (entry.genres + entry.tags)
                    .map { normalizeGenre(it) }
                    .filter { it.isNotBlank() }
                    .distinct()
                val studios = entry.studiosOrAuthors
                    .map { normalizeGenre(it) }
                    .filter { it.isNotBlank() }
                    .distinct()

                if (isNegative) {
                    val negWeight = if (calibrated != null) (1.0 - calibrated) * 4.0 else 3.0
                    genres.forEach { genre ->
                        negativeGenreMap[genre] = (negativeGenreMap[genre] ?: 0.0) + negWeight
                    }
                    studios.forEach { studio ->
                        trackerStudioWeights[studio] = (trackerStudioWeights[studio] ?: 0.0) - negWeight
                    }
                    continue
                }

                var entryWeight = when (entry.status) {
                    TrackerTasteStatus.COMPLETED -> 2.5
                    TrackerTasteStatus.REPEATING -> 4.0
                    TrackerTasteStatus.CURRENT -> 1.5
                    TrackerTasteStatus.PAUSED -> 0.5
                    TrackerTasteStatus.PLANNING, TrackerTasteStatus.DROPPED -> 0.0
                }
                if (calibrated != null) {
                    entryWeight += when {
                        calibrated >= TrackerTasteMapper.LIKE_SCORE_THRESHOLD -> 3.0
                        calibrated >= 0.55 -> 1.5
                        else -> 0.0
                    }
                }
                if (entryWeight <= 0.0) continue

                val cappedWeight = min(entryWeight, MAX_ANIME_GENRE_CONTRIBUTION)
                totalPositiveEngagement += cappedWeight

                if (entry.status == TrackerTasteStatus.COMPLETED || entry.status == TrackerTasteStatus.REPEATING) {
                    completedGenres.addAll(genres)
                }
                if (entry.status == TrackerTasteStatus.REPEATING ||
                    (calibrated != null && calibrated >= TrackerTasteMapper.FAVORITE_SCORE_THRESHOLD)
                ) {
                    favoritedGenres.addAll(genres)
                }
                entry.format?.trim()?.takeIf { it.isNotBlank() }?.lowercase()?.let { fmt ->
                    formatCounts[fmt] = (formatCounts[fmt] ?: 0.0) + 1.0
                }

                val franchiseRoot = extractFranchiseRoot(entry.title)
                for (genre in genres) {
                    val franchiseKey = franchiseRoot to genre
                    val currentFranchiseWeight = franchiseGenreCounts[franchiseKey] ?: 0.0
                    val allowed = (MAX_FRANCHISE_GENRE_CONTRIBUTION - currentFranchiseWeight).coerceAtLeast(0.0)
                    val contribution = min(cappedWeight, allowed)
                    if (contribution > 0.0) {
                        positiveGenreMap[genre] = (positiveGenreMap[genre] ?: 0.0) + contribution
                        franchiseGenreCounts[franchiseKey] = currentFranchiseWeight + contribution
                    }
                }
                studios.forEach { studio ->
                    trackerStudioWeights[studio] = (trackerStudioWeights[studio] ?: 0.0) + cappedWeight
                }
            }
        }

        val mergedExplicitFeatures = if (trackerStudioWeights.isEmpty()) {
            explicit
        } else {
            val existingStudios = explicit["studios"].orEmpty()
            val mergedStudios = trackerStudioWeights + existingStudios
            explicit + ("studios" to mergedStudios)
        }

        val eraWeights = if (yearByLocalAnimeId.isNotEmpty() ||
            yearByAnilistId.isNotEmpty() ||
            trackerAnimeEntries.any { it.releaseYear != null }
        ) {
            YakusokuWrappedCalculator.computeEraWeights(
                input = WrappedInput(
                    libraryAnime = library,
                    trackerAnimeEntries = trackerAnimeEntries,
                    animeYearByLocalId = yearByLocalAnimeId,
                    animeYearByAnilistId = yearByAnilistId,
                    likedAnimeIds = userRatings.filterValues { it >= 7.0 }.keys,
                    dislikedAnimeIds = negativeAnimeIds,
                ),
                uniqueAnime = library.distinctBy { it.id },
                uniqueManga = emptyList(),
            )
        } else {
            emptyMap()
        }
        val eraAffinity = YakusokuWrappedCalculator.computeEraAffinity(eraWeights)
        val eraAffinities = eraAffinity.shares.mapValues { it.value.toDouble() }

        return UserTasteProfile(
            explicitFeatures = mergedExplicitFeatures,
            dislikedKeys = animeFeedback.filter {
                it.target.episodeKey == null && it.reaction == Reaction.DISLIKE
            }.map { it.target.animeKey }.toSet(),
            positiveGenreWeights = positiveGenreMap,
            negativeGenreWeights = negativeGenreMap,
            preferredFormats = formatCounts,
            eraAffinities = eraAffinities,
            dominantEra = eraAffinity.dominantEra,
            completedTitles = completedTitles,
            completedAnimeIds = completedAnimeIds,
            libraryTitles = libraryTitles,
            libraryAnimeIds = libraryAnimeIds,
            completedGenres = completedGenres,
            favoritedGenres = favoritedGenres,
            rewatchedGenres = rewatchedGenres,
            dismissedIds = dismissedIds,
            negativeAnimeIds = negativeAnimeIds,
            excludedAnilistIds = trackerExclusion.anilistIds,
            excludedMalIds = trackerExclusion.malIds,
            totalPositiveEngagement = totalPositiveEngagement,
        )
    }

    /**
     * Scores a candidate anime against a user taste profile using the 5-factor ranking model:
     * score(a, u) = 0.40 * tasteSimilarity + 0.25 * genreThemeMatch + 0.15 * behaviorAffinity + 0.10 * freshness + 0.10 * discovery
     *
     * Factor 1 (tasteSimilarity): Evaluates the weighted profile coverage ratio (with explicit negative penalty)
     * measuring how much of the user's positive taste distribution is covered by the candidate's genres.
     * Factor 2 (genreThemeMatch): Measures candidate-level genre specificity (matchingCount / candidateGenres.size)
     * and preferred format alignment, preventing unrelated candidate genres from receiving inflated scores.
     */
    fun scoreCandidate(
        candidate: HomeMediaItem,
        profile: UserTasteProfile,
        normalizedScore: Double,
        referenceYear: Int = REFERENCE_YEAR,
    ): CandidateScore {
        val candidateGenres = candidate.genres.map { normalizeGenre(it) }.filter { it.isNotBlank() }.toSet()

        // 1. Taste Similarity [0.0, 1.0] (Weight 0.40)
        // Mathematically calculates the user's weighted profile coverage ratio with negative preference penalty:
        // posIntersection / unionSum evaluates how much of the user's positive taste distribution is satisfied by
        // the candidate's genres. Unmatched genres on the candidate are evaluated by factor 2 (genreThemeMatch specificity).
        val tasteSimilarity = if (candidateGenres.isEmpty()) {
            0.15 // Neutral default for missing genres
        } else {
            val posIntersection = candidateGenres.sumOf { profile.positiveGenreWeights[it] ?: 0.0 }
            val allPositiveKeys = profile.positiveGenreWeights.keys
            val unionSet = candidateGenres.union(allPositiveKeys)
            val unionSum = unionSet.sumOf { profile.positiveGenreWeights[it] ?: 0.0 }

            val rawSim = if (unionSum > 0.0) {
                (posIntersection / unionSum).coerceIn(0.0, 1.0)
            } else {
                0.0
            }

            // Explicit negative preference penalty
            val negIntersection = candidateGenres.sumOf { profile.negativeGenreWeights[it] ?: 0.0 }
            val totalNeg = profile.negativeGenreWeights.values.sum()
            val negPenalty = if (totalNeg > 0.0) {
                (negIntersection / totalNeg) * 0.5
            } else {
                0.0
            }

            (rawSim - negPenalty).coerceIn(0.0, 1.0)
        }

        // 2. Genre & Theme Match [0.0, 1.0] (Weight 0.25)
        val genreThemeMatch = if (candidateGenres.isEmpty()) {
            0.20
        } else {
            val matchingCount = candidateGenres.count { (profile.positiveGenreWeights[it] ?: 0.0) > 0.0 }
            val coverage = matchingCount.toDouble() / candidateGenres.size

            val formatScore = if (candidate.format != null && profile.preferredFormats.isNotEmpty()) {
                val weight = profile.preferredFormats[candidate.format.lowercase()] ?: 0.0
                val maxWeight = profile.preferredFormats.values.maxOrNull() ?: 1.0
                (weight / maxWeight).coerceIn(0.0, 1.0)
            } else {
                0.50
            }

            (0.80 * coverage + 0.20 * formatScore).coerceIn(0.0, 1.0)
        }

        // 3. Behavior Affinity [0.0, 1.0] (Weight 0.15)
        val behaviorAffinity = if (candidateGenres.isEmpty()) {
            0.0
        } else {
            val completedOverlap = if (profile.completedGenres.isNotEmpty()) {
                candidateGenres.intersect(profile.completedGenres).size.toDouble() / candidateGenres.size
            } else {
                0.0
            }

            val favoriteOverlap = if (profile.favoritedGenres.isNotEmpty()) {
                candidateGenres.intersect(profile.favoritedGenres).size.toDouble() / candidateGenres.size
            } else {
                0.0
            }

            val rewatchOverlap = if (profile.rewatchedGenres.isNotEmpty()) {
                candidateGenres.intersect(profile.rewatchedGenres).size.toDouble() / candidateGenres.size
            } else {
                0.0
            }

            (0.40 * completedOverlap + 0.35 * favoriteOverlap + 0.25 * rewatchOverlap).coerceIn(0.0, 1.0)
        }

        // 4. Freshness [0.0, 1.0] (Weight 0.10)
        val isAiring = candidate.status?.lowercase()?.let {
            it.contains("ongoing") || it.contains("airing")
        } ?: false
        val statusBonus = if (isAiring) 0.90 else 0.0

        val year = parseYear(candidate.year)
        val yearScore = if (year != null) {
            when {
                year >= referenceYear - 1 -> 1.0
                year == referenceYear - 2 -> 0.85
                year == referenceYear - 3 -> 0.70
                year == referenceYear - 4 -> 0.55
                else -> (1.0 / (1.0 + 0.15 * (referenceYear - 1 - year))).coerceIn(0.10, 1.0)
            }
        } else {
            0.40
        }
        val freshness = maxOf(statusBonus, yearScore).coerceIn(0.0, 1.0)

        // 5. Discovery & Novelty [0.0, 1.0] (Weight 0.10)
        val noveltyBonus = if (candidateGenres.any { (profile.positiveGenreWeights[it] ?: 0.0) in 0.1..2.5 }) {
            0.80
        } else {
            0.40
        }
        val discovery = (0.70 * normalizedScore + 0.30 * noveltyBonus).coerceIn(0.0, 1.0)

        // Explicit negative preference penalty
        val negIntersection = candidateGenres.sumOf { profile.negativeGenreWeights[it] ?: 0.0 }
        val totalNeg = profile.negativeGenreWeights.values.sum()
        val negPenalty = if (totalNeg > 0.0) {
            (negIntersection / totalNeg) * 0.5
        } else {
            0.0
        }

        // Final Weighted Score (with negative preference reduction and next-season prioritization)
        val franchiseRoot = extractFranchiseRoot(candidate.title)
        val parsedSeason = AnimeSeriesGrouper.parseTitleSeason(candidate.title)
        val isNextSeason = if (parsedSeason?.seasonNumber != null && (parsedSeason.seasonNumber ?: 0f) > 1f) {
            profile.completedTitles.any { it.contains(franchiseRoot) }
        } else {
            false
        }
        val sequelBonus = if (isNextSeason) 0.35 else 0.0

        val baseScore = (
            WEIGHT_TASTE_SIMILARITY *
                tasteSimilarity +
                WEIGHT_GENRE_THEME *
                genreThemeMatch +
                WEIGHT_BEHAVIOR_AFFINITY *
                behaviorAffinity +
                WEIGHT_FRESHNESS *
                freshness +
                WEIGHT_DISCOVERY *
                discovery
            )
        val metadata = mapOf(
            "formats" to listOfNotNull(candidate.format?.lowercase()),
            "studios" to listOfNotNull(candidate.studio?.lowercase()),
        )
        val explicitMetadata =
            metadata.flatMap { (dimension, labels) ->
                labels.map { profile.explicitFeatures[dimension]?.get(it) ?: 0.0 }
            }.sum().coerceIn(-5.0, 5.0) /
                50.0
        val eraBoost = if (profile.eraAffinities.isNotEmpty() && year != null) {
            val candidateEra = EraBucket.fromYear(year)
            val maxEra = profile.eraAffinities.values.maxOrNull() ?: 0.0
            if (candidateEra != null && maxEra > 0.0) {
                val share = (profile.eraAffinities[candidateEra] ?: 0.0) / maxEra
                (share * MAX_ERA_BOOST).coerceIn(0.0, MAX_ERA_BOOST)
            } else {
                0.0
            }
        } else {
            0.0
        }
        val totalScore = (baseScore - (negPenalty * 0.20) + sequelBonus + explicitMetadata + eraBoost).coerceIn(
            0.0,
            1.0,
        )

        // Evidence-grounded explanation
        val explanation =
            buildExplanation(
                candidate,
                candidateGenres,
                profile,
                tasteSimilarity,
                behaviorAffinity,
                freshness,
                discovery,
                isNextSeason,
            )

        return CandidateScore(
            item = candidate.copy(explanation = explanation),
            tasteSimilarity = tasteSimilarity,
            genreThemeMatch = genreThemeMatch,
            behaviorAffinity = behaviorAffinity,
            freshness = freshness,
            discovery = discovery,
            totalScore = totalScore,
            explanation = explanation,
        )
    }

    /**
     * Builds concise, evidence-based explanations grounded in actual score components.
     */
    private fun buildExplanation(
        candidate: HomeMediaItem,
        candidateGenres: Set<String>,
        profile: UserTasteProfile,
        tasteSimilarity: Double,
        behaviorAffinity: Double,
        freshness: Double,
        discovery: Double,
        isNextSeason: Boolean = false,
    ): String {
        if (isNextSeason) {
            return "Next season of an anime you completed."
        }
        val matchedGenres = candidateGenres
            .filter { (profile.positiveGenreWeights[it] ?: 0.0) > 0.0 }
            .sortedByDescending { profile.positiveGenreWeights[it] ?: 0.0 }

        return when {
            behaviorAffinity >= 0.30 && candidateGenres.any { it in profile.completedGenres } -> {
                "Similar themes to an anime you completed."
            }
            tasteSimilarity >= 0.25 && matchedGenres.size >= 2 -> {
                val g1 = matchedGenres[0].replaceFirstChar(Char::titlecase)
                val g2 = matchedGenres[1].replaceFirstChar(Char::titlecase)
                "Matches your $g1 and $g2 preferences."
            }
            tasteSimilarity >= 0.20 && matchedGenres.size == 1 -> {
                val g = matchedGenres[0].replaceFirstChar(Char::titlecase)
                "Fits your interest in $g."
            }
            freshness >= 0.85 && matchedGenres.isNotEmpty() -> {
                "A recent release that matches your interests."
            }
            discovery >= 0.70 && matchedGenres.isNotEmpty() -> {
                "A different pick based on your broader preferences."
            }
            matchedGenres.isNotEmpty() -> {
                val g = matchedGenres[0].replaceFirstChar(Char::titlecase)
                "Fits your interest in $g."
            }
            else -> {
                "Recommended based on your library taste profile."
            }
        }
    }

    /**
     * Scores candidates during cold start when user has no watch history or preference signals.
     */
    fun scoreColdStart(
        candidate: HomeMediaItem,
        referenceYear: Int = REFERENCE_YEAR,
    ): CandidateScore {
        val rawScore = parseScore(candidate.score)
        val normalizedScore = if (rawScore > 0f) (rawScore / 100.0).coerceIn(0.0, 1.0) else 0.50

        val year = parseYear(candidate.year)
        val freshness = if (year != null) {
            when {
                year >= referenceYear - 1 -> 1.0
                year == referenceYear - 2 -> 0.85
                year == referenceYear - 3 -> 0.70
                else -> 0.50
            }
        } else {
            0.40
        }

        val totalScore = (0.60 * normalizedScore + 0.40 * freshness).coerceIn(0.0, 1.0)

        val explanation = if (normalizedScore >= 0.80) {
            "Top-rated release."
        } else {
            "Popular with anime viewers."
        }

        return CandidateScore(
            item = candidate.copy(explanation = explanation),
            tasteSimilarity = 0.0,
            genreThemeMatch = 0.0,
            behaviorAffinity = 0.0,
            freshness = freshness,
            discovery = normalizedScore,
            totalScore = totalScore,
            explanation = explanation,
        )
    }

    /**
     * Primary entry point: Computes recommendations deterministically on-device.
     *
     * @param candidates Candidates available from AniDB catalog and cached feeds.
     * @param library User's local library items.
     * @param history User's viewing history.
     * @param localAnimeById Map of local Anime entity by ID.
     * @param fallbackPool High-quality fallback pool for cold start or low candidate counts.
     * @param userRatings Explicit tracking ratings mapped by local Anime ID.
     * @param dismissedAnimeIds Anime IDs explicitly marked "not interested" or dismissed.
     * @param excludeCompleted If true, excludes anime already completed by the user.
     * @param excludeLibrary If true, excludes anime currently in user's library (for discovery rail).
     * @param maxPerFranchise Maximum allowed recommendations from the same franchise.
     * @param limit Maximum number of recommended items to return.
     * @param referenceYear Reference year for freshness score calculation.
     */
    fun computeRecommendations(
        candidates: List<HomeMediaItem>,
        library: List<LibraryAnime>,
        history: List<AnimeHistoryWithRelations>,
        localAnimeById: Map<Long, Anime>,
        fallbackPool: List<HomeMediaItem> = emptyList(),
        userRatings: Map<Long, Double> = emptyMap(),
        dismissedAnimeIds: Set<String> = emptySet(),
        excludeCompleted: Boolean = true,
        excludeLibrary: Boolean = true,
        maxPerFranchise: Int = 1,
        limit: Int = 15,
        referenceYear: Int = REFERENCE_YEAR,
        feedback: Collection<FeedbackRecord> = emptyList(),
        remoteModels: Collection<TasteSnapshot> = emptyList(),
        trackerAnimeEntries: List<TrackerTasteEntry> = emptyList(),
        yearByLocalAnimeId: Map<Long, Int> = emptyMap(),
        yearByAnilistId: Map<Long, Int> = emptyMap(),
    ): RecommendationResult {
        if (candidates.isEmpty() && fallbackPool.isEmpty()) {
            return RecommendationResult(
                items = emptyList(),
                isPersonalized = false,
                explanations = emptyMap(),
            )
        }

        // 1. Build Taste Profile
        val profile = buildTasteProfile(
            library = library,
            history = history,
            localAnimeById = localAnimeById,
            userRatings = userRatings,
            dismissedIds = dismissedAnimeIds,
            feedback = feedback,
            remoteModels = remoteModels,
            trackerAnimeEntries = trackerAnimeEntries,
            yearByLocalAnimeId = yearByLocalAnimeId,
            yearByAnilistId = yearByAnilistId,
        )

        // 2. Candidate Deduplication & Eligibility Filtering
        val rawPool = (candidates + fallbackPool).distinctBy { it.id }

        val likedKeys = feedback.filter {
            it.target.episodeKey == null && it.reaction == Reaction.LIKE
        }.map { it.target.animeKey }.toSet()
        val eligibleCandidates = rawPool.filter { item ->
            val feedbackKey = FeedbackTarget.anime(item)?.animeKey
            if (feedbackKey in profile.dislikedKeys) return@filter false
            val normTitle = normalizeTitle(item.title)
            val localId = item.localAnimeId

            // Exclude dismissed items (ID variants, local IDs, and normalized title tokens)
            if (feedbackKey !in likedKeys &&
                (isItemDismissed(item, profile.dismissedIds) || isItemDismissed(item, dismissedAnimeIds))
            ) {
                return@filter false
            }

            // Exclude explicit negative feedback items
            if (localId != null && profile.negativeAnimeIds.contains(localId)) {
                return@filter false
            }

            // Exclude completed/tracker-excluded items per app semantics
            val itemAnilistId = (item.anilistId ?: item.id.removePrefix("anilist_").toIntOrNull())?.toLong()
            if (excludeCompleted) {
                if (profile.completedTitles.contains(normTitle)) return@filter false
                if (localId != null && profile.completedAnimeIds.contains(localId)) return@filter false
                if (itemAnilistId != null && itemAnilistId > 0L && itemAnilistId in profile.excludedAnilistIds) {
                    return@filter false
                }
            }

            // Exclude library items for discovery rail if requested
            if (excludeLibrary) {
                if (profile.libraryTitles.contains(normTitle)) return@filter false
                if (localId != null && profile.libraryAnimeIds.contains(localId)) return@filter false
            }

            // Season-aware: Do not recommend Season 2+ if user has not watched Season 1
            if (!profile.isEmpty) {
                val parsedSeason = AnimeSeriesGrouper.parseTitleSeason(item.title)
                val seasonNum = parsedSeason?.seasonNumber
                if (seasonNum != null && (seasonNum ?: 0f) > 1f) {
                    val franchiseRoot = extractFranchiseRoot(item.title)
                    val hasWatchedRoot = profile.libraryTitles.any { it.contains(franchiseRoot) } ||
                        profile.completedTitles.any { it.contains(franchiseRoot) } ||
                        history.any { normalizeTitle(it.title).contains(franchiseRoot) }
                    if (!hasWatchedRoot) {
                        return@filter false
                    }
                }
            }

            true
        }

        // Deduplicate near-identical candidate titles (e.g. Sub vs Dub or provider clones)
        val deduplicatedCandidates = eligibleCandidates.distinctBy { normalizeTitle(it.title) }

        if (deduplicatedCandidates.isEmpty()) {
            return RecommendationResult(
                items = emptyList(),
                isPersonalized = false,
                explanations = emptyMap(),
            )
        }

        // 3. Cold Start check
        if (profile.isEmpty) {
            val scoredColdStart = deduplicatedCandidates.map { item ->
                scoreColdStart(item, referenceYear)
            }.sortedWith(
                compareByDescending<CandidateScore> { it.totalScore }
                    .thenBy { it.item.id }
                    .thenBy { it.item.title },
            )

            val diversified = applyFranchiseDiversity(scoredColdStart, maxPerFranchise, limit)
            val items = diversified.map { it.item }
            val explanations = diversified.associate { it.item.id to it.explanation }

            return RecommendationResult(
                items = items,
                isPersonalized = false,
                explanations = explanations,
            )
        }

        // 4. Personalized Scoring
        val scoredItems = deduplicatedCandidates.map { candidate ->
            val rawScore = parseScore(candidate.score)
            val normalizedScore = if (rawScore > 0f) (rawScore / 100.0).coerceIn(0.0, 1.0) else 0.50
            scoreCandidate(candidate, profile, normalizedScore, referenceYear)
        }

        // Filter items with positive taste match
        val hasTasteMatch = scoredItems.filter { it.tasteSimilarity > 0.0 || it.genreThemeMatch > 0.3 }

        val poolToRank = if (hasTasteMatch.size >= 3) {
            hasTasteMatch
        } else {
            // Blend matching items with top scored candidates
            scoredItems
        }

        // Deterministic ranking: totalScore descending, stable tie-break by ID then Title
        val ranked = poolToRank.sortedWith(
            compareByDescending<CandidateScore> { it.totalScore }
                .thenBy { it.item.id }
                .thenBy { it.item.title },
        )

        // 5. Diversity Selection (Limiting franchise saturation)
        val diversified = applyFranchiseDiversity(ranked, maxPerFranchise, limit)

        val items = diversified.map { it.item }
        val explanations = diversified.associate { it.item.id to it.explanation }

        return RecommendationResult(
            items = items,
            isPersonalized = hasTasteMatch.isNotEmpty(),
            explanations = explanations,
        )
    }

    /**
     * Applies franchise diversity to prevent a single anime franchise or sequel list from dominating recommendations.
     */
    private fun applyFranchiseDiversity(
        ranked: List<CandidateScore>,
        maxPerFranchise: Int,
        limit: Int,
    ): List<CandidateScore> {
        val selected = mutableListOf<CandidateScore>()
        val franchiseCounts = mutableMapOf<String, Int>()
        val deferred = mutableListOf<CandidateScore>()

        for (candidate in ranked) {
            val root = extractFranchiseRoot(candidate.item.title)
            val currentCount = franchiseCounts[root] ?: 0

            if (currentCount < maxPerFranchise) {
                selected.add(candidate)
                franchiseCounts[root] = currentCount + 1
                if (selected.size == limit) break
            } else {
                deferred.add(candidate)
            }
        }

        // If strict diversity left remaining slots open, backfill from deferred items
        if (selected.size < limit && deferred.isNotEmpty()) {
            for (candidate in deferred) {
                selected.add(candidate)
                if (selected.size == limit) break
            }
        }

        return selected
    }
}
