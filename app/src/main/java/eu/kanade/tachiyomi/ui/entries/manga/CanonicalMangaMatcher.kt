package eu.kanade.tachiyomi.ui.entries.manga

import eu.kanade.tachiyomi.metadata.anilist.AnilistMatchingHelper
import eu.kanade.tachiyomi.source.model.SManga
import tachiyomi.domain.entries.manga.model.Manga

internal sealed interface MangaMatchOutcome {
    data class Matched(val candidate: SManga, val score: Int) : MangaMatchOutcome
    data class Ambiguous(val candidates: List<SManga>) : MangaMatchOutcome
    data class NotFound(val candidates: List<SManga>) : MangaMatchOutcome
}

/**
 * Conservative canonical manga matching across sources.
 * Preserves exact-title/alias precedence, rejects conflicting edition/format markers
 * and contradictory creators, supports safe stem-prefix similarity and concatenated/reversed
 * romanized creator matching, and surfaces structured outcomes for manual picker fallback.
 */
internal object CanonicalMangaMatcher {

    private val EDITION_OR_FORMAT_TOKENS = setOf(
        "novel",
        "light novel",
        "web novel",
        "ln",
        "wn",
        "colored",
        "official colored",
        "full color",
        "digital colored",
        "anthology",
        "spinoff",
        "spin off",
        "doujinshi",
        "fanbook",
        "guidebook",
        "artbook",
        "oneshot",
        "one shot",
        "pilot",
        "raw",
    )

    private val editionPatterns = EDITION_OR_FORMAT_TOKENS.associateWith { Regex("""\b${Regex.escape(it)}\b""") }
    private val TRAILING_BRACKET_LANG_OR_TAG = Regex("""\s*[\(\[][A-Za-z0-9\s\-_]{1,20}[\)\]]\s*$""")
    private val CREATOR_SPLIT_REGEX = Regex("""[,;/&\u3001]""")
    private val POSSESSIVE_REGEX = Regex("""['\u2019]s\b""", RegexOption.IGNORE_CASE)
    private val WHITESPACE_REGEX = Regex("""\s+""")

    private const val MIN_COMPACT_CREATOR_LEN = 4
    private const val MIN_STEM_PREFIX_LEN = 4
    private const val MIN_STEM_PREFIX_RATIO = 0.62f
    private const val MIN_MATCHED_STEMS = 2
    private const val MIN_STEM_OVERLAP = 0.55f
    private const val MIN_STEM_OVERLAP_WITH_CREATOR = 0.45f
    private const val STEM_SCORE_BASE = 30
    private const val STEM_SCORE_MAX = 55
    private const val STEM_AMBIGUITY_MARGIN = 10

    private data class ScoredCandidate(
        val candidate: SManga,
        val score: Int,
        val isExact: Boolean,
        val hasCreatorMatch: Boolean,
    )

    fun normalizeTitle(title: String): String {
        return AnilistMatchingHelper.normalizeTitle(title)
    }

    private fun editionMarkers(title: String): Set<String> {
        val norm = normalizeTitle(title)
        if (norm.isBlank()) return emptySet()
        return editionPatterns.filterValues { it.containsMatchIn(norm) }.keys
    }

    private fun creatorTokens(raw: String?): Set<String> {
        if (raw.isNullOrBlank()) return emptySet()
        return raw.split(CREATOR_SPLIT_REGEX)
            .map { normalizeTitle(it).replace(WHITESPACE_REGEX, " ").trim() }
            .filter { it.isNotBlank() }
            .toSet()
    }

    private fun singleCreatorMatches(t: String, c: String): Boolean {
        if (t == c) return true
        val tParts = t.split(' ').filter { it.isNotBlank() }
        val cParts = c.split(' ').filter { it.isNotBlank() }
        if (tParts.size >= 2 && tParts.toSet() == cParts.toSet()) return true
        val tCompact = tParts.joinToString("")
        val cCompact = cParts.joinToString("")
        if (tCompact.length >= MIN_COMPACT_CREATOR_LEN && cCompact.length >= MIN_COMPACT_CREATOR_LEN) {
            if (tCompact == cCompact) return true
            if (tParts.size >= 2 && tParts.reversed().joinToString("") == cCompact) return true
            if (cParts.size >= 2 && cParts.reversed().joinToString("") == tCompact) return true
        }
        return false
    }

    fun creatorsCompatible(target: Manga, candidate: SManga): Boolean {
        val targetCreators = creatorTokens(target.author) + creatorTokens(target.artist)
        val candidateCreators = creatorTokens(candidate.author) + creatorTokens(candidate.artist)
        return creatorsCompatible(targetCreators, candidateCreators)
    }

    private fun creatorsCompatible(targetCreators: Set<String>, candidateCreators: Set<String>): Boolean {
        if (targetCreators.isEmpty() || candidateCreators.isEmpty()) return true
        return targetCreators.any { t ->
            candidateCreators.any { c -> singleCreatorMatches(t, c) }
        }
    }

    private fun hasVerifiedCreatorMatch(targetCreators: Set<String>, candidateCreators: Set<String>): Boolean {
        if (targetCreators.isEmpty() || candidateCreators.isEmpty()) return false
        return creatorsCompatible(targetCreators, candidateCreators)
    }

    fun editionsCompatible(targetTitle: String, candidateTitle: String): Boolean {
        return editionMarkers(targetTitle) == editionMarkers(candidateTitle)
    }

    private fun distinctiveTokens(title: String): List<String> {
        val withoutPossessive = title.replace(POSSESSIVE_REGEX, "")
        val stripped = withoutPossessive.replace(TRAILING_BRACKET_LANG_OR_TAG, "")
        return normalizeTitle(stripped)
            .split(' ')
            .filter { it.isNotBlank() && it !in MangaSourceSearchQueries.STOPWORDS }
            .distinct()
    }

    private fun stemsMatch(a: String, b: String): Boolean {
        if (a == b) return true
        val minLen = minOf(a.length, b.length)
        if (minLen < MIN_STEM_PREFIX_LEN) return false
        val prefixLen = a.commonPrefixWith(b).length
        return prefixLen >= MIN_STEM_PREFIX_LEN && prefixLen.toFloat() / minLen.toFloat() >= MIN_STEM_PREFIX_RATIO
    }

    /**
     * Returns a stem similarity score in [STEM_SCORE_BASE, STEM_SCORE_MAX] when the two titles
     * pass safe overlap thresholds, or null otherwise.
     */
    private fun computeStemScore(
        referenceTokens: List<String>,
        candidateTokens: List<String>,
        hasCreatorMatch: Boolean,
    ): Int? {
        if (referenceTokens.size < MIN_MATCHED_STEMS || candidateTokens.size < MIN_MATCHED_STEMS) return null
        val usedCandidateIndices = BooleanArray(candidateTokens.size)
        var matched = 0
        for (refToken in referenceTokens) {
            for (i in candidateTokens.indices) {
                if (!usedCandidateIndices[i] && stemsMatch(refToken, candidateTokens[i])) {
                    usedCandidateIndices[i] = true
                    matched++
                    break
                }
            }
        }
        if (matched < MIN_MATCHED_STEMS) return null
        val shorterSize = minOf(referenceTokens.size, candidateTokens.size)
        val overlap = matched.toFloat() / shorterSize.toFloat()
        val threshold = if (hasCreatorMatch) MIN_STEM_OVERLAP_WITH_CREATOR else MIN_STEM_OVERLAP
        if (overlap < threshold) return null
        return (STEM_SCORE_BASE + (overlap * (STEM_SCORE_MAX - STEM_SCORE_BASE)).toInt())
            .coerceIn(STEM_SCORE_BASE, STEM_SCORE_MAX)
    }

    fun verifyDetailsCompatible(target: Manga, details: SManga, verifiedAliases: List<String> = emptyList()): Boolean {
        val targetCreators = creatorTokens(target.author) + creatorTokens(target.artist)
        val detailCreators = creatorTokens(details.author) + creatorTokens(details.artist)
        if (!creatorsCompatible(targetCreators, detailCreators)) return false

        if (details.title.isNotBlank()) {
            val allAliases = (listOf(target.title) + verifiedAliases).filter { it.isNotBlank() }.distinct()
            val normalizedDetailTitle = normalizeTitle(details.title)
            val strippedDetailTitle = normalizeTitle(details.title.replace(TRAILING_BRACKET_LANG_OR_TAG, ""))
            val matchesExactAlias = allAliases.any { alias ->
                val normAlias = normalizeTitle(alias)
                (normAlias == normalizedDetailTitle || normAlias == strippedDetailTitle) &&
                    editionsCompatible(alias, details.title)
            }
            if (!matchesExactAlias) {
                if (!editionsCompatible(target.title, details.title)) return false
                val hasCreatorMatch = hasVerifiedCreatorMatch(targetCreators, detailCreators)
                val detailTokens = distinctiveTokens(details.title)
                val matchesStemAlias = allAliases.any { alias ->
                    editionsCompatible(alias, details.title) &&
                        computeStemScore(distinctiveTokens(alias), detailTokens, hasCreatorMatch) != null
                }
                if (!matchesStemAlias) return false
            }
        }
        return true
    }

    fun matchProviderOutcome(
        target: Manga,
        candidates: List<SManga>,
        verifiedAliases: List<String> = emptyList(),
    ): MangaMatchOutcome {
        val uniqueCandidates = candidates
            .filter { it.url.isNotBlank() && it.title.isNotBlank() }
            .distinctBy { it.url }
        if (uniqueCandidates.isEmpty()) return MangaMatchOutcome.NotFound(emptyList())

        val primaryNorm = normalizeTitle(target.title)
        if (primaryNorm.isBlank()) return MangaMatchOutcome.NotFound(uniqueCandidates)

        val verifiedNorms = verifiedAliases
            .map { it to normalizeTitle(it) }
            .filter { it.second.isNotBlank() }
        val aliasTokens = (listOf(target.title) + verifiedAliases)
            .filter { it.isNotBlank() }
            .distinct()
            .map { it to distinctiveTokens(it) }

        val targetCreators = creatorTokens(target.author) + creatorTokens(target.artist)
        val scored = uniqueCandidates.mapNotNull { candidate ->
            val candidateCreators = creatorTokens(candidate.author) + creatorTokens(candidate.artist)
            if (!creatorsCompatible(targetCreators, candidateCreators)) return@mapNotNull null
            val hasCreatorMatch = hasVerifiedCreatorMatch(targetCreators, candidateCreators)

            val candidateNorm = normalizeTitle(candidate.title)
            val candidateBracketStripped = normalizeTitle(candidate.title.replace(TRAILING_BRACKET_LANG_OR_TAG, ""))

            val exactPrimary = candidateNorm == primaryNorm && editionsCompatible(target.title, candidate.title)
            val bracketPrimary = !exactPrimary &&
                candidateBracketStripped == primaryNorm &&
                editionsCompatible(target.title, candidate.title)
            val exactVerifiedAlias = !exactPrimary &&
                !bracketPrimary &&
                verifiedNorms.any { (rawAlias, normAlias) ->
                    (candidateNorm == normAlias || candidateBracketStripped == normAlias) &&
                        editionsCompatible(rawAlias, candidate.title)
                }

            if (exactPrimary || bracketPrimary || exactVerifiedAlias) {
                var score = when {
                    exactPrimary -> 100
                    bracketPrimary -> 80
                    else -> 60
                }
                if (hasCreatorMatch) {
                    score += 40
                }
                return@mapNotNull ScoredCandidate(
                    candidate = candidate,
                    score = score,
                    isExact = true,
                    hasCreatorMatch = hasCreatorMatch,
                )
            }

            // Lower-priority safe token/stem similarity tier (must pass target edition safety).
            if (!editionsCompatible(target.title, candidate.title)) return@mapNotNull null
            val candidateTokens = distinctiveTokens(candidate.title)
            val bestStem = aliasTokens.mapNotNull { (rawAlias, refTokens) ->
                if (!editionsCompatible(rawAlias, candidate.title)) return@mapNotNull null
                computeStemScore(refTokens, candidateTokens, hasCreatorMatch)
            }.maxOrNull() ?: return@mapNotNull null

            val totalScore = if (hasCreatorMatch) bestStem + 40 else bestStem
            ScoredCandidate(
                candidate = candidate,
                score = totalScore,
                isExact = false,
                hasCreatorMatch = hasCreatorMatch,
            )
        }

        if (scored.isEmpty()) return MangaMatchOutcome.NotFound(uniqueCandidates)
        if (scored.size == 1) return MangaMatchOutcome.Matched(scored[0].candidate, scored[0].score)

        val sorted = scored.sortedByDescending { it.score }
        val best = sorted[0]
        val runnerUp = sorted[1]
        val unambiguous = if (best.isExact) {
            best.score > runnerUp.score
        } else {
            best.score - runnerUp.score >= STEM_AMBIGUITY_MARGIN ||
                (best.score > runnerUp.score && best.hasCreatorMatch)
        }
        return if (unambiguous) {
            MangaMatchOutcome.Matched(best.candidate, best.score)
        } else {
            MangaMatchOutcome.Ambiguous(sorted.map { it.candidate })
        }
    }

    fun matchProvider(
        target: Manga,
        candidates: List<SManga>,
        verifiedAliases: List<String> = emptyList(),
    ): SManga? {
        return (matchProviderOutcome(target, candidates, verifiedAliases) as? MangaMatchOutcome.Matched)?.candidate
    }
}
