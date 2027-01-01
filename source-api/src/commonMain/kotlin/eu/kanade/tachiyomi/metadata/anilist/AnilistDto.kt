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

package eu.kanade.tachiyomi.metadata.anilist

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

@Serializable
data class AnilistGraphQLRequest(
    val query: String,
    val variables: Map<String, JsonElement> = emptyMap(),
)

@Serializable
data class AnilistPageResponse(
    val data: AnilistPageDataDto? = null,
    val errors: List<AnilistGraphQLError>? = null,
)

@Serializable
data class AnilistPageDataDto(
    val Page: AnilistPageDto? = null,
)

@Serializable
data class AnilistPageDto(
    val media: List<AnilistMediaDto> = emptyList(),
    val airingSchedules: List<AnilistAiringScheduleDto> = emptyList(),
)

@Serializable
data class AnilistAiringScheduleDto(
    val id: Int,
    val airingAt: Long,
    val timeUntilAiring: Long = 0L,
    val episode: Int,
    val media: AnilistMediaDto? = null,
)

@Serializable
data class AnilistMediaResponse(
    val data: AnilistMediaDataDto? = null,
    val errors: List<AnilistGraphQLError>? = null,
)

@Serializable
data class AnilistMediaDataDto(
    val Media: AnilistMediaDto? = null,
)

@Serializable
data class AnilistMediaDto(
    val id: Int,
    val idMal: Int? = null,
    val type: String? = null,
    val title: AnilistTitleDto? = null,
    val synonyms: List<String>? = null,
    val description: String? = null,
    val status: String? = null,
    val episodes: Int? = null,
    val chapters: Int? = null,
    val volumes: Int? = null,
    val seasonYear: Int? = null,
    val countryOfOrigin: String? = null,
    val isAdult: Boolean? = null,
    val popularity: Int? = null,
    val trending: Int? = null,
    val coverImage: AnilistCoverImageDto? = null,
    val bannerImage: String? = null,
    val genres: List<String>? = null,
    val tags: List<AnilistTagDto>? = null,
    val staff: AnilistStaffConnectionDto? = null,
    val format: String? = null,
    val averageScore: Int? = null,
    val startDate: AnilistDateDto? = null,
    val relations: AnilistRelationConnectionDto? = null,
)

@Serializable
data class AnilistStaffConnectionDto(
    val edges: List<AnilistStaffEdgeDto>? = null,
)

@Serializable
data class AnilistStaffEdgeDto(
    val role: String? = null,
    val node: AnilistStaffNodeDto? = null,
)

@Serializable
data class AnilistStaffNodeDto(
    val id: Int,
    val name: AnilistStaffNameDto? = null,
)

@Serializable
data class AnilistStaffNameDto(
    val full: String? = null,
    val native: String? = null,
    val userPreferred: String? = null,
)

@Serializable
data class AnilistRelationConnectionDto(
    val edges: List<AnilistRelationEdgeDto>? = null,
)

@Serializable
data class AnilistRelationEdgeDto(
    val relationType: String? = null,
    val node: AnilistRelationNodeDto? = null,
)

@Serializable
data class AnilistRelationNodeDto(
    val isAdult: Boolean? = null,
    val id: Int,
    val type: String? = null,
    val format: String? = null,
    val status: String? = null,
    val episodes: Int? = null,
    val chapters: Int? = null,
    val volumes: Int? = null,
    val countryOfOrigin: String? = null,
    val title: AnilistTitleDto? = null,
    val startDate: AnilistDateDto? = null,
    val coverImage: AnilistCoverImageDto? = null,
    val bannerImage: String? = null,
)

@Serializable
data class AnilistDateDto(
    val year: Int? = null,
    val month: Int? = null,
    val day: Int? = null,
)

@Serializable
data class AnilistTitleDto(
    val romaji: String? = null,
    val english: String? = null,
    val native: String? = null,
    val userPreferred: String? = null,
)

@Serializable
data class AnilistCoverImageDto(
    val extraLarge: String? = null,
    val large: String? = null,
    val medium: String? = null,
)

@Serializable
data class AnilistGraphQLError(
    val message: String,
    val status: Int? = null,
)

@Serializable
data class AnilistContentSenseMediaResponse(
    val data: AnilistContentSenseMediaDataDto? = null,
    val errors: List<AnilistGraphQLError>? = null,
)

@Serializable
data class AnilistContentSenseMediaDataDto(
    val Media: AnilistContentSenseMediaDto? = null,
)

@Serializable
data class AnilistContentSenseMediaDto(
    val id: Int,
    val idMal: Int? = null,
    val title: AnilistTitleDto? = null,
    val synonyms: List<String>? = null,
    val description: String? = null,
    val status: String? = null,
    val episodes: Int? = null,
    val duration: Int? = null,
    val season: String? = null,
    val seasonYear: Int? = null,
    val source: String? = null,
    val isAdult: Boolean? = null,
    val genres: List<String>? = null,
    val format: String? = null,
    val averageScore: Int? = null,
    val startDate: AnilistDateDto? = null,
    val tags: List<AnilistTagDto>? = null,
    val studios: AnilistStudioConnectionDto? = null,
    val characters: AnilistCharacterConnectionDto? = null,
    val relations: AnilistRelationConnectionDto? = null,
)

@Serializable
data class AnilistTagDto(
    val id: Int? = null,
    val name: String,
    val description: String? = null,
    val category: String? = null,
    val rank: Int? = null,
    val isGeneralSpoiler: Boolean? = null,
    val isMediaSpoiler: Boolean? = null,
    val isAdult: Boolean? = null,
)

@Serializable
data class AnilistStudioConnectionDto(
    val edges: List<AnilistStudioEdgeDto>? = null,
)

@Serializable
data class AnilistStudioEdgeDto(
    val isMain: Boolean? = null,
    val node: AnilistStudioNodeDto? = null,
)

@Serializable
data class AnilistStudioNodeDto(
    val id: Int,
    val name: String,
    val isAnimationStudio: Boolean? = null,
)

@Serializable
data class AnilistCharacterConnectionDto(
    val edges: List<AnilistCharacterEdgeDto>? = null,
)

@Serializable
data class AnilistCharacterEdgeDto(
    val role: String? = null,
    val node: AnilistCharacterNodeDto? = null,
)

@Serializable
data class AnilistCharacterNodeDto(
    val id: Int,
    val name: AnilistCharacterNameDto? = null,
    val description: String? = null,
    val age: String? = null,
    val gender: String? = null,
)

@Serializable
data class AnilistCharacterNameDto(
    val full: String? = null,
    val native: String? = null,
    val alternative: List<String>? = null,
)

@Serializable
data class AnilistRecommendationsResponse(
    val data: AnilistRecommendationsDataDto? = null,
    val errors: List<AnilistGraphQLError>? = null,
)

@Serializable
data class AnilistRecommendationsDataDto(
    val Media: AnilistRecommendationsMediaDto? = null,
)

@Serializable
data class AnilistRecommendationsMediaDto(
    val id: Int,
    val recommendations: AnilistRecommendationConnectionDto? = null,
)

@Serializable
data class AnilistRecommendationConnectionDto(
    val nodes: List<AnilistRecommendationNodeDto>? = null,
)

@Serializable
data class AnilistRecommendationNodeDto(
    val rating: Int? = null,
    val mediaRecommendation: AnilistMediaDto? = null,
)
