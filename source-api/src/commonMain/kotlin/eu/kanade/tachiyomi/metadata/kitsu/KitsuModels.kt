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

package eu.kanade.tachiyomi.metadata.kitsu

import kotlinx.serialization.Serializable

@Serializable
data class KitsuAnimeListResponse(
    val data: List<KitsuAnimeResource> = emptyList(),
    val meta: KitsuMeta? = null,
    val links: KitsuPaginationLinks? = null,
)

@Serializable
data class KitsuAnimeResource(
    val id: String,
    val type: String = "anime",
    val attributes: KitsuAnimeAttributes = KitsuAnimeAttributes(),
)

@Serializable
data class KitsuAnimeAttributes(
    val slug: String? = null,
    val canonicalTitle: String? = null,
    val titles: Map<String, String?> = emptyMap(),
    val abbreviatedTitles: List<String> = emptyList(),
    val synopsis: String? = null,
    val description: String? = null,
    val episodeCount: Int? = null,
    val subtype: String? = null,
    val status: String? = null,
    val startDate: String? = null,
    val endDate: String? = null,
    val posterImage: KitsuImageUrls? = null,
    val coverImage: KitsuImageUrls? = null,
) {
    fun allTitles(): List<String> {
        val list = mutableListOf<String>()
        canonicalTitle?.let { list.add(it) }
        titles.values.filterNotNull().forEach { list.add(it) }
        list.addAll(abbreviatedTitles)
        return list.filter { it.isNotBlank() }.distinct()
    }
}

@Serializable
data class KitsuImageUrls(
    val original: String? = null,
    val medium: String? = null,
    val small: String? = null,
    val tiny: String? = null,
)

@Serializable
data class KitsuEpisodeListResponse(
    val data: List<KitsuEpisodeResource> = emptyList(),
    val meta: KitsuMeta? = null,
    val links: KitsuPaginationLinks? = null,
)

@Serializable
data class KitsuEpisodeResource(
    val id: String,
    val type: String = "episodes",
    val attributes: KitsuEpisodeAttributes = KitsuEpisodeAttributes(),
)

@Serializable
data class KitsuEpisodeAttributes(
    val canonicalTitle: String? = null,
    val titles: Map<String, String?> = emptyMap(),
    val number: Double? = null,
    val seasonNumber: Int? = null,
    val relativeNumber: Int? = null,
    val synopsis: String? = null,
    val description: String? = null,
    val airdate: String? = null,
    val length: Int? = null,
    val thumbnail: KitsuImageUrls? = null,
)

@Serializable
data class KitsuMeta(
    val count: Int? = null,
)

@Serializable
data class KitsuPaginationLinks(
    val first: String? = null,
    val prev: String? = null,
    val next: String? = null,
    val last: String? = null,
)

@Serializable
data class KitsuMappingListResponse(
    val data: List<KitsuMappingResource> = emptyList(),
    val included: List<KitsuAnimeResource>? = null,
    val meta: KitsuMeta? = null,
)

@Serializable
data class KitsuMappingResource(
    val id: String,
    val type: String = "mappings",
    val attributes: KitsuMappingAttributes = KitsuMappingAttributes(),
)

@Serializable
data class KitsuMappingAttributes(
    val externalSite: String? = null,
    val externalId: String? = null,
)

class KitsuHttpException(val statusCode: Int, message: String) : Exception(message)

class KitsuAmbiguityException(
    message: String,
    val candidateTitles: List<String> = emptyList(),
) : Exception(message)

class KitsuNoMatchException(message: String) : Exception(message)

class KitsuPaginationException(message: String) : Exception(message)
