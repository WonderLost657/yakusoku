package eu.kanade.tachiyomi.ui.entries.manga

import eu.kanade.tachiyomi.metadata.anilist.AnilistMatchingHelper
import eu.kanade.tachiyomi.metadata.anilist.AnilistMedia
import eu.kanade.tachiyomi.source.model.SManga
import tachiyomi.domain.entries.manga.model.Manga
import java.text.Normalizer
import java.util.Calendar
import kotlin.math.abs

internal data class CanonicalMangaIdentity(
    val englishTitle: String? = null,
    val romajiTitle: String? = null,
    val nativeTitle: String? = null,
    val synonyms: List<String> = emptyList(),
    val startYear: Int? = null,
)

internal fun AnilistMedia.toCanonicalIdentity(): CanonicalMangaIdentity = CanonicalMangaIdentity(
    englishTitle = englishTitle,
    romajiTitle = romajiTitle,
    nativeTitle = nativeTitle,
    synonyms = synonyms,
    startYear = seasonYear ?: startDate?.year,
)

internal fun AnilistMedia.extractAuthorAndArtist(): Pair<String, String> {
    val authors = staff.filter { credit ->
        val role = credit.role.orEmpty()
        role.contains("Story", ignoreCase = true) ||
            role.contains("Original Creator", ignoreCase = true) ||
            role.contains("Original Story", ignoreCase = true)
    }.map { it.name }.filter { it.isNotBlank() }.distinct()
    val artists = staff.filter { credit ->
        credit.role.orEmpty().contains("Art", ignoreCase = true)
    }.map { it.name }.filter { it.isNotBlank() }.distinct()
    return if (authors.isEmpty() && artists.isEmpty()) {
        staff.map { it.name }.filter { it.isNotBlank() }.distinct().joinToString() to ""
    } else {
        authors.joinToString() to artists.joinToString()
    }
}

internal sealed interface MangaMatchOutcome {
    data class Matched(val candidate: SManga, val score: Int) : MangaMatchOutcome
    data class Ambiguous(val candidates: List<SManga>) : MangaMatchOutcome
    data class NotFound(val candidates: List<SManga>) : MangaMatchOutcome
}

/**
 * Conservative canonical manga matching across sources.
 * Preserves exact-title/alias precedence, rejects conflicting edition/format markers,
 * contradictory creators, and contradictory release years, supports NFKD Latin diacritic
 * folding, safe Japanese romanization equivalence, stem-prefix similarity, description
 * alt-title corroboration, and concatenated/reversed/comma-inverted creator matching.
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
    private val NON_COMMA_CREATOR_SPLIT_REGEX = Regex("""[;/&\u3001]""")
    private val COMMA_SPLIT_REGEX = Regex("""[,\uFF0C]""")
    private val CREATOR_ROLE_SUFFIX_REGEX = Regex(
        """\s*[\(\[](?:story|art|artist|author|writer|original\s+story|original\s+creator|original\s+work|original|illustrator|illustration|illustrations|script|character\s+design|story\s*&\s*art|story\s*and\s*art|story\s*/\s*art|art\s*/\s*story|mangaka|creator|supervision|composition|scenario|colorist|coloring|lettering|assistant|editor|adaptation|line\s+art|backgrounds?)(?:\s*[,/&]\s*(?:story|art|artist|author|writer|original|illustrator|illustration|script|creator|character\s+design))*[\)\]]""",
        RegexOption.IGNORE_CASE,
    )
    private val POSSESSIVE_REGEX = Regex("""['\u2019]s\b""", RegexOption.IGNORE_CASE)
    private val WHITESPACE_REGEX = Regex("""\s+""")
    private val PAREN_YEAR_REGEX = Regex("""[\(\[]\s*((?:19|20)\d{2})\s*[\)\]]""")
    private val LABELED_YEAR_REGEX = Regex(
        """\b(?:released|release\s*date|year|published|pub\.?|serialization|serialized|start\s*year|first\s*published)\s*[:\-–—]?\s*(?:[A-Za-z]+\s+\d{1,2},?\s+)?((?:19|20)\d{2})\b""",
        RegexOption.IGNORE_CASE,
    )
    private val ALT_TITLE_LABEL_PREFIX = Regex(
        """^(?:alt(?:ernative)?(?:\s+titles?|\s+names?)?|aliases?|also\s+known\s+as|aka|associated\s+names?|other\s+(?:titles?|names?)|synonyms?|original\s+title|native\s*(?:title)?|japanese\s*(?:title)?|korean\s*(?:title)?|chinese\s*(?:title)?|english\s*(?:title)?|romaji\s*(?:title)?)\s*[:\-–—]\s*(.+)$""",
        RegexOption.IGNORE_CASE,
    )
    private val ALT_TITLE_HEADER_ONLY = Regex(
        """^(?:alt(?:ernative)?(?:\s+titles?|\s+names?)?|aliases?|also\s+known\s+as|associated\s+names?|other\s+(?:titles?|names?)|synonyms?)\s*[:\-–—]?\s*$""",
        RegexOption.IGNORE_CASE,
    )
    private val ALT_TITLE_SEGMENT_SPLIT = Regex("""[;|/\n]+""")

    private const val MIN_VALID_YEAR = 1950
    private val MAX_VALID_YEAR = Calendar.getInstance().get(Calendar.YEAR) + 1
    private const val YEAR_TOLERANCE = 1
    private const val YEAR_EXACT_BONUS = 25
    private const val CREATOR_MATCH_BONUS = 40
    private const val MIN_ROMANIZATION_FOLD_LEN = 3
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

    private fun foldRomanization(norm: String): String {
        if (!norm.contains("ou") && !norm.contains("uu")) return norm
        return norm.replace("ou", "o").replace("uu", "u")
    }

    private fun titlesMatchExact(normA: String, normB: String): Boolean {
        if (normA.isBlank() || normB.isBlank()) return false
        if (normA == normB) return true
        return normA.length >= MIN_ROMANIZATION_FOLD_LEN &&
            normB.length >= MIN_ROMANIZATION_FOLD_LEN &&
            foldRomanization(normA) == foldRomanization(normB)
    }

    fun normalizeTitle(title: String): String {
        return AnilistMatchingHelper.normalizeTitle(foldLatinDiacritics(title))
    }

    private fun editionMarkers(title: String): Set<String> {
        val norm = normalizeTitle(title)
        if (norm.isBlank()) return emptySet()
        return editionPatterns.filterValues { it.containsMatchIn(norm) }.keys
    }

    private fun creatorTokens(raw: String?): Set<String> {
        if (raw.isNullOrBlank()) return emptySet()
        val stripped = raw.replace(CREATOR_ROLE_SUFFIX_REGEX, " ")
        val tokens = mutableSetOf<String>()
        for (chunk in stripped.split(NON_COMMA_CREATOR_SPLIT_REGEX)) {
            val commaParts = chunk.split(COMMA_SPLIT_REGEX)
                .map { normalizeTitle(it).replace(WHITESPACE_REGEX, " ").trim() }
                .filter { it.isNotBlank() }
            if (commaParts.isEmpty()) continue
            if (commaParts.size == 2 && commaParts.all { ' ' !in it }) {
                val surname = commaParts[0]
                val given = commaParts[1]
                tokens.add("$surname $given")
                tokens.add("$given $surname")
            } else {
                tokens.addAll(commaParts)
            }
        }
        return tokens
    }

    private fun singleCreatorMatches(t: String, c: String): Boolean {
        if (t == c) return true
        val tFold = foldRomanization(t)
        val cFold = foldRomanization(c)
        if (tFold == cFold) return true
        val tParts = tFold.split(' ').filter { it.isNotBlank() }
        val cParts = cFold.split(' ').filter { it.isNotBlank() }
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

    private fun validYearOrNull(raw: String?): Int? {
        val parsed = raw?.toIntOrNull() ?: return null
        return parsed.takeIf { it in MIN_VALID_YEAR..MAX_VALID_YEAR }
    }

    fun extractCandidateYear(candidate: SManga): Int? {
        PAREN_YEAR_REGEX.find(candidate.title)?.groupValues?.get(1)?.let(::validYearOrNull)?.let { return it }
        val desc = candidate.description ?: return null
        LABELED_YEAR_REGEX.find(desc)?.groupValues?.get(1)?.let(::validYearOrNull)?.let { return it }
        PAREN_YEAR_REGEX.find(desc)?.groupValues?.get(1)?.let(::validYearOrNull)?.let { return it }
        return null
    }

    private fun yearsCompatible(targetYear: Int?, candidateYear: Int?): Boolean {
        if (targetYear == null || candidateYear == null) return true
        return abs(targetYear - candidateYear) <= YEAR_TOLERANCE
    }

    private fun canonicalAliases(
        target: Manga,
        verifiedAliases: List<String>,
        identity: CanonicalMangaIdentity?,
    ): List<String> = buildList {
        target.title.takeIf { it.isNotBlank() }?.let(::add)
        identity?.englishTitle?.takeIf { it.isNotBlank() }?.let(::add)
        identity?.romajiTitle?.takeIf { it.isNotBlank() }?.let(::add)
        identity?.nativeTitle?.takeIf { it.isNotBlank() }?.let(::add)
        identity?.synonyms.orEmpty().filter { it.isNotBlank() }.forEach(::add)
        verifiedAliases.filter { it.isNotBlank() }.forEach(::add)
    }.distinct()

    private fun extractDescriptionAltTitleCandidates(description: String?): List<String> {
        if (description.isNullOrBlank()) return emptyList()
        val result = mutableListOf<String>()
        var inAltSection = false
        for (rawLine in description.lineSequence()) {
            val line = rawLine.trim().trimStart('-', '*', '•', '·').trim()
            if (line.isEmpty()) {
                inAltSection = false
                continue
            }
            val labeled = ALT_TITLE_LABEL_PREFIX.find(line)
            if (labeled != null) {
                val payload = labeled.groupValues[1].trim()
                if (payload.isNotEmpty()) {
                    result.add(payload)
                    payload.split(ALT_TITLE_SEGMENT_SPLIT).forEach { seg ->
                        val s = seg.trim()
                        if (s.isNotEmpty()) result.add(s)
                    }
                    if (payload.contains(',')) {
                        payload.split(',').forEach { seg ->
                            val s = seg.trim()
                            if (s.isNotEmpty()) result.add(s)
                        }
                    }
                }
                inAltSection = false
                continue
            }
            if (ALT_TITLE_HEADER_ONLY.matches(line)) {
                inAltSection = true
                continue
            }
            if (inAltSection) {
                if (line.length <= 160 && !line.contains(". ")) {
                    result.add(line)
                    line.split(ALT_TITLE_SEGMENT_SPLIT).forEach { seg ->
                        val s = seg.trim()
                        if (s.isNotEmpty()) result.add(s)
                    }
                } else {
                    inAltSection = false
                }
                continue
            }
            if (line.length <= 140 && !line.contains(". ")) {
                result.add(line)
                if (line.any { it == ';' || it == '|' || it == '/' }) {
                    line.split(ALT_TITLE_SEGMENT_SPLIT).forEach { seg ->
                        val s = seg.trim()
                        if (s.isNotEmpty()) result.add(s)
                    }
                }
            }
        }
        return result
    }

    private fun matchesDescriptionAltTitle(description: String?, aliases: List<String>): Boolean {
        val segments = extractDescriptionAltTitleCandidates(description)
        if (segments.isEmpty() || aliases.isEmpty()) return false
        val normalizedSegments = segments.map { seg ->
            Triple(
                seg,
                normalizeTitle(seg),
                normalizeTitle(seg.replace(TRAILING_BRACKET_LANG_OR_TAG, "")),
            )
        }.filter { it.second.isNotBlank() }
        if (normalizedSegments.isEmpty()) return false
        return aliases.any { alias ->
            val normAlias = normalizeTitle(alias)
            if (normAlias.isBlank()) return@any false
            normalizedSegments.any { (rawSeg, normSeg, strippedSeg) ->
                (titlesMatchExact(normSeg, normAlias) || titlesMatchExact(strippedSeg, normAlias)) &&
                    editionsCompatible(alias, rawSeg)
            }
        }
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
        val af = foldRomanization(a)
        val bf = foldRomanization(b)
        if (af == bf) return true
        val minLen = minOf(af.length, bf.length)
        if (minLen < MIN_STEM_PREFIX_LEN) return false
        val prefixLen = af.commonPrefixWith(bf).length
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

    fun verifyDetailsCompatible(
        target: Manga,
        details: SManga,
        verifiedAliases: List<String> = emptyList(),
        identity: CanonicalMangaIdentity? = null,
    ): Boolean {
        val targetCreators = creatorTokens(target.author) + creatorTokens(target.artist)
        val detailCreators = creatorTokens(details.author) + creatorTokens(details.artist)
        if (!creatorsCompatible(targetCreators, detailCreators)) return false

        val targetYear = identity?.startYear
        val detailYear = extractCandidateYear(details)
        if (!yearsCompatible(targetYear, detailYear)) return false

        if (details.title.isNotBlank()) {
            val allAliases = canonicalAliases(target, verifiedAliases, identity)
            val hasCreatorMatch = hasVerifiedCreatorMatch(targetCreators, detailCreators)
            val normalizedDetailTitle = normalizeTitle(details.title)
            val strippedDetailTitle = normalizeTitle(details.title.replace(TRAILING_BRACKET_LANG_OR_TAG, ""))
            val matchesExactAlias = allAliases.any { alias ->
                val normAlias = normalizeTitle(alias)
                (
                    titlesMatchExact(
                        normAlias,
                        normalizedDetailTitle,
                    ) ||
                        titlesMatchExact(normAlias, strippedDetailTitle)
                    ) &&
                    editionsCompatible(alias, details.title)
            }
            if (!matchesExactAlias) {
                if (!editionsCompatible(target.title, details.title)) return false
                val detailTokens = distinctiveTokens(details.title)
                val matchesStemAlias = allAliases.any { alias ->
                    editionsCompatible(alias, details.title) &&
                        computeStemScore(distinctiveTokens(alias), detailTokens, hasCreatorMatch) != null
                }
                val matchesDescAlt = hasCreatorMatch && matchesDescriptionAltTitle(details.description, allAliases)
                if (!matchesStemAlias && !matchesDescAlt) return false
            }
        }
        return true
    }

    fun matchProviderOutcome(
        target: Manga,
        candidates: List<SManga>,
        verifiedAliases: List<String> = emptyList(),
        identity: CanonicalMangaIdentity? = null,
    ): MangaMatchOutcome {
        val uniqueCandidates = candidates
            .filter { it.url.isNotBlank() && it.title.isNotBlank() }
            .distinctBy { it.url }
        if (uniqueCandidates.isEmpty()) return MangaMatchOutcome.NotFound(emptyList())

        val primaryNorm = normalizeTitle(target.title)
        if (primaryNorm.isBlank()) return MangaMatchOutcome.NotFound(uniqueCandidates)

        val allAliases = canonicalAliases(target, verifiedAliases, identity)
        val verifiedNorms = allAliases
            .drop(1)
            .map { it to normalizeTitle(it) }
            .filter { it.second.isNotBlank() }
        val aliasTokens = allAliases.map { it to distinctiveTokens(it) }
        val targetYear = identity?.startYear

        val targetCreators = creatorTokens(target.author) + creatorTokens(target.artist)
        val scored = uniqueCandidates.mapNotNull { candidate ->
            val candidateCreators = creatorTokens(candidate.author) + creatorTokens(candidate.artist)
            if (!creatorsCompatible(targetCreators, candidateCreators)) return@mapNotNull null
            val hasCreatorMatch = hasVerifiedCreatorMatch(targetCreators, candidateCreators)

            val candidateYear = extractCandidateYear(candidate)
            if (!yearsCompatible(targetYear, candidateYear)) return@mapNotNull null
            val yearBonus = if (targetYear != null && candidateYear != null && targetYear == candidateYear) {
                YEAR_EXACT_BONUS
            } else {
                0
            }

            val candidateNorm = normalizeTitle(candidate.title)
            val candidateBracketStripped = normalizeTitle(candidate.title.replace(TRAILING_BRACKET_LANG_OR_TAG, ""))

            val exactPrimary = titlesMatchExact(candidateNorm, primaryNorm) &&
                editionsCompatible(target.title, candidate.title)
            val bracketPrimary = !exactPrimary &&
                titlesMatchExact(candidateBracketStripped, primaryNorm) &&
                editionsCompatible(target.title, candidate.title)
            val exactVerifiedAlias = !exactPrimary &&
                !bracketPrimary &&
                verifiedNorms.any { (rawAlias, normAlias) ->
                    (
                        titlesMatchExact(candidateNorm, normAlias) ||
                            titlesMatchExact(candidateBracketStripped, normAlias)
                        ) &&
                        editionsCompatible(rawAlias, candidate.title)
                }

            if (exactPrimary || bracketPrimary || exactVerifiedAlias) {
                var score = when {
                    exactPrimary -> 100
                    bracketPrimary -> 80
                    else -> 60
                }
                if (hasCreatorMatch) {
                    score += CREATOR_MATCH_BONUS
                }
                score += yearBonus
                return@mapNotNull ScoredCandidate(
                    candidate = candidate,
                    score = score,
                    isExact = true,
                    hasCreatorMatch = hasCreatorMatch,
                )
            }

            // Edition safety applies to both stem and description alt-title tiers.
            if (!editionsCompatible(target.title, candidate.title)) return@mapNotNull null

            // Corroborated hydrated details: matching creator + canonical title in description + compatible year.
            if (hasCreatorMatch && matchesDescriptionAltTitle(candidate.description, allAliases)) {
                return@mapNotNull ScoredCandidate(
                    candidate = candidate,
                    score = 60 + CREATOR_MATCH_BONUS + yearBonus,
                    isExact = true,
                    hasCreatorMatch = true,
                )
            }

            // Lower-priority safe token/stem similarity tier.
            val candidateTokens = distinctiveTokens(candidate.title)
            val bestStem = aliasTokens.mapNotNull { (rawAlias, refTokens) ->
                if (!editionsCompatible(rawAlias, candidate.title)) return@mapNotNull null
                computeStemScore(refTokens, candidateTokens, hasCreatorMatch)
            }.maxOrNull() ?: return@mapNotNull null

            val totalScore = bestStem + (if (hasCreatorMatch) CREATOR_MATCH_BONUS else 0) + yearBonus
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
        identity: CanonicalMangaIdentity? = null,
    ): SManga? {
        return (matchProviderOutcome(target, candidates, verifiedAliases, identity) as? MangaMatchOutcome.Matched)
            ?.candidate
    }
}
