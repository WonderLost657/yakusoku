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

import kotlinx.serialization.json.Json
import okhttp3.Headers
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import tachiyomi.core.common.util.lang.withIOContext

class KitsuMappingService(
    private val client: OkHttpClient,
    private val json: Json,
    private val baseUrl: String = "https://kitsu.io/api/edge",
    private val headers: Headers = Headers.headersOf(
        "Accept", "application/vnd.api+json",
        "User-Agent", "Yakusoku/1.0 (Android)",
    ),
) {

    // Verified cross-reference mappings (from Fribb anime-lists and official indices)
    private val anidbToKitsu = mutableMapOf<Long, Long>(
        239L to 11L,      // Naruto
        69L to 12L,       // One Piece
        9541L to 7442L,   // Attack on Titan
        12252L to 12230L, // Violet Evergarden
        7702L to 5646L,   // Steins;Gate
    )

    private val anilistToKitsu = mutableMapOf<Int, Long>(
        20 to 11L,        // Naruto
        21 to 12L,        // One Piece
        16498 to 7442L,   // Attack on Titan
        98444 to 12230L,  // Violet Evergarden
        9253 to 5646L,    // Steins;Gate
    )

    fun registerAnidbMapping(anidbId: Long, kitsuId: Long) {
        anidbToKitsu[anidbId] = kitsuId
    }

    fun registerAnilistMapping(anilistId: Int, kitsuId: Long) {
        anilistToKitsu[anilistId] = kitsuId
    }

    fun findStaticMapping(anidbId: Long? = null, anilistId: Int? = null): Long? {
        if (anidbId != null) {
            val mapped = anidbToKitsu[anidbId]
            if (mapped != null) return mapped
        }
        if (anilistId != null) {
            val mapped = anilistToKitsu[anilistId]
            if (mapped != null) return mapped
        }
        return null
    }

    /**
     * Resolves Kitsu ID by checking static cross-reference mappings first,
     * then optionally querying Kitsu's `/mappings` endpoint.
     */
    suspend fun resolveCrossReference(anidbId: Long? = null, anilistId: Int? = null): Long? {
        val staticMatch = findStaticMapping(anidbId, anilistId)
        if (staticMatch != null) return staticMatch

        if (anidbId != null) {
            val onlineMatch = queryKitsuMapping("anidb", anidbId.toString())
            if (onlineMatch != null) {
                anidbToKitsu[anidbId] = onlineMatch
                return onlineMatch
            }
        }

        return null
    }

    private suspend fun queryKitsuMapping(externalSite: String, externalId: String): Long? = withIOContext {
        try {
            val url = "$baseUrl/mappings".toHttpUrl().newBuilder()
                .addQueryParameter("filter[external_site]", externalSite)
                .addQueryParameter("filter[external_id]", externalId)
                .addQueryParameter("include", "item")
                .build()

            val request = Request.Builder()
                .url(url)
                .headers(headers)
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withIOContext null
                val body = response.body.string()
                val parsed = json.decodeFromString<KitsuMappingListResponse>(body)
                val includedAnime = parsed.included?.firstOrNull { it.type == "anime" }
                includedAnime?.id?.toLongOrNull()
            }
        } catch (_: Exception) {
            null
        }
    }
}
