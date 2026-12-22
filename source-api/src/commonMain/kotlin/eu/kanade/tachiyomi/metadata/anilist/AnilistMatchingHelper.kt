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

package eu.kanade.tachiyomi.metadata.anilist

sealed class AnilistMatchResult {
    /**
     * An unambiguous, high-confidence match auto-selected based on normalized exact title match
     * or weighted confidence scoring.
     */
    data class ExactMatch(val media: AnilistMedia) : AnilistMatchResult()

    /**
     * Multiple candidates found, or candidates that require explicit user confirmation.
     * Sorted by descending confidence score.
     */
    data class Ambiguous(val candidates: List<AnilistMedia>) : AnilistMatchResult()

    /**
     * No candidates found, or all candidates scored below the minimum confidence threshold.
     */
    data object NoMatch : AnilistMatchResult()
}

/**
 * Scored candidate produced by [AnilistMatchingHelper.scoreCandidate].
 * All component scores are in [0.0, 1.0]; [confidence] is their weighted sum.
 */

data class ScoredCandidate(
    val media: AnilistMedia,
    val confidence: Float,
    val titleScore: Float,
    val yearScore: Float,
    val formatScore: Float,
    val episodeScore: Float,
)

object AnilistMatchingHelper {

    // ── Regexes ──────────────────────────────────────────────────────────────

    private val PUNCTUATION_REGEX = Regex("""[^\p{L}\p{N}\s]""")
    private val WHITESPACE_REGEX = Regex("""\s+""")

    /** Matches a bare 4-digit year (e.g. "(2024)" or "2024") in a title. */
    private val YEAR_REGEX = Regex("""\b((?:19|20)\d{2})\b""")

    /**
     * Ordinal season patterns, capturing a positive numeric value.
     * "Part II" is treated as season 2 to cover split-cour conventions.
     */
    private val SEASON_PATTERNS = listOf(
        Regex("""(?i)\bseason\s*([1-9]\d*)\b"""),
        Regex("""(?i)\b([1-9]\d*)(?:st|nd|rd|th)\s+season"""),
        Regex("""(?i)\b([1-9]\d*)(?:st|nd|rd|th)\s+cour"""),
        Regex("""(?i)\bpart\s*([1-9]\d*)\b"""),
        // Roman numerals II..IX at word boundary
        Regex("""(?i)\b(II|III|IV|V|VI|VII|VIII|IX)\b"""),
    )

    /** Roman numeral → int for season ordinal detection. */
    private val ROMAN = mapOf(
        "II" to 2,
        "III" to 3,
        "IV" to 4,
        "V" to 5,
        "VI" to 6,
        "VII" to 7,
        "VIII" to 8,
        "IX" to 9,
    )

    // ── Confidence weights ────────────────────────────────────────────────────

    private const val W_TITLE = 0.50f
    private const val W_YEAR = 0.15f
    private const val W_FORMAT = 0.15f
    private const val W_EPISODE = 0.10f
    private const val W_SEQUEL = 0.10f // applied as a bonus/penalty inside titleScore slot

    // ── Confidence thresholds ────────────────────────────────────────────────
    // These thresholds govern auto‑accept and ambiguous handling.
    // Values are tuned to prefer high‑confidence exact matches while avoiding
    // premature auto‑selection on borderline cases.
    private const val THRESHOLD_AUTO = 0.85f // confidence required for unconditional auto‑accept
    private const val THRESHOLD_GAP = 0.70f // minimum confidence for candidate to be considered
    private const val THRESHOLD_GAP_DELTA = 0.15f // confidence must exceed the next best by at least this margin
    private const val THRESHOLD_AMBIGUOUS_MIN = 0.40f // lowest confidence to keep a candidate in the list

    /**
     * Determines whether the best candidate should be auto‑accepted as an [AnilistMatchResult.ExactMatch].
     * Mirrors the original inline decision logic used in [findBestMatch].
     */
    internal fun shouldAutoAccept(best: ScoredCandidate, second: ScoredCandidate?): Boolean {
        // Single high‑confidence hit
        if (best.confidence >= THRESHOLD_AUTO && second == null) return true
        // Best clearly ahead of the pack
        if (best.confidence >= THRESHOLD_GAP &&
            (second == null || best.confidence - second.confidence >= THRESHOLD_GAP_DELTA)
        ) {
            return true
        }
        return false
    }

    // =========================================================================
    // Public API
    // =========================================================================

    /**
     * Normalizes a title for safe comparison by:
     * 1. Converting to lower case.
     * 2. Removing punctuation symbols (preserving letters, numbers, and whitespace).
     * 3. Collapsing multiple spaces into a single space and trimming.
     */
    fun normalizeTitle(title: String): String {
        return title.lowercase()
            .replace(PUNCTUATION_REGEX, " ")
            .replace(WHITESPACE_REGEX, " ")
            .trim()
    }

    /**
     * Multi-stage matching pipeline:
     *
     * **Stage 1 – Exact normalized title match** (unchanged behaviour):
     *   If exactly one candidate shares a normalized title with the query → ExactMatch.
     *   If multiple candidates share the same normalized title → Ambiguous.
     *
     * **Stage 2 – Weighted confidence scoring** of remaining candidates:
     *   Each candidate is scored via [scoreCandidate]. Results with confidence < 0.40 are
     *   dropped. The remaining list is used to decide ExactMatch / Ambiguous / NoMatch
     *   according to the thresholds documented on the class.
     */
    fun findBestMatch(queryTitle: String, candidates: List<AnilistMedia>): AnilistMatchResult {
        if (candidates.isEmpty()) return AnilistMatchResult.NoMatch
        val normalizedQuery = normalizeTitle(queryTitle)
        if (normalizedQuery.isBlank()) return AnilistMatchResult.NoMatch

        // ── Stage 1: Exact normalized title match ────────────────────────────
        val exactMatches = candidates.filter { candidate ->
            candidate.allTitles().any { title -> normalizeTitle(title) == normalizedQuery }
        }
        if (exactMatches.size == 1) return AnilistMatchResult.ExactMatch(exactMatches.first())
        if (exactMatches.size > 1) return AnilistMatchResult.Ambiguous(exactMatches)

        // ── Stage 2: Weighted confidence scoring ─────────────────────────────
        val scored = candidates
            .map { scoreCandidate(queryTitle, it) }
            .filter { it.confidence >= THRESHOLD_AMBIGUOUS_MIN }
            .sortedByDescending { it.confidence }

        if (scored.isEmpty()) return AnilistMatchResult.NoMatch

        val best = scored.first()
        val second = scored.getOrNull(1)

        return when {
            shouldAutoAccept(best, second) -> {
                println("Auto‑accepted ExactMatch with confidence ${best.confidence}")
                AnilistMatchResult.ExactMatch(best.media)
            }
            else -> AnilistMatchResult.Ambiguous(scored.map { it.media })
        }
    }

    /**
     * Scores a single [candidate] against [queryTitle] and returns a [ScoredCandidate].
     * Exposed publicly so unit tests can inspect individual score components.
     *
     * Confidence formula (weights sum to 1.0):
     * ```
     *   confidence = titleScore   * 0.50
     *              + yearScore    * 0.15
     *              + formatScore  * 0.15
     *              + episodeScore * 0.10
     *              + sequelScore  * 0.10
     * ```
     */
    fun scoreCandidate(queryTitle: String, candidate: AnilistMedia): ScoredCandidate {
        val normalizedQuery = normalizeTitle(queryTitle)
        val queryLower = queryTitle.lowercase()

        val titleScore = computeTitleScore(normalizedQuery, candidate)
        val yearScore = computeYearScore(queryLower, candidate)
        val formatScore = computeFormatScore(queryLower, candidate)
        val episodeScore = computeEpisodeScore(queryLower, candidate)
        val sequelScore = computeSequelScore(normalizedQuery, queryLower, candidate)

        val confidence = (titleScore * W_TITLE) +
            (yearScore * W_YEAR) +
            (formatScore * W_FORMAT) +
            (episodeScore * W_EPISODE) +
            (sequelScore * W_SEQUEL)

        return ScoredCandidate(
            media = candidate,
            confidence = confidence.coerceIn(0f, 1f),
            titleScore = titleScore,
            yearScore = yearScore,
            formatScore = formatScore,
            episodeScore = episodeScore,
        )
    }

    // =========================================================================
    // Private scoring functions
    // =========================================================================

    /**
     * Title score using the best match across all candidate titles.
     *
     * - Exact normalized match   → 1.0
     * - Full containment (either direction) → 0.75
     * - Jaccard word-token overlap          → scaled to [0.0, 0.70]
     */
    private fun computeTitleScore(normalizedQuery: String, candidate: AnilistMedia): Float {
        val queryTokens = wordTokens(normalizedQuery)
        var best = 0f
        for (title in candidate.allTitles()) {
            val normTitle = normalizeTitle(title)
            if (normTitle.isBlank()) continue
            val score = when {
                normTitle == normalizedQuery -> 1.0f
                normTitle.contains(normalizedQuery) || normalizedQuery.contains(normTitle) -> 0.75f
                else -> {
                    val titleTokens = wordTokens(normTitle)
                    jaccardSimilarity(queryTokens, titleTokens) * 0.70f
                }
            }
            if (score > best) best = score
            if (best >= 1.0f) break
        }
        return best
    }

    /**
     * Year score: compares a 4-digit year extracted from the query (if any) against
     * the candidate's [AnilistMedia.seasonYear].
     *
     * - No year in query  → 0.5 (neutral, don't penalise)
     * - Exact year match  → 1.0
     * - Within ±1 year    → 0.5
     * - Larger difference → 0.0
     */
    private fun computeYearScore(queryLower: String, candidate: AnilistMedia): Float {
        val queryYear = extractYear(queryLower) ?: return 0.5f
        val candidateYear = candidate.seasonYear ?: return 0.5f
        return when (Math.abs(queryYear - candidateYear)) {
            0 -> 1.0f
            1 -> 0.5f
            else -> 0.0f
        }
    }

    /**
     * Format score: infers expected format from the query and compares with the candidate.
     *
     * - No format signal in query → 0.5 (neutral)
     * - Correct format match      → 1.0
     * - Format mismatch           → 0.0
     */
    private fun computeFormatScore(queryLower: String, candidate: AnilistMedia): Float {
        val expectedFormat = inferQueryFormat(queryLower) ?: return 0.5f
        val candidateFormat = candidate.format?.uppercase() ?: return 0.5f
        return if (candidateFormat == expectedFormat ||
            isCompatibleFormat(expectedFormat, candidateFormat)
        ) {
            1.0f
        } else {
            0.0f
        }
    }

    /**
     * Episode score: compares episode count similarity.
     *
     * - No episode count in query  → 0.5 (neutral)
     * - No count on candidate      → 0.5 (neutral)
     * - Exact match                → 1.0
     * - Within 10% (± inclusive)   → 0.7
     * - Within 25%                 → 0.4
     * - Otherwise                  → 0.0
     */
    private fun computeEpisodeScore(queryLower: String, candidate: AnilistMedia): Float {
        val queryEpisodes = extractEpisodeCount(queryLower) ?: return 0.5f
        val candidateEpisodes = candidate.episodes ?: return 0.5f
        if (queryEpisodes == 0 || candidateEpisodes == 0) return 0.5f
        val diff = Math.abs(queryEpisodes - candidateEpisodes).toFloat()
        val ratio = diff / maxOf(queryEpisodes, candidateEpisodes).toFloat()
        return when {
            ratio == 0f -> 1.0f
            ratio <= 0.10f -> 0.7f
            ratio <= 0.25f -> 0.4f
            else -> 0.0f
        }
    }

    /**
     * Sequel/ordinal score: detects season/part ordinals in both query and candidate titles.
     *
     * - No ordinal in query                     → 0.5 (neutral, avoid penalising S1 entries)
     * - Query ordinal matches candidate ordinal  → 1.0
     * - Mismatch (e.g. query says S2, candidate has S3) → 0.0
     * - Query has ordinal, candidate has none    → 0.2 (mild penalty)
     */
    private fun computeSequelScore(normalizedQuery: String, queryLower: String, candidate: AnilistMedia): Float {
        val queryOrdinal = extractSeasonOrdinal(queryLower) ?: extractSeasonOrdinal(normalizedQuery) ?: return 0.5f
        for (title in candidate.allTitles()) {
            val normTitle = normalizeTitle(title)
            val candidateOrdinal =
                extractSeasonOrdinal(title.lowercase()) ?: extractSeasonOrdinal(normTitle) ?: continue
            return if (candidateOrdinal == queryOrdinal) 1.0f else 0.0f
        }
        return 0.2f
    }

    // =========================================================================
    // Helper utilities
    // =========================================================================

    private fun wordTokens(normalized: String): Set<String> =
        normalized.split(" ").filter { it.isNotBlank() }.toSet()

    private fun jaccardSimilarity(a: Set<String>, b: Set<String>): Float {
        if (a.isEmpty() && b.isEmpty()) return 1.0f
        if (a.isEmpty() || b.isEmpty()) return 0.0f
        val intersection = a.intersect(b).size.toFloat()
        val union = (a + b).size.toFloat()
        return intersection / union
    }

    private fun extractYear(text: String): Int? =
        YEAR_REGEX.find(text)?.groupValues?.get(1)?.toIntOrNull()

    internal fun extractEpisodeCount(queryLower: String): Int? {
        val pattern = Regex("""\b(\d{1,3})\s*ep(?:isode)?s?\b""")
        return pattern.find(queryLower)?.groupValues?.get(1)?.toIntOrNull()
    }

    /**
     * Returns the inferred AniList format string for the query, or null when no signal.
     */
    fun inferQueryFormat(queryLower: String): String? = when {
        queryLower.contains("movie") ||
            queryLower.contains("film") ||
            queryLower.contains("gekijouban") -> "MOVIE"
        queryLower.contains(" ova") ||
            queryLower.startsWith("ova") ||
            queryLower.contains("special") ||
            Regex("""\bsp\b""").containsMatchIn(queryLower) -> "OVA"
        else -> null
    }

    private fun isCompatibleFormat(expected: String, actual: String): Boolean = when (expected) {
        "OVA" -> actual == "SPECIAL" || actual == "OVA"
        "MOVIE" -> actual == "MOVIE"
        else -> false
    }

    /**
     * Extracts a numeric season ordinal from a text string, or null when none is found.
     * Handles patterns like "Season 2", "2nd Season", "Part 2", "II", "2nd Cour".
     */
    fun extractSeasonOrdinal(text: String): Int? {
        for (pattern in SEASON_PATTERNS) {
            val match = pattern.find(text) ?: continue
            val raw = match.groupValues[1]
            val ordinal = raw.toIntOrNull() ?: ROMAN[raw.uppercase()]
            if (ordinal != null && ordinal > 0) return ordinal
        }
        return null
    }
}
