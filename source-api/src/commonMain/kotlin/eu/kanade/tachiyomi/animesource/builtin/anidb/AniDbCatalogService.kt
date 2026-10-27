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

import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.animesource.model.AnimesPage
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.awaitSuccess
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.Json
import okhttp3.Headers
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

class AniDbCatalogService(
    private val client: OkHttpClient,
    private val json: Json,
    private val baseUrl: String = DEFAULT_BASE_URL,
    private val headers: Headers = Headers.Builder().build(),
) {

    private val postCache = SimpleLruCache<Long, PostDto>(POST_CACHE_SIZE)

    // ============================== Popular ===============================

    suspend fun getPopularAnime(page: Int): AnimesPage = getSectionAnime(POPULAR_SECTION)

    fun popularAnimeRequest(page: Int): Request = GET("$baseUrl/api/home", headers)

    // ============================== Latest ================================

    suspend fun getLatestUpdates(page: Int): AnimesPage = getPostsPage(latestUpdatesRequest(page))

    fun latestUpdatesRequest(page: Int): Request = GET("$baseUrl/api/latest?page=$page", headers)

    // =============================== Search ===============================

    suspend fun getSearchAnime(page: Int, query: String, filters: AnimeFilterList): AnimesPage {
        val url = query.toHttpUrlOrNull()
        if (url != null && url.host == LEGACY_HOST && url.pathSegments.firstOrNull() == "anime") {
            val anime = fetchPost(url.encodedPath.toPostId()).toSAnime()
            return AnimesPage(listOf(anime), false)
        }

        if (query.isBlank()) {
            val section = filters.filterIsInstance<AniDbFilters.SectionFilter>().firstOrNull()
            if (section != null && !section.isDefault()) {
                return getSectionAnime(section.toUriPart())
            }
        }

        return getPostsPage(searchAnimeRequest(page, query, filters))
    }

    fun searchAnimeRequest(page: Int, query: String, filters: AnimeFilterList): Request {
        if (query.isNotBlank()) {
            val url = "$baseUrl/api/search".toHttpUrl().newBuilder()
                .addQueryParameter("query", query)
                .addQueryParameter("page", page.toString())
                .build()
            return GET(url, headers)
        }

        val categoryId = filters.filterIsInstance<AniDbFilters.GenreFilter>()
            .firstOrNull()?.takeUnless { it.isDefault() }?.toUriPart()
            ?: filters.filterIsInstance<AniDbFilters.ThemeFilter>()
                .firstOrNull()?.takeUnless { it.isDefault() }?.toUriPart()
            ?: return latestUpdatesRequest(page)

        return GET("$baseUrl/api/category?id=$categoryId&page=$page", headers)
    }

    // =========================== Anime Details ============================

    fun animeDetailsRequest(anime: SAnime): Request = postRequest(anime.url.toPostId())

    fun parseAnimeDetails(response: Response): SAnime {
        val bodyString = response.body.string()
        return json.decodeFromString<PostDto>(bodyString).toSAnime()
    }

    suspend fun getAnimeDetails(anime: SAnime): SAnime {
        return fetchPost(anime.url.toPostId()).toSAnime()
    }

    // ============================= Utilities ==============================

    suspend fun getHomeDto(): HomeDto {
        val response = client.newCall(popularAnimeRequest(1)).awaitSuccess()
        val homeDto = json.decodeFromString<HomeDto>(response.body.string())
        homeDto.featured?.let { postCache.put(it.id, it) }
        return homeDto
    }

    suspend fun getHomeFeed(limitPerSection: Int = 10): AniDbHomeFeed = coroutineScope {
        val homeDto = getHomeDto()
        val featuredAnime = homeDto.featured?.toSAnime()

        fun extractSectionPosts(name: String): List<PostItemDto> {
            return homeDto.sections
                .firstOrNull { it.name.equals(name, ignoreCase = true) }
                ?.posts
                ?.take(limitPerSection)
                .orEmpty()
        }

        val spotlightPosts = extractSectionPosts(SPOTLIGHT_SECTION)
        val trendingPosts = extractSectionPosts(TRENDING_SECTION)
        val popularPosts = extractSectionPosts(POPULAR_SECTION)
        val topAiringPosts = extractSectionPosts(TOP_AIRING_SECTION)

        val allUniqueIds = (spotlightPosts + trendingPosts + popularPosts + topAiringPosts)
            .map { it.id }
            .distinct()

        val resolvedPostsMap = allUniqueIds.map { id ->
            async {
                id to runCatching { fetchPost(id).toSAnime() }.getOrNull()
            }
        }.awaitAll().toMap()

        fun mapSection(posts: List<PostItemDto>): List<SAnime> {
            return posts.mapNotNull { resolvedPostsMap[it.id] }
        }

        AniDbHomeFeed(
            featured = featuredAnime,
            spotlight = mapSection(spotlightPosts),
            trending = mapSection(trendingPosts),
            popular = mapSection(popularPosts),
            topAiring = mapSection(topAiringPosts),
        )
    }

    suspend fun getSectionAnime(name: String): AnimesPage {
        val homeDto = getHomeDto()
        val posts = homeDto.sections
            .firstOrNull { it.name.equals(name, ignoreCase = true) }
            ?.posts.orEmpty()
        return AnimesPage(posts.toSAnimeList(), false)
    }

    private suspend fun getPostsPage(request: Request): AnimesPage {
        val response = client.newCall(request).awaitSuccess()
        val postListDto = json.decodeFromString<PostListDto>(response.body.string())
        val posts = postListDto.posts
        return AnimesPage(posts.toSAnimeList(), posts.size >= PAGE_SIZE)
    }

    suspend fun List<PostItemDto>.toSAnimeList(): List<SAnime> = coroutineScope {
        map { item ->
            async {
                runCatching { fetchPost(item.id).toSAnime() }.getOrNull()
            }
        }.awaitAll().filterNotNull()
    }

    suspend fun fetchPost(id: Long): PostDto {
        postCache[id]?.let { return it }
        val response = client.newCall(postRequest(id)).awaitSuccess()
        val post = json.decodeFromString<PostDto>(response.body.string())
        postCache.put(id, post)
        return post
    }

    fun postRequest(id: Long): Request = GET("$baseUrl/api/post?id=$id", headers)

    fun String.toPostId(): Long {
        val id = POST_ID_REGEX.find(trimEnd('/'))?.value?.toLong()
            ?: throw IllegalArgumentException("Invalid AniDB URL: $this")
        return if (id < POST_ID_OFFSET) id + POST_ID_OFFSET else id
    }

    fun clearCache() {
        postCache.clear()
    }

    companion object {
        const val DEFAULT_BASE_URL = "https://anilab2.amdapi.click"
        const val LEGACY_HOST = "anidb.app"
        const val SPOTLIGHT_SECTION = "Spotlight"
        const val TRENDING_SECTION = "Trending"
        const val POPULAR_SECTION = "Most Popular"
        const val TOP_AIRING_SECTION = "Top Airing"
        const val MOST_WATCHED_SECTION = "Most Watched"
        const val MOST_FAVORITE_SECTION = "Most Favorite"
        const val POST_ID_OFFSET = 1_000_000_000L
        const val POST_CACHE_SIZE = 300
        const val PAGE_SIZE = 30

        private val POST_ID_REGEX = Regex("""\d+$""")
    }
}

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
}
