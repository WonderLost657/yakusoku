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
     * An unambiguous, high-confidence match auto-selected based on normalized exact title match.
     */
    data class ExactMatch(val media: AnilistMedia) : AnilistMatchResult()

    /**
     * Multiple candidates found, or candidates that require explicit user confirmation.
     */
    data class Ambiguous(val candidates: List<AnilistMedia>) : AnilistMatchResult()

    /**
     * No candidates found.
     */
    data object NoMatch : AnilistMatchResult()
}

object AnilistMatchingHelper {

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
     * Safely evaluates a list of AniList candidates against a query title.
     *
     * Auto-selects an [AnilistMatchResult.ExactMatch] ONLY when:
     * - Exactly one candidate matches the normalized query title across its known titles
     *   (preferred, English, Romaji, native, or synonyms).
     *
     * In all other cases:
     * - If candidates is empty -> [AnilistMatchResult.NoMatch]
     * - If multiple candidates match or no candidate has an exact normalized title match -> [AnilistMatchResult.Ambiguous]
     */
    fun findBestMatch(queryTitle: String, candidates: List<AnilistMedia>): AnilistMatchResult {
        if (candidates.isEmpty()) {
            return AnilistMatchResult.NoMatch
        }

        val normalizedQuery = normalizeTitle(queryTitle)
        if (normalizedQuery.isBlank()) {
            return AnilistMatchResult.NoMatch
        }

        val exactMatches = candidates.filter { candidate ->
            candidate.allTitles().any { title ->
                normalizeTitle(title) == normalizedQuery
            }
        }

        return when {
            exactMatches.size == 1 -> AnilistMatchResult.ExactMatch(exactMatches.first())
            exactMatches.size > 1 -> AnilistMatchResult.Ambiguous(exactMatches)
            else -> {
                val relevantCandidates = candidates.filter { candidate ->
                    hasClearEvidence(normalizedQuery, candidate)
                }
                if (relevantCandidates.isEmpty()) {
                    AnilistMatchResult.NoMatch
                } else {
                    AnilistMatchResult.Ambiguous(relevantCandidates)
                }
            }
        }
    }

    private fun hasClearEvidence(normalizedQuery: String, candidate: AnilistMedia): Boolean {
        if (normalizedQuery.isBlank()) return false
        val queryTokens = normalizedQuery.split(" ").filter { it.isNotBlank() }
        val significantQueryTokens = queryTokens.filter { it.length > 2 }.ifEmpty { queryTokens }

        return candidate.allTitles().any { title ->
            val normTitle = normalizeTitle(title)
            if (normTitle.isBlank()) return@any false

            // Substring containment in either direction
            if (normTitle.contains(normalizedQuery) || normalizedQuery.contains(normTitle)) {
                return@any true
            }

            // Meaningful token overlap
            val titleTokens = normTitle.split(" ").filter { it.isNotBlank() }.toSet()
            significantQueryTokens.any { it in titleTokens }
        }
    }
}
