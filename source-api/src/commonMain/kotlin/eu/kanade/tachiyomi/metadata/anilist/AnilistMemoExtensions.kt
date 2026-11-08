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
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

const val ANILIST_ID_KEY = "yakusoku.anilist_id"

/**
 * Merges a confirmed AniList ID into a JSON memo object without altering existing fields.
 */
fun JsonObject.withAnilistId(anilistId: Int): JsonObject {
    val newMap = toMutableMap()
    newMap[ANILIST_ID_KEY] = JsonPrimitive(anilistId)
    return JsonObject(newMap)
}

/**
 * Extracts a stored AniList ID from a JSON memo object if present.
 */
fun JsonObject.getAnilistId(): Int? {
    val element = this[ANILIST_ID_KEY] ?: return null
    return (element as? JsonPrimitive)?.intOrNull ?: (element as? JsonPrimitive)?.content?.toIntOrNull()
}

/**
 * Sets the confirmed AniList ID on this [SAnime] memo.
 */
fun SAnime.withAnilistId(anilistId: Int): SAnime {
    memo = memo.withAnilistId(anilistId)
    return this
}

/**
 * Extracts the confirmed AniList ID from this [SAnime] memo.
 */
fun SAnime.getAnilistId(): Int? {
    return memo.getAnilistId()
}
