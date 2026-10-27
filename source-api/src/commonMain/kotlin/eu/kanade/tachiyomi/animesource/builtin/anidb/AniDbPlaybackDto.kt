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

import eu.kanade.tachiyomi.animesource.model.SEpisode
import kotlinx.serialization.Serializable

@Serializable
data class EpisodeListDto(
    val list: List<EpisodeDto> = emptyList(),
)

@Serializable
data class EpisodeDto(
    val id: String,
    val number: String,
    val filler: Boolean = false,
) {
    fun toSEpisode(offset: Float = 0f): SEpisode = SEpisode.create().apply {
        val adjustedNumber = number.toFloatOrNull()?.minus(offset) ?: 0f
        name = "Episode ${adjustedNumber.toString().removeSuffix(".0")}"
        episode_number = adjustedNumber
        fillermark = filler
        url = id
    }
}

@Serializable
data class ServerListDto(
    val list: List<ServerDto> = emptyList(),
)

@Serializable
data class ServerDto(
    val id: String,
)

@Serializable
data class IframeDto(
    val link: String,
)
