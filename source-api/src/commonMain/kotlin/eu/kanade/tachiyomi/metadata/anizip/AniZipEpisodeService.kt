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

import eu.kanade.tachiyomi.animesource.model.SEpisode
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Headers
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import tachiyomi.core.common.util.lang.withIOContext
import java.util.concurrent.ConcurrentHashMap

/**
 * Service to retrieve supplementary episode-level metadata from AniZip.
 * AniList remains authoritative for show-level metadata; AniZip provides
 * supplementary episode titles, synopses, and thumbnails.
 */
class AniZipEpisodeService(
    private val client: OkHttpClient,
    private val json: Json,
    private val baseUrl: String = DEFAULT_BASE_URL,
    private val headers: Headers = defaultHeaders(),
) {

    companion object {
        const val DEFAULT_BASE_URL = "https://api.ani.zip"

        fun defaultHeaders(): Headers = Headers.Builder()
            .set("User-Agent", "Yakusoku/1.0 (Android; Anime Metadata Integration)")
            .set("Accept", "application/json")
            .build()

        /**
         * Parses an episode key (e.g. "1", "2", "6.5", "S1", "S2") into a Double episode number.
         */
        fun parseEpisodeKey(key: String): Pair<Double, Boolean> {
            val trimmed = key.trim()
            if (trimmed.startsWith("S", ignoreCase = true)) {
                val num = trimmed.substring(1).toDoubleOrNull() ?: 0.0
                return Pair(num, true)
            }
            val num = trimmed.toDoubleOrNull() ?: 0.0
            return Pair(num, false)
        }
    }

    private val cache = ConcurrentHashMap<Int, AniZipEpisodeData>()

    /**
     * Builds request strictly against the /v1/episodes endpoint (never /mappings).
     */
    fun episodeListRequest(anilistId: Int): Request {
        require(anilistId > 0) { "Invalid AniList ID: $anilistId. Must be a positive integer." }
        val url = "$baseUrl/v1/episodes".toHttpUrl().newBuilder()
            .addQueryParameter("anilist_id", anilistId.toString())
            .build()
        return Request.Builder()
            .url(url)
            .headers(headers)
            .get()
            .build()
    }

    suspend fun getEpisodesForAnilistId(anilistId: Int): AniZipEpisodeData? = withIOContext {
        if (anilistId <= 0) return@withIOContext null

        cache[anilistId]?.let { return@withIOContext it }

        try {
            val request = episodeListRequest(anilistId)
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withIOContext null
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) return@withIOContext null

                val data = parseEpisodeData(anilistId, body)
                cache[anilistId] = data
                data
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Graceful fallback on network or parsing failure - never crash or throw unhandled exceptions
            null
        }
    }

    fun parseEpisodeData(anilistId: Int, jsonString: String): AniZipEpisodeData {
        val root = json.parseToJsonElement(jsonString).jsonObject
        val episodesObj = root["episodes"]?.jsonObject ?: return AniZipEpisodeData(anilistId, emptyMap())

        val episodeMap = mutableMapOf<String, AniZipEpisode>()
        for ((key, element) in episodesObj) {
            if (element !is JsonObject) continue
            val (epNum, isSpecial) = parseEpisodeKey(key)

            // Extract title in preferred order: en -> x-jat -> ja -> raw title
            val titleObj = element["title"]?.let {
                if (it is JsonObject) it else null
            }
            val title = titleObj?.get("en")?.jsonPrimitive?.content
                ?: titleObj?.get("x-jat")?.jsonPrimitive?.content
                ?: titleObj?.get("ja")?.jsonPrimitive?.content
                ?: element["title"]?.jsonPrimitive?.content

            val summary = element["overview"]?.jsonPrimitive?.content
                ?: element["summary"]?.jsonPrimitive?.content
            val image = element["image"]?.jsonPrimitive?.content
            val airdate = element["airdate"]?.jsonPrimitive?.content
            val runtime = element["runtime"]?.jsonPrimitive?.content?.toIntOrNull()
            val anidbEid = element["anidbEid"]?.jsonPrimitive?.content?.toIntOrNull()

            episodeMap[key] = AniZipEpisode(
                episodeNumber = epNum,
                episodeKey = key,
                isSpecial = isSpecial,
                title = title?.takeIf { it.isNotBlank() },
                summary = summary?.takeIf { it.isNotBlank() },
                image = image?.takeIf { it.isNotBlank() },
                airdate = airdate?.takeIf { it.isNotBlank() },
                runtime = runtime,
                anidbEid = anidbEid,
            )
        }

        val mappingsObj = root["mappings"]?.let { if (it is JsonObject) it else null }
        val mappings = mappingsObj?.let { m ->
            AniZipMappings(
                anilistId = m["anilist_id"]?.jsonPrimitive?.content?.toIntOrNull(),
                malId = m["mal_id"]?.jsonPrimitive?.content?.toIntOrNull(),
                kitsuId = m["kitsu_id"]?.jsonPrimitive?.content?.toLongOrNull(),
                anidbId = m["anidb_id"]?.jsonPrimitive?.content?.toLongOrNull(),
                thetvdbId = m["thetvdb_id"]?.jsonPrimitive?.content?.toIntOrNull(),
                imdbId = m["imdb_id"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() },
            )
        }

        return AniZipEpisodeData(
            anilistId = anilistId,
            episodes = episodeMap,
            mappings = mappings,
        )
    }

    /**
     * Enriches existing source episodes with AniZip metadata without fabricating missing episodes.
     * Does not overwrite valid provider episode URLs or IDs.
     */
    fun enrichEpisodes(
        sourceEpisodes: List<SEpisode>,
        aniZipData: AniZipEpisodeData,
    ): List<SEpisode> {
        val episodesByNumber = aniZipData.episodes.values
            .filter { !it.isSpecial }
            .associateBy { it.episodeNumber }

        return sourceEpisodes.map { ep ->
            val match = episodesByNumber[ep.episode_number.toDouble()]
            if (match != null && !match.title.isNullOrBlank()) {
                // If source episode has a generic name (e.g. "Episode 1"), enrich with AniZip title
                if (ep.name.isBlank() || ep.name.matches(Regex("""(?i)^Episode\s+\d+(\.5)?$"""))) {
                    ep.name = match.title
                }
            }
            ep
        }
    }
}
