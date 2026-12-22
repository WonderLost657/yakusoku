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

package tachiyomi.domain.entries.anime.model.franchise

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.anime.model.getAnilistId

const val FRANCHISE_CACHE_KEY = "yakusoku.franchise"

// Bumped to version 3 for Milestone 31D.29 simplified title-based anime franchise grouping.
const val CURRENT_FRANCHISE_SCHEMA_VERSION = 3
const val FRANCHISE_CACHE_TTL_MS = 24 * 60 * 60 * 1000L // 24 hours

private val franchiseJson = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
    encodeDefaults = true
}

/**
 * Serializes and stores a [FranchiseGraph] within the JSON memo object.
 * Preserves all existing, unrelated memo keys.
 */
fun JsonObject.withFranchiseGraph(graph: FranchiseGraph): JsonObject {
    val validatedGraph = if (graph.canonSeasons.isNotEmpty()) {
        FranchiseGraphOrdering.orderAndValidate(
            nodes = graph.canonSeasons + graph.relatedMedia,
            primaryAnilistId = graph.primaryAnilistId,
            seedAnilistId = graph.seedAnilistId,
            isIncomplete = graph.integrity == GraphIntegrity.INCOMPLETE,
            canonCandidateIds = graph.canonSeasons.map { it.anilistId }.toSet(),
        ).let { validated ->
            validated.copy(
                franchiseId = graph.franchiseId.takeIf { it.isNotBlank() } ?: validated.franchiseId,
                lastUpdatedEpoch = graph.lastUpdatedEpoch,
                validationNotes = (graph.validationNotes + validated.validationNotes).distinct(),
            )
        }
    } else {
        graph
    }

    val serialized = runCatching {
        franchiseJson.encodeToString(FranchiseGraph.serializer(), validatedGraph)
    }.getOrNull() ?: return this

    val payload = mapOf(
        "schema_version" to JsonPrimitive(CURRENT_FRANCHISE_SCHEMA_VERSION),
        "franchise_id" to JsonPrimitive(validatedGraph.franchiseId),
        "primary_anilist_id" to JsonPrimitive(validatedGraph.primaryAnilistId),
        "integrity" to JsonPrimitive(validatedGraph.integrity.name),
        "last_updated_epoch" to JsonPrimitive(validatedGraph.lastUpdatedEpoch),
        "payload" to JsonPrimitive(serialized),
    )

    val updatedMap = toMutableMap()
    updatedMap[FRANCHISE_CACHE_KEY] = JsonObject(payload)
    return JsonObject(updatedMap)
}

/**
 * Extracts a cached [FranchiseGraph] from the JSON memo object if present, valid, and supported.
 * Returns null if missing, malformed, or using an incompatible schema version.
 */
fun JsonObject.getFranchiseGraph(): FranchiseGraph? = runCatching { readFranchiseGraph() }.getOrNull()

private fun JsonObject.readFranchiseGraph(): FranchiseGraph? {
    val container = this[FRANCHISE_CACHE_KEY] as? JsonObject ?: return null
    val schemaVersion = container["schema_version"]?.jsonPrimitive?.intOrNull ?: return null
    if (schemaVersion != CURRENT_FRANCHISE_SCHEMA_VERSION) {
        return null
    }

    val rawJson = container["payload"]?.jsonPrimitive?.contentOrNull ?: return null
    return runCatching {
        val graph = franchiseJson.decodeFromString(FranchiseGraph.serializer(), rawJson)
        require(graph.franchiseId == container["franchise_id"]?.jsonPrimitive?.contentOrNull)
        require(graph.primaryAnilistId == container["primary_anilist_id"]?.jsonPrimitive?.intOrNull)
        require(
            graph.canonSeasons.any { it.anilistId == graph.seedAnilistId } ||
                graph.relatedMedia.any { it.anilistId == graph.seedAnilistId },
        )
        FranchiseGraphOrdering.orderAndValidate(
            nodes = graph.canonSeasons + graph.relatedMedia,
            primaryAnilistId = graph.primaryAnilistId,
            seedAnilistId = graph.seedAnilistId,
            isIncomplete = graph.integrity == GraphIntegrity.INCOMPLETE,
            canonCandidateIds = graph.canonSeasons.map { it.anilistId }.toSet(),
        ).let { validated ->
            validated.copy(
                franchiseId = graph.franchiseId.takeIf { it.isNotBlank() } ?: validated.franchiseId,
                lastUpdatedEpoch = graph.lastUpdatedEpoch,
                validationNotes = (graph.validationNotes + validated.validationNotes).distinct(),
            )
        }
    }.getOrNull()
}

/**
 * Checks whether the stored franchise graph is fresh relative to [nowEpoch] and [maxAgeMs].
 */
fun JsonObject.isFranchiseGraphFresh(
    nowEpoch: Long = System.currentTimeMillis(),
    maxAgeMs: Long = FRANCHISE_CACHE_TTL_MS,
): Boolean {
    val container = this[FRANCHISE_CACHE_KEY] as? JsonObject ?: return false
    val lastUpdated =
        runCatching { container["last_updated_epoch"]?.jsonPrimitive?.longOrNull }.getOrNull() ?: return false
    return (nowEpoch - lastUpdated) in 0..maxAgeMs
}

/**
 * Clears any cached franchise metadata from this JSON memo while preserving other keys.
 */
fun JsonObject.withoutFranchiseGraph(): JsonObject {
    if (!containsKey(FRANCHISE_CACHE_KEY)) return this
    val updatedMap = toMutableMap()
    updatedMap.remove(FRANCHISE_CACHE_KEY)
    return JsonObject(updatedMap)
}

/**
 * Stores a [FranchiseGraph] into this [Anime]'s memo.
 */
fun Anime.withFranchiseGraph(graph: FranchiseGraph): Anime {
    return copy(memo = memo.withFranchiseGraph(graph))
}

/**
 * Retrieves the cached [FranchiseGraph] from this [Anime], verifying that:
 * 1. The cache is intact and supported.
 * 2. If the anime has a confirmed AniList ID, the graph contains it (either as primary, seed, root, canon season, or related media).
 *
 * If the confirmed AniList ID has changed to an unrelated anime, the cached graph is invalidated and returns null.
 */
fun Anime.getFranchiseGraph(): FranchiseGraph? {
    val graph = memo.getFranchiseGraph() ?: return null
    val confirmedAnilistId = getAnilistId()
    if (confirmedAnilistId != null && confirmedAnilistId > 0 && !graph.containsAnilistId(confirmedAnilistId)) {
        // Invalidate stale franchise data belonging to an unrelated AniList association
        return null
    }
    return graph
}

/**
 * Returns true if this [Anime] possesses a fresh, unexpired franchise graph cache.
 */
fun Anime.isFranchiseGraphFresh(
    nowEpoch: Long = System.currentTimeMillis(),
    maxAgeMs: Long = FRANCHISE_CACHE_TTL_MS,
): Boolean {
    if (getFranchiseGraph()?.integrity != GraphIntegrity.VALID) return false
    return memo.isFranchiseGraphFresh(nowEpoch, maxAgeMs)
}
