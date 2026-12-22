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

import kotlin.math.abs

/**
 * Resolves the catalog layout of a streaming provider entry relative to an AniList installment.
 *
 * Employs multi-source evidence:
 * 1. Exact provider identity or confirmed installment mapping.
 * 2. Exact episode identity match (e.g. Kitsu ID / external ID).
 * 3. Verified provider-to-AniList installment relationship.
 * 4. Strong title and catalog identity evidence.
 * 5. Verified episode-count and numbering evidence.
 *
 * Crucial safety rule: Never classifies an ambiguous 1..24 catalog as CONTINUOUS_PART,
 * MERGED_SEASON, or ABSOLUTE_ROOT based solely on its episode number range.
 */
object ProviderCatalogLayoutResolver {

    private val MULTI_SEASON_REGEX = Regex(
        """(?i)(?:Seasons?|S)\s*(\d+)\s*(?:-|–|&|and|\+)\s*(\d+)""",
    )

    /**
     * Resolves the provider catalog layout for a given target AniList installment.
     */
    fun resolveLayout(
        targetAnilistId: Int,
        franchiseGraph: FranchiseGraph,
        offsetTable: FranchiseOffsetTable,
        catalogEntry: ProviderCatalogEntry,
        providerEpisodes: List<ProviderEpisode>,
    ): ProviderCatalogLayout {
        val supportingEvidence = mutableListOf<String>()
        val missingEvidence = mutableListOf<String>()
        val conflictingInterpretations = mutableListOf<String>()

        if (catalogEntry.entryId.isBlank() || catalogEntry.providerId.isBlank()) {
            return ProviderCatalogLayout(
                layout = null,
                confidence = LayoutConfidence.UNRESOLVED,
                targetAnilistId = targetAnilistId,
                providerEntryId = catalogEntry.entryId,
                missingEvidence = listOf("Missing or blank providerId or entryId in catalog entry"),
            )
        }

        val targetNode = franchiseGraph.canonSeasons.find { it.anilistId == targetAnilistId }
            ?: franchiseGraph.relatedMedia.find { it.anilistId == targetAnilistId }

        if (targetNode == null) {
            return ProviderCatalogLayout(
                layout = null,
                confidence = LayoutConfidence.UNRESOLVED,
                targetAnilistId = targetAnilistId,
                providerEntryId = catalogEntry.entryId,
                missingEvidence = listOf("Target AniList ID $targetAnilistId not found in franchise graph"),
            )
        }

        val graphIds = (franchiseGraph.canonSeasons + franchiseGraph.relatedMedia).map { it.anilistId }.toSet()
        if (catalogEntry.matchedAnilistIds.any { it !in graphIds } ||
            !FranchiseIdentity.sameFranchiseTitle(
                catalogEntry.title,
                listOfNotNull(
                    targetNode.title,
                    targetNode.englishTitle,
                    targetNode.romajiTitle,
                    targetNode.nativeTitle,
                ) +
                    targetNode.synonyms,
            )
        ) {
            return ProviderCatalogLayout(
                layout = null,
                confidence = LayoutConfidence.UNRESOLVED,
                targetAnilistId = targetAnilistId,
                providerEntryId = catalogEntry.entryId,
                conflictingInterpretations = listOf(
                    "Provider catalog identity does not belong to the target franchise",
                ),
            )
        }

        val targetOffsets = offsetTable.getOffsets(targetAnilistId)
        val courOffset = targetOffsets?.courOffset
        val isCourOffsetVerified = targetOffsets?.isCourOffsetVerified == true
        val absoluteOffset = targetOffsets?.absoluteOffset
        val isAbsoluteVerified = targetOffsets?.isAbsoluteOffsetVerified == true

        // Filter out specials from regular sequential numbering analysis
        val sequentialEpisodes = providerEpisodes.filter { !it.isSpecial && it.episodeNumber > 0.0 }
        val minEp = sequentialEpisodes.minOfOrNull { it.episodeNumber } ?: catalogEntry.episodeRangeStart ?: 1.0
        val maxEp = sequentialEpisodes.maxOfOrNull { it.episodeNumber } ?: catalogEntry.episodeRangeEnd ?: 1.0
        val totalProviderEps = if (sequentialEpisodes.isNotEmpty()) {
            sequentialEpisodes.size
        } else {
            (
                catalogEntry.totalEpisodes
                    ?: 0
                )
        }

        // Title parsing
        val entryParsed = FranchiseOffsetCalculator.parseSeasonPart(catalogEntry.title)
        val targetParsed = FranchiseOffsetCalculator.parseSeasonPart(targetNode.title)

        // Tier 1: Explicit mapping in catalog entry
        if (catalogEntry.matchedAnilistIds.contains(targetAnilistId)) {
            supportingEvidence.add("Catalog entry explicitly matched to AniList ID $targetAnilistId")

            if (catalogEntry.matchedAnilistIds.size > 1) {
                // Multi-season merged entry
                supportingEvidence.add(
                    "Catalog contains multiple matched AniList seasons: ${catalogEntry.matchedAnilistIds}",
                )
                val mergedOffset =
                    calculateMergedSeasonOffset(
                        targetAnilistId,
                        catalogEntry.matchedAnilistIds,
                        franchiseGraph,
                        offsetTable,
                    )
                return ProviderCatalogLayout(
                    layout = CatalogLayout.MERGED_SEASON,
                    confidence = LayoutConfidence.HIGH_CONFIDENCE,
                    appliedCourOffset = courOffset,
                    appliedAbsoluteOffset = absoluteOffset,
                    appliedMergedSeasonOffset = mergedOffset ?: 0,
                    targetAnilistId = targetAnilistId,
                    providerEntryId = catalogEntry.entryId,
                    supportingEvidence = supportingEvidence,
                    isOffsetVerified = mergedOffset != null,
                )
            } else {
                supportingEvidence.add("Single matched AniList ID confirms EXACT_PART layout")
                return ProviderCatalogLayout(
                    layout = CatalogLayout.EXACT_PART,
                    confidence = LayoutConfidence.HIGH_CONFIDENCE,
                    appliedCourOffset = 0,
                    appliedAbsoluteOffset = absoluteOffset,
                    appliedMergedSeasonOffset = 0,
                    targetAnilistId = targetAnilistId,
                    providerEntryId = catalogEntry.entryId,
                    supportingEvidence = supportingEvidence,
                    isOffsetVerified = true,
                )
            }
        }

        // Tier 2: Check for Multi-Season Title (MERGED_SEASON)
        val multiSeasonMatch = MULTI_SEASON_REGEX.find(catalogEntry.title)
        if (multiSeasonMatch != null) {
            val startSeason = multiSeasonMatch.groupValues[1].toIntOrNull() ?: 1
            val endSeason = multiSeasonMatch.groupValues[2].toIntOrNull() ?: startSeason
            supportingEvidence.add(
                "Catalog title explicitly covers seasons $startSeason to $endSeason: '${catalogEntry.title}'",
            )

            val targetSeason = targetOffsets?.seasonNumber ?: targetParsed.seasonNumber ?: 1
            if (targetSeason in startSeason..endSeason) {
                val mergedIds = franchiseGraph.canonSeasons
                    .filter {
                        val s = offsetTable.getOffsets(it.anilistId)?.seasonNumber
                            ?: FranchiseOffsetCalculator.parseSeasonPart(it.title).seasonNumber ?: 1
                        s in startSeason..endSeason
                    }
                    .map { it.anilistId }

                val mergedOffset = calculateMergedSeasonOffset(targetAnilistId, mergedIds, franchiseGraph, offsetTable)
                if (mergedOffset != null) {
                    supportingEvidence.add("Calculated merged season offset: $mergedOffset")
                    return ProviderCatalogLayout(
                        layout = CatalogLayout.MERGED_SEASON,
                        confidence = LayoutConfidence.HIGH_CONFIDENCE,
                        appliedCourOffset = courOffset,
                        appliedAbsoluteOffset = absoluteOffset,
                        appliedMergedSeasonOffset = mergedOffset,
                        targetAnilistId = targetAnilistId,
                        providerEntryId = catalogEntry.entryId,
                        supportingEvidence = supportingEvidence,
                        isOffsetVerified = true,
                    )
                } else {
                    missingEvidence.add("Preceding merged season episode count is unverified")
                    return ProviderCatalogLayout(
                        layout = CatalogLayout.MERGED_SEASON,
                        confidence = LayoutConfidence.UNRESOLVED,
                        targetAnilistId = targetAnilistId,
                        providerEntryId = catalogEntry.entryId,
                        supportingEvidence = supportingEvidence,
                        missingEvidence = missingEvidence,
                        isOffsetVerified = false,
                    )
                }
            }
        }

        // Tier 3: Check for ABSOLUTE_ROOT Layout
        if (catalogEntry.isFranchiseRoot) {
            supportingEvidence.add("Catalog entry explicitly designated as franchise root")

            if (franchiseGraph.integrity != GraphIntegrity.VALID) {
                conflictingInterpretations.add(
                    "Franchise graph integrity is ${franchiseGraph.integrity}; cannot calculate absolute root offsets safely",
                )
                return ProviderCatalogLayout(
                    layout = CatalogLayout.ABSOLUTE_ROOT,
                    confidence = LayoutConfidence.UNRESOLVED,
                    targetAnilistId = targetAnilistId,
                    providerEntryId = catalogEntry.entryId,
                    supportingEvidence = supportingEvidence,
                    conflictingInterpretations = conflictingInterpretations,
                    isOffsetVerified = false,
                )
            }

            if (!isAbsoluteVerified || absoluteOffset == null) {
                missingEvidence.add(
                    "Absolute franchise offset unverified: preceding canon installments have unknown episode counts",
                )
                return ProviderCatalogLayout(
                    layout = CatalogLayout.ABSOLUTE_ROOT,
                    confidence = LayoutConfidence.UNRESOLVED,
                    targetAnilistId = targetAnilistId,
                    providerEntryId = catalogEntry.entryId,
                    supportingEvidence = supportingEvidence,
                    missingEvidence = missingEvidence,
                    isOffsetVerified = false,
                )
            }

            supportingEvidence.add(
                "Franchise graph is VALID and all preceding canon counts verified; absolute offset = $absoluteOffset",
            )
            return ProviderCatalogLayout(
                layout = CatalogLayout.ABSOLUTE_ROOT,
                confidence = LayoutConfidence.HIGH_CONFIDENCE,
                appliedCourOffset = courOffset,
                appliedAbsoluteOffset = absoluteOffset,
                appliedMergedSeasonOffset = 0,
                targetAnilistId = targetAnilistId,
                providerEntryId = catalogEntry.entryId,
                supportingEvidence = supportingEvidence,
                isOffsetVerified = true,
            )
        }

        // Tier 4: Check for CONTINUOUS_PART Layout
        // Split-cour: e.g. Season 2 Part 2
        val targetPartNum = targetParsed.partNumber
        if (targetPartNum != null && targetPartNum > 1) {
            val partNum = targetPartNum
            val hasPartInEntry = entryParsed.partNumber == partNum ||
                catalogEntry.title.contains("Part $partNum", ignoreCase = true) ||
                catalogEntry.title.contains("Cour $partNum", ignoreCase = true)

            if (hasPartInEntry && minEp <= 1.0) {
                // Provider specifically has Part 2 as a separate entry, and numbers it 1..12!
                // That is EXACT_PART for Part 2! (Independent of Part 1 offset)
                supportingEvidence.add(
                    "Provider entry is specific to Part $partNum and numbers from 1..$totalProviderEps (EXACT_PART)",
                )
                return ProviderCatalogLayout(
                    layout = CatalogLayout.EXACT_PART,
                    confidence = LayoutConfidence.HIGH_CONFIDENCE,
                    appliedCourOffset = 0,
                    appliedAbsoluteOffset = absoluteOffset,
                    appliedMergedSeasonOffset = 0,
                    targetAnilistId = targetAnilistId,
                    providerEntryId = catalogEntry.entryId,
                    supportingEvidence = supportingEvidence,
                    isOffsetVerified = true,
                )
            }

            // Continuous part or whole season coverage requires a verified, non-null courOffset
            if (!isCourOffsetVerified || courOffset == null) {
                missingEvidence.add(
                    "Preceding split-cour episode counts are unverified; cannot determine cour offset for Part $partNum",
                )
                return ProviderCatalogLayout(
                    layout = CatalogLayout.CONTINUOUS_PART,
                    confidence = LayoutConfidence.UNRESOLVED,
                    appliedCourOffset = null,
                    appliedAbsoluteOffset = absoluteOffset,
                    appliedMergedSeasonOffset = 0,
                    targetAnilistId = targetAnilistId,
                    providerEntryId = catalogEntry.entryId,
                    supportingEvidence = supportingEvidence,
                    missingEvidence = missingEvidence,
                    isOffsetVerified = false,
                )
            }

            // Subcase A: Entry is titled Part 2, but episode numbers start at (courOffset + 1) e.g. 13..24
            if (minEp > courOffset && maxEp >= minEp) {
                supportingEvidence.add(
                    "Catalog episode numbers start at $minEp (> courOffset $courOffset) matching continuous part numbering",
                )
                return ProviderCatalogLayout(
                    layout = CatalogLayout.CONTINUOUS_PART,
                    confidence = LayoutConfidence.HIGH_CONFIDENCE,
                    appliedCourOffset = courOffset,
                    appliedAbsoluteOffset = absoluteOffset,
                    appliedMergedSeasonOffset = 0,
                    targetAnilistId = targetAnilistId,
                    providerEntryId = catalogEntry.entryId,
                    supportingEvidence = supportingEvidence,
                    isOffsetVerified = true,
                )
            }

            // Subcase B: Entry covers entire season (e.g. S2 1..24) and title does NOT say Part 1 exclusively
            val declaredTotal = catalogEntry.totalEpisodes ?: totalProviderEps
            val entryIsWholeSeason = (entryParsed.seasonNumber != null && entryParsed.partNumber == null) ||
                catalogEntry.title.contains("Season ${targetParsed.seasonNumber}", ignoreCase = true) ||
                (
                    catalogEntry.seasonNumber != null &&
                        catalogEntry.seasonNumber == targetParsed.seasonNumber &&
                        catalogEntry.partNumber == null
                    )

            if (entryIsWholeSeason && (declaredTotal > courOffset || totalProviderEps > courOffset)) {
                supportingEvidence.add(
                    "Catalog covers full split-cour season with declared/actual episodes (total $declaredTotal); continuous part applied for Part $partNum",
                )
                return ProviderCatalogLayout(
                    layout = CatalogLayout.CONTINUOUS_PART,
                    confidence = LayoutConfidence.HIGH_CONFIDENCE,
                    appliedCourOffset = courOffset,
                    appliedAbsoluteOffset = absoluteOffset,
                    appliedMergedSeasonOffset = 0,
                    targetAnilistId = targetAnilistId,
                    providerEntryId = catalogEntry.entryId,
                    supportingEvidence = supportingEvidence,
                    isOffsetVerified = true,
                )
            }
        }

        // Cross-season protection: never match Season > 1 to an unnumbered / Season 1 installment
        val targetSeasonNum = targetParsed.seasonNumber ?: targetOffsets?.seasonNumber ?: 1
        val entrySeasonNum = entryParsed.seasonNumber ?: catalogEntry.seasonNumber

        val isTargetSeasonMatch = when {
            entrySeasonNum != null && entrySeasonNum > 1 && targetSeasonNum == 1 -> false
            targetSeasonNum > 1 && entrySeasonNum != null && entrySeasonNum != targetSeasonNum -> false
            targetSeasonNum > 1 && catalogEntry.title.contains("Season $targetSeasonNum", ignoreCase = true) -> true
            entrySeasonNum == targetSeasonNum -> true
            targetParsed.seasonNumber == null && entryParsed.seasonNumber == null -> true
            else -> false
        }

        // Cross-part protection: never match Part > 1 to an unnumbered / Part 1 installment
        val entryPartNum = entryParsed.partNumber ?: catalogEntry.partNumber
        val isTargetPartMatch = when {
            entryPartNum != null && entryPartNum > 1 && (targetPartNum == null || targetPartNum == 1) -> false
            targetPartNum != null && targetPartNum > 1 && (entryPartNum == null || entryPartNum == 1) -> false
            entryPartNum != null && targetPartNum != null -> entryPartNum == targetPartNum
            entryPartNum == null && (targetPartNum == null || targetPartNum == 1) -> true
            else -> false
        }

        val targetEpCount = targetNode.episodes
        val countMatchesTarget =
            targetEpCount != null && (totalProviderEps == targetEpCount || abs(totalProviderEps - targetEpCount) <= 1)

        if (isTargetSeasonMatch && isTargetPartMatch && (minEp <= 1.0 || totalProviderEps == targetEpCount)) {
            val targetAliases =
                listOfNotNull(
                    targetNode.title,
                    targetNode.englishTitle,
                    targetNode.romajiTitle,
                    targetNode.nativeTitle,
                ) +
                    targetNode.synonyms
            val hasExplicitSeasonTitle = entryParsed.seasonNumber != null ||
                entryParsed.partNumber != null ||
                catalogEntry.seasonNumber != null ||
                catalogEntry.partNumber != null ||
                FranchiseIdentity.matchesTitle(catalogEntry.title, targetAliases)

            if (hasExplicitSeasonTitle || countMatchesTarget) {
                supportingEvidence.add("Catalog matches target season/part with 1-based episode indexing (EXACT_PART)")
                return ProviderCatalogLayout(
                    layout = CatalogLayout.EXACT_PART,
                    confidence = if (hasExplicitSeasonTitle &&
                        countMatchesTarget
                    ) {
                        LayoutConfidence.HIGH_CONFIDENCE
                    } else {
                        LayoutConfidence.MEDIUM_CONFIDENCE
                    },
                    appliedCourOffset = 0,
                    appliedAbsoluteOffset = absoluteOffset,
                    appliedMergedSeasonOffset = 0,
                    targetAnilistId = targetAnilistId,
                    providerEntryId = catalogEntry.entryId,
                    supportingEvidence = supportingEvidence,
                    isOffsetVerified = true,
                )
            }
        }

        // Ambiguous Catalog Detection (§4.2 & §9.2)
        // If the catalog just has episodes 1..24 without qualifying title or metadata,
        // it cannot be assumed to be CONTINUOUS_PART, MERGED_SEASON, or ABSOLUTE_ROOT!
        conflictingInterpretations.add(
            "Catalog has $totalProviderEps episodes (range $minEp..$maxEp) with no qualifying season/part indicators",
        )
        conflictingInterpretations.add(
            "Could represent a single season, 2 cours, 2 merged seasons, or a partial franchise sequence",
        )

        return ProviderCatalogLayout(
            layout = null,
            confidence = LayoutConfidence.AMBIGUOUS,
            targetAnilistId = targetAnilistId,
            providerEntryId = catalogEntry.entryId,
            conflictingInterpretations = conflictingInterpretations,
            missingEvidence = listOf(
                "Missing explicit season/part designator or confirmed provider-to-installment mapping",
            ),
            isOffsetVerified = false,
        )
    }

    private fun calculateMergedSeasonOffset(
        targetAnilistId: Int,
        mergedAnilistIds: List<Int>,
        franchiseGraph: FranchiseGraph,
        offsetTable: FranchiseOffsetTable,
    ): Int? {
        val targetIdx = mergedAnilistIds.indexOf(targetAnilistId)
        if (targetIdx <= 0) return 0 // Target is first season in merged set

        var runningMergedOffset = 0
        for (i in 0 until targetIdx) {
            val precedingId = mergedAnilistIds[i]
            val node = franchiseGraph.canonSeasons.find { it.anilistId == precedingId }
            val count = node?.episodes
            val offsetMeta = offsetTable.getOffsets(precedingId)

            if (count != null &&
                count > 0 &&
                offsetMeta?.countProvenance != EpisodeCountProvenance.UNKNOWN &&
                offsetMeta?.countProvenance != EpisodeCountProvenance.CONFLICTING
            ) {
                runningMergedOffset += count
            } else {
                return null // Preceding season episode count is unknown or conflicting
            }
        }
        return runningMergedOffset
    }
}
