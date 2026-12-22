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

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.anime.model.getAnilistId

const val RESOLUTION_CACHE_KEY = "yakusoku.episode_resolution"
const val CURRENT_RESOLUTION_SCHEMA_VERSION = 1
const val RESOLUTION_CACHE_TTL_MS = 24 * 60 * 60 * 1000L // 24 hours

private val resolutionJson = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
    encodeDefaults = true
}

/**
 * Cache entry persisting a verified catalog layout and offsets in Anime memo.
 */
@Serializable
data class CachedCatalogLayout(
    val schemaVersion: Int = CURRENT_RESOLUTION_SCHEMA_VERSION,
    val providerId: String,
    val providerEntryId: String,
    val anilistId: Int,
    val layout: CatalogLayout,
    val appliedCourOffset: Int? = null,
    val appliedAbsoluteOffset: Int? = null,
    val appliedMergedOffset: Int? = null,
    val timestamp: Long,
)

/**
 * Serializes and stores a [CachedCatalogLayout] within the JSON memo object.
 * Preserves all other unrelated memo keys.
 */
fun JsonObject.withCachedCatalogLayout(cached: CachedCatalogLayout): JsonObject {
    val serialized = runCatching {
        resolutionJson.encodeToString(CachedCatalogLayout.serializer(), cached)
    }.getOrNull() ?: return this

    val payload = mapOf(
        "schema_version" to JsonPrimitive(CURRENT_RESOLUTION_SCHEMA_VERSION),
        "provider_id" to JsonPrimitive(cached.providerId),
        "provider_entry_id" to JsonPrimitive(cached.providerEntryId),
        "anilist_id" to JsonPrimitive(cached.anilistId),
        "timestamp" to JsonPrimitive(cached.timestamp),
        "payload" to JsonPrimitive(serialized),
    )

    val updatedMap = toMutableMap()
    updatedMap[RESOLUTION_CACHE_KEY] = JsonObject(payload)
    return JsonObject(updatedMap)
}

/**
 * Extracts a cached catalog layout from the JSON memo, verifying:
 * 1. Schema version compatibility.
 * 2. Provider ID and AniList ID match expected identity.
 * 3. Freshness against [maxAgeMs].
 * 4. Required layout offsets are verified and non-null.
 */
fun JsonObject.getCachedCatalogLayout(
    expectedProviderId: String,
    expectedAnilistId: Int,
    expectedProviderEntryId: String? = null,
    nowEpoch: Long = System.currentTimeMillis(),
    maxAgeMs: Long = RESOLUTION_CACHE_TTL_MS,
): CachedCatalogLayout? {
    return runCatching {
        readCachedCatalogLayout(expectedProviderId, expectedAnilistId, expectedProviderEntryId, nowEpoch, maxAgeMs)
    }.getOrNull()
}

private fun JsonObject.readCachedCatalogLayout(
    expectedProviderId: String,
    expectedAnilistId: Int,
    expectedProviderEntryId: String?,
    nowEpoch: Long,
    maxAgeMs: Long,
): CachedCatalogLayout? {
    val container = this[RESOLUTION_CACHE_KEY] as? JsonObject ?: return null
    val schemaVersion = container["schema_version"]?.jsonPrimitive?.intOrNull ?: return null
    if (schemaVersion != CURRENT_RESOLUTION_SCHEMA_VERSION) {
        return null
    }

    val providerId = container["provider_id"]?.jsonPrimitive?.contentOrNull ?: return null
    if (providerId != expectedProviderId) {
        return null
    }

    if (expectedProviderEntryId != null) {
        val entryId = container["provider_entry_id"]?.jsonPrimitive?.contentOrNull
        if (entryId != expectedProviderEntryId) {
            return null
        }
    }

    val anilistId = container["anilist_id"]?.jsonPrimitive?.intOrNull ?: return null
    if (anilistId != expectedAnilistId) {
        return null
    }

    val timestamp = container["timestamp"]?.jsonPrimitive?.longOrNull ?: return null
    if ((nowEpoch - timestamp) !in 0..maxAgeMs) {
        return null
    }

    val rawJson = container["payload"]?.jsonPrimitive?.contentOrNull ?: return null
    val decoded = runCatching {
        resolutionJson.decodeFromString(CachedCatalogLayout.serializer(), rawJson)
    }.getOrNull() ?: return null

    if (decoded.schemaVersion != schemaVersion ||
        decoded.timestamp != timestamp ||
        decoded.providerEntryId != container["provider_entry_id"]?.jsonPrimitive?.contentOrNull
    ) {
        return null
    }

    // Layout-specific integrity validation
    if (decoded.layout == CatalogLayout.CONTINUOUS_PART && decoded.appliedCourOffset == null) {
        return null
    }
    if (decoded.layout == CatalogLayout.ABSOLUTE_ROOT && decoded.appliedAbsoluteOffset == null) {
        return null
    }
    if (decoded.layout == CatalogLayout.MERGED_SEASON &&
        decoded.appliedMergedOffset == null &&
        decoded.appliedAbsoluteOffset == null
    ) {
        return null
    }
    if (decoded.anilistId != expectedAnilistId || decoded.providerId != expectedProviderId) {
        return null
    }
    if (expectedProviderEntryId != null && decoded.providerEntryId != expectedProviderEntryId) {
        return null
    }

    return decoded
}

/**
 * Stores a [CachedCatalogLayout] into this [Anime]'s memo.
 */
fun Anime.withCachedCatalogLayout(cached: CachedCatalogLayout): Anime {
    return copy(memo = memo.withCachedCatalogLayout(cached))
}

/**
 * Retrieves the cached catalog layout from this [Anime], verifying provider identity
 * and confirmed AniList ID.
 */
fun Anime.getCachedCatalogLayout(
    expectedProviderId: String,
    expectedProviderEntryId: String? = null,
    nowEpoch: Long = System.currentTimeMillis(),
    maxAgeMs: Long = RESOLUTION_CACHE_TTL_MS,
): CachedCatalogLayout? {
    val anilistId = getAnilistId() ?: return null
    return memo.getCachedCatalogLayout(
        expectedProviderId = expectedProviderId,
        expectedAnilistId = anilistId,
        expectedProviderEntryId = expectedProviderEntryId,
        nowEpoch = nowEpoch,
        maxAgeMs = maxAgeMs,
    )
}
