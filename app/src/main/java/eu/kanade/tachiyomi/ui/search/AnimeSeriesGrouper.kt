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

import eu.kanade.tachiyomi.metadata.anilist.AnilistMedia
import eu.kanade.tachiyomi.ui.entries.anime.model.AnimeSeriesGroup
import eu.kanade.tachiyomi.ui.entries.anime.model.AnimeSeriesInstallment
import eu.kanade.tachiyomi.ui.entries.anime.model.GroupingConfidence
import eu.kanade.tachiyomi.ui.entries.anime.model.RelationshipType
import eu.kanade.tachiyomi.ui.home.HomeMediaItem

/**
 * Conservative series grouping engine that consolidates verified seasons/installments
 * of the same anime under a single parent-series entry with season selection.
 *
 * Priority:
 * 1. Verified AniList relationship metadata (SEQUEL, PREQUEL).
 * 2. Conservative title-based fallback with explicit season structure.
 *
 * Non-season media (Movies, OVAs, ONAs, Specials, Spin-offs, Remakes) and ambiguous
 * titles are preserved as independent entries.
 */
class AnimeSeriesGrouper {

    companion object {
        // Explicit season designators: e.g. "Season 2", "2nd Season", "Part 2", "Cour 2"
        // Also captures compound "Season N Part M" and "Season N Cour M" suffixes.
        private val SEASON_SUFFIX_REGEX = Regex(
            """(?i)^(.+?)(?:\s*[:\-–]\s*|\s+)(?:Season\s+(\d+)|(\d+)(?:nd|rd|th|st)\s+Season|Part\s+(\d+)|Cour\s+(\d+))$"""
        )

        // Compound season+part suffix: "Season N Part M" or "Season N Cour M"
        // Used to assign a fine-grained ordering key that prevents S2P2 before S2P1.
        private val COMPOUND_SEASON_PART_REGEX = Regex(
            """(?i)^(.+?)(?:\s*[:\-–]\s*|\s+)Season\s+(\d+)(?:\s+(?:Part|Cour)\s+(\d+))?$"""
        )

        // Roman numerals following root title: e.g. "Mob Psycho 100 II", "Sword Art Online II"
        private val ROMAN_NUMERAL_REGEX = Regex(
            """(?i)^(.+?)(?:\s*[:\-–]\s*|\s+)(II|III|IV|V|VI|VII|VIII|IX|X)$"""
        )

        // Keywords that disqualify an item from being treated as a main series season
        private val EXCLUDED_FORMAT_KEYWORDS = listOf(
            "movie", "gekijouban", "ova", "ona", "special", "specials", "music",
            "picture drama", "chibi", "junior high", "brotherhood", "alternative",
            "spin off", "spinoff"
        )

        /**
         * Minimum normalized title length for title-based season grouping to avoid short-token
         * false positives (e.g. "Fate" matching unrelated franchise entries via prefix).
         */
        private const val MIN_ROOT_TITLE_LENGTH_FOR_GROUPING = 6
    }

    /**
     * Groups verified seasons/installments among the ranked search candidates.
     *
     * @param query The user's search query (used to detect if user specifically searched for a season).
     * @param candidates Ranked and filtered search candidates.
     * @param anilistMediaMap Map of normalized title to AniList metadata with relations.
     * @return Consolidated search results where grouped series are represented by their primary entry.
     */
    fun groupSeries(
        query: String,
        candidates: List<HomeMediaItem>,
        anilistMediaMap: Map<String, AnilistMedia> = emptyMap(),
    ): List<HomeMediaItem> {
        val uniqueCandidates = candidates.distinctBy { it.id }
        if (uniqueCandidates.size <= 1) return uniqueCandidates

        val n = uniqueCandidates.size
        // Adjacency list for connected components
        val adj = Array(n) { mutableListOf<Int>() }

        // Find verified relationships between all pairs of candidates
        for (i in 0 until n) {
            val a = uniqueCandidates[i]
            val aAnilist = anilistMediaMap[a.id]
                ?: anilistMediaMap[normalize(a.title)]
                ?: a.alternateTitles.firstNotNullOfOrNull { anilistMediaMap[normalize(it)] }

            for (j in i + 1 until n) {
                val b = uniqueCandidates[j]
                val bAnilist = anilistMediaMap[b.id]
                    ?: anilistMediaMap[normalize(b.title)]
                    ?: b.alternateTitles.firstNotNullOfOrNull { anilistMediaMap[normalize(it)] }

                val areRelated = areVerifiedSeriesInstallments(a, b, aAnilist, bAnilist)
                if (areRelated) {
                    adj[i].add(j)
                    adj[j].add(i)
                }
            }
        }

        // Find connected components
        val visited = BooleanArray(n)
        val result = mutableListOf<HomeMediaItem>()

        for (i in 0 until n) {
            if (visited[i]) continue

            val componentIndices = mutableListOf<Int>()
            val queue = ArrayDeque<Int>()
            queue.add(i)
            visited[i] = true

            while (queue.isNotEmpty()) {
                val curr = queue.removeFirst()
                componentIndices.add(curr)
                for (neighbor in adj[curr]) {
                    if (!visited[neighbor]) {
                        visited[neighbor] = true
                        queue.add(neighbor)
                    }
                }
            }

            if (componentIndices.size == 1) {
                // Standalone entry, not grouped
                result.add(uniqueCandidates[i])
            } else {
                // Group verified installments
                val groupItems = componentIndices.map { uniqueCandidates[it] }
                val seriesGroup = buildSeriesGroup(query, groupItems, anilistMediaMap)
                val primaryItem = groupItems.firstOrNull { it.id == seriesGroup.primaryEntryId } ?: groupItems.first()
                result.add(primaryItem.copy(seriesGroup = seriesGroup))
            }
        }

        return result
    }

    /**
     * Checks if candidate A and candidate B are verified seasons or installments of the same series.
     */
    fun areVerifiedSeriesInstallments(
        a: HomeMediaItem,
        b: HomeMediaItem,
        aAnilist: AnilistMedia? = null,
        bAnilist: AnilistMedia? = null,
    ): Boolean {
        // Disqualify if format is non-episodic (Movies, Specials, OVAs)
        if (isExcludedFormat(a) || isExcludedFormat(b)) return false

        // 1. Check AniList verified relations
        if (aAnilist != null) {
            val hasRelation = aAnilist.relations.any { rel ->
                isSeasonRelationType(rel.relationType) &&
                    isCompatibleFormat(rel.format) &&
                    matchesTarget(rel.id, rel.title, rel.romajiTitle, rel.englishTitle, b, bAnilist)
            }
            if (hasRelation) return true
        }

        if (bAnilist != null) {
            val hasRelation = bAnilist.relations.any { rel ->
                isSeasonRelationType(rel.relationType) &&
                    isCompatibleFormat(rel.format) &&
                    matchesTarget(rel.id, rel.title, rel.romajiTitle, rel.englishTitle, a, aAnilist)
            }
            if (hasRelation) return true
        }

        // 2. Conservative title-based grouping
        return areTitleBasedSeasons(a, b)
    }

    private fun areTitleBasedSeasons(a: HomeMediaItem, b: HomeMediaItem): Boolean {
        // Check if one item is the base title and the other has a season suffix
        val aParsed = parseTitleSeason(a.title)
        val bParsed = parseTitleSeason(b.title)

        // Case 1: a is base title, b is season X
        if (aParsed == null && bParsed != null) {
            val aNorm = normalize(a.title)
            val bRootNorm = normalize(bParsed.rootTitle)
            val bBaseNorm = normalize(bParsed.rootTitle.split(Regex("""[:\-–]""")).first())
            // Require strict equality AND a minimum length to prevent short-token false positives
            // (e.g. "Pokemon" root matching unrelated franchise sequels via short prefix overlap).
            val rootLenOk = aNorm.length >= MIN_ROOT_TITLE_LENGTH_FOR_GROUPING
            if (rootLenOk && (bRootNorm == aNorm || bBaseNorm == aNorm)) {
                return true
            }
        }

        // Case 2: b is base title, a is season X
        if (bParsed == null && aParsed != null) {
            val bNorm = normalize(b.title)
            val aRootNorm = normalize(aParsed.rootTitle)
            val aBaseNorm = normalize(aParsed.rootTitle.split(Regex("""[:\-–]""")).first())
            val rootLenOk = bNorm.length >= MIN_ROOT_TITLE_LENGTH_FOR_GROUPING
            if (rootLenOk && (aRootNorm == bNorm || aBaseNorm == bNorm)) {
                return true
            }
        }

        // Case 3: both are explicit seasons with the same root title (e.g. Season 2 and Season 3)
        if (aParsed != null && bParsed != null) {
            val aRootNorm = normalize(aParsed.rootTitle)
            val bRootNorm = normalize(bParsed.rootTitle)
            val aBaseNorm = normalize(aParsed.rootTitle.split(Regex("""[:\-–]""")).first())
            val bBaseNorm = normalize(bParsed.rootTitle.split(Regex("""[:\-–]""")).first())
            val rootLenOk = aBaseNorm.length >= MIN_ROOT_TITLE_LENGTH_FOR_GROUPING
            if (rootLenOk && (aRootNorm == bRootNorm || aBaseNorm == bBaseNorm)) {
                return true
            }
        }

        return false
    }

    private data class ParsedSeason(
        val rootTitle: String,
        /** Primary season number (e.g. 2 for Season 2, 2 for Season 2 Part 1) */
        val seasonNumber: Float?,
        /**
         * Fine-grained sort key that encodes compound season+part ordering.
         * For "Season 2 Part 1": 2.1, for "Season 2 Part 2": 2.2, for "Season 2": 2.0.
         * This ensures Part 1 always sorts before Part 2 within the same season.
         */
        val sortKey: Float,
        val suffixLabel: String,
    )

    private fun parseTitleSeason(title: String): ParsedSeason? {
        val trimmed = title.trim()
        if (isExcludedTitle(trimmed)) return null

        // 1. Try compound "Season N Part M" / "Season N Cour M" first (more specific)
        val compoundMatch = COMPOUND_SEASON_PART_REGEX.find(trimmed)
        if (compoundMatch != null) {
            val root = compoundMatch.groupValues[1].trim()
            val seasonNum = compoundMatch.groupValues[2].toIntOrNull()
            val partNum = compoundMatch.groupValues[3].toIntOrNull()
            if (seasonNum != null) {
                val label = trimmed.substring(root.length).replace(Regex("""^[\s:\-–]+"""), "").trim()
                val sortKey = if (partNum != null) {
                    // e.g. Season 2 Part 1 → 2.1, Season 2 Part 2 → 2.2
                    seasonNum.toFloat() + (partNum.toFloat() / 100f)
                } else {
                    seasonNum.toFloat()
                }
                return ParsedSeason(
                    rootTitle = root,
                    seasonNumber = seasonNum.toFloat(),
                    sortKey = sortKey,
                    suffixLabel = label,
                )
            }
        }

        // 2. Try the standard single-suffix regex
        val suffixMatch = SEASON_SUFFIX_REGEX.find(trimmed)
        if (suffixMatch != null) {
            val root = suffixMatch.groupValues[1].trim()
            val numStr = suffixMatch.groupValues[2].ifEmpty {
                suffixMatch.groupValues[3].ifEmpty {
                    suffixMatch.groupValues[4].ifEmpty {
                        suffixMatch.groupValues[5]
                    }
                }
            }
            val num = numStr.toFloatOrNull()
            // Suffix label: e.g. "Season 2" or "Part 2"
            val label = trimmed.substring(root.length).replace(Regex("""^[\s:\-–]+"""), "").trim()
            return ParsedSeason(rootTitle = root, seasonNumber = num, sortKey = num ?: 0f, suffixLabel = label)
        }

        // 3. Roman numeral suffix
        val romanMatch = ROMAN_NUMERAL_REGEX.find(trimmed)
        if (romanMatch != null) {
            val root = romanMatch.groupValues[1].trim()
            val roman = romanMatch.groupValues[2].trim()
            val num = parseRomanNumeral(roman)
            if (num != null && num > 1) {
                return ParsedSeason(rootTitle = root, seasonNumber = num.toFloat(), sortKey = num.toFloat(), suffixLabel = "Season $num")
            }
        }

        return null
    }

    private fun parseRomanNumeral(roman: String): Int? {
        return when (roman.uppercase()) {
            "II" -> 2
            "III" -> 3
            "IV" -> 4
            "V" -> 5
            "VI" -> 6
            "VII" -> 7
            "VIII" -> 8
            "IX" -> 9
            "X" -> 10
            else -> null
        }
    }

    private fun isSeasonRelationType(type: String): Boolean {
        return when (type.uppercase()) {
            "SEQUEL", "PREQUEL" -> true
            else -> false // Exclude SPIN_OFF, ALTERNATIVE, SIDE_STORY, SUMMARY, ADAPTATION
        }
    }

    private fun isCompatibleFormat(format: String?): Boolean {
        if (format == null) return true
        val upper = format.uppercase()
        return upper.contains("TV")
    }

    private fun isExcludedFormat(item: HomeMediaItem): Boolean {
        val f = item.format?.lowercase() ?: ""
        if (f.contains("movie") || f.contains("ova") || f.contains("ona") || f.contains("special") || f.contains("music")) {
            return true
        }
        return isExcludedTitle(item.title)
    }

    private fun isExcludedTitle(title: String): Boolean {
        val lower = title.lowercase()
        return EXCLUDED_FORMAT_KEYWORDS.any { lower.contains(it) }
    }

    private fun matchesTarget(
        relId: Int?,
        title: String,
        romaji: String?,
        english: String?,
        target: HomeMediaItem,
        targetAnilist: AnilistMedia? = null,
    ): Boolean {
        if (relId != null) {
            if (targetAnilist != null && targetAnilist.id == relId) return true
            if (target.id == relId.toString() || target.id == "anidb_$relId") return true
        }
        val candidateTitles = (listOf(target.title) + target.alternateTitles).map { normalize(it) }
        val checkTitles = listOfNotNull(title, romaji, english).map { normalize(it) }

        return checkTitles.any { it in candidateTitles }
    }

    private fun normalize(text: String): String {
        return text.lowercase().replace(Regex("[^a-z0-9]"), "")
    }

    private fun buildSeriesGroup(
        query: String,
        items: List<HomeMediaItem>,
        anilistMediaMap: Map<String, AnilistMedia>,
    ): AnimeSeriesGroup {
        // Parse seasons for all items
        val parsedList = items.map { item ->
            val p = parseTitleSeason(item.title)
            val anilist = anilistMediaMap[item.id]
                ?: anilistMediaMap[normalize(item.title)]
                ?: item.alternateTitles.firstNotNullOfOrNull { anilistMediaMap[normalize(it)] }
            Triple(item, p, anilist)
        }

        val hasExplicitNumberedSeason = parsedList.any { (_, p, _) ->
            p?.seasonNumber != null && p.seasonNumber > 1.0f
        }

        // Determine chronological order to establish primary parent entry.
        // Use sortKey (encodes compound Season N Part M ordering) for fine-grained correctness.
        val sortedByChronology = parsedList.sortedWith(
            compareBy<Triple<HomeMediaItem, ParsedSeason?, AnilistMedia?>> { (_, p, _) ->
                p?.sortKey ?: 1.0f
            }
                .thenBy { (item, _, _) -> item.year ?: "9999" }
                .thenBy { (item, _, _) -> item.title.length }
                .thenBy { (item, _, _) -> item.title }
        )
        val primaryItem = sortedByChronology.first().first
        val primaryAnilist = sortedByChronology.first().third
        val rootTitle = parseTitleSeason(primaryItem.title)?.rootTitle ?: primaryItem.title

        val installments = sortedByChronology.map { (item, p, itemAnilist) ->
            val isPrimary = item.id == primaryItem.id
            val seasonNum: Float?
            val displayLabel: String
            val relType: RelationshipType

            if (p != null) {
                seasonNum = p.seasonNumber
                displayLabel = p.suffixLabel
                relType = if (isPrimary) RelationshipType.PRIMARY else RelationshipType.SEASON
            } else if (hasExplicitNumberedSeason) {
                if (isPrimary) {
                    seasonNum = 1.0f
                    displayLabel = "Season 1"
                    relType = RelationshipType.PRIMARY
                } else {
                    seasonNum = null
                    displayLabel = extractInstallmentLabel(item.title, rootTitle)
                    relType = inferRelationshipType(item, itemAnilist, primaryItem, primaryAnilist)
                }
            } else {
                // Non-numbered sequel/installment: preserve actual semantics, do NOT fabricate Season 2
                seasonNum = null
                if (isPrimary) {
                    displayLabel = item.title
                    relType = RelationshipType.PRIMARY
                } else {
                    displayLabel = extractInstallmentLabel(item.title, rootTitle)
                    relType = inferRelationshipType(item, itemAnilist, primaryItem, primaryAnilist)
                }
            }

            // Carry the compound sort key (encodes Season N Part M ordering) alongside the installment
            val sortKey = p?.sortKey ?: (seasonNum ?: 0f)

            Pair(
                AnimeSeriesInstallment(
                    id = item.id,
                    title = item.title,
                    displayLabel = displayLabel,
                    seasonNumber = seasonNum,
                    relationshipType = relType,
                    isPrimary = isPrimary,
                    format = item.format,
                    year = item.year,
                    score = item.score,
                    coverUrl = item.coverUrl,
                    description = item.description,
                    source = if (item.id.startsWith("anidb_")) "AniDB" else "AniList",
                ),
                sortKey,
            )
        }

        // Sort installments for the selector: Primary first, then by compound sortKey (handles Season N Part M),
        // then year, then title — preserving correct Part 1 < Part 2 ordering within the same season.
        val finalInstallments = installments.sortedWith(
            compareBy<Pair<AnimeSeriesInstallment, Float>> { (inst, sortKey) ->
                when {
                    inst.isPrimary -> 0f
                    inst.seasonNumber != null -> sortKey
                    inst.relationshipType == RelationshipType.PREQUEL -> -1f
                    inst.relationshipType == RelationshipType.SEQUEL -> 100f
                    else -> 50f
                }
            }
                .thenBy { (inst, _) -> inst.year ?: "9999" }
                .thenBy { (inst, _) -> inst.title }
        ).map { it.first }

        // Determine default installment based on user query
        val normalizedQuery = normalize(query)
        val defaultInstallment = finalInstallments.firstOrNull { inst ->
            if (inst.isPrimary) return@firstOrNull false
            val instNorm = normalize(inst.title)
            val labelNorm = normalize(inst.displayLabel)

            (instNorm.isNotEmpty() && normalizedQuery.contains(instNorm)) ||
                (labelNorm.length >= 2 && normalizedQuery.contains(labelNorm)) ||
                (inst.seasonNumber != null && (
                    normalizedQuery.contains("season${inst.seasonNumber.toInt()}") ||
                        normalizedQuery.contains("${inst.seasonNumber.toInt()}ndseason") ||
                        normalizedQuery.contains("${inst.seasonNumber.toInt()}rdseason") ||
                        normalizedQuery.contains("${inst.seasonNumber.toInt()}thseason") ||
                        normalizedQuery.contains("${inst.seasonNumber.toInt()}stseason") ||
                        normalizedQuery.contains("part${inst.seasonNumber.toInt()}") ||
                        normalizedQuery.contains("cour${inst.seasonNumber.toInt()}")
                    ))
        } ?: finalInstallments.firstOrNull { it.isPrimary } ?: finalInstallments.first()

        val allAliases = items.flatMap { it.alternateTitles }.distinct()
        val hasVerifiedMetadata = parsedList.any { it.third != null }

        return AnimeSeriesGroup(
            seriesId = "series_${primaryItem.id}",
            displayTitle = rootTitle,
            primaryEntryId = primaryItem.id,
            installments = finalInstallments,
            defaultInstallmentId = defaultInstallment.id,
            aliases = allAliases,
            confidence = if (hasVerifiedMetadata) GroupingConfidence.VERIFIED else GroupingConfidence.TITLE_INFERRED,
        )
    }

    private fun inferRelationshipType(
        item: HomeMediaItem,
        itemAnilist: AnilistMedia?,
        primaryItem: HomeMediaItem,
        primaryAnilist: AnilistMedia?,
    ): RelationshipType {
        if (primaryAnilist != null) {
            val rel = primaryAnilist.relations.firstOrNull {
                matchesTarget(it.id, it.title, it.romajiTitle, it.englishTitle, item, itemAnilist)
            }
            if (rel != null) {
                return when (rel.relationType.uppercase()) {
                    "SEQUEL" -> RelationshipType.SEQUEL
                    "PREQUEL" -> RelationshipType.PREQUEL
                    "SIDE_STORY" -> RelationshipType.SIDE_STORY
                    "ALTERNATIVE" -> RelationshipType.ALTERNATIVE
                    else -> RelationshipType.SEQUEL
                }
            }
        }
        if (itemAnilist != null) {
            val rel = itemAnilist.relations.firstOrNull {
                matchesTarget(it.id, it.title, it.romajiTitle, it.englishTitle, primaryItem, primaryAnilist)
            }
            if (rel != null) {
                return when (rel.relationType.uppercase()) {
                    "PREQUEL" -> RelationshipType.SEQUEL
                    "SEQUEL" -> RelationshipType.PREQUEL
                    else -> RelationshipType.SEQUEL
                }
            }
        }
        return RelationshipType.SEQUEL
    }

    private fun extractInstallmentLabel(title: String, rootTitle: String): String {
        if (title.startsWith(rootTitle, ignoreCase = true)) {
            val suffix = title.substring(rootTitle.length).replace(Regex("""^[\s:\-–]+"""), "").trim()
            if (suffix.length >= 2) return suffix
        }
        val parts = title.split(Regex("""\s*[:\-–]\s*"""))
        if (parts.size > 1 && parts.last().length >= 2) {
            return parts.last().trim()
        }
        return title
    }
}

