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
import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.metadata.anilist.getAnilistId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import okhttp3.Headers
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import tachiyomi.core.common.util.lang.withIOContext
import java.time.LocalDate
import java.time.ZoneOffset

class KitsuEpisodeService(
    private val client: OkHttpClient,
    private val json: Json,
    private val baseUrl: String = DEFAULT_BASE_URL,
    private val headers: Headers = defaultHeaders(),
    val mappingService: KitsuMappingService = KitsuMappingService(client, json, baseUrl, headers),
) {

    // =========================== Anime Search ===========================

    fun animeSearchRequest(query: String, limit: Int = 10): Request {
        val url = "$baseUrl/anime".toHttpUrl().newBuilder()
            .addQueryParameter("filter[text]", query)
            .addQueryParameter("page[limit]", limit.toString())
            .build()
        return Request.Builder()
            .url(url)
            .headers(headers)
            .get()
            .build()
    }

    suspend fun searchAnime(query: String, limit: Int = 10): List<KitsuAnimeResource> = withIOContext {
        val request = animeSearchRequest(query, limit)
        executeWithRetry(request).use { response ->
            if (!response.isSuccessful) {
                throw KitsuHttpException(response.code, "Kitsu search failed with HTTP ${response.code}")
            }
            val body = response.body.string()
            json.decodeFromString<KitsuAnimeListResponse>(body).data
        }
    }

    // ======================== Episode Discovery ========================

    fun episodeListRequest(kitsuAnimeId: Long): Request {
        val url = "$baseUrl/anime/$kitsuAnimeId/episodes".toHttpUrl().newBuilder()
            .addQueryParameter("page[limit]", PAGE_LIMIT.toString())
            .addQueryParameter("page[offset]", "0")
            .build()
        return Request.Builder()
            .url(url)
            .headers(headers)
            .get()
            .build()
    }

    fun episodePageRequest(url: String): Request {
        return Request.Builder()
            .url(url)
            .headers(headers)
            .get()
            .build()
    }

    data class EpisodePageResult(
        val episodes: List<SEpisode>,
        val nextUrl: String?,
        val totalCount: Int?,
    )

    fun parseEpisodePage(response: Response): EpisodePageResult {
        if (!response.isSuccessful) {
            throw KitsuHttpException(response.code, "Kitsu episode request failed with HTTP ${response.code}")
        }
        val body = response.body.string()
        val parsed = json.decodeFromString<KitsuEpisodeListResponse>(body)
        val episodes = parsed.data.map { toSEpisode(it) }
        return EpisodePageResult(
            episodes = episodes,
            nextUrl = parsed.links?.next,
            totalCount = parsed.meta?.count,
        )
    }

    /**
     * Retrieves the entire complete episode collection for the given [kitsuAnimeId].
     *
     * In accordance with Milestone 14C safety requirements:
     * - Consumes every pagination page sequentially.
     * - Protects against cyclic/repeated pagination links.
     * - Protects against duplicate episode records.
     * - Only returns a complete collection when all pages succeed.
     * - Throws immediately on HTTP/pagination error to prevent passing partial data to sync.
     */
    suspend fun getEpisodeList(kitsuAnimeId: Long): List<SEpisode> = withIOContext {
        val allEpisodes = mutableListOf<SEpisode>()
        val visitedUrls = mutableSetOf<String>()
        val seenEpisodeIds = mutableSetOf<String>()

        var currentUrl: String? = "$baseUrl/anime/$kitsuAnimeId/episodes?page[limit]=$PAGE_LIMIT&page[offset]=0"
        var pageIndex = 0

        while (currentUrl != null) {
            if (!visitedUrls.add(currentUrl)) {
                throw KitsuPaginationException("Cyclic pagination detected at URL: $currentUrl")
            }
            if (pageIndex >= MAX_PAGES) {
                throw KitsuPaginationException("Exceeded maximum supported pagination pages ($MAX_PAGES)")
            }

            val request = episodePageRequest(currentUrl)
            val pageResult = try {
                executeWithRetry(request).use { response ->
                    parseEpisodePage(response)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                throw KitsuPaginationException("Failed to fetch episode page $pageIndex: ${e.message}")
            }

            // Confirmed empty collection on initial page
            if (pageIndex == 0 && pageResult.episodes.isEmpty()) {
                return@withIOContext emptyList()
            }

            for (episode in pageResult.episodes) {
                val epId = episode.url.removePrefix("kitsu:episode:")
                if (epId.isNotBlank() && !seenEpisodeIds.add(epId)) {
                    // Duplicate episode ID detected across pages; skip duplicate
                    continue
                }
                allEpisodes.add(episode)
            }

            currentUrl = pageResult.nextUrl
            pageIndex++
        }

        allEpisodes
    }

    // ==================== Anime Identity Resolution ====================

    /**
     * Resolves the Kitsu anime ID using the strict 4-tier priority:
     * 1. Existing confirmed Kitsu ID in [SAnime.memo].
     * 2. Verified cross-reference mapping (Fribb / AniDB / AniList).
     * 3. High-confidence, unambiguous title matching.
     * 4. Manual selection required when multiple plausible candidates remain.
     */
    suspend fun resolveKitsuId(anime: SAnime): Long {
        val title = runCatching { anime.title }.getOrNull()?.trim().orEmpty()
        val isAquarian = title.contains("aquarian", ignoreCase = true)

        // Priority 1: Confirmed Kitsu ID in memo
        val confirmedId = anime.getKitsuId()
        if (confirmedId != null && confirmedId > 0) {
            if (confirmedId == 1101L && !isAquarian) {
                // Invalidate contaminated Aquarian Age ID on unrelated anime
                anime.memo = JsonObject(anime.memo - KITSU_ID_KEY - "kitsu_id")
            } else {
                return confirmedId
            }
        }

        // Priority 2: Verified cross-reference mapping
        val anidbId = extractAnidbId(anime)
        val anilistId = anime.getAnilistId()
        val mappedId = mappingService.resolveCrossReference(anidbId, anilistId)
        if (mappedId != null && mappedId > 0) {
            if (mappedId == 1101L && !isAquarian) {
                // Reject invalid cross-reference mapping to Aquarian Age
            } else {
                anime.withKitsuId(mappedId)
                return mappedId
            }
        }

        // Priority 3: High-confidence, unambiguous title match
        if (title.isNotBlank()) {
            val candidates = searchAnime(title)
            when (val matchResult = KitsuMatchingHelper.findBestMatch(title, candidates)) {
                is KitsuMatchResult.ExactMatch -> {
                    val candidateId = matchResult.anime.id.toLongOrNull()
                        ?: throw KitsuPaginationException("Invalid Kitsu anime ID: ${matchResult.anime.id}")
                    if (candidateId == 1101L && !isAquarian) {
                        throw KitsuNoMatchException("Rejected corrupted candidate 1101 for \"$title\"")
                    }
                    anime.withKitsuId(candidateId)
                    return candidateId
                }
                is KitsuMatchResult.Ambiguous -> {
                    val titles = matchResult.candidates.map { it.attributes.canonicalTitle ?: it.id }
                    throw KitsuAmbiguityException(
                        "Multiple Kitsu adaptations match \"$title\": ${titles.joinToString()}",
                        candidateTitles = titles,
                    )
                }
                is KitsuMatchResult.NoMatch -> {
                    throw KitsuNoMatchException("No Kitsu anime found matching \"$title\"")
                }
            }
        }

        throw KitsuNoMatchException("Cannot resolve Kitsu ID for anime with blank title")
    }

    /**
     * Discovers episodes for the given [SAnime] by resolving its Kitsu identity
     * and fetching its complete, validated episode collection.
     */
    suspend fun getEpisodeListForAnime(anime: SAnime): List<SEpisode> {
        val kitsuId = resolveKitsuId(anime)
        return getEpisodeList(kitsuId)
    }

    // =========================== Helpers ===========================

    private fun toSEpisode(resource: KitsuEpisodeResource): SEpisode {
        val attr = resource.attributes
        val epId = resource.id

        val number: Float = attr.number?.toFloat()
            ?: (attr.relativeNumber?.toFloat() ?: -1f)

        val title = attr.canonicalTitle?.ifBlank { null }
            ?: attr.titles.values.firstOrNull { !it.isNullOrBlank() }
            ?: if (number >= 0f) "Episode ${if (number % 1f == 0f) number.toInt() else number}" else "Special"

        val summary = attr.synopsis?.ifBlank { null } ?: attr.description?.ifBlank { null }
        val previewUrl = attr.thumbnail?.original ?: attr.thumbnail?.medium

        val memo = buildJsonObject {
            put("kitsu_episode_id", JsonPrimitive(epId))
            attr.seasonNumber?.let { put("season_number", JsonPrimitive(it)) }
            attr.relativeNumber?.let { put("relative_number", JsonPrimitive(it)) }
            attr.length?.let { put("length_minutes", JsonPrimitive(it)) }
        }

        return SEpisode.create().apply {
            url = "kitsu:episode:$epId"
            name = title
            episode_number = number
            this.summary = summary
            this.preview_url = previewUrl
            date_upload = parseAirdateToMillis(attr.airdate)
            this.memo = memo
        }
    }

    private fun parseAirdateToMillis(airdate: String?): Long {
        if (airdate.isNullOrBlank()) return 0L
        return try {
            LocalDate.parse(airdate.trim())
                .atStartOfDay(ZoneOffset.UTC)
                .toInstant()
                .toEpochMilli()
        } catch (_: Exception) {
            0L
        }
    }

    private fun extractAnidbId(anime: SAnime): Long? {
        val memoAid = runCatching {
            anime.memo["anidb.id"]?.toString()?.trim('"')?.toLongOrNull()
                ?: anime.memo["anidb_id"]?.toString()?.trim('"')?.toLongOrNull()
        }.getOrNull()
        if (memoAid != null) return memoAid
        val url = runCatching { anime.url }.getOrNull() ?: return null
        // AniDB ID must only be extracted from explicit AniDB URLs, never streaming providers
        if (!url.startsWith("/anime/") && !url.contains("anidb.net")) return null
        val cleanUrl = url.substringBefore("#").trimEnd('/')
        val digits = POST_ID_REGEX.find(cleanUrl)?.value?.toLongOrNull() ?: return null
        return if (digits >= 1_000_000_000L) digits - 1_000_000_000L else digits
    }

    private suspend fun executeWithRetry(request: Request, maxRetries: Int = 2): Response {
        var attempt = 0
        while (true) {
            try {
                val response = client.newCall(request).execute()
                if (response.code == 429 && attempt < maxRetries) {
                    response.close()
                    attempt++
                    delay(500L * attempt)
                    continue
                }
                return response
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                attempt++
                if (attempt > maxRetries) throw e
                delay(300L * attempt)
            }
        }
    }

    companion object {
        const val DEFAULT_BASE_URL = "https://kitsu.io/api/edge"
        const val PAGE_LIMIT = 20
        const val MAX_PAGES = 150 // Supports up to 3000 episodes (One Piece, Detective Conan)

        private val POST_ID_REGEX = Regex("""\d+$""")

        fun defaultHeaders(): Headers = Headers.headersOf(
            "Accept",
            "application/vnd.api+json",
            "User-Agent",
            "Yakusoku/1.0 (Android)",
        )
    }
}
