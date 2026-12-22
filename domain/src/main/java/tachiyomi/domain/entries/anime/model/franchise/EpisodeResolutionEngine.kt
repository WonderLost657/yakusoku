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
 * Metadata-driven episode resolution engine that translates an AniList season and episode
 * into the correct episode in a streaming provider's catalog.
 *
 * Core rule: Never trade correctness for an automatic match.
 * An explicit unresolved or ambiguous result is always preferred over guessing.
 */
object EpisodeResolutionEngine {

    private const val FLOAT_EPSILON = 0.0001

    /**
     * Resolves a target AniList episode within a provider catalog.
     *
     * @param targetAnilistId AniList ID of the target season/installment.
     * @param targetAnilistEpisodeNumber Local episode number within that AniList installment.
     * @param franchiseGraph Validated franchise graph containing the target and related installments.
     * @param offsetTable Computed offset table for the franchise graph.
     * @param catalogEntry Provider catalog entry metadata.
     * @param providerEpisodes Available episodes in this provider entry.
     * @param existingMappings Optional explicit identity mappings (e.g. Kitsu or provider episode IDs).
     */
    fun resolve(
        targetAnilistId: Int,
        targetAnilistEpisodeNumber: Double,
        franchiseGraph: FranchiseGraph,
        offsetTable: FranchiseOffsetTable,
        catalogEntry: ProviderCatalogEntry,
        providerEpisodes: List<ProviderEpisode>,
        existingMappings: Map<String, String> = emptyMap(),
    ): EpisodeResolutionResult {
        // Tier 0: Catalog Entry Scope Validation
        if (catalogEntry.entryId.isBlank() || catalogEntry.providerId.isBlank()) {
            return EpisodeResolutionResult(
                targetAnilistId = targetAnilistId,
                targetAnilistEpisodeNumber = targetAnilistEpisodeNumber,
                providerEntryId = catalogEntry.entryId,
                resolvedProviderEpisodeId = null,
                resolvedProviderEpisodeNumber = null,
                detectedLayout = null,
                appliedCourOffset = null,
                appliedAbsoluteOffset = null,
                offsetReliability = EpisodeCountProvenance.UNKNOWN,
                confidence = LayoutConfidence.UNRESOLVED,
                status = ResolutionStatus.UNRESOLVED_UNKNOWN_OFFSET,
                diagnosticExplanation =
                "Missing or insufficient catalog-entry identity: providerId or entryId is blank",
                matchedByIdentity = false,
            )
        }

        // Tier 1: Exact Identity-Based Resolution
        val identityMatchKey = "$targetAnilistId:$targetAnilistEpisodeNumber"
        val explicitEpisodeId = existingMappings[identityMatchKey] ?: existingMappings["episode_id:$identityMatchKey"]
        val kitsuTargetKey = existingMappings["kitsu_episode_id:$identityMatchKey"]

        val hasIdentityCandidate = explicitEpisodeId != null || kitsuTargetKey != null

        if (hasIdentityCandidate) {
            // Validate provider scope: do not allow identities from other providers
            val mappingProviderId = existingMappings["provider_id"] ?: existingMappings["provider_id:$identityMatchKey"]
            val isProviderMismatch = mappingProviderId != null && mappingProviderId != catalogEntry.providerId

            // Validate catalog entry scope: do not allow identities from other catalog entries
            val mappingEntryId = existingMappings["provider_entry_id"]
                ?: existingMappings["provider_entry_id:$identityMatchKey"]
            val isEntryMismatch = mappingEntryId != null && mappingEntryId != catalogEntry.entryId

            // Validate AniList installment scope: do not allow identities from other installments
            val mappingAnilistId = existingMappings["target_anilist_id"]
                ?: existingMappings["anilist_id:$identityMatchKey"]
            val isInstallmentMismatch = mappingAnilistId != null && mappingAnilistId.toIntOrNull() != targetAnilistId

            // Validate season scope: do not allow identities from other seasons
            val mappingSeason = existingMappings["season:$identityMatchKey"]?.toIntOrNull()
                ?: existingMappings["season"]?.toIntOrNull()
            val targetSeason = offsetTable.getOffsets(targetAnilistId)?.seasonNumber
            val isSeasonMismatch = mappingSeason != null && targetSeason != null && mappingSeason != targetSeason

            val isStaleMapping = existingMappings["is_stale:$identityMatchKey"] == "true" ||
                existingMappings["is_stale"] == "true"

            val hasScopeViolation = isProviderMismatch ||
                isEntryMismatch ||
                isInstallmentMismatch ||
                isSeasonMismatch ||
                isStaleMapping

            if (!hasScopeViolation) {
                if (explicitEpisodeId != null) {
                    val matchedEps = providerEpisodes.filter { it.episodeId == explicitEpisodeId }
                    if (matchedEps.size > 1) {
                        return EpisodeResolutionResult(
                            targetAnilistId = targetAnilistId,
                            targetAnilistEpisodeNumber = targetAnilistEpisodeNumber,
                            providerEntryId = catalogEntry.entryId,
                            resolvedProviderEpisodeId = null,
                            resolvedProviderEpisodeNumber = null,
                            detectedLayout = CatalogLayout.EXACT_PART,
                            appliedCourOffset = 0,
                            appliedAbsoluteOffset = null,
                            offsetReliability = EpisodeCountProvenance.VERIFIED_EXTERNAL,
                            confidence = LayoutConfidence.AMBIGUOUS,
                            status = ResolutionStatus.AMBIGUOUS,
                            diagnosticExplanation =
                            "Ambiguous identity match: multiple episodes match episode ID '$explicitEpisodeId'",
                            matchedByIdentity = true,
                        )
                    } else if (matchedEps.size == 1) {
                        val matchedEp = matchedEps.first()
                        return EpisodeResolutionResult(
                            targetAnilistId = targetAnilistId,
                            targetAnilistEpisodeNumber = targetAnilistEpisodeNumber,
                            providerEntryId = catalogEntry.entryId,
                            resolvedProviderEpisodeId = matchedEp.episodeId,
                            resolvedProviderEpisodeNumber = matchedEp.episodeNumber,
                            detectedLayout = CatalogLayout.EXACT_PART,
                            appliedCourOffset = 0,
                            appliedAbsoluteOffset = null,
                            offsetReliability = EpisodeCountProvenance.VERIFIED_EXTERNAL,
                            confidence = LayoutConfidence.HIGH_CONFIDENCE,
                            status = ResolutionStatus.RESOLVED,
                            diagnosticExplanation =
                            "Resolved via exact episode identity mapping for key '$identityMatchKey'",
                            matchedByIdentity = true,
                        )
                    }
                }

                // Check if any episode in providerEpisodes has a matching Kitsu ID or external ID
                if (kitsuTargetKey != null) {
                    val matchedKitsu = providerEpisodes.filter {
                        it.kitsuId == kitsuTargetKey ||
                            it.externalId == kitsuTargetKey
                    }
                    if (matchedKitsu.size > 1) {
                        return EpisodeResolutionResult(
                            targetAnilistId = targetAnilistId,
                            targetAnilistEpisodeNumber = targetAnilistEpisodeNumber,
                            providerEntryId = catalogEntry.entryId,
                            resolvedProviderEpisodeId = null,
                            resolvedProviderEpisodeNumber = null,
                            detectedLayout = CatalogLayout.EXACT_PART,
                            appliedCourOffset = 0,
                            appliedAbsoluteOffset = null,
                            offsetReliability = EpisodeCountProvenance.VERIFIED_EXTERNAL,
                            confidence = LayoutConfidence.AMBIGUOUS,
                            status = ResolutionStatus.AMBIGUOUS,
                            diagnosticExplanation =
                            "Ambiguous identity match: multiple episodes share Kitsu ID '$kitsuTargetKey'",
                            matchedByIdentity = true,
                        )
                    } else if (matchedKitsu.size == 1) {
                        val matchedEp = matchedKitsu.first()
                        return EpisodeResolutionResult(
                            targetAnilistId = targetAnilistId,
                            targetAnilistEpisodeNumber = targetAnilistEpisodeNumber,
                            providerEntryId = catalogEntry.entryId,
                            resolvedProviderEpisodeId = matchedEp.episodeId,
                            resolvedProviderEpisodeNumber = matchedEp.episodeNumber,
                            detectedLayout = CatalogLayout.EXACT_PART,
                            appliedCourOffset = 0,
                            appliedAbsoluteOffset = null,
                            offsetReliability = EpisodeCountProvenance.VERIFIED_EXTERNAL,
                            confidence = LayoutConfidence.HIGH_CONFIDENCE,
                            status = ResolutionStatus.RESOLVED,
                            diagnosticExplanation = "Resolved via exact Kitsu/external episode identity match",
                            matchedByIdentity = true,
                        )
                    }
                }
            }
        }

        // Tier 2: Provider Catalog Layout Detection
        val layoutResult = ProviderCatalogLayoutResolver.resolveLayout(
            targetAnilistId = targetAnilistId,
            franchiseGraph = franchiseGraph,
            offsetTable = offsetTable,
            catalogEntry = catalogEntry,
            providerEpisodes = providerEpisodes,
        )

        val targetOffsetMeta = offsetTable.getOffsets(targetAnilistId)
        val offsetReliability = targetOffsetMeta?.countProvenance ?: EpisodeCountProvenance.UNKNOWN

        // Handle Ambiguous Layout
        if (layoutResult.confidence == LayoutConfidence.AMBIGUOUS || layoutResult.layout == null) {
            return EpisodeResolutionResult(
                targetAnilistId = targetAnilistId,
                targetAnilistEpisodeNumber = targetAnilistEpisodeNumber,
                providerEntryId = catalogEntry.entryId,
                resolvedProviderEpisodeId = null,
                resolvedProviderEpisodeNumber = null,
                detectedLayout = null,
                appliedCourOffset = null,
                appliedAbsoluteOffset = null,
                offsetReliability = offsetReliability,
                confidence = LayoutConfidence.AMBIGUOUS,
                status = ResolutionStatus.AMBIGUOUS,
                diagnosticExplanation = "Ambiguous catalog layout: cannot safely determine episode offset. " +
                    layoutResult.conflictingInterpretations.joinToString("; "),
            )
        }

        // Handle Unresolved Layout / Unknown Offset
        if (layoutResult.confidence == LayoutConfidence.UNRESOLVED) {
            return EpisodeResolutionResult(
                targetAnilistId = targetAnilistId,
                targetAnilistEpisodeNumber = targetAnilistEpisodeNumber,
                providerEntryId = catalogEntry.entryId,
                resolvedProviderEpisodeId = null,
                resolvedProviderEpisodeNumber = null,
                detectedLayout = layoutResult.layout,
                appliedCourOffset = null,
                appliedAbsoluteOffset = null,
                offsetReliability = offsetReliability,
                confidence = LayoutConfidence.UNRESOLVED,
                status = ResolutionStatus.UNRESOLVED_UNKNOWN_OFFSET,
                diagnosticExplanation = "Unresolved offset: " + layoutResult.missingEvidence.joinToString("; "),
            )
        }

        // Tier 3: Compute Expected Provider Episode Number
        val expectedProviderNumber: Double = when (layoutResult.layout) {
            CatalogLayout.EXACT_PART -> {
                targetAnilistEpisodeNumber
            }
            CatalogLayout.CONTINUOUS_PART -> {
                if (layoutResult.appliedCourOffset == null || !layoutResult.isOffsetVerified) {
                    return EpisodeResolutionResult(
                        targetAnilistId = targetAnilistId,
                        targetAnilistEpisodeNumber = targetAnilistEpisodeNumber,
                        providerEntryId = catalogEntry.entryId,
                        resolvedProviderEpisodeId = null,
                        resolvedProviderEpisodeNumber = null,
                        detectedLayout = CatalogLayout.CONTINUOUS_PART,
                        appliedCourOffset = null,
                        appliedAbsoluteOffset = null,
                        offsetReliability = EpisodeCountProvenance.UNKNOWN,
                        confidence = LayoutConfidence.UNRESOLVED,
                        status = ResolutionStatus.UNRESOLVED_UNKNOWN_OFFSET,
                        diagnosticExplanation =
                        "Preceding split-cour episode counts are unverified; cannot resolve continuous part " +
                            "episode",
                    )
                }
                targetAnilistEpisodeNumber + layoutResult.appliedCourOffset
            }
            CatalogLayout.MERGED_SEASON -> {
                targetAnilistEpisodeNumber + layoutResult.appliedMergedSeasonOffset
            }
            CatalogLayout.ABSOLUTE_ROOT -> {
                if (layoutResult.appliedAbsoluteOffset == null || !layoutResult.isOffsetVerified) {
                    return EpisodeResolutionResult(
                        targetAnilistId = targetAnilistId,
                        targetAnilistEpisodeNumber = targetAnilistEpisodeNumber,
                        providerEntryId = catalogEntry.entryId,
                        resolvedProviderEpisodeId = null,
                        resolvedProviderEpisodeNumber = null,
                        detectedLayout = CatalogLayout.ABSOLUTE_ROOT,
                        appliedCourOffset = layoutResult.appliedCourOffset,
                        appliedAbsoluteOffset = null,
                        offsetReliability = EpisodeCountProvenance.UNKNOWN,
                        confidence = LayoutConfidence.UNRESOLVED,
                        status = ResolutionStatus.UNRESOLVED_UNKNOWN_OFFSET,
                        diagnosticExplanation =
                        "Preceding installment episode counts are unknown; cannot resolve absolute root episode",
                    )
                }
                targetAnilistEpisodeNumber + layoutResult.appliedAbsoluteOffset
            }
        }

        // Tier 4: Match in Provider Episode List
        val isTargetSpecial = targetAnilistEpisodeNumber < 0.0

        val candidates = providerEpisodes.filter { ep ->
            if (isTargetSpecial) {
                ep.isSpecial
            } else {
                !ep.isSpecial && abs(ep.episodeNumber - expectedProviderNumber) < FLOAT_EPSILON
            }
        }

        if (candidates.isEmpty()) {
            return EpisodeResolutionResult(
                targetAnilistId = targetAnilistId,
                targetAnilistEpisodeNumber = targetAnilistEpisodeNumber,
                providerEntryId = catalogEntry.entryId,
                resolvedProviderEpisodeId = null,
                resolvedProviderEpisodeNumber = expectedProviderNumber,
                detectedLayout = layoutResult.layout,
                appliedCourOffset = layoutResult.appliedCourOffset,
                appliedAbsoluteOffset = layoutResult.appliedAbsoluteOffset,
                offsetReliability = offsetReliability,
                confidence = layoutResult.confidence,
                status = ResolutionStatus.UNRESOLVED_MISSING_EPISODE,
                diagnosticExplanation =
                "Calculated provider episode $expectedProviderNumber does not exist in provider catalog",
            )
        }

        if (candidates.size > 1) {
            return EpisodeResolutionResult(
                targetAnilistId = targetAnilistId,
                targetAnilistEpisodeNumber = targetAnilistEpisodeNumber,
                providerEntryId = catalogEntry.entryId,
                resolvedProviderEpisodeId = null,
                resolvedProviderEpisodeNumber = expectedProviderNumber,
                detectedLayout = layoutResult.layout,
                appliedCourOffset = layoutResult.appliedCourOffset,
                appliedAbsoluteOffset = layoutResult.appliedAbsoluteOffset,
                offsetReliability = offsetReliability,
                confidence = LayoutConfidence.AMBIGUOUS,
                status = ResolutionStatus.AMBIGUOUS,
                diagnosticExplanation = "Multiple provider episodes match calculated number $expectedProviderNumber",
            )
        }

        val resolvedEp = candidates.first()
        return EpisodeResolutionResult(
            targetAnilistId = targetAnilistId,
            targetAnilistEpisodeNumber = targetAnilistEpisodeNumber,
            providerEntryId = catalogEntry.entryId,
            resolvedProviderEpisodeId = resolvedEp.episodeId,
            resolvedProviderEpisodeNumber = resolvedEp.episodeNumber,
            detectedLayout = layoutResult.layout,
            appliedCourOffset = layoutResult.appliedCourOffset,
            appliedAbsoluteOffset = layoutResult.appliedAbsoluteOffset,
            offsetReliability = offsetReliability,
            confidence = layoutResult.confidence,
            status = ResolutionStatus.RESOLVED,
            diagnosticExplanation =
            "Successfully resolved to provider episode ${resolvedEp.episodeNumber} (${resolvedEp.episodeId}) via " +
                "${layoutResult.layout}",
            matchedByIdentity = false,
        )
    }
}
