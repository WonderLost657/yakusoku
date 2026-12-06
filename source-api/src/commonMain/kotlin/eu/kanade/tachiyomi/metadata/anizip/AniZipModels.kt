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

package eu.kanade.tachiyomi.metadata.anizip

import kotlinx.serialization.Serializable

@Serializable
data class AniZipEpisode(
    val episodeNumber: Double,
    val episodeKey: String,
    val isSpecial: Boolean = false,
    val title: String? = null,
    val summary: String? = null,
    val image: String? = null,
    val airdate: String? = null,
    val runtime: Int? = null,
    val anidbEid: Int? = null,
)

@Serializable
data class AniZipMappings(
    val anilistId: Int? = null,
    val malId: Int? = null,
    val kitsuId: Long? = null,
    val anidbId: Long? = null,
    val thetvdbId: Int? = null,
    val imdbId: String? = null,
)

data class AniZipEpisodeData(
    val anilistId: Int,
    val episodes: Map<String, AniZipEpisode> = emptyMap(),
    val mappings: AniZipMappings? = null,
)
