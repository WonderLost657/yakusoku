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
        """(?i)(?:Season\s+(\d+)\s+)?(?:Part|Cour)\s+(\d+)|(?:(\d+)(?:nd|rd|th|st)\s+(?:Season\s+)?(?:Part|Cour))""",
    )
    private val SEASON_REGEX = Regex(
        """(?i)(?:Season\s+(\d+)|(\d+)(?:nd|rd|th|st)\s+Season)""",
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
                diagnosticNotes = listOf(
                    "Rejected: Contradictory relationship directions in franchise graph (CONFLICTED)",
                ),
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
                node.episodes != null && node.episodes > 0 -> ResolvedCount(
                    node.episodes,
                    EpisodeCountProvenance.VERIFIED_ANILIST,
                )
                else -> ResolvedCount(null, EpisodeCountProvenance.UNKNOWN)
            }
            node.anilistId to resolved
        }

        // 3. Detect Cour / Part Groupings among Canon Seasons
        // Split-cours require explicit part/cour evidence, never just sequence adjacency or shared unnumbered titles.
        val parsedSeasonParts = graph.canonSeasons.map { node ->
            val parsed = parseSeasonPart(node.title)
            Triple(node, parsed.seasonNumber, parsed.partNumber)
        }

        // Group into split-cour season ONLY when explicit part/cour designators exist
        val seasonGroupMap = mutableMapOf<Int, MutableList<Triple<FranchiseNode, Int?, Int?>>>()
        var syntheticSeasonCounter = 1000
        val explicitPartSeasons = parsedSeasonParts.filter { it.third != null }.map { it.second ?: 1 }.toSet()
        val explicitPartOneSeasons = parsedSeasonParts.filter { it.third == 1 }.map { it.second ?: 1 }.toSet()

        for (item in parsedSeasonParts) {
            val (node, seasonNum, partNum) = item
            if (partNum != null) {
                // Node has explicit Part/Cour designator
                val sKey = seasonNum ?: 1
                seasonGroupMap.getOrPut(sKey) { mutableListOf() }.add(item)
            } else if (seasonNum != null) {
                // Explicit season number (e.g. Season 2) without part designator
                // Only join an existing group if that group has parts belonging to the same season AND no explicit Part 1
                if (seasonNum in explicitPartSeasons && seasonNum !in explicitPartOneSeasons) {
                    seasonGroupMap.getOrPut(seasonNum) { mutableListOf() }.add(item)
                } else {
                    // Standalone season
                    seasonGroupMap[syntheticSeasonCounter++] = mutableListOf(item)
                }
            } else {
                // Separate unnumbered installment (e.g. sequel with subtitle) -> standalone season
                seasonGroupMap[syntheticSeasonCounter++] = mutableListOf(item)
            }
        }

        // 4. Calculate Cour Offsets
        val courOffsets = mutableMapOf<Int, Int?>()
        val isCourOffsetVerifiedMap = mutableMapOf<Int, Boolean>()
        val courMeta = mutableMapOf<Int, Triple<Int, Int, Int?>>() // anilistId -> (courIndex, totalCours, seasonNumber)

        for ((seasonKey, items) in seasonGroupMap) {
            val hasExplicitParts = items.any { it.third != null }
            if (items.size > 1 && hasExplicitParts) {
                // Proven split-cour structure within this season
                var runningCourOffset: Int? = 0
                var precedingCountsAllVerified = true

                // Part evidence, not graph encounter order, defines cour order.
                val orderedParts = items.sortedBy { it.third ?: 1 }
                for (idx in orderedParts.indices) {
                    val node = orderedParts[idx].first
                    val partNum = orderedParts[idx].third ?: 1

                    if (partNum != idx + 1) precedingCountsAllVerified = false
                    if (idx == 0 && partNum == 1) {
                        // Part 1 of a split-cour always has a legitimate verified cour offset of 0
                        courOffsets[node.anilistId] = 0
                        isCourOffsetVerifiedMap[node.anilistId] = true
                    } else if (precedingCountsAllVerified && runningCourOffset != null) {
                        courOffsets[node.anilistId] = runningCourOffset
                        isCourOffsetVerifiedMap[node.anilistId] = true
                    } else {
                        // Preceding part count is unverified/unknown/conflicting/untrusted
                        courOffsets[node.anilistId] = null
                        isCourOffsetVerifiedMap[node.anilistId] = false
                    }

                    courMeta[node.anilistId] = Triple(partNum, items.size, orderedParts[idx].second)

                    val resolved = canonCounts[node.anilistId]
                    val isCountTrusted = resolved?.count != null &&
                        resolved.count > 0 &&
                        resolved.provenance != EpisodeCountProvenance.UNKNOWN &&
                        resolved.provenance != EpisodeCountProvenance.CONFLICTING &&
                        resolved.provenance != EpisodeCountProvenance.DERIVED_PROVIDER

                    if (isCountTrusted && resolved?.count != null) {
                        runningCourOffset = runningCourOffset?.plus(resolved.count)
                    } else {
                        precedingCountsAllVerified = false
                        runningCourOffset = null
                    }
                }
            } else {
                // Standalone season or distinct sequel installment: legitimate verified cour offset of 0
                for (item in items) {
                    val node = item.first
                    val missingEarlierParts = (item.third ?: 1) > 1
                    courOffsets[node.anilistId] = if (missingEarlierParts) null else 0
                    isCourOffsetVerifiedMap[node.anilistId] = !missingEarlierParts
                    courMeta[node.anilistId] = Triple(item.third ?: 1, 1, item.second)
                }
            }
        }

        // 5. Calculate Absolute Franchise Offsets
        val offsetsMap = mutableMapOf<Int, InstallmentOffsets>()
        val unverifiedIds = mutableSetOf<Int>()

        // Identify linear prefix nodes before any branching point in a BRANCHED graph
        val canonIdSet = graph.canonSeasons.map { it.anilistId }.toSet()
        val branchedNodeIds = mutableSetOf<Int>()

        for (node in graph.canonSeasons) {
            val canonPrequels = node.prequels.filter { it in canonIdSet }
            if (canonPrequels.size > 1) {
                branchedNodeIds.add(node.anilistId)
            }
            val canonSequels = node.sequels.filter { it in canonIdSet }
            if (canonSequels.size > 1) {
                branchedNodeIds.addAll(canonSequels)
            }
        }
        // Propagate branched status downstream
        var changed = true
        while (changed) {
            changed = false
            for (node in graph.canonSeasons) {
                if (node.anilistId !in branchedNodeIds) {
                    val canonPrequels = node.prequels.filter { it in canonIdSet }
                    if (canonPrequels.any { it in branchedNodeIds }) {
                        branchedNodeIds.add(node.anilistId)
                        changed = true
                    }
                }
            }
        }

        if (graph.canonSeasons.size == 1) {
            // Single-season anime has zero preceding offset
            val single = graph.canonSeasons.first()
            val resolved = canonCounts[single.anilistId] ?: ResolvedCount(null, EpisodeCountProvenance.UNKNOWN)
            val (cIdx, tCours, sNum) = courMeta[single.anilistId] ?: Triple(1, 1, 1)
            offsetsMap[single.anilistId] = InstallmentOffsets(
                anilistId = single.anilistId,
                courOffset = courOffsets[single.anilistId],
                isCourOffsetVerified = isCourOffsetVerifiedMap[single.anilistId] == true,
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
                val (cIdx, tCours, sNum) = courMeta[node.anilistId] ?: Triple(1, 1, 1)

                val isAbsoluteVerified: Boolean
                val currentAbsoluteOffset: Int?

                val isNodeInBranchedRegion = graph.integrity == GraphIntegrity.BRANCHED &&
                    (node.anilistId in branchedNodeIds || (idx > 0 && branchedNodeIds.isEmpty()))

                if (isNodeInBranchedRegion) {
                    // Divergent branches reject linear absolute offsets; linear prefix before branch is preserved
                    currentAbsoluteOffset = null
                    isAbsoluteVerified = false
                    unverifiedIds.add(node.anilistId)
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
                    courOffset = courOffsets[node.anilistId],
                    isCourOffsetVerified = isCourOffsetVerifiedMap[node.anilistId] == true,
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
                    resolved.provenance != EpisodeCountProvenance.CONFLICTING &&
                    resolved.provenance != EpisodeCountProvenance.DERIVED_PROVIDER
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
                rel.episodes != null && rel.episodes > 0 -> ResolvedCount(
                    rel.episodes,
                    EpisodeCountProvenance.VERIFIED_ANILIST,
                )
                else -> ResolvedCount(null, EpisodeCountProvenance.UNKNOWN)
            }
            offsetsMap[rel.anilistId] = InstallmentOffsets(
                anilistId = rel.anilistId,
                courOffset = null,
                isCourOffsetVerified = false,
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
