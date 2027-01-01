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
    val type: String? = null,
    val chapters: Int? = null,
    val volumes: Int? = null,
    val countryOfOrigin: String? = null,
    val popularity: Int? = null,
    val trending: Int? = null,
    val isAdult: Boolean = false,
    val staff: List<AnilistStaffCredit> = emptyList(),
    val tags: List<AnilistContentTag> = emptyList(),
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

data class AnilistStaffCredit(
    val id: Int,
    val name: String,
    val role: String?,
) : Serializable

enum class MangaRegionalClassification {
    MANGA,
    MANHWA,
    MANHUA,
    UNCLASSIFIED,
}

/**
 * Excludes light/web novels from ordinary comic discovery unless explicitly included.
 */
fun AnilistMedia.isComicWork(): Boolean {
    val fmt = format?.uppercase() ?: return true
    return fmt != "NOVEL"
}

/**
 * Maps AniList format and countryOfOrigin without fabricating origin from artwork or title text.
 */
fun AnilistMedia.regionalClassification(): MangaRegionalClassification {
    val fmt = format?.uppercase()
    if (fmt !in setOf("MANGA", "ONE_SHOT")) return MangaRegionalClassification.UNCLASSIFIED
    return when (countryOfOrigin?.uppercase()) {
        "JP" -> MangaRegionalClassification.MANGA
        "KR" -> MangaRegionalClassification.MANHWA
        "CN" -> MangaRegionalClassification.MANHUA
        else -> MangaRegionalClassification.UNCLASSIFIED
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
    val type: String? = null,
    val chapters: Int? = null,
    val volumes: Int? = null,
    val countryOfOrigin: String? = null,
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
        if (type == "MANGA" && node.isAdult != false) return@mapNotNull null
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
            type = node.type,
            chapters = node.chapters,
            volumes = node.volumes,
            countryOfOrigin = node.countryOfOrigin,
        )
    }.orEmpty()

    val domainStaff = staff?.edges.orEmpty().mapNotNull { edge ->
        val node = edge.node ?: return@mapNotNull null
        val staffName = node.name?.full?.takeIf { it.isNotBlank() }
            ?: node.name?.userPreferred?.takeIf { it.isNotBlank() }
            ?: node.name?.native?.takeIf { it.isNotBlank() }
            ?: return@mapNotNull null
        AnilistStaffCredit(
            id = node.id,
            name = staffName,
            role = edge.role,
        )
    }

    val domainTags = tags.orEmpty()
        .filter { it.isGeneralSpoiler != true && it.isMediaSpoiler != true }
        .map {
            AnilistContentTag(
                name = it.name,
                category = it.category,
                rank = it.rank,
                isGeneralSpoiler = false,
                isMediaSpoiler = false,
                isAdult = it.isAdult == true,
            )
        }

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
        type = type,
        chapters = chapters,
        volumes = volumes,
        countryOfOrigin = countryOfOrigin,
        popularity = popularity,
        trending = trending,
        isAdult = isAdult == true,
        staff = domainStaff,
        tags = domainTags,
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

data class AnilistContentTag(
    val name: String,
    val category: String?,
    val rank: Int?,
    val isGeneralSpoiler: Boolean,
    val isMediaSpoiler: Boolean,
    val isAdult: Boolean,
) : Serializable

data class AnilistCharacterInfo(
    val id: Int,
    val name: String,
    val alternativeNames: List<String>,
    val role: String?,
    val description: String?,
) : Serializable

data class AnilistContentSenseDetails(
    val id: Int,
    val idMal: Int?,
    val preferredTitle: String,
    val allTitles: List<String>,
    val description: String?,
    val format: String?,
    val season: String?,
    val seasonYear: Int?,
    val episodes: Int?,
    val durationMinutes: Int?,
    val sourceMaterial: String?,
    val isAdult: Boolean,
    val averageScore: Int?,
    val genres: List<String>,
    val tags: List<AnilistContentTag>,
    val studios: List<String>,
    val characters: List<AnilistCharacterInfo>,
    val relations: List<AnilistRelation>,
) : Serializable

fun AnilistContentSenseMediaDto.toContentSenseDomain(): AnilistContentSenseDetails {
    val preferred = title?.english
        ?: title?.romaji
        ?: title?.userPreferred
        ?: title?.native
        ?: ""
    val allTitles = buildList {
        preferred.takeIf { it.isNotBlank() }?.let(::add)
        title?.english?.takeIf { it.isNotBlank() }?.let(::add)
        title?.romaji?.takeIf { it.isNotBlank() }?.let(::add)
        title?.native?.takeIf { it.isNotBlank() }?.let(::add)
        synonyms.orEmpty().filter { it.isNotBlank() }.forEach(::add)
    }.distinct()

    val domainRelations = relations?.edges?.mapNotNull { edge ->
        val node = edge.node ?: return@mapNotNull null
        val relType = edge.relationType ?: return@mapNotNull null
        val relTitle = node.title?.english
            ?: node.title?.romaji
            ?: node.title?.userPreferred
            ?: node.title?.native
            ?: return@mapNotNull null
        AnilistRelation(
            id = node.id,
            relationType = relType,
            format = node.format,
            title = relTitle,
            romajiTitle = node.title?.romaji,
            englishTitle = node.title?.english,
            episodes = node.episodes,
            startDate = node.startDate,
        )
    }.orEmpty()

    val domainTags = tags.orEmpty().map {
        AnilistContentTag(
            name = it.name,
            category = it.category,
            rank = it.rank,
            isGeneralSpoiler = it.isGeneralSpoiler == true,
            isMediaSpoiler = it.isMediaSpoiler == true,
            isAdult = it.isAdult == true,
        )
    }

    val domainStudios = studios?.edges.orEmpty()
        .sortedByDescending { it.isMain == true }
        .mapNotNull { it.node?.name?.takeIf { n -> n.isNotBlank() } }
        .distinct()

    val domainChars = characters?.edges.orEmpty().mapNotNull { edge ->
        val node = edge.node ?: return@mapNotNull null
        val cName = node.name?.full?.takeIf { it.isNotBlank() }
            ?: node.name?.native?.takeIf { it.isNotBlank() }
            ?: return@mapNotNull null
        val alts = buildList {
            node.name?.native?.takeIf { it.isNotBlank() }?.let(::add)
            node.name?.alternative.orEmpty().filter { it.isNotBlank() }.forEach(::add)
        }.distinct()
        AnilistCharacterInfo(
            id = node.id,
            name = cName,
            alternativeNames = alts,
            role = edge.role,
            description = node.description,
        )
    }

    return AnilistContentSenseDetails(
        id = id,
        idMal = idMal,
        preferredTitle = preferred,
        allTitles = allTitles,
        description = description,
        format = format,
        season = season,
        seasonYear = seasonYear,
        episodes = episodes,
        durationMinutes = duration,
        sourceMaterial = source,
        isAdult = isAdult == true,
        averageScore = averageScore,
        genres = genres.orEmpty(),
        tags = domainTags,
        studios = domainStudios,
        characters = domainChars,
        relations = domainRelations,
    )
}

data class AnilistRecommendation(
    val id: Int,
    val preferredTitle: String,
    val coverImageUrl: String?,
    val genres: List<String> = emptyList(),
    val averageScore: Int? = null,
    val format: String? = null,
    val episodes: Int? = null,
    val chapters: Int? = null,
    val countryOfOrigin: String? = null,
    val type: String? = null,
    val isAdult: Boolean = false,
    val rating: Int = 0,
    val seasonYear: Int? = null,
) : Serializable

fun AnilistRecommendationNodeDto.toDomain(): AnilistRecommendation? {
    val node = mediaRecommendation ?: return null
    val title = node.title?.english?.takeIf { it.isNotBlank() }
        ?: node.title?.romaji?.takeIf { it.isNotBlank() }
        ?: node.title?.userPreferred?.takeIf { it.isNotBlank() }
        ?: node.title?.native?.takeIf { it.isNotBlank() }
        ?: return null
    val cover = node.coverImage?.extraLarge?.takeIf { it.isNotBlank() }
        ?: node.coverImage?.large?.takeIf { it.isNotBlank() }
        ?: node.coverImage?.medium?.takeIf { it.isNotBlank() }
    return AnilistRecommendation(
        id = node.id,
        preferredTitle = title,
        coverImageUrl = cover,
        genres = node.genres.orEmpty(),
        averageScore = node.averageScore,
        format = node.format,
        episodes = node.episodes,
        chapters = node.chapters,
        countryOfOrigin = node.countryOfOrigin,
        type = node.type,
        isAdult = node.isAdult == true,
        rating = rating ?: 0,
        seasonYear = node.seasonYear ?: node.startDate?.year,
    )
}
