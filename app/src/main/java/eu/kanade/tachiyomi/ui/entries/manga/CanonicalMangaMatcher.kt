package eu.kanade.tachiyomi.ui.entries.manga

import eu.kanade.tachiyomi.metadata.anilist.AnilistMatchingHelper
import eu.kanade.tachiyomi.source.model.SManga
import tachiyomi.domain.entries.manga.model.Manga

/**
 * Conservative canonical manga matching across sources.
 * Never matches works solely by similar/substring titles or anime adaptation IDs,
 * rejects conflicting edition/format markers and contradictory creators, and
 * rejects ambiguous multi-candidate ties.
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
    private val WHITESPACE_REGEX = Regex("""\s+""")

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

    fun creatorsCompatible(target: Manga, candidate: SManga): Boolean {
        val targetCreators = creatorTokens(target.author) + creatorTokens(target.artist)
        val candidateCreators = creatorTokens(candidate.author) + creatorTokens(candidate.artist)
        return creatorsCompatible(targetCreators, candidateCreators)
    }

    private fun creatorsCompatible(targetCreators: Set<String>, candidateCreators: Set<String>): Boolean {
        if (targetCreators.isEmpty() || candidateCreators.isEmpty()) return true
        return targetCreators.any { t ->
            candidateCreators.any { c ->
                t == c ||
                    // Handle "First Last" vs "Last First" same-word-set formatting only when multi-word
                    (t.split(' ').size >= 2 && t.split(' ').toSet() == c.split(' ').toSet())
            }
        }
    }

    fun editionsCompatible(targetTitle: String, candidateTitle: String): Boolean {
        return editionMarkers(targetTitle) == editionMarkers(candidateTitle)
    }

    fun verifyDetailsCompatible(target: Manga, details: SManga, verifiedAliases: List<String> = emptyList()): Boolean {
        if (!creatorsCompatible(target, details)) return false
        if (details.title.isNotBlank()) {
            val allAliases = (listOf(target.title) + verifiedAliases).filter { it.isNotBlank() }.distinct()
            val normalizedDetailTitle = normalizeTitle(details.title)
            val strippedDetailTitle = normalizeTitle(details.title.replace(TRAILING_BRACKET_LANG_OR_TAG, ""))
            val matchesAlias = allAliases.any { alias ->
                val normAlias = normalizeTitle(alias)
                (normAlias == normalizedDetailTitle || normAlias == strippedDetailTitle) &&
                    editionsCompatible(alias, details.title)
            }
            if (!matchesAlias) return false
        }
        return true
    }

    fun matchProvider(
        target: Manga,
        candidates: List<SManga>,
        verifiedAliases: List<String> = emptyList(),
    ): SManga? {
        val uniqueCandidates = candidates
            .filter { it.url.isNotBlank() && it.title.isNotBlank() }
            .distinctBy { it.url }
        if (uniqueCandidates.isEmpty()) return null

        val primaryNorm = normalizeTitle(target.title)
        if (primaryNorm.isBlank()) return null
        val verifiedNorms = verifiedAliases
            .map { it to normalizeTitle(it) }
            .filter { it.second.isNotBlank() }

        val targetCreators = creatorTokens(target.author) + creatorTokens(target.artist)
        val scored = uniqueCandidates.mapNotNull { candidate ->
            val candidateNorm = normalizeTitle(candidate.title)
            val candidateBracketStripped = normalizeTitle(candidate.title.replace(TRAILING_BRACKET_LANG_OR_TAG, ""))

            val exactPrimary = candidateNorm == primaryNorm && editionsCompatible(target.title, candidate.title)
            val bracketPrimary = !exactPrimary &&
                candidateBracketStripped == primaryNorm &&
                editionsCompatible(target.title, candidate.title)
            val exactVerifiedAlias = !exactPrimary && !bracketPrimary && verifiedNorms.any { (rawAlias, normAlias) ->
                (candidateNorm == normAlias || candidateBracketStripped == normAlias) &&
                    editionsCompatible(rawAlias, candidate.title)
            }

            if (!exactPrimary && !bracketPrimary && !exactVerifiedAlias) {
                return@mapNotNull null
            }

            var score = when {
                exactPrimary -> 100
                bracketPrimary -> 80
                else -> 60
            }

            val candidateCreators = creatorTokens(candidate.author) + creatorTokens(candidate.artist)
            if (!creatorsCompatible(targetCreators, candidateCreators)) return@mapNotNull null
            if (targetCreators.isNotEmpty() && candidateCreators.isNotEmpty()) {
                score += 40
            }

            candidate to score
        }

        if (scored.isEmpty()) return null
        if (scored.size == 1) return scored[0].first

        val sorted = scored.sortedByDescending { it.second }
        return if (sorted[0].second > sorted[1].second) sorted[0].first else null
    }
}
