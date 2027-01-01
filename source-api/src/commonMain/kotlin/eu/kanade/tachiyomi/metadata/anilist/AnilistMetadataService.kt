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

import eu.kanade.tachiyomi.network.HttpException
import eu.kanade.tachiyomi.network.POST
import eu.kanade.tachiyomi.network.await
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import okhttp3.Headers
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

open class AnilistException(message: String, cause: Throwable? = null) : IOException(message, cause)

class AnilistRateLimitException(
    val retryAfterSeconds: Long?,
    message: String = "AniList rate limit exceeded. Retry after ${retryAfterSeconds ?: "unknown"} seconds",
) : AnilistException(message)

class AnilistGraphQLException(
    val errors: List<AnilistGraphQLError>,
    message: String = "AniList GraphQL error: ${errors.joinToString { it.message }}",
) : AnilistException(message)

class SimpleLruCache<K : Any, V : Any>(private val maxSize: Int) {
    private val map = object : LinkedHashMap<K, V>(maxSize, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<K, V>?): Boolean {
            return size > maxSize
        }
    }

    @Synchronized
    operator fun get(key: K): V? = map[key]

    @Synchronized
    fun put(key: K, value: V) {
        map[key] = value
    }

    @Synchronized
    fun clear() {
        map.clear()
    }

    val size: Int
        @Synchronized get() = map.size
}

open class AnilistMetadataService(
    private val client: OkHttpClient,
    private val json: Json = DEFAULT_JSON,
    private val apiUrl: String = DEFAULT_API_URL,
    private val headers: Headers = DEFAULT_HEADERS,
    searchCacheSize: Int = DEFAULT_SEARCH_CACHE_SIZE,
    detailsCacheSize: Int = DEFAULT_DETAILS_CACHE_SIZE,
    curatedCacheSize: Int = DEFAULT_CURATED_CACHE_SIZE,
    scheduleCacheSize: Int = DEFAULT_SCHEDULE_CACHE_SIZE,
) {

    private val searchCache = SimpleLruCache<String, List<AnilistMedia>>(searchCacheSize)
    private val detailsCache = SimpleLruCache<Int, AnilistMedia>(detailsCacheSize)
    private val contentSenseCache = SimpleLruCache<Int, AnilistContentSenseDetails>(detailsCacheSize)
    private val curatedCache = SimpleLruCache<String, List<AnilistMedia>>(curatedCacheSize)
    private val scheduleCache = SimpleLruCache<String, List<AnilistAiringEpisode>>(scheduleCacheSize)
    private val mangaSearchCache = SimpleLruCache<String, Pair<Long, List<AnilistMedia>>>(searchCacheSize)
    private val mangaDetailsCache = SimpleLruCache<Int, AnilistMedia>(detailsCacheSize)
    private val mangaCuratedCache = SimpleLruCache<String, Pair<Long, List<AnilistMedia>>>(curatedCacheSize)
    private val recommendationsCache = SimpleLruCache<String, List<AnilistRecommendation>>(curatedCacheSize)

    suspend fun getCuratedAnime(
        sort: List<String> = listOf("TRENDING_DESC", "POPULARITY_DESC"),
        page: Int = 1,
        perPage: Int = 20,
    ): List<AnilistMedia> {
        val cacheKey = "${sort.joinToString(",")}:$page:$perPage"
        curatedCache[cacheKey]?.let { return it }

        val variables = buildJsonObject {
            put("sort", kotlinx.serialization.json.JsonArray(sort.map { JsonPrimitive(it) }))
            put("page", JsonPrimitive(page))
            put("perPage", JsonPrimitive(perPage))
        }

        val requestPayload = AnilistGraphQLRequest(
            query = CURATED_ANIME_QUERY,
            variables = variables,
        )

        val requestBody = json.encodeToString(AnilistGraphQLRequest.serializer(), requestPayload)
            .toRequestBody(MEDIA_TYPE_JSON)

        val request = POST(
            url = apiUrl,
            headers = headers.newBuilder()
                .set("Content-Type", "application/json")
                .set("Accept", "application/json")
                .build(),
            body = requestBody,
        )

        val response = client.newCall(request).await()

        if (response.code == 429) {
            val retryAfter = response.header("Retry-After")?.toLongOrNull()
            response.close()
            throw AnilistRateLimitException(retryAfterSeconds = retryAfter)
        }

        val bodyString = response.body.string()

        if (!response.isSuccessful) {
            val errorResponse = runCatching {
                json.decodeFromString<AnilistPageResponse>(bodyString)
            }.getOrNull()

            if (!errorResponse?.errors.isNullOrEmpty()) {
                throw AnilistGraphQLException(errorResponse.errors)
            }
            throw HttpException(response.code)
        }

        val pageResponse = json.decodeFromString<AnilistPageResponse>(bodyString)
        if (!pageResponse.errors.isNullOrEmpty()) {
            throw AnilistGraphQLException(pageResponse.errors)
        }

        val mediaList = pageResponse.data?.Page?.media.orEmpty().map { it.toDomain() }
        curatedCache.put(cacheKey, mediaList)
        // Catalog responses must not replace complete details or search metadata.
        return mediaList
    }

    suspend fun getExploreAnime(
        sort: List<String> = listOf("POPULARITY_DESC"),
        genre: String? = null,
        season: String? = null,
        seasonYear: Int? = null,
        page: Int = 1,
        perPage: Int = 20,
    ): List<AnilistMedia> {
        val cacheKey = "explore:${sort.joinToString(",")}:$genre:$season:$seasonYear:$page:$perPage"
        curatedCache[cacheKey]?.let { return it }

        val variables = buildJsonObject {
            put("sort", kotlinx.serialization.json.JsonArray(sort.map { JsonPrimitive(it) }))
            if (!genre.isNullOrBlank()) {
                put("genre", JsonPrimitive(genre))
            }
            if (!season.isNullOrBlank()) {
                put("season", JsonPrimitive(season.uppercase()))
            }
            if (seasonYear != null && seasonYear > 0) {
                put("seasonYear", JsonPrimitive(seasonYear))
            }
            put("page", JsonPrimitive(page))
            put("perPage", JsonPrimitive(perPage))
        }

        val requestPayload = AnilistGraphQLRequest(
            query = EXPLORE_ANIME_QUERY,
            variables = variables,
        )

        val requestBody = json.encodeToString(AnilistGraphQLRequest.serializer(), requestPayload)
            .toRequestBody(MEDIA_TYPE_JSON)

        val request = POST(
            url = apiUrl,
            headers = headers.newBuilder()
                .set("Content-Type", "application/json")
                .set("Accept", "application/json")
                .build(),
            body = requestBody,
        )

        val response = client.newCall(request).await()

        if (response.code == 429) {
            val retryAfter = response.header("Retry-After")?.toLongOrNull()
            response.close()
            throw AnilistRateLimitException(retryAfterSeconds = retryAfter)
        }

        val bodyString = response.body.string()

        if (!response.isSuccessful) {
            val errorResponse = runCatching {
                json.decodeFromString<AnilistPageResponse>(bodyString)
            }.getOrNull()

            if (!errorResponse?.errors.isNullOrEmpty()) {
                throw AnilistGraphQLException(errorResponse.errors)
            }
            throw HttpException(response.code)
        }

        val pageResponse = json.decodeFromString<AnilistPageResponse>(bodyString)
        if (!pageResponse.errors.isNullOrEmpty()) {
            throw AnilistGraphQLException(pageResponse.errors)
        }

        val mediaList = pageResponse.data?.Page?.media.orEmpty().map { it.toDomain() }
        curatedCache.put(cacheKey, mediaList)
        // Catalog responses must not replace complete details or search metadata.
        return mediaList
    }

    suspend fun getAiringSchedule(
        airingAtGreater: Long,
        airingAtLesser: Long,
        page: Int = 1,
        perPage: Int = 50,
    ): List<AnilistAiringEpisode> {
        val cacheKey = "$airingAtGreater:$airingAtLesser:$page:$perPage"
        scheduleCache[cacheKey]?.let { return it }

        val variables = buildJsonObject {
            put("airingAt_greater", JsonPrimitive(airingAtGreater))
            put("airingAt_lesser", JsonPrimitive(airingAtLesser))
            put("page", JsonPrimitive(page))
            put("perPage", JsonPrimitive(perPage))
        }

        val requestPayload = AnilistGraphQLRequest(
            query = AIRING_SCHEDULE_QUERY,
            variables = variables,
        )

        val requestBody = json.encodeToString(AnilistGraphQLRequest.serializer(), requestPayload)
            .toRequestBody(MEDIA_TYPE_JSON)

        val request = POST(
            url = apiUrl,
            headers = headers.newBuilder()
                .set("Content-Type", "application/json")
                .set("Accept", "application/json")
                .build(),
            body = requestBody,
        )

        val response = client.newCall(request).await()

        if (response.code == 429) {
            val retryAfter = response.header("Retry-After")?.toLongOrNull()
            response.close()
            throw AnilistRateLimitException(retryAfterSeconds = retryAfter)
        }

        val bodyString = response.body.string()

        if (!response.isSuccessful) {
            val errorResponse = runCatching {
                json.decodeFromString<AnilistPageResponse>(bodyString)
            }.getOrNull()

            if (!errorResponse?.errors.isNullOrEmpty()) {
                throw AnilistGraphQLException(errorResponse.errors)
            }
            throw HttpException(response.code)
        }

        val pageResponse = json.decodeFromString<AnilistPageResponse>(bodyString)
        if (!pageResponse.errors.isNullOrEmpty()) {
            throw AnilistGraphQLException(pageResponse.errors)
        }

        val scheduleList = pageResponse.data?.Page?.airingSchedules.orEmpty()
            .mapNotNull { it.toDomain() }

        scheduleCache.put(cacheKey, scheduleList)

        return scheduleList
    }

    suspend fun searchAnime(
        query: String,
        page: Int = 1,
        perPage: Int = 10,
    ): List<AnilistMedia> {
        if (query.isBlank()) return emptyList()

        val cacheKey = "$query:$page:$perPage"
        searchCache[cacheKey]?.let { return it }

        val variables = buildJsonObject {
            put("search", JsonPrimitive(query))
            put("page", JsonPrimitive(page))
            put("perPage", JsonPrimitive(perPage))
        }

        val requestPayload = AnilistGraphQLRequest(
            query = SEARCH_ANIME_QUERY,
            variables = variables,
        )

        val requestBody = json.encodeToString(AnilistGraphQLRequest.serializer(), requestPayload)
            .toRequestBody(MEDIA_TYPE_JSON)

        val request = POST(
            url = apiUrl,
            headers = headers.newBuilder()
                .set("Content-Type", "application/json")
                .set("Accept", "application/json")
                .build(),
            body = requestBody,
        )

        val response = client.newCall(request).await()

        if (response.code == 429) {
            val retryAfter = response.header("Retry-After")?.toLongOrNull()
            response.close()
            throw AnilistRateLimitException(retryAfterSeconds = retryAfter)
        }

        val bodyString = response.body.string()

        if (!response.isSuccessful) {
            val errorResponse = runCatching {
                json.decodeFromString<AnilistPageResponse>(bodyString)
            }.getOrNull()

            if (!errorResponse?.errors.isNullOrEmpty()) {
                throw AnilistGraphQLException(errorResponse.errors)
            }
            throw HttpException(response.code)
        }

        val pageResponse = json.decodeFromString<AnilistPageResponse>(bodyString)
        if (!pageResponse.errors.isNullOrEmpty()) {
            throw AnilistGraphQLException(pageResponse.errors)
        }

        val mediaList = pageResponse.data?.Page?.media.orEmpty().map { it.toDomain() }
        searchCache.put(cacheKey, mediaList)
        mediaList.forEach { detailsCache.put(it.id, it) }
        return mediaList
    }

    open suspend fun getAnimeById(id: Int): AnilistMedia? {
        detailsCache[id]?.let { return it }

        val variables = buildJsonObject {
            put("id", JsonPrimitive(id))
        }

        val requestPayload = AnilistGraphQLRequest(
            query = MEDIA_DETAILS_QUERY,
            variables = variables,
        )

        val requestBody = json.encodeToString(AnilistGraphQLRequest.serializer(), requestPayload)
            .toRequestBody(MEDIA_TYPE_JSON)

        val request = POST(
            url = apiUrl,
            headers = headers.newBuilder()
                .set("Content-Type", "application/json")
                .set("Accept", "application/json")
                .build(),
            body = requestBody,
        )

        val response = client.newCall(request).await()

        if (response.code == 429) {
            val retryAfter = response.header("Retry-After")?.toLongOrNull()
            response.close()
            throw AnilistRateLimitException(retryAfterSeconds = retryAfter)
        }

        val bodyString = response.body.string()

        if (!response.isSuccessful) {
            val errorResponse = runCatching {
                json.decodeFromString<AnilistMediaResponse>(bodyString)
            }.getOrNull()

            if (!errorResponse?.errors.isNullOrEmpty()) {
                throw AnilistGraphQLException(errorResponse.errors)
            }
            throw HttpException(response.code)
        }

        val mediaResponse = json.decodeFromString<AnilistMediaResponse>(bodyString)
        if (!mediaResponse.errors.isNullOrEmpty()) {
            throw AnilistGraphQLException(mediaResponse.errors)
        }

        val media = mediaResponse.data?.Media?.toDomain()
        if (media != null) {
            check(media.id == id) { "AniList response identity ${media.id} does not match requested ID $id" }
            detailsCache.put(id, media)
        }
        return media
    }

    fun isSearchCached(query: String, page: Int = 1, perPage: Int = 10): Boolean {
        return searchCache["$query:$page:$perPage"] != null
    }

    fun isMediaCached(id: Int): Boolean {
        return detailsCache[id] != null
    }

    fun isMangaSearchCached(
        query: String,
        genre: String? = null,
        status: String? = null,
        countryOfOrigin: String? = null,
        includeNovels: Boolean = false,
        includeAdult: Boolean = false,
        page: Int = 1,
        perPage: Int = 20,
    ): Boolean {
        val cacheKey =
            mangaSearchCacheKey(query, genre, status, countryOfOrigin, includeNovels, includeAdult, page, perPage)
        return mangaSearchCache["$cacheKey:SEARCH_MATCH"] != null
    }

    fun isMangaCached(id: Int): Boolean {
        return mangaDetailsCache[id] != null
    }

    fun clearCache() {
        searchCache.clear()
        detailsCache.clear()
        contentSenseCache.clear()
        curatedCache.clear()
        scheduleCache.clear()
        mangaSearchCache.clear()
        mangaDetailsCache.clear()
        mangaCuratedCache.clear()
        recommendationsCache.clear()
    }

    open suspend fun getRecommendations(
        mediaId: Int,
        type: String,
        limit: Int = 16,
    ): List<AnilistRecommendation> {
        val normalizedType = type.trim().uppercase()
        if (mediaId <= 0 || limit <= 0 || normalizedType !in setOf("ANIME", "MANGA")) {
            return emptyList()
        }
        val cacheKey = "$normalizedType:$mediaId:$limit"
        recommendationsCache[cacheKey]?.let { return it }

        val variables = buildJsonObject {
            put("id", JsonPrimitive(mediaId))
            put("type", JsonPrimitive(normalizedType))
            put("limit", JsonPrimitive(limit))
        }
        val requestPayload = AnilistGraphQLRequest(
            query = RECOMMENDATIONS_QUERY,
            variables = variables,
        )
        val requestBody = json.encodeToString(AnilistGraphQLRequest.serializer(), requestPayload)
            .toRequestBody(MEDIA_TYPE_JSON)
        val request = POST(
            url = apiUrl,
            headers = headers.newBuilder()
                .set("Content-Type", "application/json")
                .set("Accept", "application/json")
                .build(),
            body = requestBody,
        )

        val response = client.newCall(request).await()
        if (response.code == 429) {
            val retryAfter = response.header("Retry-After")?.toLongOrNull()
            response.close()
            throw AnilistRateLimitException(retryAfterSeconds = retryAfter)
        }

        val bodyString = response.body.string()
        if (!response.isSuccessful) {
            val errorResponse = runCatching {
                json.decodeFromString<AnilistRecommendationsResponse>(bodyString)
            }.getOrNull()
            if (!errorResponse?.errors.isNullOrEmpty()) {
                throw AnilistGraphQLException(errorResponse.errors)
            }
            throw HttpException(response.code)
        }

        val parsed = json.decodeFromString<AnilistRecommendationsResponse>(bodyString)
        if (!parsed.errors.isNullOrEmpty()) {
            throw AnilistGraphQLException(parsed.errors)
        }

        val results = parsed.data?.Media?.recommendations?.nodes.orEmpty()
            .mapNotNull { it.toDomain() }
            .filter { rec ->
                !rec.isAdult &&
                    rec.id != mediaId &&
                    (normalizedType != "MANGA" || !rec.format.equals("NOVEL", ignoreCase = true))
            }
            .distinctBy { it.id }
        recommendationsCache.put(cacheKey, results)
        return results
    }

    open suspend fun getCuratedManga(
        sort: List<String> = listOf("TRENDING_DESC", "POPULARITY_DESC"),
        includeNovels: Boolean = false,
        includeAdult: Boolean = false,
        page: Int = 1,
        perPage: Int = 20,
    ): List<AnilistMedia> {
        return getExploreManga(
            sort = sort,
            includeNovels = includeNovels,
            includeAdult = includeAdult,
            page = page,
            perPage = perPage,
        )
    }

    open suspend fun getExploreManga(
        sort: List<String> = listOf("POPULARITY_DESC"),
        genre: String? = null,
        status: String? = null,
        countryOfOrigin: String? = null,
        includeNovels: Boolean = false,
        includeAdult: Boolean = false,
        page: Int = 1,
        perPage: Int = 20,
    ): List<AnilistMedia> {
        val normGenre = genre?.trim()?.takeIf { it.isNotEmpty() }
        val normStatus = status?.trim()?.uppercase()?.takeIf { it.isNotEmpty() }
        val normCountry = countryOfOrigin?.trim()?.uppercase()?.takeIf { it.isNotEmpty() }
        val cacheKey = "manga:explore:${sort.joinToString(
            ",",
        )}:$normGenre:$normStatus:$normCountry:$includeNovels:$includeAdult:$page:$perPage"
        mangaCuratedCache[cacheKey]?.let { (time, items) ->
            if (System.currentTimeMillis() - time <
                900_000
            ) {
                return items
            }
        }

        val variables = buildJsonObject {
            put("sort", kotlinx.serialization.json.JsonArray(sort.map { JsonPrimitive(it) }))
            if (normGenre != null) put("genre", JsonPrimitive(normGenre))
            if (normStatus != null) put("status", JsonPrimitive(normStatus))
            if (normCountry != null) put("countryOfOrigin", JsonPrimitive(normCountry))
            if (!includeNovels) {
                put("formatNotIn", kotlinx.serialization.json.JsonArray(listOf(JsonPrimitive("NOVEL"))))
            }
            if (!includeAdult) {
                put("isAdult", JsonPrimitive(false))
            }
            put("page", JsonPrimitive(page))
            put("perPage", JsonPrimitive(perPage))
        }

        val mediaList = executePageQuery(EXPLORE_MANGA_QUERY, variables)
            .filter { (includeAdult || !it.isAdult) && (includeNovels || it.isComicWork()) }
        mangaCuratedCache.put(cacheKey, System.currentTimeMillis() to mediaList)
        mediaList.forEach { mangaDetailsCache.put(it.id, it) }
        return mediaList
    }

    open suspend fun searchManga(
        query: String,
        genre: String? = null,
        status: String? = null,
        countryOfOrigin: String? = null,
        includeNovels: Boolean = false,
        includeAdult: Boolean = false,
        page: Int = 1,
        perPage: Int = 20,
        sort: List<String> = listOf("SEARCH_MATCH"),
    ): List<AnilistMedia> {
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty()) return emptyList()
        val normGenre = genre?.trim()?.takeIf { it.isNotEmpty() }
        val normStatus = status?.trim()?.uppercase()?.takeIf { it.isNotEmpty() }
        val normCountry = countryOfOrigin?.trim()?.uppercase()?.takeIf { it.isNotEmpty() }
        val cacheKey =
            mangaSearchCacheKey(
                cleanQuery,
                normGenre,
                normStatus,
                normCountry,
                includeNovels,
                includeAdult,
                page,
                perPage,
            ) +
                ":" +
                sort.joinToString(",")
        mangaSearchCache[cacheKey]?.let { (time, items) ->
            if (System.currentTimeMillis() - time <
                900_000
            ) {
                return items
            }
        }

        val variables = buildJsonObject {
            put("sort", kotlinx.serialization.json.JsonArray(sort.map { JsonPrimitive(it) }))
            put("search", JsonPrimitive(cleanQuery))
            if (normGenre != null) put("genre", JsonPrimitive(normGenre))
            if (normStatus != null) put("status", JsonPrimitive(normStatus))
            if (normCountry != null) put("countryOfOrigin", JsonPrimitive(normCountry))
            if (!includeNovels) {
                put("formatNotIn", kotlinx.serialization.json.JsonArray(listOf(JsonPrimitive("NOVEL"))))
            }
            if (!includeAdult) {
                put("isAdult", JsonPrimitive(false))
            }
            put("page", JsonPrimitive(page))
            put("perPage", JsonPrimitive(perPage))
        }

        val mediaList = executePageQuery(SEARCH_MANGA_QUERY, variables)
            .filter { (includeAdult || !it.isAdult) && (includeNovels || it.isComicWork()) }
        mangaSearchCache.put(cacheKey, System.currentTimeMillis() to mediaList)
        mediaList.forEach { mangaDetailsCache.put(it.id, it) }
        return mediaList
    }

    open suspend fun getMangaById(id: Int, includeAdult: Boolean = false): AnilistMedia? {
        if (id <= 0) return null
        mangaDetailsCache[id]?.let { cached ->
            return if (includeAdult || !cached.isAdult) cached else null
        }

        val variables = buildJsonObject {
            put("id", JsonPrimitive(id))
        }
        val media = executeMediaQuery(MANGA_DETAILS_QUERY, variables) ?: return null
        check(media.id == id) { "AniList manga response identity ${media.id} does not match requested ID $id" }
        if (!includeAdult && media.isAdult) return null
        mangaDetailsCache.put(id, media)
        return media
    }

    private fun mangaSearchCacheKey(
        query: String,
        genre: String?,
        status: String?,
        countryOfOrigin: String?,
        includeNovels: Boolean,
        includeAdult: Boolean,
        page: Int,
        perPage: Int,
    ): String {
        return "manga:$query:$genre:$status:$countryOfOrigin:$includeNovels:$includeAdult:$page:$perPage"
    }

    private suspend fun executePageQuery(
        query: String,
        variables: kotlinx.serialization.json.JsonObject,
    ): List<AnilistMedia> {
        val requestPayload = AnilistGraphQLRequest(query = query, variables = variables)
        val requestBody = json.encodeToString(AnilistGraphQLRequest.serializer(), requestPayload)
            .toRequestBody(MEDIA_TYPE_JSON)
        val request = POST(
            url = apiUrl,
            headers = headers.newBuilder()
                .set("Content-Type", "application/json")
                .set("Accept", "application/json")
                .build(),
            body = requestBody,
        )
        val response = client.newCall(request).await()
        if (response.code == 429) {
            val retryAfter = response.header("Retry-After")?.toLongOrNull()
            response.close()
            throw AnilistRateLimitException(retryAfterSeconds = retryAfter)
        }
        val bodyString = response.body.string()
        if (!response.isSuccessful) {
            val errorResponse = runCatching {
                json.decodeFromString<AnilistPageResponse>(bodyString)
            }.getOrNull()
            if (!errorResponse?.errors.isNullOrEmpty()) {
                throw AnilistGraphQLException(errorResponse.errors)
            }
            throw HttpException(response.code)
        }
        val pageResponse = json.decodeFromString<AnilistPageResponse>(bodyString)
        if (!pageResponse.errors.isNullOrEmpty()) {
            throw AnilistGraphQLException(pageResponse.errors)
        }
        return pageResponse.data?.Page?.media.orEmpty().filter {
            it.type == "MANGA" && it.isAdult != null
        }.map { it.toDomain() }
    }

    private suspend fun executeMediaQuery(
        query: String,
        variables: kotlinx.serialization.json.JsonObject,
    ): AnilistMedia? {
        val requestPayload = AnilistGraphQLRequest(query = query, variables = variables)
        val requestBody = json.encodeToString(AnilistGraphQLRequest.serializer(), requestPayload)
            .toRequestBody(MEDIA_TYPE_JSON)
        val request = POST(
            url = apiUrl,
            headers = headers.newBuilder()
                .set("Content-Type", "application/json")
                .set("Accept", "application/json")
                .build(),
            body = requestBody,
        )
        val response = client.newCall(request).await()
        if (response.code == 429) {
            val retryAfter = response.header("Retry-After")?.toLongOrNull()
            response.close()
            throw AnilistRateLimitException(retryAfterSeconds = retryAfter)
        }
        val bodyString = response.body.string()
        if (!response.isSuccessful) {
            val errorResponse = runCatching {
                json.decodeFromString<AnilistMediaResponse>(bodyString)
            }.getOrNull()
            if (!errorResponse?.errors.isNullOrEmpty()) {
                throw AnilistGraphQLException(errorResponse.errors)
            }
            throw HttpException(response.code)
        }
        val mediaResponse = json.decodeFromString<AnilistMediaResponse>(bodyString)
        if (!mediaResponse.errors.isNullOrEmpty()) {
            throw AnilistGraphQLException(mediaResponse.errors)
        }
        return mediaResponse.data?.Media?.takeIf { it.type == "MANGA" && it.isAdult != null }?.toDomain()
    }

    open suspend fun getContentSenseDetailsById(id: Int): AnilistContentSenseDetails? {
        if (id <= 0) return null
        contentSenseCache[id]?.let { return it }

        val variables = buildJsonObject {
            put("id", JsonPrimitive(id))
        }
        val requestPayload = AnilistGraphQLRequest(
            query = CONTENT_SENSE_DETAILS_QUERY,
            variables = variables,
        )
        val requestBody = json.encodeToString(AnilistGraphQLRequest.serializer(), requestPayload)
            .toRequestBody(MEDIA_TYPE_JSON)
        val request = POST(
            url = apiUrl,
            headers = headers.newBuilder()
                .set("Content-Type", "application/json")
                .set("Accept", "application/json")
                .build(),
            body = requestBody,
        )

        val response = client.newCall(request).await()
        if (response.code == 429) {
            val retryAfter = response.header("Retry-After")?.toLongOrNull()
            response.close()
            throw AnilistRateLimitException(retryAfterSeconds = retryAfter)
        }

        val bodyString = response.body.string()
        if (!response.isSuccessful) {
            val errorResponse = runCatching {
                json.decodeFromString<AnilistContentSenseMediaResponse>(bodyString)
            }.getOrNull()
            if (!errorResponse?.errors.isNullOrEmpty()) {
                throw AnilistGraphQLException(errorResponse.errors)
            }
            throw HttpException(response.code)
        }

        val parsed = json.decodeFromString<AnilistContentSenseMediaResponse>(bodyString)
        if (!parsed.errors.isNullOrEmpty()) {
            throw AnilistGraphQLException(parsed.errors)
        }

        val details = parsed.data?.Media?.toContentSenseDomain()
        if (details != null) {
            check(details.id == id) { "AniList ContentSense response identity ${details.id} != $id" }
            contentSenseCache.put(id, details)
        }
        return details
    }

    companion object {
        const val DEFAULT_API_URL = "https://graphql.anilist.co"
        const val DEFAULT_SEARCH_CACHE_SIZE = 100
        const val DEFAULT_DETAILS_CACHE_SIZE = 250
        const val DEFAULT_CURATED_CACHE_SIZE = 50
        const val DEFAULT_SCHEDULE_CACHE_SIZE = 50

        private val MEDIA_TYPE_JSON = "application/json; charset=utf-8".toMediaType()

        private val DEFAULT_HEADERS = Headers.Builder()
            .set("User-Agent", "Yakusoku/1.0 (Android)")
            .build()

        private val DEFAULT_JSON = Json {
            ignoreUnknownKeys = true
            explicitNulls = false
        }

        const val EXPLORE_ANIME_QUERY = """
query (${'$'}sort: [MediaSort], ${'$'}page: Int, ${'$'}perPage: Int, ${'$'}genre: String, ${'$'}season: MediaSeason, ${'$'}seasonYear: Int) {
  Page(page: ${'$'}page, perPage: ${'$'}perPage) {
    media(type: ANIME, sort: ${'$'}sort, genre: ${'$'}genre, season: ${'$'}season, seasonYear: ${'$'}seasonYear) {
      id
      idMal
      title {
        romaji
        english
        native
        userPreferred
      }
      synonyms
      description
      status
      episodes
      seasonYear
      coverImage {
        extraLarge
        large
        medium
      }
      bannerImage
      genres
      format
      averageScore
      relations {
        edges {
          relationType(version: 2)
          node {
            id format status episodes
            startDate { year month day }
            title { english romaji native userPreferred }
          }
        }
      }
    }
  }
}
"""

        const val CURATED_ANIME_QUERY = """
query (${'$'}sort: [MediaSort], ${'$'}page: Int, ${'$'}perPage: Int) {
  Page(page: ${'$'}page, perPage: ${'$'}perPage) {
    media(type: ANIME, sort: ${'$'}sort) {
      id
      idMal
      title {
        romaji
        english
        native
        userPreferred
      }
      synonyms
      description
      status
      episodes
      seasonYear
      coverImage {
        extraLarge
        large
        medium
      }
      bannerImage
      genres
      format
      averageScore
      relations {
        edges {
          relationType(version: 2)
          node {
            id format status episodes
            startDate { year month day }
            title { english romaji native userPreferred }
          }
        }
      }
    }
  }
}
"""

        const val AIRING_SCHEDULE_QUERY = """
query (${'$'}airingAt_greater: Int, ${'$'}airingAt_lesser: Int, ${'$'}page: Int, ${'$'}perPage: Int) {
  Page(page: ${'$'}page, perPage: ${'$'}perPage) {
    airingSchedules(airingAt_greater: ${'$'}airingAt_greater, airingAt_lesser: ${'$'}airingAt_lesser, sort: TIME) {
      id
      airingAt
      timeUntilAiring
      episode
      media {
        id
        idMal
        title {
          romaji
          english
          native
          userPreferred
        }
        synonyms
        description
        status
        episodes
        seasonYear
        coverImage {
          extraLarge
          large
          medium
        }
        bannerImage
        genres
        format
        averageScore
      }
    }
  }
}
"""

        const val SEARCH_ANIME_QUERY = """
query (${'$'}search: String, ${'$'}page: Int, ${'$'}perPage: Int) {
  Page(page: ${'$'}page, perPage: ${'$'}perPage) {
    media(search: ${'$'}search, type: ANIME) {
      id
      idMal
      title {
        romaji
        english
        native
        userPreferred
      }
      synonyms
      description
      status
      episodes
      seasonYear
      startDate {
        year
        month
        day
      }
      coverImage {
        extraLarge
        large
        medium
      }
      bannerImage
      genres
      format
      averageScore
      relations {
        edges {
          relationType(version: 2)
          node {
            id
            format
            status
            episodes
            startDate {
              year
              month
              day
            }
            title {
              romaji
              english
              native
              userPreferred
            }
            coverImage {
              extraLarge
              large
              medium
            }
            bannerImage
          }
        }
      }
    }
  }
}
"""

        const val MEDIA_DETAILS_QUERY = """
query (${'$'}id: Int) {
  Media(id: ${'$'}id, type: ANIME) {
    id
    idMal
    title {
      romaji
      english
      native
      userPreferred
    }
    synonyms
    description
    status
    episodes
    seasonYear
    startDate {
      year
      month
      day
    }
    coverImage {
      extraLarge
      large
      medium
    }
    bannerImage
    genres
    format
    averageScore
    relations {
      edges {
        relationType(version: 2)
        node {
          id
          format
          status
          episodes
          startDate {
            year
            month
            day
          }
          title {
            romaji
            english
            native
            userPreferred
          }
          coverImage {
            extraLarge
            large
            medium
          }
          bannerImage
        }
      }
    }
  }
}
"""

        private const val MANGA_SUMMARY_FIELDS = """
      id
      idMal
      type
      title {
        romaji
        english
        native
        userPreferred
      }
      synonyms
      description(asHtml: false)
      status
      chapters
      volumes
      seasonYear
      countryOfOrigin
      isAdult
      popularity
      trending
      coverImage {
        extraLarge
        large
        medium
      }
      bannerImage
      genres
      format
      averageScore
      startDate {
        year
        month
        day
      }
      tags {
        id
        name
        category
        rank
        isGeneralSpoiler
        isMediaSpoiler
        isAdult
      }
      staff(sort: [RELEVANCE, ID], page: 1, perPage: 10) {
        edges {
          role
          node {
            id
            name {
              full
              native
              userPreferred
            }
          }
        }
      }
      relations {
        edges {
          relationType(version: 2)
          node {
            id
            type
            isAdult
            format
            status
            episodes
            chapters
            volumes
            countryOfOrigin
            startDate {
              year
              month
              day
            }
            title {
              romaji
              english
              native
              userPreferred
            }
            coverImage {
              extraLarge
              large
              medium
            }
            bannerImage
          }
        }
      }
        """

        const val EXPLORE_MANGA_QUERY = """
query (${'$'}sort: [MediaSort], ${'$'}page: Int, ${'$'}perPage: Int, ${'$'}genre: String, ${'$'}status: MediaStatus, ${'$'}countryOfOrigin: CountryCode, ${'$'}formatNotIn: [MediaFormat], ${'$'}isAdult: Boolean) {
  Page(page: ${'$'}page, perPage: ${'$'}perPage) {
    media(type: MANGA, sort: ${'$'}sort, genre: ${'$'}genre, status: ${'$'}status, countryOfOrigin: ${'$'}countryOfOrigin, format_not_in: ${'$'}formatNotIn, isAdult: ${'$'}isAdult) {
$MANGA_SUMMARY_FIELDS
    }
  }
}
"""

        const val SEARCH_MANGA_QUERY = """
query (${'$'}sort: [MediaSort], ${'$'}search: String, ${'$'}page: Int, ${'$'}perPage: Int, ${'$'}genre: String, ${'$'}status: MediaStatus, ${'$'}countryOfOrigin: CountryCode, ${'$'}formatNotIn: [MediaFormat], ${'$'}isAdult: Boolean) {
  Page(page: ${'$'}page, perPage: ${'$'}perPage) {
    media(sort: ${'$'}sort, search: ${'$'}search, type: MANGA, genre: ${'$'}genre, status: ${'$'}status, countryOfOrigin: ${'$'}countryOfOrigin, format_not_in: ${'$'}formatNotIn, isAdult: ${'$'}isAdult) {
$MANGA_SUMMARY_FIELDS
    }
  }
}
"""

        const val MANGA_DETAILS_QUERY = """
query (${'$'}id: Int) {
  Media(id: ${'$'}id, type: MANGA) {
$MANGA_SUMMARY_FIELDS
  }
}
"""

        const val RECOMMENDATIONS_QUERY = """
query (${'$'}id: Int, ${'$'}type: MediaType, ${'$'}limit: Int) {
  Media(id: ${'$'}id, type: ${'$'}type) {
    id
    recommendations(sort: RATING_DESC, perPage: ${'$'}limit) {
      nodes {
        rating
        mediaRecommendation {
          id
          type
          title {
            english
            romaji
            userPreferred
            native
          }
          coverImage {
            extraLarge
            large
            medium
          }
          genres
          averageScore
          format
          episodes
          chapters
          seasonYear
          startDate {
            year
          }
          countryOfOrigin
          isAdult
        }
      }
    }
  }
}
"""

        const val CONTENT_SENSE_DETAILS_QUERY = """
query (${'$'}id: Int) {
  Media(id: ${'$'}id, type: ANIME) {
    id
    idMal
    title {
      romaji
      english
      native
      userPreferred
    }
    synonyms
    description(asHtml: false)
    status
    episodes
    duration
    season
    seasonYear
    source
    isAdult
    genres
    format
    averageScore
    tags {
      id
      name
      description
      category
      rank
      isGeneralSpoiler
      isMediaSpoiler
      isAdult
    }
    studios(isMain: true) {
      edges {
        isMain
        node {
          id
          name
          isAnimationStudio
        }
      }
    }
    characters(sort: [ROLE, RELEVANCE, ID], page: 1, perPage: 15) {
      edges {
        role
        node {
          id
          name {
            full
            native
            alternative
          }
          description(asHtml: false)
          age
          gender
        }
      }
    }
    relations {
      edges {
        relationType(version: 2)
        node {
          id
          format
          status
          episodes
          startDate {
            year
            month
            day
          }
          title {
            romaji
            english
            native
            userPreferred
          }
        }
      }
    }
  }
}
"""
    }
}
