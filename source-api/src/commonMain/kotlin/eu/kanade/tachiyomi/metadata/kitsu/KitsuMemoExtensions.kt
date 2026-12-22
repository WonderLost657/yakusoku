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

import eu.kanade.tachiyomi.animesource.model.SAnime
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

const val KITSU_ID_KEY = "yakusoku.kitsu_id"

/**
 * Merges a confirmed Kitsu ID into a JSON memo object without altering existing fields.
 */
fun JsonObject.withKitsuId(kitsuId: Long): JsonObject {
    val newMap = toMutableMap()
    newMap[KITSU_ID_KEY] = JsonPrimitive(kitsuId)
    return JsonObject(newMap)
}

/**
 * Extracts a stored Kitsu ID from a JSON memo object if present.
 */
fun JsonObject.getKitsuId(): Long? {
    return this[KITSU_ID_KEY]?.jsonPrimitive?.longOrNull
}

/**
 * Sets the confirmed Kitsu ID on this [SAnime] memo.
 */
fun SAnime.withKitsuId(kitsuId: Long): SAnime {
    memo = memo.withKitsuId(kitsuId)
    return this
}

/**
 * Extracts the confirmed Kitsu ID from this [SAnime] memo.
 */
fun SAnime.getKitsuId(): Long? {
    return memo.getKitsuId()
}
