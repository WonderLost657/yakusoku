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

package eu.kanade.tachiyomi.ui.entries.anime.model

import java.io.Serializable

/**
 * Presentation-layer relationship model grouping verified seasons or installments of a single anime series.
 *
 * Preserves the underlying AniDB identities for catalog fetching and direct MPV playback.
 */
data class AnimeSeriesGroup(
    val seriesId: String,
    val displayTitle: String,
    val primaryEntryId: String,
    val installments: List<AnimeSeriesInstallment>,
    val defaultInstallmentId: String? = null,
    val aliases: List<String> = emptyList(),
    val confidence: GroupingConfidence = GroupingConfidence.VERIFIED,
    val relatedMedia: List<AnimeSeriesInstallment> = emptyList(),
    val isComplete: Boolean = false,
    val franchiseGraph: tachiyomi.domain.entries.anime.model.franchise.FranchiseGraph? = null,
) : Serializable {

    val seasonCountLabel: String
        get() = if (confidence == GroupingConfidence.TITLE_INFERRED) {
            "${installments.size} Catalog Entries"
        } else {
            "${installments.map {
                it.seasonNumber ?: it.id
            }.distinct().size} ${if (isComplete) "Seasons" else "Known Seasons"}"
        }

    val defaultInstallment: AnimeSeriesInstallment?
        get() = installments.firstOrNull { it.id == defaultInstallmentId }
            ?: installments.firstOrNull { it.isPrimary }
            ?: installments.firstOrNull()

    val primaryInstallment: AnimeSeriesInstallment?
        get() = installments.firstOrNull { it.id == primaryEntryId }
            ?: installments.firstOrNull { it.isPrimary }
            ?: installments.firstOrNull()
}

/**
 * Represents a single underlying anime entry within a series group.
 */
data class AnimeSeriesInstallment(
    val id: String,
    val title: String,
    val displayLabel: String,
    val seasonNumber: Float? = null,
    val relationshipType: RelationshipType = RelationshipType.SEASON,
    val isPrimary: Boolean = false,
    val format: String? = null,
    val year: String? = null,
    val score: String? = null,
    val coverUrl: String? = null,
    val description: String? = null,
    val source: String = "AniDB",
    val canonicalAnilistId: Int? = null,
    val franchiseId: String? = null,
    val alternateTitles: List<String> = emptyList(),
) : Serializable

enum class RelationshipType {
    PRIMARY,
    SEASON,
    SEQUEL,
    PREQUEL,
    ALTERNATIVE,
    SIDE_STORY,
    SPLIT_COUR,
    MOVIE,
    OVA,
    ONA,
    SPECIAL,
    RECAP,
    SPIN_OFF,
    REMAKE,
    UPCOMING,
}

enum class GroupingConfidence {
    VERIFIED,
    TITLE_INFERRED,
    HIGH,
    MEDIUM,
    LOW,
    ;

    val isHigh: Boolean get() = this == HIGH || this == VERIFIED
    val isMedium: Boolean get() = this == MEDIUM || this == TITLE_INFERRED
    val isLow: Boolean get() = this == LOW
}
