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

package tachiyomi.domain.entries.anime.model

import eu.kanade.tachiyomi.metadata.anilist.getAnilistId
import eu.kanade.tachiyomi.metadata.anilist.withAnilistId

/**
 * Returns a copy of this [Anime] with the confirmed AniList ID stored in its [Anime.memo],
 * without altering [Anime.id], [Anime.source], [Anime.url], or any other property.
 */
fun Anime.withAnilistId(anilistId: Int): Anime {
    val currentMemo = try {
        memo
    } catch (_: Throwable) {
        kotlinx.serialization.json.JsonObject(emptyMap())
    }
    return copy(memo = currentMemo.withAnilistId(anilistId))
}

/**
 * Extracts the confirmed AniList ID from this [Anime]'s memo if present.
 */
fun Anime.getAnilistId(): Int? {
    return try {
        memo.getAnilistId()
    } catch (_: Throwable) {
        null
    }
}
