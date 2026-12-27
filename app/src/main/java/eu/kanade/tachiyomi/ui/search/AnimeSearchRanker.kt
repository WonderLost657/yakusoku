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

package eu.kanade.tachiyomi.ui.search

import eu.kanade.tachiyomi.ui.home.HomeMediaItem
import java.text.Normalizer
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Deterministic local relevance ranker and filter for anime search.
 *
 * Ranking Hierarchy:
 * 1. Exact canonical-title match
 * 2. Exact alternate-title match
 * 3. Canonical-title prefix match
 * 4. Alternate-title prefix match
 * 5. Strong title-token match
 * 6. High-confidence fuzzy match (for minor spelling mistakes)
 *
 * Items with NO meaningful relationship (Tier 7) are filtered out completely.
 */
class AnimeSearchRanker {

    enum class MatchTier(val priority: Int) {
        EXACT_CANONICAL(1),
        EXACT_ALTERNATE(2),
        CANONICAL_PREFIX(3),
        ALTERNATE_PREFIX(4),
        STRONG_TOKEN(5),
        HIGH_CONFIDENCE_FUZZY(6),
        NO_MATCH(7),
    }

    data class ScoredCandidate(
        val item: HomeMediaItem,
        val tier: MatchTier,
        val matchedText: String,
        val tierScore: Double,
        val formatScore: Double,
        val qualityScore: Double,
    ) : Comparable<ScoredCandidate> {

        override fun compareTo(other: ScoredCandidate): Int {
            // 1. Tier Priority (1 is highest/best, 7 is no match)
            val tierCmp = this.tier.priority.compareTo(other.tier.priority)
            if (tierCmp != 0) return tierCmp

            // 2. Format priority (TV Series > Movie > OVA > Special)
            // Within the same match tier (e.g. prefix matches or token matches),
            // primary TV series outranks side-story movies and specials.
            val formatCmp = other.formatScore.compareTo(this.formatScore)
            if (formatCmp != 0) return formatCmp

            // 3. Intra-tier score (higher is better)
            val scoreCmp = other.tierScore.compareTo(this.tierScore)
            if (scoreCmp != 0) return scoreCmp

            // 4. Primary streaming source bonus (AnimeKai / AniDB before AniList-only)
            val primaryThis = if (this.item.id.startsWith("animekai_") || this.item.id.startsWith("anidb_")) 1 else 0
            val primaryOther = if (other.item.id.startsWith("animekai_") || other.item.id.startsWith("anidb_")) 1 else 0
            val primaryCmp = primaryOther.compareTo(primaryThis)
            if (primaryCmp != 0) return primaryCmp

            // 5. Supporting quality score
            val qualityCmp = other.qualityScore.compareTo(this.qualityScore)
            if (qualityCmp != 0) return qualityCmp

            // 6. Deterministic alphabetical title comparison
            val titleCmp = this.item.title.compareTo(other.item.title, ignoreCase = true)
            if (titleCmp != 0) return titleCmp

            // 7. Deterministic ID comparison
            return this.item.id.compareTo(other.item.id)
        }
    }

    companion object {
        // Minimum query length for fuzzy matching to avoid false positives on short queries
        const val MIN_FUZZY_QUERY_LENGTH = 4

        // Minimum length before applying ou->o / uu->u romanization folding
        private const val MIN_ROMANIZATION_FOLD_LEN = 3

        // Common stopwords / particles in English and Japanese romaji titles
        val STOP_WORDS = setOf(
            "the", "a", "an", "of", "in", "on", "at", "to", "for", "with",
            "feat", "featuring", "and", "or", "is",
            // Japanese particles
            "no", "wa", "ga", "wo", "de", "ni", "to", "mo", "ya", "ka",
        )

        // Semantic synonym mappings for common Japanese / English anime terms
        private val COMMON_SYNONYMS = mapOf(
            "alchemist" to listOf("renkin", "renkinjutsushi", "alchemy"),
            "alchemy" to listOf("renkin", "renkinjutsushi", "alchemist"),
            "titan" to listOf("kyojin"),
            "kyojin" to listOf("titan"),
            "shingeki" to listOf("attack"),
            "hero" to listOf("yuusha", "hero"),
            "demon" to listOf("akuma", "kimetsu", "oni"),
            "slayer" to listOf("yaiba"),
        )
    }

    private fun foldLatinDiacritics(text: String): String {
        if (text.none { it.code in 0x00C0..0x024F || it.code in 0x0300..0x036F || it.code in 0x1E00..0x1EFF }) {
            return text
        }
        val nfkd = Normalizer.normalize(text, Normalizer.Form.NFKD)
        val stripped = buildString(nfkd.length) {
            var lastWasLatin = false
            for (ch in nfkd) {
                val type = Character.getType(ch)
                if (type == Character.NON_SPACING_MARK.toInt() ||
                    type == Character.COMBINING_SPACING_MARK.toInt()
                ) {
                    if (!lastWasLatin) append(ch)
                } else {
                    lastWasLatin = ch in 'A'..'Z' || ch in 'a'..'z'
                    append(ch)
                }
            }
        }
        return Normalizer.normalize(stripped, Normalizer.Form.NFC)
    }

    private fun foldRomanization(text: String): String {
        if (!text.contains("ou") && !text.contains("uu")) return text
        return text.replace("ou", "o").replace("uu", "u")
    }

    private fun matchesExactRomanized(a: String, b: String): Boolean {
        if (a.isEmpty() || b.isEmpty()) return false
        if (a == b) return true
        return a.length >= MIN_ROMANIZATION_FOLD_LEN &&
            b.length >= MIN_ROMANIZATION_FOLD_LEN &&
            foldRomanization(a) == foldRomanization(b)
    }

    private fun matchesPrefixRomanized(prefix: String, target: String): Boolean {
        if (prefix.isEmpty() || target.isEmpty()) return false
        if (target.startsWith(prefix)) return true
        return prefix.length >= MIN_ROMANIZATION_FOLD_LEN &&
            target.length >= MIN_ROMANIZATION_FOLD_LEN &&
            foldRomanization(target).startsWith(foldRomanization(prefix))
    }

    fun normalizeCompact(text: String): String {
        return foldLatinDiacritics(text).lowercase().replace(Regex("[^\\p{L}\\p{N}]"), "")
    }

    fun tokenize(text: String): List<String> {
        return foldLatinDiacritics(text).lowercase()
            .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
            .trim()
            .split(Regex("\\s+"))
            .filter { it.isNotEmpty() }
    }

    fun evaluate(query: String, item: HomeMediaItem): ScoredCandidate {
        val qCompact = normalizeCompact(query)
        if (qCompact.isEmpty()) {
            return ScoredCandidate(item, MatchTier.NO_MATCH, "", 0.0, 0.0, 0.0)
        }

        val qTokens = tokenize(query)
        val canonicalCompact = normalizeCompact(item.title)
        val canonicalTokens = tokenize(item.title)

        val altTitles = item.alternateTitles.filter { it.isNotBlank() }

        val formatScore = getFormatScore(item.format)
        val qualityScore = getQualityScore(item.score)

        // 1. Exact Canonical Match
        if (matchesExactRomanized(canonicalCompact, qCompact)) {
            return ScoredCandidate(item, MatchTier.EXACT_CANONICAL, item.title, 1.0, formatScore, qualityScore)
        }

        // 2. Exact Alternate Match
        for (alt in altTitles) {
            if (matchesExactRomanized(normalizeCompact(alt), qCompact)) {
                return ScoredCandidate(item, MatchTier.EXACT_ALTERNATE, alt, 1.0, formatScore, qualityScore)
            }
        }

        // 3. Canonical Prefix Match
        if (matchesPrefixRomanized(qCompact, canonicalCompact) || isWordPrefix(qTokens, canonicalTokens)) {
            val lengthRatio = qCompact.length.toDouble() / max(canonicalCompact.length, 1).toDouble()
            return ScoredCandidate(item, MatchTier.CANONICAL_PREFIX, item.title, lengthRatio, formatScore, qualityScore)
        }

        // 4. Alternate Prefix Match
        for (alt in altTitles) {
            val altCompact = normalizeCompact(alt)
            val altTokens = tokenize(alt)
            if (matchesPrefixRomanized(qCompact, altCompact) || isWordPrefix(qTokens, altTokens)) {
                val lengthRatio = qCompact.length.toDouble() / max(altCompact.length, 1).toDouble()
                return ScoredCandidate(item, MatchTier.ALTERNATE_PREFIX, alt, lengthRatio, formatScore, qualityScore)
            }
        }

        // 5. Strong Title-Token Match
        val canonicalTokenScore = computeTokenMatchScore(qTokens, canonicalTokens)
        if (canonicalTokenScore > 0.0) {
            return ScoredCandidate(
                item,
                MatchTier.STRONG_TOKEN,
                item.title,
                canonicalTokenScore,
                formatScore,
                qualityScore,
            )
        }

        for (alt in altTitles) {
            val altTokens = tokenize(alt)
            val altTokenScore = computeTokenMatchScore(qTokens, altTokens)
            if (altTokenScore > 0.0) {
                return ScoredCandidate(
                    item,
                    MatchTier.STRONG_TOKEN,
                    alt,
                    altTokenScore * 0.95,
                    formatScore,
                    qualityScore,
                )
            }
        }

        // 6. High-Confidence Fuzzy Match
        if (qCompact.length >= MIN_FUZZY_QUERY_LENGTH) {
            // Check full title similarity
            val titleSim = computeSimilarity(qCompact, canonicalCompact)
            if (titleSim >= 0.75) {
                return ScoredCandidate(
                    item,
                    MatchTier.HIGH_CONFIDENCE_FUZZY,
                    item.title,
                    titleSim,
                    formatScore,
                    qualityScore,
                )
            }

            // Check single-token queries against individual title/alternate words
            if (qTokens.size == 1) {
                val singleQuery = qTokens[0]
                for (targetToken in canonicalTokens) {
                    val sim = computeSimilarity(singleQuery, targetToken)
                    if (sim >= 0.80) {
                        return ScoredCandidate(
                            item,
                            MatchTier.HIGH_CONFIDENCE_FUZZY,
                            item.title,
                            sim * 0.9,
                            formatScore,
                            qualityScore,
                        )
                    }
                }

                for (alt in altTitles) {
                    for (targetToken in tokenize(alt)) {
                        val sim = computeSimilarity(singleQuery, targetToken)
                        if (sim >= 0.80) {
                            return ScoredCandidate(
                                item,
                                MatchTier.HIGH_CONFIDENCE_FUZZY,
                                alt,
                                sim * 0.85,
                                formatScore,
                                qualityScore,
                            )
                        }
                    }
                }
            } else {
                // Multi-word query with minor typos across tokens
                val substantive = if (qTokens.any {
                        it !in STOP_WORDS
                    }
                ) {
                    qTokens.filter { it !in STOP_WORDS }
                } else {
                    qTokens
                }
                val multiWordSim = computeMultiWordFuzzy(substantive, canonicalTokens)
                if (multiWordSim >= 0.75) {
                    return ScoredCandidate(
                        item,
                        MatchTier.HIGH_CONFIDENCE_FUZZY,
                        item.title,
                        multiWordSim,
                        formatScore,
                        qualityScore,
                    )
                }

                var bestAltSim = 0.0
                var bestAlt = ""
                for (alt in altTitles) {
                    val altSim = computeMultiWordFuzzy(substantive, tokenize(alt))
                    if (altSim >= 0.75 && altSim > bestAltSim) {
                        bestAltSim = altSim
                        bestAlt = alt
                    }
                }
                if (bestAltSim >= 0.75) {
                    return ScoredCandidate(
                        item,
                        MatchTier.HIGH_CONFIDENCE_FUZZY,
                        bestAlt,
                        bestAltSim * 0.95,
                        formatScore,
                        qualityScore,
                    )
                }
            }
        }

        // 7. No Match
        return ScoredCandidate(item, MatchTier.NO_MATCH, "", 0.0, formatScore, qualityScore)
    }

    fun rankAndFilter(query: String, candidates: List<HomeMediaItem>): List<HomeMediaItem> {
        val trimmedQuery = query.trim()
        if (trimmedQuery.isBlank()) {
            return candidates
        }

        return candidates
            .map { evaluate(trimmedQuery, it) }
            .filter { it.tier != MatchTier.NO_MATCH }
            .sorted()
            .map { it.item }
    }

    private fun isWordPrefix(queryTokens: List<String>, targetTokens: List<String>): Boolean {
        if (queryTokens.isEmpty() || targetTokens.size < queryTokens.size) return false
        for (i in queryTokens.indices) {
            if (i == queryTokens.size - 1) {
                if (!matchesPrefixRomanized(queryTokens[i], targetTokens[i])) return false
            } else {
                if (!matchesExactRomanized(queryTokens[i], targetTokens[i])) return false
            }
        }
        return true
    }

    private fun computeTokenMatchScore(queryTokens: List<String>, targetTokens: List<String>): Double {
        if (queryTokens.isEmpty() || targetTokens.isEmpty()) return 0.0

        // Substantive query tokens (excluding stop-words/particles unless query contains only stop words)
        val substantiveQueryTokens = if (queryTokens.any { it !in STOP_WORDS }) {
            queryTokens.filter { it !in STOP_WORDS }
        } else {
            queryTokens
        }

        var matchedCount = 0
        var directMatchCount = 0
        var lastTargetIndex = -1
        var inOrderCount = 0

        for (q in substantiveQueryTokens) {
            val synonyms = COMMON_SYNONYMS[q].orEmpty()
            // Check direct match first
            var targetIdx = targetTokens.indexOfFirst { t ->
                matchesExactRomanized(t, q) || (matchesPrefixRomanized(q, t) && q.length >= 3)
            }
            val isDirect = targetIdx != -1

            if (!isDirect) {
                // Check synonym match
                targetIdx = targetTokens.indexOfFirst { t ->
                    synonyms.any { s -> t == s || t.contains(s) }
                }
            }

            if (targetIdx != -1) {
                matchedCount++
                if (isDirect) directMatchCount++
                if (targetIdx > lastTargetIndex) {
                    inOrderCount++
                }
                lastTargetIndex = targetIdx
            }
        }

        if (matchedCount < substantiveQueryTokens.size) return 0.0

        val coverage = substantiveQueryTokens.size.toDouble() / targetTokens.size.toDouble()
        val directRatio = directMatchCount.toDouble() / substantiveQueryTokens.size.toDouble()
        val orderBonus = if (inOrderCount == substantiveQueryTokens.size) 0.15 else 0.0

        // Direct token matches score significantly higher (0.50 base) than synonym matches
        return (0.50 * directRatio + 0.35 * coverage + orderBonus).coerceIn(0.1, 1.0)
    }

    fun computeSimilarity(s1: String, s2: String): Double {
        val maxLen = max(s1.length, s2.length)
        if (maxLen == 0) return 1.0
        val dist = damerauLevenshteinDistance(s1, s2)

        val maxAllowedDistance = when {
            maxLen <= 3 -> 0
            maxLen in 4..6 -> 1
            maxLen in 7..10 -> 2
            else -> 3
        }

        if (dist > maxAllowedDistance) return 0.0
        return 1.0 - (dist.toDouble() / maxLen.toDouble())
    }

    private fun computeMultiWordFuzzy(queryTokens: List<String>, targetTokens: List<String>): Double {
        if (queryTokens.isEmpty() || targetTokens.size < queryTokens.size) return 0.0
        var totalSim = 0.0

        for (i in queryTokens.indices) {
            val q = queryTokens[i]
            val bestWordSim = targetTokens.maxOfOrNull { computeSimilarity(q, it) } ?: 0.0
            if (bestWordSim < 0.70) return 0.0
            totalSim += bestWordSim
        }

        return totalSim / queryTokens.size.toDouble()
    }

    fun damerauLevenshteinDistance(s1: String, s2: String): Int {
        val len1 = s1.length
        val len2 = s2.length
        if (len1 == 0) return len2
        if (len2 == 0) return len1

        val d = Array(len1 + 1) { IntArray(len2 + 1) }

        for (i in 0..len1) d[i][0] = i
        for (j in 0..len2) d[0][j] = j

        for (i in 1..len1) {
            for (j in 1..len2) {
                val cost = if (s1[i - 1] == s2[j - 1]) 0 else 1
                d[i][j] = minOf(
                    d[i - 1][j] + 1, // deletion
                    d[i][j - 1] + 1, // insertion
                    d[i - 1][j - 1] + cost, // substitution
                )
                // Transposition
                if (i > 1 && j > 1 && s1[i - 1] == s2[j - 2] && s1[i - 2] == s2[j - 1]) {
                    d[i][j] = min(d[i][j], d[i - 2][j - 2] + 1)
                }
            }
        }
        return d[len1][len2]
    }

    private fun getFormatScore(format: String?): Double {
        if (format == null) return 0.85
        val upper = format.uppercase()
        return when {
            upper.contains("TV") -> 1.0
            upper.contains("MOVIE") -> 0.80
            upper.contains("OVA") || upper.contains("ONA") -> 0.70
            upper.contains("SPECIAL") -> 0.60
            upper.contains("MUSIC") -> 0.40
            else -> 0.85
        }
    }

    private fun getQualityScore(scoreStr: String?): Double {
        if (scoreStr.isNullOrBlank()) return 0.50
        val clean = scoreStr.replace("%", "").trim()
        val num = clean.toDoubleOrNull() ?: return 0.50
        return if (num in 0.0..10.0) {
            num / 10.0
        } else if (num in 0.0..100.0) {
            num / 100.0
        } else {
            0.50
        }
    }

    fun getSeasonIdentityKey(title: String): String? {
        return AnimeSeriesGrouper.getSeasonIdentityKey(title)
    }
}
