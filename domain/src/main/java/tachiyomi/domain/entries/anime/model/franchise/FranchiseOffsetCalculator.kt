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

/**
 * Calculates structural episode offsets across anime franchise installments.
 *
 * Maintains absolute independence between:
 * - Cour offsets (preceding verified episodes within the same season / split-cour)
 * - Absolute franchise offsets (preceding verified episodes across all canon seasons)
 *
 * Adheres strictly to unknown-count propagation and graph integrity rules:
 * - Never guesses 12 episodes when metadata is missing.
 * - Unknown episode counts invalidate downstream absolute franchise offsets,
 *   while independent cour offsets within later seasons remain intact.
 * - Cyclic and Conflicted graphs reject canonical offset calculation.
 * - Branched graphs restrict linear franchise-wide offsets.
 * - Related media (specials, movies, OVAs) are isolated and never contribute to season offsets.
 */
object FranchiseOffsetCalculator {

    private val PART_REGEX = Regex(
        """(?i)(?:Season\s+(\d+)\s+)?(?:Part|Cour)\s+(\d+)|(?:(\d+)(?:nd|rd|th|st)\s+(?:Season\s+)?(?:Part|Cour))"""
    )
    private val SEASON_REGEX = Regex(
        """(?i)(?:Season\s+(\d+)|(\d+)(?:nd|rd|th|st)\s+Season)"""
    )

    data class ParsedSeasonPart(
        val seasonNumber: Int?,
        val partNumber: Int?,
    )

    fun parseSeasonPart(title: String): ParsedSeasonPart {
        var seasonNum: Int? = null
        var partNum: Int? = null

        val partMatch = PART_REGEX.find(title)
        if (partMatch != null) {
            val s1 = partMatch.groupValues[1].toIntOrNull()
            val p1 = partMatch.groupValues[2].toIntOrNull()
            val p2 = partMatch.groupValues[3].toIntOrNull()
            seasonNum = s1
            partNum = p1 ?: p2
        }

        if (seasonNum == null) {
            val seasonMatch = SEASON_REGEX.find(title)
            if (seasonMatch != null) {
                seasonNum = seasonMatch.groupValues[1].toIntOrNull() ?: seasonMatch.groupValues[2].toIntOrNull()
            }
        }

        return ParsedSeasonPart(seasonNumber = seasonNum, partNumber = partNum)
    }

    /**
     * Calculates installment offsets for the provided [FranchiseGraph].
     *
     * @param graph Validated canonical franchise graph.
     * @param countOverrides Optional explicit episode count overrides with provenance.
     */
    fun calculateOffsets(
        graph: FranchiseGraph,
        countOverrides: Map<Int, InstallmentEpisodeCount> = emptyMap(),
    ): FranchiseOffsetTable {
        val diagnosticNotes = mutableListOf<String>()

        // 1. Graph Integrity Rejection
        if (graph.integrity == GraphIntegrity.CYCLIC) {
            return FranchiseOffsetTable(
                franchiseId = graph.franchiseId,
                offsets = emptyMap(),
                integrity = graph.integrity,
                unverifiedInstallmentIds = graph.canonSeasons.map { it.anilistId }.toSet(),
                diagnosticNotes = listOf("Rejected: Directed cycles detected in franchise graph (CYCLIC)"),
            )
        }

        if (graph.integrity == GraphIntegrity.CONFLICTED) {
            return FranchiseOffsetTable(
                franchiseId = graph.franchiseId,
                offsets = emptyMap(),
                integrity = graph.integrity,
                unverifiedInstallmentIds = graph.canonSeasons.map { it.anilistId }.toSet(),
                diagnosticNotes = listOf("Rejected: Contradictory relationship directions in franchise graph (CONFLICTED)"),
            )
        }

        if (graph.integrity == GraphIntegrity.INCOMPLETE) {
            diagnosticNotes.add("Incomplete graph traversal: franchise-wide offsets may be unverified")
        }

        if (graph.integrity == GraphIntegrity.BRANCHED) {
            diagnosticNotes.add("Branched graph: alternative branches reject arbitrary linear absolute offsets")
        }

        // 2. Resolve Provenance and Verified Counts for Canon Seasons
        data class ResolvedCount(
            val count: Int?,
            val provenance: EpisodeCountProvenance,
        )

        val canonCounts = graph.canonSeasons.associate { node ->
            val override = countOverrides[node.anilistId]
            val resolved = when {
                override != null -> ResolvedCount(override.count, override.provenance)
                node.episodes != null && node.episodes > 0 -> ResolvedCount(node.episodes, EpisodeCountProvenance.VERIFIED_ANILIST)
                else -> ResolvedCount(null, EpisodeCountProvenance.UNKNOWN)
            }
            node.anilistId to resolved
        }

        // 3. Detect Cour / Part Groupings among Canon Seasons
        // Group consecutive canon seasons that share the same season number or part designation
        val seasonParts = graph.canonSeasons.map { node ->
            val parsed = parseSeasonPart(node.title)
            val seasonNumber = parsed.seasonNumber ?: 1
            val partNumber = parsed.partNumber ?: 1
            Triple(node, seasonNumber, partNumber)
        }

        // Group by detected season number if multiple parts exist
        val seasonGroupMap = mutableMapOf<Int, MutableList<Triple<FranchiseNode, Int, Int>>>()
        for (item in seasonParts) {
            val sNum = item.second
            seasonGroupMap.getOrPut(sNum) { mutableListOf() }.add(item)
        }

        // 4. Calculate Cour Offsets
        val courOffsets = mutableMapOf<Int, Int>()
        val courMeta = mutableMapOf<Int, Triple<Int, Int, Int?>>() // anilistId -> (courIndex, totalCours, seasonNumber)

        for ((seasonNum, items) in seasonGroupMap) {
            if (items.size > 1 || items.any { it.third > 1 }) {
                // Split-cour structure within this season
                var runningCourOffset = 0
                for (idx in items.indices) {
                    val node = items[idx].first
                    val partNum = items[idx].third.coerceAtLeast(idx + 1)
                    courOffsets[node.anilistId] = runningCourOffset
                    courMeta[node.anilistId] = Triple(partNum, items.size, seasonNum)

                    val resolved = canonCounts[node.anilistId]
                    if (resolved?.count != null && resolved.provenance != EpisodeCountProvenance.UNKNOWN && resolved.provenance != EpisodeCountProvenance.CONFLICTING) {
                        runningCourOffset += resolved.count
                    } else {
                        // If a preceding part's count is unknown, subsequent parts cannot verify cour offset
                        runningCourOffset = 0
                    }
                }
            } else {
                // Single part standalone season
                val node = items.first().first
                courOffsets[node.anilistId] = 0
                courMeta[node.anilistId] = Triple(1, 1, seasonNum)
            }
        }

        // 5. Calculate Absolute Franchise Offsets
        val offsetsMap = mutableMapOf<Int, InstallmentOffsets>()
        val unverifiedIds = mutableSetOf<Int>()

        if (graph.canonSeasons.size == 1) {
            // Single-season anime has zero preceding offset
            val single = graph.canonSeasons.first()
            val resolved = canonCounts[single.anilistId] ?: ResolvedCount(null, EpisodeCountProvenance.UNKNOWN)
            val (cIdx, tCours, sNum) = courMeta[single.anilistId] ?: Triple(1, 1, 1)
            offsetsMap[single.anilistId] = InstallmentOffsets(
                anilistId = single.anilistId,
                courOffset = 0,
                absoluteOffset = 0,
                isAbsoluteOffsetVerified = true,
                countProvenance = resolved.provenance,
                courIndex = cIdx,
                totalCoursInSeason = tCours,
                seasonNumber = sNum,
            )
        } else {
            var runningAbsoluteOffset: Int? = 0
            var previousCountsAllVerified = true

            for (idx in graph.canonSeasons.indices) {
                val node = graph.canonSeasons[idx]
                val resolved = canonCounts[node.anilistId] ?: ResolvedCount(null, EpisodeCountProvenance.UNKNOWN)
                val courOffset = courOffsets[node.anilistId] ?: 0
                val (cIdx, tCours, sNum) = courMeta[node.anilistId] ?: Triple(1, 1, 1)

                val isAbsoluteVerified: Boolean
                val currentAbsoluteOffset: Int?

                if (graph.integrity == GraphIntegrity.BRANCHED) {
                    // Branching graphs reject linear absolute offsets unless completely unambiguous
                    currentAbsoluteOffset = if (idx == 0) 0 else null
                    isAbsoluteVerified = idx == 0
                    if (idx > 0) unverifiedIds.add(node.anilistId)
                } else if (graph.integrity == GraphIntegrity.INCOMPLETE && idx > 0) {
                    currentAbsoluteOffset = null
                    isAbsoluteVerified = false
                    unverifiedIds.add(node.anilistId)
                } else if (!previousCountsAllVerified || runningAbsoluteOffset == null) {
                    // Downstream installment receives unknown absolute offset
                    currentAbsoluteOffset = null
                    isAbsoluteVerified = false
                    unverifiedIds.add(node.anilistId)
                } else {
                    currentAbsoluteOffset = runningAbsoluteOffset
                    isAbsoluteVerified = true
                }

                offsetsMap[node.anilistId] = InstallmentOffsets(
                    anilistId = node.anilistId,
                    courOffset = courOffset,
                    absoluteOffset = currentAbsoluteOffset,
                    isAbsoluteOffsetVerified = isAbsoluteVerified,
                    countProvenance = resolved.provenance,
                    courIndex = cIdx,
                    totalCoursInSeason = tCours,
                    seasonNumber = sNum,
                )

                // Update running absolute count for next canon installments
                if (resolved.count != null &&
                    resolved.provenance != EpisodeCountProvenance.UNKNOWN &&
                    resolved.provenance != EpisodeCountProvenance.CONFLICTING
                ) {
                    runningAbsoluteOffset = runningAbsoluteOffset?.plus(resolved.count)
                } else {
                    previousCountsAllVerified = false
                    runningAbsoluteOffset = null
                    unverifiedIds.add(node.anilistId)
                }
            }
        }

        // 6. Ensure Related Media are Isolated
        for (rel in graph.relatedMedia) {
            val override = countOverrides[rel.anilistId]
            val resolved = when {
                override != null -> ResolvedCount(override.count, override.provenance)
                rel.episodes != null && rel.episodes > 0 -> ResolvedCount(rel.episodes, EpisodeCountProvenance.VERIFIED_ANILIST)
                else -> ResolvedCount(null, EpisodeCountProvenance.UNKNOWN)
            }
            offsetsMap[rel.anilistId] = InstallmentOffsets(
                anilistId = rel.anilistId,
                courOffset = 0,
                absoluteOffset = null, // Related media does not participate in canonical sequence offsets
                isAbsoluteOffsetVerified = false,
                countProvenance = resolved.provenance,
                courIndex = 1,
                totalCoursInSeason = 1,
                seasonNumber = null,
            )
        }

        return FranchiseOffsetTable(
            franchiseId = graph.franchiseId,
            offsets = offsetsMap,
            integrity = graph.integrity,
            unverifiedInstallmentIds = unverifiedIds,
            diagnosticNotes = diagnosticNotes,
        )
    }
}
