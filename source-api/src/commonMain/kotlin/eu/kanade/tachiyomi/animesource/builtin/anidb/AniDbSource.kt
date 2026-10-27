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

import eu.kanade.tachiyomi.animesource.ConfigurableAnimeSource
import eu.kanade.tachiyomi.animesource.PreferenceScreen
import eu.kanade.tachiyomi.animesource.model.AnimeFilter
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.animesource.model.AnimesPage
import eu.kanade.tachiyomi.animesource.model.Hoster
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import kotlinx.serialization.json.Json
import okhttp3.Headers
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

@Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
class AniDbSource(
    client: OkHttpClient? = null,
    json: Json? = null,
) : AnimeHttpSource(), ConfigurableAnimeSource {

    override val name = "AniDB"

    override val baseUrl = AniDbCatalogService.DEFAULT_BASE_URL

    override val lang = "en"

    override val supportsLatest = true

    override val id: Long = ID

    private val effectiveClient: OkHttpClient by lazy {
        client ?: runCatching { network.client }.getOrElse { OkHttpClient() }
    }

    override val client: OkHttpClient
        get() = effectiveClient

    private val effectiveJson: Json by lazy {
        json ?: runCatching { Injekt.get<Json>() }.getOrNull() ?: Json {
            ignoreUnknownKeys = true
            explicitNulls = false
        }
    }

    override fun headersBuilder(): Headers.Builder = Headers.Builder().apply {
        val userAgent = runCatching { network.defaultUserAgentProvider() }
            .getOrDefault("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36")
        add("User-Agent", userAgent)
    }

    val catalogService: AniDbCatalogService by lazy {
        AniDbCatalogService(
            client = effectiveClient,
            json = effectiveJson,
            baseUrl = baseUrl,
            headers = headers,
        )
    }

    // ============================== Popular ===============================

    suspend fun getHomeFeed(limitPerSection: Int = 10): AniDbHomeFeed = catalogService.getHomeFeed(limitPerSection)

    override suspend fun getPopularAnime(page: Int): AnimesPage = catalogService.getPopularAnime(page)

    override fun popularAnimeRequest(page: Int): Request = catalogService.popularAnimeRequest(page)

    override fun popularAnimeParse(response: Response): AnimesPage = throw UnsupportedOperationException()

    // ============================== Latest ================================

    override suspend fun getLatestUpdates(page: Int): AnimesPage = catalogService.getLatestUpdates(page)

    override fun latestUpdatesRequest(page: Int): Request = catalogService.latestUpdatesRequest(page)

    override fun latestUpdatesParse(response: Response): AnimesPage = throw UnsupportedOperationException()

    // =============================== Search ===============================

    override suspend fun getSearchAnime(page: Int, query: String, filters: AnimeFilterList): AnimesPage =
        catalogService.getSearchAnime(page, query, filters)

    override fun searchAnimeRequest(page: Int, query: String, filters: AnimeFilterList): Request =
        catalogService.searchAnimeRequest(page, query, filters)

    override fun searchAnimeParse(response: Response): AnimesPage = throw UnsupportedOperationException()

    override fun getFilterList(): AnimeFilterList = AnimeFilterList(
        AnimeFilter.Header("Filters are ignored when searching by text"),
        AnimeFilter.Header("Only one applies: Section, then Genre, then Theme"),
        AniDbFilters.SectionFilter(),
        AniDbFilters.GenreFilter(),
        AniDbFilters.ThemeFilter(),
    )

    // =========================== Anime Details ============================

    override fun animeDetailsRequest(anime: SAnime): Request = catalogService.animeDetailsRequest(anime)

    override fun animeDetailsParse(response: Response): SAnime = catalogService.parseAnimeDetails(response)

    override suspend fun getAnimeDetails(anime: SAnime): SAnime = catalogService.getAnimeDetails(anime)

    val playbackService: AniDbPlaybackService by lazy {
        AniDbPlaybackService(
            client = effectiveClient,
            json = effectiveJson,
            baseUrl = AniDbPlaybackService.DEFAULT_PLAY_URL,
            headers = headers,
        )
    }

    // ============================== Episodes ==============================

    override suspend fun getEpisodeList(anime: SAnime): List<SEpisode> {
        return playbackService.getEpisodeList(anime)
    }

    override fun episodeListRequest(anime: SAnime): Request = playbackService.episodeListRequest(anime)

    override fun episodeListParse(response: Response): List<SEpisode> = playbackService.parseEpisodeList(response)

    // ============================ Video Links =============================

    override suspend fun getHosterList(episode: SEpisode): List<Hoster> {
        val hosters = playbackService.getHosterList(episode)
        val prefLang = runCatching {
            getSourcePreferences().getString(AniDbPlaybackService.PREF_LANG_KEY, AniDbPlaybackService.PREF_LANG_DEFAULT)
        }.getOrNull() ?: AniDbPlaybackService.PREF_LANG_DEFAULT
        return playbackService.sortHosters(hosters, prefLang)
    }

    override fun hosterListRequest(episode: SEpisode): Request = playbackService.hosterListRequest(episode)

    override fun hosterListParse(response: Response): List<Hoster> = playbackService.parseHosterList(response)

    override suspend fun getVideoList(hoster: Hoster): List<Video> {
        val videos = playbackService.getVideoList(hoster)
        val prefQuality = runCatching {
            getSourcePreferences().getString(AniDbPlaybackService.PREF_QUALITY_KEY, AniDbPlaybackService.PREF_QUALITY_DEFAULT)
        }.getOrNull() ?: AniDbPlaybackService.PREF_QUALITY_DEFAULT
        return playbackService.sortVideos(videos, prefQuality)
    }

    override fun setupPreferenceScreen(screen: PreferenceScreen) {
        setupAniDbPreferences(screen)
    }

    companion object {
        const val ID = 3556703948634317295L
    }
}
