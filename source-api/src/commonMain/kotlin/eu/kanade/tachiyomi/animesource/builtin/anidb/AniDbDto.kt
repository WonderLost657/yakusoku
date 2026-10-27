/*
 * Copyright 2024-2026 Yuzono / Aniyomi Contributors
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

package eu.kanade.tachiyomi.animesource.builtin.anidb

import eu.kanade.tachiyomi.animesource.model.SAnime
import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

@Serializable
data class HomeDto(
    val featured: PostDto? = null,
    val sections: List<SectionDto> = emptyList(),
)

@Serializable
data class SectionDto(
    val name: String,
    val posts: List<PostItemDto> = emptyList(),
)

@Serializable
data class PostListDto(
    val posts: List<PostItemDto> = emptyList(),
)

@Serializable
data class PostItemDto(
    val id: Long,
    val poster: String? = null,
    val age: String? = null,
)

@Serializable
data class PostDto(
    val id: Long,
    val title: String,
    val type: String? = null,
    val poster: String? = null,
    val overview: String? = null,
    val status: String? = null,
    val runtime: String? = null,
    val premiered: String? = null,
    val rating: String? = null,
    val age: String? = null,
    val score: String? = null,
    val genres: String? = null,
) {
    fun toSAnime(): SAnime = SAnime.create().apply {
        url = id.toString()
        title = this@PostDto.title
        thumbnail_url = poster
        genre = genres
        status = when (this@PostDto.status?.lowercase()?.trim()) {
            "currently airing" -> SAnime.ONGOING
            "finished airing" -> SAnime.COMPLETED
            else -> SAnime.UNKNOWN
        }
        description = buildString {
            score?.toFloatOrNull()?.let {
                val filled = (it / 2.0).roundToInt().coerceIn(0, 5)
                append("★".repeat(filled) + "☆".repeat(5 - filled) + " $it\n\n")
            }
            overview?.let { append(it) }
            val meta = listOfNotNull(
                type?.let { "**Type:** $it" },
                premiered?.let { "**Season:** $it" },
                runtime?.let { "**Duration:** $it" },
                age?.let { "**Rating:** $it" },
            ).joinToString(" | ")
            if (meta.isNotEmpty()) append("\n\n$meta")
        }.trim()
    }
}

data class AniDbHomeFeed(
    val featured: SAnime? = null,
    val spotlight: List<SAnime> = emptyList(),
    val trending: List<SAnime> = emptyList(),
    val popular: List<SAnime> = emptyList(),
    val topAiring: List<SAnime> = emptyList(),
)
