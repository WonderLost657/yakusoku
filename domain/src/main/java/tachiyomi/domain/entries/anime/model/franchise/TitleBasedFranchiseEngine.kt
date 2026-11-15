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

package tachiyomi.domain.entries.anime.model.franchise

import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.metadata.anilist.AnilistMatchingHelper
import eu.kanade.tachiyomi.metadata.anilist.AnilistMedia
import eu.kanade.tachiyomi.metadata.anilist.AnilistMetadataService
import kotlinx.coroutines.CancellationException

/**
 * Simplified, deterministic title-based anime franchise grouping engine.
 *
 * Replaces recursive PREQUEL/SEQUEL relationship traversal with title-first
 * franchise discovery, anchored token-boundary matching, hierarchical suffix
 * parsing (Act, Season, Part/Cour, Date), and exact duplicate collapsing.
 */
object TitleBasedFranchiseEngine {

    private val RELEASE_DECORATION_REGEX = Regex(
        """(?i)(?:\s*[\(\[](?:sub|dub|softsub|dual\s+audio|raw|uncensored|tv)[\)\]]|\s*\((?:19|20)\d{2}\)|\s+\b(?:sub|dub|softsub|raw)\b$)"""
    )

    private val COMPOUND_SEASON_PART_REGEX = Regex(
        """(?i)(?:\s*[:\-–]\s*|\s+)(?:Season\s+(\d+)|(\d+)(?:st|nd|rd|th)\s+Season|The\s+Final\s+Season|Final\s+Season|(First|Second|Third|Fourth)\s+Season)(?:\s+(?:Part|Cour)\s+(\d+))?(?:\s*[:\-–]\s*(.*)|\s+(.*))?$"""
    )

    private val ACT_REGEX = Regex(
        """(?i)(?:\s*[:\-–]\s*|\s+)Act\s+([IVX]+|\d+)(?:\s+(?:Second|2nd|Third|3rd|Fourth|4th)\s+Season|\s+Season\s+(\d+))?(?:\s*[:\-–]\s*(.*)|\s+(.*))?$"""
    )

    private val SIMPLE_PART_COUR_REGEX = Regex(
        """(?i)(?:\s*[:\-–]\s*|\s+)(?:Part|Cour)\s+(\d+)(?:\s*[:\-–]\s*(.*)|\s+(.*))?$"""
    )

    private val ROMAN_NUMERAL_REGEX = Regex(
        """(?i)(?:\s*[:\-–]\s*|\s+)(II|III|IV|V|VI|VII|VIII|IX|X)(?:\s*[:\-–]\s*(.*))?$"""
    )

    private val JAPANESE_SUFFIX_REGEX = Regex(
        """(?i)(?:\s*[:\-–]\s*|\s+)?(?:第(\d+)期|第(\d+)クール|第(\d+)部|完結編|前編|後編|シーズン(\d+)|パート(\d+)).*$"""
    )

    private val NON_CANON_FORMATS = setOf("MOVIE", "OVA", "SPECIAL", "MUSIC")

    private val EXCLUDED_FORMAT_KEYWORDS = listOf(
        "movie", "gekijouban", "film", "the movie", "ova", "oad", "special", "specials", "music",
        "mv", "picture drama", "chibi", "recap", "summary", "digest"
    )

    private val SUBTITLE_SEPARATOR_REGEX = Regex(
        """(?::\s+|\s+-\s*|\s*-\s+|\s+–\s*)"""
    )

    /**
     * Extracts the base franchise title from an anime title by stripping release decorations
     * and recognized installment suffixes.
     */
    fun extractBaseFranchiseTitle(title: String): String {
        val cleaned = stripReleaseDecorations(title)

        // 1. Check subtitle separators (": ", " -", "- ", " – ")
        // Avoid splitting "Re:Zero" or very short prefixes (length <= 2)
        val sepMatch = SUBTITLE_SEPARATOR_REGEX.find(cleaned)
        if (sepMatch != null && sepMatch.range.first > 0) {
            val candidatePrefix = cleaned.substring(0, sepMatch.range.first).trimEnd(' ', ':', '-', '–', ',').trim()
            if (candidatePrefix.length > 2 && !candidatePrefix.equals("Re", ignoreCase = true)) {
                val strippedPrefix = stripSuffixFromRoot(candidatePrefix).trimEnd(' ', ':', '-', '–', ',').trim()
                if (strippedPrefix.length >= 2) {
                    return strippedPrefix
                }
            }
        }

        return stripSuffixFromRoot(cleaned).trimEnd(' ', ':', '-', '–', ',').trim()
    }

    private fun stripSuffixFromRoot(title: String): String {
        var current = title.trim()

        // Check Act suffix
        ACT_REGEX.find(current)?.let { m ->
            val root = current.substring(0, m.range.first).trim()
            if (root.length >= 2) return root
        }

        // Check Compound Season/Part suffix
        COMPOUND_SEASON_PART_REGEX.find(current)?.let { m ->
            val root = current.substring(0, m.range.first).trim()
            if (root.length >= 2) return root
        }

        // Check Simple Part/Cour suffix
        SIMPLE_PART_COUR_REGEX.find(current)?.let { m ->
            val root = current.substring(0, m.range.first).trim()
            if (root.length >= 2) return root
        }

        // Check Roman Numeral suffix
        ROMAN_NUMERAL_REGEX.find(current)?.let { m ->
            val root = current.substring(0, m.range.first).trim()
            if (root.length >= 2) return root
        }

        // Check Japanese installment suffix
        JAPANESE_SUFFIX_REGEX.find(current)?.let { m ->
            val root = current.substring(0, m.range.first).trim()
            if (root.length >= 2) return root
        }

        return current
    }

    fun stripReleaseDecorations(title: String): String {
        var result = title.trim()
        while (RELEASE_DECORATION_REGEX.containsMatchIn(result)) {
            result = result.replace(RELEASE_DECORATION_REGEX, " ").trim()
        }
        return result
    }

    fun normalizeTitle(title: String): String {
        val stripped = stripReleaseDecorations(title)
            .replace("×", " x ")
            .replace("\u00d7", " x ")
        return AnilistMatchingHelper.normalizeTitle(stripped)
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    /**
     * Compares candidate and base title using anchored, token-boundary-aware matching.
     * Candidate must start with the base title and transition at a token boundary.
     */
    fun matchesFranchiseTitle(candidateTitle: String, baseTitle: String): Boolean {
        val cNorm = normalizeTitle(candidateTitle)
        val bNorm = normalizeTitle(baseTitle)
        if (cNorm.isBlank() || bNorm.isBlank()) return false
        if (cNorm == bNorm) return true

        if (cNorm.startsWith(bNorm)) {
            if (cNorm.length > bNorm.length) {
                val nextChar = cNorm[bNorm.length]
                return nextChar == ' '
            }
            return true
        }
        return false
    }

    /**
     * Checks if candidate media matches the seed anime across any available language titles.
     */
    fun isFranchiseMatch(
        candidate: AnilistMedia,
        seedAnilistId: Int,
        baseTitles: List<String>,
    ): Boolean {
        if (candidate.id == seedAnilistId) return true

        val candidateTitles = listOfNotNull(
            candidate.preferredTitle,
            candidate.englishTitle,
            candidate.romajiTitle,
            candidate.nativeTitle,
        ) + candidate.synonyms

        for (candidateTitle in candidateTitles) {
            for (baseTitle in baseTitles) {
                if (matchesFranchiseTitle(candidateTitle, baseTitle)) {
                    return true
                }
            }
        }
        return false
    }

    data class ParsedInstallment(
        val media: AnilistMedia,
        val displayLabel: String,
        val act: Int,
        val season: Float?,
        val part: Int,
        val cour: Int,
        val arcName: String?,
        val isCanonFormat: Boolean,
        val startDate: FranchiseDate?,
        val episodes: Int?,
    )

    fun parseInstallment(
        media: AnilistMedia,
        baseTitles: List<String>,
        primaryTitle: String,
    ): ParsedInstallment {
        val rawTitle = media.preferredTitle.ifBlank { media.englishTitle ?: media.romajiTitle ?: "" }
        val trimmed = stripReleaseDecorations(rawTitle)

        var act = 1
        var season: Float? = null
        var part = 0
        var cour = 0
        var arcName: String? = null
        var customLabel: String? = null

        // 1. Check Act
        val actMatch = ACT_REGEX.find(trimmed)
        if (actMatch != null) {
            val actNumStr = actMatch.groupValues[1]
            act = parseRomanOrArabic(actNumStr) ?: 2
            val seasonNum = actMatch.groupValues[2].toIntOrNull()
            val isSecondSeason = actMatch.value.contains("Second Season", ignoreCase = true) ||
                actMatch.value.contains("2nd Season", ignoreCase = true)
            season = when {
                seasonNum != null -> seasonNum.toFloat()
                isSecondSeason -> 2f
                else -> 1f
            }
            customLabel = when {
                season > 1f -> "Act ${toRoman(act)} Season ${season.toInt()}"
                else -> "Act ${toRoman(act)}"
            }
        } else {
            // 2. Check Compound Season + Part / Cour
            val compoundMatch = COMPOUND_SEASON_PART_REGEX.find(trimmed)
            if (compoundMatch != null) {
                val sNum = compoundMatch.groupValues[1].toIntOrNull()
                    ?: compoundMatch.groupValues[2].toIntOrNull()
                    ?: parseWordOrdinal(compoundMatch.groupValues[3])
                    ?: if (compoundMatch.value.contains("Final Season", ignoreCase = true)) 4 else null
                season = sNum?.toFloat()
                part = compoundMatch.groupValues[4].toIntOrNull() ?: 0
                val sub = compoundMatch.groupValues[5].ifEmpty { compoundMatch.groupValues[6] }.trim()
                if (sub.isNotBlank()) arcName = sub
            } else {
                // 3. Simple Part / Cour
                val partMatch = SIMPLE_PART_COUR_REGEX.find(trimmed)
                if (partMatch != null) {
                    part = partMatch.groupValues[1].toIntOrNull() ?: 0
                    val sub = partMatch.groupValues[2].ifEmpty { partMatch.groupValues[3] }.trim()
                    if (sub.isNotBlank()) arcName = sub
                } else {
                    // 4. Roman Numeral Suffix
                    val romanMatch = ROMAN_NUMERAL_REGEX.find(trimmed)
                    if (romanMatch != null) {
                        val num = parseRomanOrArabic(romanMatch.groupValues[1])
                        if (num != null && num > 1) {
                            season = num.toFloat()
                            val sub = romanMatch.groupValues[2].trim()
                            if (sub.isNotBlank()) arcName = sub
                        }
                    } else {
                        // 5. Japanese installment expression
                        val jpMatch = JAPANESE_SUFFIX_REGEX.find(trimmed)
                        if (jpMatch != null) {
                            val s = jpMatch.groupValues[1].toIntOrNull()
                                ?: jpMatch.groupValues[4].toIntOrNull()
                            val c = jpMatch.groupValues[2].toIntOrNull()
                            val p = jpMatch.groupValues[5].toIntOrNull()
                            if (s != null) season = s.toFloat()
                            if (c != null) cour = c
                            if (p != null) part = p
                        }
                    }
                }
            }
        }

        // Compute display label if not explicitly formed by Act
        val displayLabel = customLabel ?: computeDisplayLabel(trimmed, baseTitles, primaryTitle, season, part, cour, arcName)

        val format = media.format?.uppercase()?.trim()
        val isCanon = format !in NON_CANON_FORMATS &&
            !EXCLUDED_FORMAT_KEYWORDS.any { trimmed.lowercase().contains(it) }

        val startDate = media.startDate?.let {
            FranchiseDate(it.year, it.month, it.day)
        } ?: media.seasonYear?.let { FranchiseDate(it, null, null) }

        return ParsedInstallment(
            media = media,
            displayLabel = displayLabel,
            act = act,
            season = season,
            part = part,
            cour = cour,
            arcName = arcName,
            isCanonFormat = isCanon,
            startDate = startDate,
            episodes = media.episodes,
        )
    }

    private fun computeDisplayLabel(
        title: String,
        baseTitles: List<String>,
        primaryTitle: String,
        season: Float?,
        part: Int,
        cour: Int,
        arcName: String?,
    ): String {
        // Find if title begins with a known base title
        var remaining = title
        for (base in baseTitles) {
            if (matchesFranchiseTitle(remaining, base)) {
                val normRem = normalizeTitle(remaining)
                val normBase = normalizeTitle(base)
                if (normRem == normBase) {
                    return primaryTitle
                }
                if (remaining.startsWith(base, ignoreCase = true)) {
                    remaining = remaining.substring(base.length)
                        .trimStart(' ', ':', '-', '–')
                    break
                }
            }
        }

        if (remaining.isBlank()) {
            return if (season != null) "Season ${season.toInt()}" else primaryTitle
        }

        // Clean up remaining suffix
        return remaining.ifBlank { title }
    }

    fun compareInstallments(a: ParsedInstallment, b: ParsedInstallment): Int {
        // 1. Act ordering (Act 1 before Act 2)
        if (a.act != b.act) {
            return a.act.compareTo(b.act)
        }

        // 2. Numbered seasons within same Act
        if (a.season != null && b.season != null && a.season != b.season) {
            return a.season.compareTo(b.season)
        }
        if (a.season != null && b.season == null) {
            // b has no season number: check if b is the original/earlier release
            val aDate = a.startDate?.year ?: 9999
            val bDate = b.startDate?.year ?: 9999
            if (bDate < aDate) return 1
            if (a.season > 1f) return 1
        }
        if (a.season == null && b.season != null) {
            val aDate = a.startDate?.year ?: 9999
            val bDate = b.startDate?.year ?: 9999
            if (aDate < bDate) return -1
            if (b.season > 1f) return -1
        }

        // 3. Parts and cours
        if (a.part != b.part) {
            return a.part.compareTo(b.part)
        }
        if (a.cour != b.cour) {
            return a.cour.compareTo(b.cour)
        }

        // 4. Release date
        val dateComp = (a.startDate ?: FranchiseDate(9999, 99, 99))
            .compareTo(b.startDate ?: FranchiseDate(9999, 99, 99))
        if (dateComp != 0) return dateComp

        // 5. Deterministic tie-breaker: AniList ID
        return a.media.id.compareTo(b.media.id)
    }

    /**
     * Collapses duplicate entries where normalized title, release date, and episode count
     * all match and are known. Retains canonical display entry and preserves IDs.
     */
    fun collapseDuplicates(
        items: List<ParsedInstallment>,
        seedAnilistId: Int,
    ): List<ParsedInstallment> {
        val result = mutableListOf<ParsedInstallment>()
        val grouped = LinkedHashMap<String, MutableList<ParsedInstallment>>()

        for (item in items) {
            val date = item.startDate
            val eps = item.episodes
            // Only collapse candidates when all three values are known and agree
            if (date != null && date.year != null && eps != null && eps > 0) {
                val key = "${normalizeTitle(item.media.preferredTitle)}_${date.year}_${date.month}_${date.day}_$eps"
                grouped.getOrPut(key) { mutableListOf() }.add(item)
            } else {
                result.add(item)
            }
        }

        for ((_, group) in grouped) {
            if (group.size == 1) {
                result.add(group.first())
            } else {
                // Select deterministic canonical display entry (prefer seed if present, else min ID)
                val canonical = group.firstOrNull { it.media.id == seedAnilistId }
                    ?: group.minByOrNull { it.media.id }!!

                // Merge alternate titles and synonyms from duplicates into canonical
                val allSynonyms = group.flatMap { it.media.synonyms }.distinct()
                val mergedMedia = canonical.media.copy(
                    synonyms = (canonical.media.synonyms + allSynonyms).distinct(),
                )
                result.add(canonical.copy(media = mergedMedia))
            }
        }

        return result.sortedWith(::compareInstallments)
    }

    fun extractAllBaseTitles(media: AnilistMedia): List<String> {
        val baseEnglish = media.englishTitle?.let(::extractBaseFranchiseTitle)?.takeIf { it.isNotBlank() }
        val baseRomaji = media.romajiTitle?.let(::extractBaseFranchiseTitle)?.takeIf { it.isNotBlank() }
        val baseNative = media.nativeTitle?.let(::extractBaseFranchiseTitle)?.takeIf { it.isNotBlank() }
        val basePreferred = extractBaseFranchiseTitle(media.preferredTitle).takeIf { it.isNotBlank() }
        return listOfNotNull(baseEnglish, baseRomaji, baseNative, basePreferred).distinct()
    }

    /**
     * Checks whether two media entries belong to the same franchise by evaluating
     * multi-language base title prefix matching symmetrically in either direction.
     */
    fun areInSameFranchise(a: AnilistMedia, b: AnilistMedia): Boolean {
        if (a.id == b.id) return true
        val aBases = extractAllBaseTitles(a)
        if (isFranchiseMatch(b, a.id, aBases)) return true
        val bBases = extractAllBaseTitles(b)
        return isFranchiseMatch(a, b.id, bBases)
    }

    /**
     * Groups a collection of [AnilistMedia] into deterministic, connected franchise clusters.
     * Evaluates all candidate pairs symmetrically so input ordering does not affect membership.
     */
    fun clusterFranchiseMedia(media: Collection<AnilistMedia>): List<List<AnilistMedia>> {
        val distinct = media.distinctBy { it.id }
        if (distinct.size <= 1) return if (distinct.isEmpty()) emptyList() else listOf(distinct)

        val parent = HashMap<Int, Int>(distinct.size)
        for (m in distinct) {
            parent[m.id] = m.id
        }

        fun find(id: Int): Int {
            var curr = id
            while (curr != parent[curr]!!) {
                val p = parent[curr]!!
                parent[curr] = parent[p]!!
                curr = p
            }
            return curr
        }

        fun union(id1: Int, id2: Int) {
            val r1 = find(id1)
            val r2 = find(id2)
            if (r1 != r2) {
                parent[r1] = r2
            }
        }

        val list = distinct.toList()
        for (i in list.indices) {
            val a = list[i]
            for (j in i + 1 until list.size) {
                val b = list[j]
                if (areInSameFranchise(a, b)) {
                    union(a.id, b.id)
                }
            }
        }

        val grouped = LinkedHashMap<Int, MutableList<AnilistMedia>>()
        for (m in list) {
            grouped.getOrPut(find(m.id)) { mutableListOf() }.add(m)
        }

        return grouped.values.toList()
    }

    /**
     * Converts a list of candidate [AnilistMedia] matching the seed anime into a validated [FranchiseGraph].
     */
    fun buildFranchiseGraph(
        seedAnilistId: Int,
        seedMedia: AnilistMedia,
        candidates: List<AnilistMedia>,
    ): FranchiseGraph {
        val baseTitles = extractAllBaseTitles(seedMedia)
        val primaryBaseTitle = seedMedia.englishTitle?.let(::extractBaseFranchiseTitle)?.takeIf { it.isNotBlank() }
            ?: seedMedia.romajiTitle?.let(::extractBaseFranchiseTitle)?.takeIf { it.isNotBlank() }
            ?: baseTitles.firstOrNull()
            ?: seedMedia.preferredTitle

        // Filter candidates by anchored token-boundary matching
        val matchingMedia = (candidates + seedMedia).distinctBy { it.id }.filter {
            isFranchiseMatch(it, seedAnilistId, baseTitles)
        }

        // Parse installments
        val parsed = matchingMedia.map { media ->
            parseInstallment(media, baseTitles, primaryBaseTitle)
        }

        // Sort installments deterministically
        val sorted = parsed.sortedWith(::compareInstallments)

        // Collapse exact duplicates
        val deduplicated = collapseDuplicates(sorted, seedAnilistId)

        // Partition into canon TV seasons vs Movies & Specials
        val (canonInstallments, relatedInstallments) = deduplicated.partition { it.isCanonFormat }

        val effectiveCanon = if (canonInstallments.isEmpty() && deduplicated.isNotEmpty()) {
            deduplicated
        } else {
            canonInstallments
        }
        val effectiveRelated = if (canonInstallments.isEmpty()) {
            emptyList()
        } else {
            relatedInstallments
        }

        val canonNodes = effectiveCanon.mapIndexed { idx, inst ->
            val m = inst.media
            val startDate = inst.startDate
            FranchiseNode(
                anilistId = m.id,
                title = m.preferredTitle,
                englishTitle = m.englishTitle,
                romajiTitle = m.romajiTitle,
                nativeTitle = m.nativeTitle,
                synonyms = m.synonyms,
                format = m.format,
                status = m.status,
                episodes = m.episodes,
                seasonYear = m.seasonYear,
                startDate = startDate,
                coverUrl = m.coverImageUrl,
                bannerUrl = m.bannerImageUrl,
                prequels = if (idx > 0) listOf(effectiveCanon[idx - 1].media.id) else emptyList(),
                sequels = if (idx < effectiveCanon.size - 1) listOf(effectiveCanon[idx + 1].media.id) else emptyList(),
                relatedMedia = emptyList(),
            )
        }

        val relatedNodes = effectiveRelated.map { inst ->
            val m = inst.media
            val startDate = inst.startDate
            FranchiseNode(
                anilistId = m.id,
                title = m.preferredTitle,
                englishTitle = m.englishTitle,
                romajiTitle = m.romajiTitle,
                nativeTitle = m.nativeTitle,
                synonyms = m.synonyms,
                format = m.format,
                status = m.status,
                episodes = m.episodes,
                seasonYear = m.seasonYear,
                startDate = startDate,
                coverUrl = m.coverImageUrl,
                bannerUrl = m.bannerImageUrl,
                prequels = emptyList(),
                sequels = emptyList(),
                relatedMedia = emptyList(),
            )
        }

        val rootId = canonNodes.firstOrNull()?.anilistId ?: seedAnilistId

        return FranchiseGraph(
            franchiseId = "title:${normalizeTitle(primaryBaseTitle)}",
            rootAnilistId = rootId,
            primaryAnilistId = seedAnilistId,
            seedAnilistId = seedAnilistId,
            canonSeasons = canonNodes,
            relatedMedia = relatedNodes,
            integrity = GraphIntegrity.VALID,
            lastUpdatedEpoch = System.currentTimeMillis(),
            validationNotes = listOf("Title-based deterministic grouping"),
        )
    }

    /**
     * Executes title-based franchise discovery by querying AniList search for the base franchise
     * names across bounded pages, merging responses, and generating the sorted [FranchiseGraph].
     */
    suspend fun discoverFranchiseGraph(
        seedAnilistId: Int,
        seedMedia: AnilistMedia?,
        anilistMetadataService: AnilistMetadataService,
    ): FranchiseGraph {
        val resolvedSeed = seedMedia ?: runCatching {
            anilistMetadataService.getAnimeById(seedAnilistId)
        }.getOrNull()

        if (resolvedSeed == null) {
            return FranchiseGraph(
                franchiseId = "anilist:$seedAnilistId",
                rootAnilistId = seedAnilistId,
                primaryAnilistId = seedAnilistId,
                seedAnilistId = seedAnilistId,
                canonSeasons = emptyList(),
                relatedMedia = emptyList(),
                integrity = GraphIntegrity.INCOMPLETE,
                lastUpdatedEpoch = System.currentTimeMillis(),
            )
        }

        val baseEnglish = resolvedSeed.englishTitle?.let(::extractBaseFranchiseTitle)?.takeIf { it.isNotBlank() }
        val baseRomaji = resolvedSeed.romajiTitle?.let(::extractBaseFranchiseTitle)?.takeIf { it.isNotBlank() }
        val basePreferred = extractBaseFranchiseTitle(resolvedSeed.preferredTitle).takeIf { it.isNotBlank() }

        val searchQueries = listOfNotNull(baseEnglish, baseRomaji, basePreferred)
            .distinctBy { normalizeTitle(it) }

        val candidates = mutableListOf<AnilistMedia>()
        candidates.add(resolvedSeed)

        for (query in searchQueries) {
            try {
                // Bounded search: page 1 (perPage = 30)
                val page1 = anilistMetadataService.searchAnime(query, page = 1, perPage = 30)
                candidates.addAll(page1)

                // If page 1 was full, fetch page 2 to ensure coverage of large franchises (e.g. Bleach, AoT)
                if (page1.size >= 30) {
                    val page2 = anilistMetadataService.searchAnime(query, page = 2, perPage = 30)
                    candidates.addAll(page2)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                // Network or search failure gracefully continues with candidates collected so far
            }
        }

        return buildFranchiseGraph(seedAnilistId, resolvedSeed, candidates)
    }

    private fun parseRomanOrArabic(value: String): Int? {
        val trimmed = value.trim().uppercase()
        return when (trimmed) {
            "I", "1" -> 1
            "II", "2" -> 2
            "III", "3" -> 3
            "IV", "4" -> 4
            "V", "5" -> 5
            "VI", "6" -> 6
            "VII", "7" -> 7
            "VIII", "8" -> 8
            "IX", "9" -> 9
            "X", "10" -> 10
            else -> trimmed.toIntOrNull()
        }
    }

    private fun parseWordOrdinal(word: String?): Int? {
        return when (word?.lowercase()?.trim()) {
            "first" -> 1
            "second" -> 2
            "third" -> 3
            "fourth" -> 4
            "final" -> 4
            else -> null
        }
    }

    private fun toRoman(num: Int): String {
        return when (num) {
            1 -> "I"
            2 -> "II"
            3 -> "III"
            4 -> "IV"
            5 -> "V"
            6 -> "VI"
            7 -> "VII"
            8 -> "VIII"
            9 -> "IX"
            10 -> "X"
            else -> num.toString()
        }
    }
}
