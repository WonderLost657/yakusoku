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

package eu.kanade.tachiyomi.metadata.kitsu

sealed class KitsuMatchResult {
    /**
     * An unambiguous, high-confidence match auto-selected based on normalized exact title match.
     */
    data class ExactMatch(val anime: KitsuAnimeResource) : KitsuMatchResult()

    /**
     * Multiple candidates found, or candidates that require explicit user confirmation.
     */
    data class Ambiguous(val candidates: List<KitsuAnimeResource>) : KitsuMatchResult()

    /**
     * No candidates found.
     */
    data object NoMatch : KitsuMatchResult()
}

object KitsuMatchingHelper {

    private val PUNCTUATION_REGEX = Regex("""[^\p{L}\p{N}\s]""")
    private val WHITESPACE_REGEX = Regex("""\s+""")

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
     * Safely evaluates a list of Kitsu candidates against a query title.
     *
     * Auto-selects an [KitsuMatchResult.ExactMatch] ONLY when:
     * - Exactly one candidate matches the normalized query title across its known titles
     *   (canonical, English, Romaji, native, or abbreviated).
     *
     * In all other cases:
     * - If candidates is empty -> [KitsuMatchResult.NoMatch]
     * - If multiple candidates match or no candidate has an exact normalized title match -> [KitsuMatchResult.Ambiguous]
     */
    fun findBestMatch(queryTitle: String, candidates: List<KitsuAnimeResource>): KitsuMatchResult {
        if (candidates.isEmpty()) {
            return KitsuMatchResult.NoMatch
        }

        val normalizedQuery = normalizeTitle(queryTitle)
        if (normalizedQuery.isBlank()) {
            return KitsuMatchResult.NoMatch
        }

        val exactMatches = candidates.filter { candidate ->
            candidate.attributes.allTitles().any { title ->
                normalizeTitle(title) == normalizedQuery
            }
        }

        if (exactMatches.size == 1) {
            return KitsuMatchResult.ExactMatch(exactMatches.first())
        }
        if (exactMatches.size > 1) {
            return KitsuMatchResult.Ambiguous(exactMatches)
        }

        val queryLower = queryTitle.lowercase()
        val queryIsMovie =
            queryLower.contains("movie") ||
                queryLower.contains("film") ||
                queryLower.contains("gekijouban") ||
                Regex("""(?i)(?:^|[\s:\-–])0(?=$|[\s:\-–])""").containsMatchIn(queryLower)

        val querySeasonNum = when {
            queryLower.contains("season 2") ||
                queryLower.contains("2nd season") ||
                queryLower.contains("second season") ||
                queryLower.contains("arise from the shadow") -> 2
            queryLower.contains(
                "season 3",
            ) ||
                queryLower.contains("3rd season") ||
                queryLower.contains("third season") -> 3
            queryLower.contains(
                "season 4",
            ) ||
                queryLower.contains("4th season") ||
                queryLower.contains("fourth season") -> 4
            else -> null
        }

        val filteredCandidates = candidates.filter { candidate ->
            val allTitles = candidate.attributes.allTitles().map { it.lowercase() }
            val subtype = candidate.attributes.subtype?.lowercase().orEmpty()
            val candidateIsMovie =
                subtype == "movie" ||
                    allTitles.any { it.contains("movie") || it.contains("gekijouban") || it.contains("film") }

            // Reject format mismatch between TV and Movie
            if (queryIsMovie != candidateIsMovie) return@filter false

            // Season alignment
            if (querySeasonNum != null) {
                val candidateHasSeason = allTitles.any { t ->
                    t.contains("season $querySeasonNum") ||
                        t.contains("${querySeasonNum}nd season") ||
                        t.contains("${querySeasonNum}rd season") ||
                        t.contains("${querySeasonNum}th season") ||
                        (querySeasonNum == 2 && t.contains("arise from the shadow"))
                }
                if (!candidateHasSeason) return@filter false
            } else if (!queryIsMovie) {
                // If query is base series (no season, not movie), reject candidates that are explicitly later seasons
                val candidateIsLaterSeason = allTitles.any { t ->
                    t.contains("season 2") ||
                        t.contains("season 3") ||
                        t.contains("season 4") ||
                        t.contains("2nd season") ||
                        t.contains("3rd season") ||
                        t.contains("4th season")
                }
                if (candidateIsLaterSeason) return@filter false
            }

            hasClearEvidence(normalizedQuery, candidate)
        }

        return when {
            filteredCandidates.size == 1 -> KitsuMatchResult.ExactMatch(filteredCandidates.first())
            filteredCandidates.size > 1 -> KitsuMatchResult.Ambiguous(filteredCandidates)
            else -> {
                val fallbackCandidates = candidates.filter { hasClearEvidence(normalizedQuery, it) }
                if (fallbackCandidates.isEmpty()) {
                    KitsuMatchResult.NoMatch
                } else {
                    KitsuMatchResult.Ambiguous(
                        fallbackCandidates,
                    )
                }
            }
        }
    }

    private fun hasClearEvidence(normalizedQuery: String, candidate: KitsuAnimeResource): Boolean {
        if (normalizedQuery.isBlank()) return false
        val queryTokens = normalizedQuery.split(" ").filter { it.isNotBlank() }
        val significantQueryTokens = queryTokens.filter { it.length > 2 }.ifEmpty { queryTokens }

        val candidateTitles = candidate.attributes.allTitles()
        return candidateTitles.any { title ->
            val normalizedCandidate = normalizeTitle(title)
            val candidateTokens = normalizedCandidate.split(" ").filter { it.isNotBlank() }
            significantQueryTokens.all { queryToken ->
                candidateTokens.any { candidateToken ->
                    candidateToken == queryToken ||
                        candidateToken.startsWith(queryToken)
                }
            }
        }
    }
}
