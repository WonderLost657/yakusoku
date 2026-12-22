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

import eu.kanade.tachiyomi.animesource.model.SEpisode
import kotlinx.serialization.Serializable
import tachiyomi.domain.items.episode.model.Episode

/**
 * Explicit provenance indicating the source and reliability of an installment's episode count.
 */
@Serializable
enum class EpisodeCountProvenance {
    /**
     * Sourced from verified AniList metadata with positive count.
     */
    VERIFIED_ANILIST,

    /**
     * Authoritatively verified from a confirmed provider catalog.
     */
    VERIFIED_PROVIDER,

    /**
     * Verified from trusted external database (e.g. Kitsu).
     */
    VERIFIED_EXTERNAL,

    /**
     * Heuristically derived from an unconfirmed provider catalog (untrusted for franchise offsets).
     */
    DERIVED_PROVIDER,

    /**
     * Episode count is missing, null, or unverified. Never assume 12 episodes.
     */
    UNKNOWN,

    /**
     * Multiple trusted sources declare conflicting, unresolvable episode counts.
     */
    CONFLICTING,
}

/**
 * Episode count specification with provenance tracking.
 */
@Serializable
data class InstallmentEpisodeCount(
    val count: Int?,
    val provenance: EpisodeCountProvenance,
    val notes: String? = null,
)

/**
 * Calculated structural episode offsets for a specific canon installment.
 *
 * Cour offset and Absolute franchise offset are kept completely distinct.
 */
@Serializable
data class InstallmentOffsets(
    val anilistId: Int,
    /**
     * Cour offset: verified episodes preceding this part within the SAME season / split-cour.
     * E.g., for Season 2 Part 2 where Part 1 has 12 episodes, [courOffset] = 12.
     * Standalone seasons or Part 1 of a season have verified [courOffset] = 0.
     * Null if preceding part count is unknown, conflicting, or untrusted.
     */
    val courOffset: Int?,
    val isCourOffsetVerified: Boolean = courOffset != null,
    /**
     * Absolute franchise offset: cumulative verified episodes across ALL preceding canon installments.
     * Null if any preceding installment has unknown or conflicting count, or if graph is not VALID.
     */
    val absoluteOffset: Int?,
    val isAbsoluteOffsetVerified: Boolean,
    val countProvenance: EpisodeCountProvenance,
    val courIndex: Int = 1,
    val totalCoursInSeason: Int = 1,
    val seasonNumber: Int? = null,
)

/**
 * Franchise-wide table of installment offsets.
 */
@Serializable
data class FranchiseOffsetTable(
    val franchiseId: String,
    val offsets: Map<Int, InstallmentOffsets>,
    val integrity: GraphIntegrity,
    val unverifiedInstallmentIds: Set<Int> = emptySet(),
    val diagnosticNotes: List<String> = emptyList(),
) {
    fun getOffsets(anilistId: Int): InstallmentOffsets? = offsets[anilistId]
}

/**
 * The four primary catalog layout conventions used by streaming providers.
 */
@Serializable
enum class CatalogLayout {
    /**
     * The provider has a separate catalog entry for each AniList installment or part.
     * No offset is applied (AniList S2E1 -> Provider E1).
     */
    EXACT_PART,

    /**
     * The provider combines split cours into continuous numbering while AniList retains local numbering.
     * Verified cour offset is applied (AniList S2 Part 2 E1 -> Provider E13).
     */
    CONTINUOUS_PART,

    /**
     * The provider combines multiple distinct AniList seasons into one catalog entry.
     * Cumulative merged season offset is applied (AniList S2E1 -> Provider E13).
     */
    MERGED_SEASON,

    /**
     * The provider exposes an entire franchise through one continuous episode sequence.
     * Verified absolute franchise offset is applied (AniList S3E1 -> Provider E38).
     */
    ABSOLUTE_ROOT,
}

/**
 * Classification confidence for catalog layout detection.
 */
@Serializable
enum class LayoutConfidence {
    HIGH_CONFIDENCE,
    MEDIUM_CONFIDENCE,
    LOW_CONFIDENCE,
    AMBIGUOUS,
    UNRESOLVED,
}

/**
 * Outcome status of episode resolution.
 */
@Serializable
enum class ResolutionStatus {
    RESOLVED,
    AMBIGUOUS,
    UNRESOLVED_UNKNOWN_OFFSET,
    UNRESOLVED_MISSING_EPISODE,
    UNRESOLVED_UNSUPPORTED_LAYOUT,
    UNRESOLVED_GRAPH_INTEGRITY,
}

/**
 * Generic, provider-independent catalog entry representation.
 */
@Serializable
data class ProviderCatalogEntry(
    val providerId: String,
    val entryId: String,
    val title: String,
    val totalEpisodes: Int? = null,
    val episodeRangeStart: Double? = null,
    val episodeRangeEnd: Double? = null,
    val seasonNumber: Int? = null,
    val partNumber: Int? = null,
    val isFranchiseRoot: Boolean = false,
    val matchedAnilistIds: List<Int> = emptyList(),
    val metadata: Map<String, String> = emptyMap(),
)

/**
 * Generic provider episode representation.
 */
@Serializable
data class ProviderEpisode(
    val episodeId: String,
    val episodeNumber: Double,
    val name: String? = null,
    val isSpecial: Boolean = false,
    val kitsuId: String? = null,
    val externalId: String? = null,
    val relativeNumber: Double? = null,
    val memo: Map<String, String> = emptyMap(),
)

/**
 * Mapping adapter extensions from domain and source-api models.
 */
fun SEpisode.toProviderEpisode(): ProviderEpisode {
    return ProviderEpisode(
        episodeId = url,
        episodeNumber = episode_number.toDouble(),
        name = name.takeIf { it.isNotBlank() },
        isSpecial =
        episode_number < 0f ||
            name.contains("Special", ignoreCase = true) ||
            name.contains("OVA", ignoreCase = true),
        relativeNumber = null,
    )
}

fun Episode.toProviderEpisode(): ProviderEpisode {
    return ProviderEpisode(
        episodeId = url,
        episodeNumber = episodeNumber,
        name = name.takeIf { it.isNotBlank() },
        isSpecial =
        !isRecognizedNumber ||
            name.contains("Special", ignoreCase = true) ||
            name.contains("OVA", ignoreCase = true),
        relativeNumber = null,
    )
}

/**
 * Detailed evaluation of how a provider catalog entry maps to an AniList installment.
 */
@Serializable
data class ProviderCatalogLayout(
    val layout: CatalogLayout?,
    val confidence: LayoutConfidence,
    val appliedCourOffset: Int? = 0,
    val appliedAbsoluteOffset: Int? = null,
    val appliedMergedSeasonOffset: Int = 0,
    val targetAnilistId: Int,
    val providerEntryId: String,
    val supportingEvidence: List<String> = emptyList(),
    val missingEvidence: List<String> = emptyList(),
    val conflictingInterpretations: List<String> = emptyList(),
    val isOffsetVerified: Boolean = false,
)

/**
 * Structured result of translating an AniList episode to a provider episode.
 */
@Serializable
data class EpisodeResolutionResult(
    val targetAnilistId: Int,
    val targetAnilistEpisodeNumber: Double,
    val providerEntryId: String,
    val resolvedProviderEpisodeId: String?,
    val resolvedProviderEpisodeNumber: Double?,
    val detectedLayout: CatalogLayout?,
    val appliedCourOffset: Int?,
    val appliedAbsoluteOffset: Int?,
    val offsetReliability: EpisodeCountProvenance,
    val confidence: LayoutConfidence,
    val status: ResolutionStatus,
    val diagnosticExplanation: String,
    val matchedByIdentity: Boolean = false,
)
