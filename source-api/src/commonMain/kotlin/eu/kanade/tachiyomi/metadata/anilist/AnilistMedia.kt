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

import eu.kanade.tachiyomi.animesource.model.SAnime
import java.io.Serializable

data class AnilistMedia(
    val id: Int,
    val idMal: Int?,
    val preferredTitle: String,
    val romajiTitle: String?,
    val englishTitle: String?,
    val nativeTitle: String?,
    val synonyms: List<String>,
    val description: String?,
    val status: Int,
    val episodes: Int?,
    val seasonYear: Int?,
    val coverImageUrl: String?,
    val bannerImageUrl: String?,
    val genres: List<String>,
    val format: String?,
    val averageScore: Int?,
    val relations: List<AnilistRelation> = emptyList(),
    val startDate: AnilistDateDto? = null,
) : Serializable {

    /**
     * Returns all known titles and synonyms for candidate matching.
     */
    fun allTitles(): List<String> {
        val list = mutableListOf<String>()
        preferredTitle.takeIf { it.isNotBlank() }?.let { list.add(it) }
        englishTitle?.takeIf { it.isNotBlank() }?.let { list.add(it) }
        romajiTitle?.takeIf { it.isNotBlank() }?.let { list.add(it) }
        nativeTitle?.takeIf { it.isNotBlank() }?.let { list.add(it) }
        synonyms.forEach { synonym ->
            synonym.takeIf { it.isNotBlank() }?.let { list.add(it) }
        }
        return list.distinct()
    }
}

data class AnilistRelation(
    val id: Int,
    val relationType: String,
    val format: String?,
    val title: String,
    val romajiTitle: String? = null,
    val englishTitle: String? = null,
    val status: Int? = null,
    val episodes: Int? = null,
    val startDate: AnilistDateDto? = null,
    val coverImageUrl: String? = null,
    val bannerImageUrl: String? = null,
) : Serializable

fun AnilistMediaDto.toDomain(): AnilistMedia {
    val preferred = title?.english
        ?: title?.romaji
        ?: title?.userPreferred
        ?: title?.native
        ?: ""

    val cover = coverImage?.extraLarge?.takeIf { it.isNotBlank() }
        ?: coverImage?.large?.takeIf { it.isNotBlank() }
        ?: coverImage?.medium?.takeIf { it.isNotBlank() }

    val mappedStatus = when (status?.uppercase()) {
        "FINISHED" -> SAnime.COMPLETED
        "RELEASING" -> SAnime.ONGOING
        "NOT_YET_RELEASED" -> SAnime.UPCOMING
        "CANCELLED" -> SAnime.CANCELLED
        "HIATUS" -> SAnime.ON_HIATUS
        else -> SAnime.UNKNOWN
    }

    val domainRelations = relations?.edges?.mapNotNull { edge ->
        val node = edge.node ?: return@mapNotNull null
        val relType = edge.relationType ?: return@mapNotNull null
        val relTitle = node.title?.english
            ?: node.title?.romaji
            ?: node.title?.userPreferred
            ?: node.title?.native
            ?: return@mapNotNull null

        val nodeMappedStatus = when (node.status?.uppercase()) {
            "FINISHED" -> SAnime.COMPLETED
            "RELEASING" -> SAnime.ONGOING
            "NOT_YET_RELEASED" -> SAnime.UPCOMING
            "CANCELLED" -> SAnime.CANCELLED
            "HIATUS" -> SAnime.ON_HIATUS
            else -> null
        }

        val nodeCover = node.coverImage?.extraLarge?.takeIf { it.isNotBlank() }
            ?: node.coverImage?.large?.takeIf { it.isNotBlank() }
            ?: node.coverImage?.medium?.takeIf { it.isNotBlank() }

        AnilistRelation(
            id = node.id,
            relationType = relType,
            format = node.format,
            title = relTitle,
            romajiTitle = node.title?.romaji,
            englishTitle = node.title?.english,
            status = nodeMappedStatus,
            episodes = node.episodes,
            startDate = node.startDate,
            coverImageUrl = nodeCover,
            bannerImageUrl = node.bannerImage,
        )
    }.orEmpty()

    return AnilistMedia(
        id = id,
        idMal = idMal,
        preferredTitle = preferred,
        romajiTitle = title?.romaji,
        englishTitle = title?.english,
        nativeTitle = title?.native,
        synonyms = synonyms.orEmpty(),
        description = description,
        status = mappedStatus,
        episodes = episodes,
        seasonYear = seasonYear,
        coverImageUrl = cover,
        bannerImageUrl = bannerImage,
        genres = genres.orEmpty(),
        format = format,
        averageScore = averageScore,
        relations = domainRelations,
        startDate = startDate,
    )
}

data class AnilistAiringEpisode(
    val id: Int,
    val airingAtEpoch: Long,
    val timeUntilAiringSeconds: Long,
    val episode: Int,
    val media: AnilistMedia,
) : Serializable

fun AnilistAiringScheduleDto.toDomain(): AnilistAiringEpisode? {
    val domainMedia = media?.toDomain() ?: return null
    return AnilistAiringEpisode(
        id = id,
        airingAtEpoch = airingAt,
        timeUntilAiringSeconds = timeUntilAiring,
        episode = episode,
        media = domainMedia,
    )
}

