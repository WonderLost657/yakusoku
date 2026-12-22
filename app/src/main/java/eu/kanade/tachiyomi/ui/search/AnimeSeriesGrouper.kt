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

import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.metadata.anilist.AnilistMedia
import eu.kanade.tachiyomi.ui.entries.anime.model.AnimeSeriesGroup
import eu.kanade.tachiyomi.ui.entries.anime.model.AnimeSeriesInstallment
import eu.kanade.tachiyomi.ui.entries.anime.model.GroupingConfidence
import eu.kanade.tachiyomi.ui.entries.anime.model.RelationshipType
import eu.kanade.tachiyomi.ui.home.HomeMediaItem
import tachiyomi.domain.entries.anime.model.franchise.FranchiseDate
import tachiyomi.domain.entries.anime.model.franchise.FranchiseEdge
import tachiyomi.domain.entries.anime.model.franchise.FranchiseGraph
import tachiyomi.domain.entries.anime.model.franchise.FranchiseGraphOrdering
import tachiyomi.domain.entries.anime.model.franchise.FranchiseIdentity
import tachiyomi.domain.entries.anime.model.franchise.FranchiseNode
import tachiyomi.domain.entries.anime.model.franchise.GraphIntegrity
import tachiyomi.domain.entries.anime.model.franchise.TitleBasedFranchiseEngine
import kotlin.math.roundToInt

/**
 * Conservative series grouping engine that consolidates verified seasons/installments
 * of the same anime under a single parent-series entry with season selection.
 *
 * Priority:
 * 1. Verified AniList relationship metadata (SEQUEL, PREQUEL).
 * 2. Explicit AniDB related series identifiers.
 * 3. Titles discover candidates; entries without independent relationship evidence remain separate.
 *
 * Non-season media (Movies, OVAs, ONAs, Specials, Spin-offs, Remakes) and ambiguous
 * titles are preserved as independent entries or routed to relatedMedia.
 */
class AnimeSeriesGrouper {

    companion object {
        // Explicit season designators: e.g. "Season 2", "2nd Season", "Part 2", "Cour 2"
        // Also captures compound "Season N Part M" and "Season N Cour M" suffixes and subtitles.
        val SEASON_SUFFIX_REGEX = Regex(
            """(?i)^(.+?)(?:\s*[:\-–]\s*|\s+)(?:Season\s+(\d+)|(\d+)(?:nd|rd|th|st)\s+Season|Part\s+(\d+)|Cour\s+(\d+))(?:\s*[:\-–]\s*(.*)|\s+(.*))?$""",
        )

        // Compound season+part suffix: "Season N Part M" or "Nth Season Part M" or "Season N Cour M"
        // Used to assign a fine-grained ordering key that prevents S2P2 before S2P1.
        val COMPOUND_SEASON_PART_REGEX = Regex(
            """(?i)^(.+?)(?:\s*[:\-–]\s*|\s+)(?:Season\s+(\d+)|(\d+)(?:nd|rd|th|st)\s+Season)(?:\s+(?:Part|Cour)\s+(\d+))?(?:\s*[:\-–]\s*(.*)|\s+(.*))?$""",
        )

        // Act installment suffix (e.g. "Ace of Diamond: Act II Second Season", "Ace of Diamond Act II")
        val ACT_REGEX = Regex(
            """(?i)^(.+?)(?:\s*[:\-–]\s*|\s+)Act\s+([IVX]+|\d+)(?:\s+(?:Second|2nd|Third|3rd|Fourth|4th)\s+Season|\s+Season\s+(\d+))?(?:\s*[:\-–]\s*(.*)|\s+(.*))?$""",
        )

        // Roman numerals following root title: e.g. "Mob Psycho 100 II", "Sword Art Online II"
        val ROMAN_NUMERAL_REGEX = Regex(
            """(?i)^(.+?)(?:\s*[:\-–]\s*|\s+)(II|III|IV|V|VI|VII|VIII|IX|X)(?:\s*[:\-–]\s*(.*))?$""",
        )

        // Keywords that disqualify an item from being treated as a main series season
        val EXCLUDED_FORMAT_KEYWORDS = listOf(
            "movie", "gekijouban", "film", "the movie", "ova", "oad", "ona", "special", "specials", "music",
            "mv", "picture drama", "chibi", "junior high", "brotherhood", "alternative",
            "spin off", "spinoff", "recap", "summary", "digest", "remake",
        )

        // Word ordinals for seasons: e.g. "Second Season", "Third Season", "Final Season"
        val WORD_ORDINAL_SEASON_REGEX = Regex(
            """(?i)^(.+?)(?:\s*[:\-–]\s*|\s+)(First|Second|Third|Fourth|Final)\s+Season(?:\s*[:\-–]\s*(.*)|\s+(.*))?$""",
        )

        /**
         * Minimum normalized title length for title-based season grouping to avoid short-token
         * false positives (e.g. "Fate" matching unrelated franchise entries via prefix).
         */
        const val MIN_ROOT_TITLE_LENGTH_FOR_GROUPING = 6

        data class ParsedSeason(
            val rootTitle: String,
            /** Primary season number (e.g. 2 for Season 2, 2 for Season 2 Part 1) */
            val seasonNumber: Float?,
            /**
             * Fine-grained sort key that encodes compound season+part ordering.
             * For "Season 2 Part 1": 2.01, for "Season 2 Part 2": 2.02, for "Season 2": 2.0.
             * This ensures Part 1 always sorts before Part 2 within the same season.
             */
            val sortKey: Float,
            val suffixLabel: String,
            val subtitle: String? = null,
            val act: String? = null,
        )

        fun parseTitleSeason(title: String): ParsedSeason? {
            val trimmed = title.trim()

            // 0. Check Act installment (e.g. "Ace of Diamond: Act II Second Season", "Ace of Diamond Act II")
            val actMatch = ACT_REGEX.find(trimmed)
            if (actMatch != null) {
                val root = actMatch.groupValues[1].trim()
                val actStr = actMatch.groupValues[2].trim()
                val actNum = parseRomanNumeral(actStr) ?: actStr.toIntOrNull() ?: 2
                val sNum = actMatch.groupValues[3].toIntOrNull()
                    ?: if (trimmed.contains("Second Season", ignoreCase = true) ||
                        trimmed.contains("2nd Season", ignoreCase = true)
                    ) {
                        2
                    } else {
                        1
                    }
                val subtitle = actMatch.groupValues[4].ifEmpty {
                    actMatch.groupValues[5]
                }.trim().takeIf { it.isNotEmpty() }
                val label = if (sNum > 1) "Act $actStr Season $sNum" else "Act $actStr"
                val sortKey = (actNum * 100f) + sNum
                return ParsedSeason(
                    rootTitle = root,
                    seasonNumber = sortKey,
                    sortKey = sortKey,
                    suffixLabel = label,
                    subtitle = subtitle,
                    act = "Act $actStr",
                )
            }

            // 1. Try compound "Season N Part M" / "Nth Season Part M" / "Season N Cour M" first (more specific)
            val compoundMatch = COMPOUND_SEASON_PART_REGEX.find(trimmed)
            if (compoundMatch != null) {
                val root = compoundMatch.groupValues[1].trim()
                val seasonNum = compoundMatch.groupValues[2].toIntOrNull() ?: compoundMatch.groupValues[3].toIntOrNull()
                val partNum = compoundMatch.groupValues[4].toIntOrNull()
                val subtitle = compoundMatch.groupValues[5].ifEmpty {
                    compoundMatch.groupValues[6]
                }.trim().takeIf { it.isNotEmpty() }
                if (seasonNum != null) {
                    val label = trimmed.substring(root.length).replace(Regex("""^[\s:\-–]+"""), "").trim()
                    val sortKey = if (partNum != null) {
                        // e.g. Season 2 Part 1 → 2.01, Season 2 Part 2 → 2.02
                        seasonNum.toFloat() + (partNum.toFloat() / 100f)
                    } else {
                        seasonNum.toFloat()
                    }
                    return ParsedSeason(
                        rootTitle = root,
                        seasonNumber = seasonNum.toFloat(),
                        sortKey = sortKey,
                        suffixLabel = label,
                        subtitle = subtitle,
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
                val subtitle = suffixMatch.groupValues[6].ifEmpty {
                    suffixMatch.groupValues[7]
                }.trim().takeIf { it.isNotEmpty() }
                val num = numStr.toFloatOrNull()
                val label = trimmed.substring(root.length).replace(Regex("""^[\s:\-–]+"""), "").trim()
                return ParsedSeason(
                    rootTitle = root,
                    seasonNumber = num,
                    sortKey = num ?: 0f,
                    suffixLabel = label,
                    subtitle = subtitle,
                )
            }

            // 3. Roman numeral suffix
            val romanMatch = ROMAN_NUMERAL_REGEX.find(trimmed)
            if (romanMatch != null) {
                val root = romanMatch.groupValues[1].trim()
                val roman = romanMatch.groupValues[2].trim()
                val subtitle = romanMatch.groupValues[3].trim().takeIf { it.isNotEmpty() }
                val num = parseRomanNumeral(roman)
                if (num != null && num > 1) {
                    val label = if (subtitle != null) "Season $num: $subtitle" else "Season $num"
                    return ParsedSeason(
                        rootTitle = root,
                        seasonNumber = num.toFloat(),
                        sortKey = num.toFloat(),
                        suffixLabel = label,
                        subtitle = subtitle,
                    )
                }
            }

            // 4. Word ordinal suffix ("Second Season", "Third Season", "Final Season")
            val wordMatch = WORD_ORDINAL_SEASON_REGEX.find(trimmed)
            if (wordMatch != null) {
                val root = wordMatch.groupValues[1].trim()
                val ordinalWord = wordMatch.groupValues[2].lowercase()
                val subtitle = wordMatch.groupValues[3].ifEmpty {
                    wordMatch.groupValues[4]
                }.trim().takeIf { it.isNotEmpty() }
                val num = when (ordinalWord) {
                    "first" -> 1
                    "second" -> 2
                    "third" -> 3
                    "fourth" -> 4
                    "final" -> 4
                    else -> null
                }
                if (num != null) {
                    val label = trimmed.substring(root.length).replace(Regex("""^[\s:\-–]+"""), "").trim()
                    return ParsedSeason(
                        rootTitle = root,
                        seasonNumber = num.toFloat(),
                        sortKey = num.toFloat(),
                        suffixLabel = label,
                        subtitle = subtitle,
                    )
                }
            }

            return null
        }

        fun parseRomanNumeral(roman: String): Int? {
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

        /**
         * Computes a canonical season identity key for cross-source deduplication and season matching.
         * Examples:
         * - "Classroom of the Elite II" -> "classroomoftheelite_s2"
         * - "Classroom of the Elite Season 2" -> "classroomoftheelite_s2"
         * - "Classroom of the Elite 2nd Season" -> "classroomoftheelite_s2"
         * - "Classroom of the Elite 4th Season: Second Year, First Semester" -> "classroomoftheelite_s4"
         * - "Slime Season 2 Part 1" -> "slime_s2_p1"
         */
        fun getSeasonIdentityKey(title: String): String? {
            val trimmed = title.trim()
            val parsed = parseTitleSeason(trimmed)
            if (parsed != null && parsed.seasonNumber != null) {
                val rootNorm = normalize(parsed.rootTitle)
                if (rootNorm.length >= MIN_ROOT_TITLE_LENGTH_FOR_GROUPING) {
                    if (parsed.act != null) {
                        val s = (parsed.seasonNumber % 100).toInt()
                        return "${rootNorm}_${normalize(parsed.act)}_s$s"
                    }
                    val sNum = parsed.seasonNumber.toInt()
                    val partNum = ((parsed.sortKey - sNum) * 100).roundToInt()
                    return if (partNum > 0) {
                        "${rootNorm}_s${sNum}_p$partNum"
                    } else {
                        "${rootNorm}_s$sNum"
                    }
                }
            }
            return null
        }

        /**
         * Builds an [AnimeSeriesGroup] presentation model directly from a validated [FranchiseGraph].
         * This enables entry-point independent franchise grouping (e.g. when opening from Library,
         * History, or DeepLink without search results).
         */
        fun buildGroupFromGraph(
            graph: FranchiseGraph,
            currentAnilistId: Int? = null,
        ): AnimeSeriesGroup {
            val hasNumberedSeasons = graph.canonSeasons.any { parseTitleSeason(it.title)?.seasonNumber != null }
            val canonInstallments = FranchiseIdentity.selectableSeasons(graph).mapIndexed { index, node ->
                val parsed = parseTitleSeason(node.title)
                val displayLabel = when {
                    parsed?.act != null -> parsed.suffixLabel
                    parsed != null && parsed.sortKey != parsed.seasonNumber -> parsed.suffixLabel
                    parsed?.seasonNumber != null -> "Season ${parsed.seasonNumber.toInt()}"
                    index == 0 && hasNumberedSeasons -> "Season 1"
                    index > 0 -> node.title.removePrefix(graph.canonSeasons.first().title)
                        .trimStart(' ', ':', '-', '–').ifBlank { node.title }
                    else -> node.title
                }
                val year = node.startDate?.year?.toString() ?: node.seasonYear?.toString()
                AnimeSeriesInstallment(
                    id = "anilist_${node.anilistId}",
                    title = node.title,
                    displayLabel = displayLabel,
                    seasonNumber = parsed?.seasonNumber ?: if (index == 0 && hasNumberedSeasons) 1f else null,
                    relationshipType = when {
                        node.status == SAnime.UPCOMING -> RelationshipType.UPCOMING
                        index == 0 -> RelationshipType.PRIMARY
                        parsed == null -> RelationshipType.SEQUEL
                        parsed.sortKey != parsed.seasonNumber -> RelationshipType.SPLIT_COUR
                        else -> RelationshipType.SEASON
                    },
                    isPrimary = node.anilistId == graph.rootAnilistId,
                    format = node.format,
                    year = year,
                    coverUrl = node.coverUrl,
                    source = "AniList",
                    canonicalAnilistId = node.anilistId,
                    franchiseId = graph.franchiseId,
                    alternateTitles = (
                        listOfNotNull(node.englishTitle, node.romajiTitle, node.nativeTitle) +
                            node.synonyms
                        ).distinct(),
                )
            }

            val relatedInstallments = (
                graph.relatedMedia +
                    graph.canonSeasons.filter(FranchiseIdentity::isUndatedAnnouncement)
                ).distinctBy {
                it.anilistId
            }.map { node ->
                val year = node.startDate?.year?.toString() ?: node.seasonYear?.toString()
                val relType = if (FranchiseIdentity.isUndatedAnnouncement(node)) {
                    RelationshipType.UPCOMING
                } else {
                    when (node.format?.uppercase()) {
                        "MOVIE" -> RelationshipType.MOVIE
                        "OVA" -> RelationshipType.OVA
                        "ONA" -> RelationshipType.ONA
                        "SPECIAL" -> RelationshipType.SPECIAL
                        else -> RelationshipType.SIDE_STORY
                    }
                }
                AnimeSeriesInstallment(
                    id = "anilist_${node.anilistId}",
                    title = node.title,
                    displayLabel = node.title,
                    relationshipType = relType,
                    isPrimary = false,
                    format = node.format,
                    year = year,
                    coverUrl = node.coverUrl,
                    source = "AniList",
                    canonicalAnilistId = node.anilistId,
                    franchiseId = graph.franchiseId,
                    alternateTitles = (
                        listOfNotNull(node.englishTitle, node.romajiTitle, node.nativeTitle) +
                            node.synonyms
                        ).distinct(),
                )
            }

            val defaultInstId = currentAnilistId?.let { "anilist_$it" }
                ?: "anilist_${graph.rootAnilistId ?: graph.primaryAnilistId}"

            val displayTitle = graph.canonSeasons.firstOrNull()?.title
                ?: graph.relatedMedia.firstOrNull()?.title
                ?: "Franchise"

            return AnimeSeriesGroup(
                seriesId = "franchise_${graph.franchiseId}",
                displayTitle = displayTitle,
                primaryEntryId = "anilist_${graph.rootAnilistId ?: graph.primaryAnilistId}",
                installments = canonInstallments,
                defaultInstallmentId = defaultInstId,
                confidence = GroupingConfidence.VERIFIED,
                relatedMedia = relatedInstallments,
                isComplete = graph.integrity == GraphIntegrity.VALID,
                franchiseGraph = graph,
            )
        }

        fun isUnconfirmedPlaceholder(item: HomeMediaItem, anilist: AnilistMedia? = null): Boolean {
            if (anilist != null && isUnconfirmedPlaceholder(anilist)) return true
            val isUpcomingStatus = item.status.equals("Upcoming", ignoreCase = true) ||
                item.status.equals("NOT_YET_RELEASED", ignoreCase = true)
            val hasNoYear = item.year.isNullOrBlank()
            return isUpcomingStatus && hasNoYear
        }

        fun isUnconfirmedPlaceholder(media: AnilistMedia): Boolean {
            val isNotYetReleased = media.status == SAnime.UPCOMING || media.status == SAnime.UNKNOWN
            val hasNoEpisodes = (media.episodes ?: 0) <= 0
            val hasNoYear = media.seasonYear == null
            return isNotYetReleased && hasNoEpisodes && hasNoYear
        }

        fun isNonSeasonMedia(item: HomeMediaItem, anilist: AnilistMedia? = null): Boolean {
            val f = (anilist?.format ?: item.format ?: "").lowercase()
            if (f == "tv" || f == "tv_short") return false
            if (f.contains("movie") ||
                f.contains("film") ||
                f.contains("ova") ||
                f.contains("ona") ||
                f.contains("special") ||
                f.contains("music")
            ) {
                return true
            }
            return isExcludedTitle(item.title)
        }

        fun classifyNonSeasonRelationship(item: HomeMediaItem, anilist: AnilistMedia? = null): RelationshipType {
            if (isUnconfirmedPlaceholder(item, anilist)) return RelationshipType.UPCOMING
            val f = (item.format ?: anilist?.format ?: "").lowercase()
            val t = item.title.lowercase()
            return when {
                f.contains("movie") ||
                    t.contains("movie") ||
                    t.contains("gekijouban") ||
                    t.contains("film") ||
                    Regex("""(?i)(?:^|[\s:\-–])0(?=$|[\s:\-–])""").containsMatchIn(t) -> RelationshipType.MOVIE
                f.contains("ova") || t.contains("ova") || t.contains("oad") -> RelationshipType.OVA
                f.contains("ona") || t.contains("ona") -> RelationshipType.ONA
                f.contains("special") || t.contains("special") -> RelationshipType.SPECIAL
                t.contains("recap") || t.contains("summary") || t.contains("digest") -> RelationshipType.RECAP
                t.contains("spin off") || t.contains("spinoff") -> RelationshipType.SPIN_OFF
                t.contains("remake") -> RelationshipType.REMAKE
                else -> RelationshipType.SIDE_STORY
            }
        }

        fun isExcludedFormat(item: HomeMediaItem): Boolean {
            val f = item.format?.lowercase() ?: ""
            if (f == "tv" || f == "tv_short") return false
            if (f.contains("movie") ||
                f.contains("film") ||
                f.contains("ova") ||
                f.contains("ona") ||
                f.contains("special") ||
                f.contains("music")
            ) {
                return true
            }
            return isExcludedTitle(item.title)
        }

        fun isExcludedTitle(title: String): Boolean {
            val lower = title.lowercase()
            if (EXCLUDED_FORMAT_KEYWORDS.any { lower.contains(it) }) return true
            // Disqualify standalone 0 movie suffixes like "Jujutsu Kaisen 0" while avoiding numbers inside words
            if (Regex("""(?i)(?:^|[\s:\-–])0(?=$|[\s:\-–])""").containsMatchIn(lower) &&
                !lower.contains("100")
            ) {
                return true
            }
            return false
        }

        fun normalize(text: String): String {
            return text.lowercase().replace(Regex("[^\\p{L}\\p{N}]"), "")
        }

        fun isValidGroupingKey(key: String?): Boolean {
            if (key.isNullOrBlank()) return false
            val trimmed = key.trim().lowercase()
            return trimmed != "0" && trimmed != "null" && trimmed != "undefined" && trimmed != "none" && trimmed != "-1"
        }
    }

    fun getSeasonIdentityKey(title: String): String? = Companion.getSeasonIdentityKey(title)

    fun isUnconfirmedPlaceholder(item: HomeMediaItem, anilist: AnilistMedia? = null): Boolean =
        Companion.isUnconfirmedPlaceholder(item, anilist)

    fun isUnconfirmedPlaceholder(media: AnilistMedia): Boolean =
        Companion.isUnconfirmedPlaceholder(media)

    /**
     * Groups verified seasons/installments among the ranked search candidates.
     *
     * @param query The user's search query (used to detect if user specifically searched for a season).
     * @param candidates Ranked and filtered search candidates.
     * @param anilistMediaMap Map of normalized title to AniList metadata with relations.
     * @return Consolidated search results where grouped series are represented by their primary entry.
     */
    private fun graphsFromMedia(media: Collection<AnilistMedia>): List<FranchiseGraph> {
        val distinctMedia = media.distinctBy { it.id }
        if (distinctMedia.isEmpty()) return emptyList()

        val clusters = TitleBasedFranchiseEngine.clusterFranchiseMedia(distinctMedia)
        val titleBasedGraphs = mutableListOf<FranchiseGraph>()

        for (cluster in clusters) {
            if (cluster.size <= 1) continue
            // Select canonical seed: TV format first, then earliest release year, then lowest ID
            val primary = cluster.minWithOrNull(
                compareBy<AnilistMedia> { if (it.format.equals("TV", ignoreCase = true)) 0 else 1 }
                    .thenBy { it.startDate?.year ?: it.seasonYear ?: 9999 }
                    .thenBy { it.id },
            ) ?: cluster.first()

            val graph = TitleBasedFranchiseEngine.buildFranchiseGraph(primary.id, primary, cluster)
            if (graph.canonSeasons.size > 1) {
                titleBasedGraphs.add(graph)
            }
        }

        if (titleBasedGraphs.isNotEmpty()) {
            return titleBasedGraphs
        }

        val nodes = distinctMedia.map { m ->
            FranchiseNode(
                anilistId = m.id, title = m.preferredTitle, englishTitle = m.englishTitle,
                romajiTitle = m.romajiTitle, nativeTitle = m.nativeTitle, synonyms = m.synonyms,
                format = m.format, status = m.status, episodes = m.episodes, seasonYear = m.seasonYear,
                startDate = m.startDate?.let { FranchiseDate(it.year, it.month, it.day) },
                coverUrl = m.coverImageUrl, bannerUrl = m.bannerImageUrl,
                prequels = m.relations.filter { it.relationType == "PREQUEL" }.map { it.id },
                sequels = m.relations.filter { it.relationType == "SEQUEL" }.map { it.id },
                relatedMedia = m.relations.filter { it.relationType != "PREQUEL" && it.relationType != "SEQUEL" }
                    .map { FranchiseEdge(it.id, it.relationType, it.format, it.title) },
            )
        }
        return nodes.map { seed ->
            val graph = FranchiseGraphOrdering.orderAndValidate(nodes, seed.anilistId)
            val relatedIds = graph.canonSeasons.flatMap { it.relatedMedia }.map { it.targetAnilistId }.toSet()
            graph.copy(relatedMedia = graph.relatedMedia.filter { it.anilistId in relatedIds })
        }.distinctBy { it.franchiseId }
    }

    fun groupSeries(
        query: String,
        candidates: List<HomeMediaItem>,
        anilistMediaMap: Map<String, AnilistMedia> = emptyMap(),
    ): List<HomeMediaItem> {
        val allCandidates = candidates.distinctBy { it.id }
        val metadata = anilistMediaMap.values.distinctBy { it.id }.associateBy { it.id }
        fun identity(item: HomeMediaItem): Int? = item.anilistId ?: anilistMediaMap[item.id]?.id
            ?: item.id.removePrefix("anilist_").toIntOrNull()?.takeIf { it in metadata }
        val canonicalResults = mutableListOf<HomeMediaItem>()
        val groupedIds = mutableSetOf<String>()
        for (graph in graphsFromMedia(metadata.values).filter { it.canonSeasons.size > 1 }) {
            val ids = graph.canonSeasons.map { it.anilistId }.toSet()
            val members = allCandidates.filter { identity(it) in ids && it.id !in groupedIds }
            if (members.isEmpty()) continue
            val queryKey = getSeasonIdentityKey(query)
            val selected = metadata.values.firstOrNull { m ->
                m.id in ids &&
                    m.allTitles().any {
                        normalize(it) == normalize(query) || (queryKey != null && getSeasonIdentityKey(it) == queryKey)
                    }
            }?.id
            val group = buildGroupFromGraph(graph, selected)
            if (group.installments.isEmpty()) continue
            val primary = members.firstOrNull { identity(it) == graph.rootAnilistId } ?: members.first()
            canonicalResults.add(primary.copy(seriesGroup = group))
            groupedIds.addAll(members.map { it.id })
        }
        val uniqueCandidates = allCandidates.filterNot { it.id in groupedIds }
        if (uniqueCandidates.size <= 1) {
            val single =
                uniqueCandidates.firstOrNull()
                    ?: return canonicalResults.sortedBy { item -> allCandidates.indexOfFirst { it.id == item.id } }
            val remaining = if (isUnconfirmedPlaceholder(single, anilistMediaMap[single.id]) &&
                anilistMediaMap[single.id] == null &&
                single.anilistId == null
            ) {
                emptyList()
            } else {
                uniqueCandidates
            }
            return (canonicalResults + remaining).sortedBy { item -> allCandidates.indexOfFirst { it.id == item.id } }
        }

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
        val result = canonicalResults.toMutableList()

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
                val single = uniqueCandidates[i]
                if (!isUnconfirmedPlaceholder(single, anilistMediaMap[single.id]) ||
                    anilistMediaMap[single.id] != null ||
                    single.anilistId != null
                ) {
                    result.add(single)
                }
            } else {
                // Group verified installments
                val groupItems = componentIndices.map { uniqueCandidates[it] }
                val seriesGroup = buildSeriesGroup(query, groupItems, anilistMediaMap)
                val primaryItem = groupItems.firstOrNull { item ->
                    item.id == seriesGroup.primaryEntryId ||
                        anilistMediaMap[item.id]?.id?.let { "anilist_$it" == seriesGroup.primaryEntryId } == true
                } ?: groupItems.minBy { it.id }
                result.add(primaryItem.copy(seriesGroup = seriesGroup))
            }
        }

        return result.sortedBy { item -> allCandidates.indexOfFirst { it.id == item.id } }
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
        if (isNonSeasonMedia(a, aAnilist) || isNonSeasonMedia(b, bAnilist)) return false

        if (aAnilist != null && bAnilist != null) {
            return aAnilist.id == bAnilist.id ||
                aAnilist.relations.any { it.id == bAnilist.id && isSeasonRelationType(it.relationType) } ||
                bAnilist.relations.any { it.id == aAnilist.id && isSeasonRelationType(it.relationType) }
        }

        // 0. Primary streaming source explicit relation IDs
        val aCleanId = a.id.removePrefix("animekai_").removePrefix("anidb_")
        val bCleanId = b.id.removePrefix("animekai_").removePrefix("anidb_")
        val aValidClean = isValidGroupingKey(aCleanId)
        val bValidClean = isValidGroupingKey(bCleanId)
        val aValidId = isValidGroupingKey(a.id)
        val bValidId = isValidGroupingKey(b.id)

        val aValidRelated = a.relatedIds.filter { isValidGroupingKey(it) }
        val bValidRelated = b.relatedIds.filter { isValidGroupingKey(it) }

        if ((bValidClean && aValidRelated.contains(bCleanId)) ||
            (aValidClean && bValidRelated.contains(aCleanId)) ||
            (bValidId && aValidRelated.contains(b.id)) ||
            (aValidId && bValidRelated.contains(a.id))
        ) {
            return true
        }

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

        // Missing identity evidence cannot bridge two otherwise distinct verified franchises.
        if (aAnilist != null || bAnilist != null) return false

        return false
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
        return upper.contains("TV") && !upper.contains("MOVIE") && !upper.contains("SPECIAL")
    }

    private fun matchesTarget(
        relId: Int?,
        title: String,
        romaji: String?,
        english: String?,
        target: HomeMediaItem,
        targetAnilist: AnilistMedia? = null,
    ): Boolean {
        if (relId != null && relId > 0) {
            if (targetAnilist != null) return targetAnilist.id == relId
            if (target.anilistId != null) return target.anilistId == relId
            if (target.id == relId.toString() || target.id == "anilist_$relId") return true
        }
        val candidateTitles = (listOf(target.title) + target.alternateTitles).map { normalize(it) }
        val checkTitles = listOfNotNull(title, romaji, english).map { normalize(it) }

        return checkTitles.any { it in candidateTitles }
    }

    private fun buildSeriesGroup(
        query: String,
        items: List<HomeMediaItem>,
        anilistMediaMap: Map<String, AnilistMedia>,
    ): AnimeSeriesGroup {
        val verifiedMedia = items.mapNotNull { item ->
            anilistMediaMap[item.id] ?: anilistMediaMap[normalize(item.title)]
                ?: item.alternateTitles.firstNotNullOfOrNull { anilistMediaMap[normalize(it)] }
        }.distinctBy { it.id }
        if (verifiedMedia.size > 1) {
            val nodes = verifiedMedia.map { media ->
                FranchiseNode(
                    anilistId = media.id, title = media.preferredTitle,
                    englishTitle = media.englishTitle, romajiTitle = media.romajiTitle,
                    format = media.format, status = media.status, episodes = media.episodes,
                    seasonYear = media.seasonYear,
                    startDate = media.startDate?.let { FranchiseDate(it.year, it.month, it.day) },
                    coverUrl = media.coverImageUrl, bannerUrl = media.bannerImageUrl,
                    prequels = media.relations.filter { it.relationType == "PREQUEL" }.map { it.id },
                    sequels = media.relations.filter { it.relationType == "SEQUEL" }.map { it.id },
                )
            }
            val graph = FranchiseGraphOrdering.orderAndValidate(nodes, verifiedMedia.first().id)
            val queryKey = getSeasonIdentityKey(query)
            val selected = verifiedMedia.firstOrNull { media ->
                media.allTitles().any {
                    normalize(it) == normalize(query) ||
                        (queryKey != null && getSeasonIdentityKey(it) == queryKey)
                }
            }?.id
            return buildGroupFromGraph(graph, selected)
        }

        // Parse seasons for all items
        val parsedList = items.map { item ->
            val p = parseTitleSeason(item.title)
            val anilist = anilistMediaMap[item.id]
                ?: anilistMediaMap[normalize(item.title)]
                ?: item.alternateTitles.firstNotNullOfOrNull { anilistMediaMap[normalize(it)] }
            Triple(item, p, anilist)
        }

        // Partition unconfirmed placeholders and non-season media
        val (nonSeasonOrPlaceholders, candidateSeasonsRaw) = parsedList.partition { (item, _, anilist) ->
            isNonSeasonMedia(item, anilist) || isUnconfirmedPlaceholder(item, anilist)
        }
        val candidateSeasons = if (candidateSeasonsRaw.isEmpty()) parsedList else candidateSeasonsRaw

        val hasExplicitNumberedSeason = candidateSeasons.any { (_, p, _) ->
            p?.seasonNumber != null && p.seasonNumber > 1.0f
        }

        val rootTitle = candidateSeasons.firstOrNull { it.second == null }?.first?.title
            ?: candidateSeasons.mapNotNull { it.second?.rootTitle }.firstOrNull()
            ?: items.first().title

        // Collision resolution: resolve duplicate season representations (e.g. Roman vs Arabic numeral seasons)
        // Prefer playable AnimeKai / AniDB items, merging metadata from duplicates
        val resolvedSeasons = candidateSeasons
            .groupBy { (item, _, anilist) -> anilist?.id?.let { "anilist_$it" } ?: item.id }
            .values
            .map { group ->
                if (group.size == 1) {
                    group.first()
                } else {
                    val preferred = group.sortedWith(
                        compareByDescending<Triple<HomeMediaItem, ParsedSeason?, AnilistMedia?>> { (item, _, _) ->
                            if (item.id.startsWith("animekai_") || item.id.startsWith("anidb_")) 1 else 0
                        }
                            .thenByDescending { (item, _, anilist) ->
                                (anilist?.episodes ?: 0) + (if (item.score != null) 1 else 0)
                            }
                            .thenBy { (item, _, _) -> item.id },
                    ).first()

                    val allAltTitles = group.flatMap { it.first.alternateTitles }.distinct()
                    val mergedItem = preferred.first.copy(
                        alternateTitles = (preferred.first.alternateTitles + allAltTitles).distinct(),
                        description = preferred.first.description ?: group.firstNotNullOfOrNull {
                            it.first.description
                        },
                        score = preferred.first.score ?: group.firstNotNullOfOrNull { it.first.score },
                        coverUrl = preferred.first.coverUrl ?: group.firstNotNullOfOrNull { it.first.coverUrl },
                    )
                    val mergedAnilist = preferred.third ?: group.firstNotNullOfOrNull { it.third }
                    Triple(mergedItem, preferred.second, mergedAnilist)
                }
            }

        // Determine chronological order to establish primary parent entry.
        // Use sortKey (encodes compound Season N Part M ordering) for fine-grained correctness.
        val sortedByChronology = resolvedSeasons.sortedWith(
            compareBy<Triple<HomeMediaItem, ParsedSeason?, AnilistMedia?>> { (item, p, _) ->
                if (normalize(item.title) == normalize(rootTitle) && p == null) {
                    0.5f // Ensure canonical base television title is always first as primary Season 1
                } else {
                    p?.sortKey ?: 1.0f
                }
            }
                .thenBy { (item, _, _) -> item.year ?: "9999" }
                .thenBy { (item, _, _) -> item.title.length }
                .thenBy { (item, _, _) -> item.title },
        )
        val primaryItem = sortedByChronology.first().first
        val primaryAnilist = sortedByChronology.first().third
        val inferredFranchiseId = primaryItem.anilistId?.let { "anilist:$it" }
            ?: primaryAnilist?.id?.let { "anilist:$it" }
            ?: "title:${normalize(rootTitle)}"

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
                    canonicalAnilistId = item.anilistId ?: itemAnilist?.id
                        ?: Regex("^anilist_([0-9]+)$").matchEntire(item.id)?.groupValues?.get(1)?.toIntOrNull(),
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
                    source = if (item.id.startsWith("animekai_")) {
                        "AnimeKai"
                    } else if (item.id.startsWith("anidb_")) {
                        "AniDB"
                    } else {
                        "AniList"
                    },
                    franchiseId = inferredFranchiseId,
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
                .thenBy { (inst, _) -> inst.title },
        ).map { it.first }

        // Route non-season media and unconfirmed placeholders to relatedMedia
        val relatedMediaInstallments = nonSeasonOrPlaceholders.map { (item, p, itemAnilist) ->
            val relType = classifyNonSeasonRelationship(item, itemAnilist)
            val displayLabel = if (relType == RelationshipType.UPCOMING) {
                p?.suffixLabel ?: extractInstallmentLabel(item.title, rootTitle)
            } else {
                extractInstallmentLabel(item.title, rootTitle)
            }

            AnimeSeriesInstallment(
                id = item.id,
                title = item.title,
                displayLabel = displayLabel,
                seasonNumber = p?.seasonNumber,
                relationshipType = relType,
                isPrimary = false,
                format = item.format,
                year = item.year,
                score = item.score,
                coverUrl = item.coverUrl,
                description = item.description,
                source = if (item.id.startsWith("animekai_")) {
                    "AnimeKai"
                } else if (item.id.startsWith("anidb_")) {
                    "AniDB"
                } else {
                    "AniList"
                },
                canonicalAnilistId = item.anilistId ?: itemAnilist?.id
                    ?: Regex("^anilist_([0-9]+)$").matchEntire(item.id)?.groupValues?.get(1)?.toIntOrNull(),
                franchiseId = inferredFranchiseId,
            )
        }

        // Determine default installment based on user query
        val normalizedQuery = normalize(query)
        val defaultInstallment = finalInstallments.firstOrNull { inst ->
            if (inst.isPrimary) return@firstOrNull false
            val instNorm = normalize(inst.title)
            val labelNorm = normalize(inst.displayLabel)

            (instNorm.isNotEmpty() && normalizedQuery.contains(instNorm)) ||
                (labelNorm.length >= 2 && normalizedQuery.contains(labelNorm)) ||
                (
                    inst.seasonNumber != null &&
                        (
                            normalizedQuery.contains("season${inst.seasonNumber.toInt()}") ||
                                normalizedQuery.contains("${inst.seasonNumber.toInt()}ndseason") ||
                                normalizedQuery.contains("${inst.seasonNumber.toInt()}rdseason") ||
                                normalizedQuery.contains("${inst.seasonNumber.toInt()}thseason") ||
                                normalizedQuery.contains("${inst.seasonNumber.toInt()}stseason") ||
                                normalizedQuery.contains("part${inst.seasonNumber.toInt()}") ||
                                normalizedQuery.contains("cour${inst.seasonNumber.toInt()}")
                            )
                    )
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
            relatedMedia = relatedMediaInstallments,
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

    /**
     * Orders a list of [HomeMediaItem]s using the deterministic canonical sequence established
     * by a validated [FranchiseGraph]. Items without a graph entry are sorted last.
     */
    fun orderByFranchiseGraph(
        items: List<HomeMediaItem>,
        graph: FranchiseGraph,
        anilistIdResolver: (HomeMediaItem) -> Int?,
    ): List<HomeMediaItem> {
        val canonOrder = graph.canonSeasons.mapIndexed { index, node -> node.anilistId to index }.toMap()
        val relatedOrder = graph.relatedMedia.mapIndexed { index, node ->
            node.anilistId to
                (index + graph.canonSeasons.size)
        }.toMap()

        return items.sortedWith(
            compareBy<HomeMediaItem> { item ->
                val anilistId = anilistIdResolver(item)
                when {
                    anilistId != null && anilistId in canonOrder -> canonOrder[anilistId]!!
                    anilistId != null && anilistId in relatedOrder -> relatedOrder[anilistId]!!
                    else -> Int.MAX_VALUE
                }
            }.thenBy { it.year ?: "9999" }
                .thenBy { it.title },
        )
    }
}
