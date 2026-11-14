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

package eu.kanade.tachiyomi.animesource.builtin.animekai

import eu.kanade.tachiyomi.animesource.ConfigurableAnimeSource
import eu.kanade.tachiyomi.animesource.PreferenceScreen
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.animesource.model.AnimesPage
import eu.kanade.tachiyomi.animesource.model.Hoster
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import eu.kanade.tachiyomi.metadata.kitsu.KitsuEpisodeService
import eu.kanade.tachiyomi.metadata.kitsu.getKitsuId
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.awaitSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import logcat.LogPriority
import okhttp3.Headers
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import tachiyomi.core.common.util.system.logcat
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.Locale

data class AnimeKaiHomeFeed(
    val featured: SAnime? = null,
    val spotlight: List<SAnime> = emptyList(),
    val trending: List<SAnime> = emptyList(),
    val popular: List<SAnime> = emptyList(),
    val topAiring: List<SAnime> = emptyList(),
)

@Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
class AnimeKaiSource(
    client: OkHttpClient? = null,
    json: Json? = null,
    override val baseUrl: String = DEFAULT_BASE_URL,
) : AnimeHttpSource(), ConfigurableAnimeSource {

    override val name = "AnimeKai (Unoriginal)"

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
        add("Referer", "$baseUrl/")
    }

    val extractor: AnimeKaiExtractor by lazy {
        AnimeKaiExtractor(
            client = effectiveClient,
            json = effectiveJson,
            baseUrl = baseUrl,
            baseHeaders = headers,
        )
    }

    val kitsuEpisodeService: KitsuEpisodeService by lazy {
        KitsuEpisodeService(
            client = effectiveClient,
            json = effectiveJson,
            headers = Headers.headersOf(
                "Accept", "application/vnd.api+json",
                "User-Agent", headers["User-Agent"] ?: "Yakusoku/1.0 (Android)",
            ),
        )
    }


    suspend fun getHomeFeed(limitPerSection: Int = 10): AnimeKaiHomeFeed = coroutineScope {
        val popularDeferred = async { runCatching { getPopularAnime(1) }.getOrNull()?.animes.orEmpty() }
        val latestDeferred = async { runCatching { getLatestUpdates(1) }.getOrNull()?.animes.orEmpty() }

        val popular = popularDeferred.await().take(limitPerSection)
        val latest = latestDeferred.await().take(limitPerSection)

        val featured = popular.firstOrNull() ?: latest.firstOrNull()
        val spotlight = popular.take(6)
        val trending = latest.take(limitPerSection)

        AnimeKaiHomeFeed(
            featured = featured,
            spotlight = spotlight,
            trending = trending,
            popular = popular,
            topAiring = latest,
        )
    }


    override suspend fun getPopularAnime(page: Int): AnimesPage {
        val response = client.newCall(popularAnimeRequest(page)).awaitSuccess()
        return popularAnimeParse(response)
    }

    public override fun popularAnimeRequest(page: Int): Request = GET(
        baseUrl.toHttpUrl().newBuilder().apply {
            addPathSegment("most-viewed")
            addPathSegment("")
            addQueryParameter("page", page.toString())
        }.build(),
        headers,
    )

    public override fun popularAnimeParse(response: Response): AnimesPage {
        val document = Jsoup.parse(response.body.string(), baseUrl)
        val animes = document.select(POPULAR_ANIME_SELECTOR).mapNotNull {
            runCatching { parseAnimeFromElement(it) }.getOrNull()
        }
        val hasNextPage = document.select(NEXT_PAGE_SELECTOR).firstOrNull() != null
        return AnimesPage(animes, hasNextPage)
    }


    override suspend fun getLatestUpdates(page: Int): AnimesPage {
        val response = client.newCall(latestUpdatesRequest(page)).awaitSuccess()
        return latestUpdatesParse(response)
    }

    public override fun latestUpdatesRequest(page: Int): Request = GET(
        baseUrl.toHttpUrl().newBuilder().apply {
            addPathSegment("latest-updated")
            addPathSegment("")
            addQueryParameter("page", page.toString())
        }.build(),
        headers,
    )

    public override fun latestUpdatesParse(response: Response): AnimesPage {
        val document = Jsoup.parse(response.body.string(), baseUrl)
        val animes = document.select(POPULAR_ANIME_SELECTOR).mapNotNull {
            runCatching { parseAnimeFromElement(it) }.getOrNull()
        }
        val hasNextPage = document.select(NEXT_PAGE_SELECTOR).firstOrNull() != null
        return AnimesPage(animes, hasNextPage)
    }


    override suspend fun getSearchAnime(page: Int, query: String, filters: AnimeFilterList): AnimesPage {
        val response = client.newCall(searchAnimeRequest(page, query, filters)).awaitSuccess()
        return searchAnimeParse(response)
    }

    public override fun searchAnimeRequest(page: Int, query: String, filters: AnimeFilterList): Request {
        val params = AnimeKaiFilters.getSearchParameters(filters)
        val vrf = if (query.isNotEmpty()) AnimeKaiExtractor.vrfEncrypt(query) else ""

        val url = baseUrl.toHttpUrl().newBuilder().apply {
            addPathSegment("filter")
            addQueryParameter("keyword", query)
            addQueryParameter("page", page.toString())
            if (vrf.isNotEmpty()) addQueryParameter("vrf", vrf)

            with(AnimeKaiFilters) {
                addListQueryParameter("genre", params.genres)
                addListQueryParameter("season", params.seasons)
                addListQueryParameter("year", params.years)
                addListQueryParameter("term_type", params.types)
                addListQueryParameter("status", params.statuses)
                addListQueryParameter("language", params.languages)
                addListQueryParameter("rating", params.ratings)
                addListQueryParameter("source", params.sources)
                addQueryParameterIfNotEmpty("ep_min", params.episodesMin)
                addQueryParameterIfNotEmpty("ep_max", params.episodesMax)
                addQueryParameterIfNotEmpty("sort", params.sort)
            }
        }.build()

        return GET(url, headers)
    }

    public override fun searchAnimeParse(response: Response): AnimesPage {
        val document = Jsoup.parse(response.body.string(), baseUrl)
        val animes = document.select(POPULAR_ANIME_SELECTOR).mapNotNull {
            runCatching { parseAnimeFromElement(it) }.getOrNull()
        }
        val hasNextPage = document.select(NEXT_PAGE_SELECTOR).firstOrNull() != null
        return AnimesPage(animes, hasNextPage)
    }

    override fun getFilterList(): AnimeFilterList = AnimeKaiFilters.getFilterList()


    public override fun animeDetailsRequest(anime: SAnime): Request {
        val animePath = anime.url.substringBefore("#")
        val targetUrl = if (animePath.startsWith("http://") || animePath.startsWith("https://")) {
            animePath
        } else {
            "$baseUrl${if (animePath.startsWith("/")) animePath else "/$animePath"}"
        }
        return GET(targetUrl, headers)
    }

    public override fun animeDetailsParse(response: Response): SAnime {
        val doc = Jsoup.parse(response.body.string(), baseUrl)
        val titleElement = doc.select("h1.title, h2.title").firstOrNull()
        val animeId = doc.select("[data-id]").firstOrNull()?.attr("data-id")
            ?: doc.select("[data-tip]").firstOrNull()?.attr("data-tip")

        return SAnime.create().apply {
            val path = response.request.url.encodedPath
            url = if (!animeId.isNullOrBlank()) "$path#$animeId" else path
            titleElement?.let { getTitle(it) }?.takeIf { it.isNotEmpty() }?.let { title = it }
            genre = doc.select("div:contains(Genres) > span > a").joinToString { it.text() }
            author = doc.select("div:contains(Studios) > span > a").joinToString { it.text() }
            status = parseStatus(doc.select("div:contains(Status) > span").text())
            description = buildDescription(doc, titleElement)

            doc.select("div.poster img").firstOrNull()?.let { img ->
                val imgUrl = img.attr("data-src").ifBlank { img.attr("src") }
                if (imgUrl.isNotEmpty()) thumbnail_url = imgUrl
            }
        }
    }


    fun relatedAnimeListRequest(anime: SAnime): Request = animeDetailsRequest(anime)

    fun relatedAnimeListParse(response: Response): List<SAnime> {
        val doc = Jsoup.parse(response.body.string(), baseUrl)
        val currentAnimePath = response.request.url.encodedPath
        val resultList = mutableListOf<SAnime>()

        doc.select("section.w-side-section").firstOrNull {
            it.select(".head .title").text().equals("Recommended", ignoreCase = true)
        }?.select("a.item")?.forEach { element ->
            val href = element.attr("href").substringBefore("?").trim()
            val hrefPath = if (href.startsWith("http://") || href.startsWith("https://")) {
                runCatching { href.toHttpUrl().encodedPath }.getOrDefault(href)
            } else {
                href
            }
            val path = EP_URL_SUFFIX_REGEX.replace(hrefPath, "").takeIf { it.startsWith("/watch/") } ?: return@forEach
            if (path == currentAnimePath) return@forEach

            val nameElement = element.select(".info .name").firstOrNull() ?: return@forEach
            resultList.add(
                SAnime.create().apply {
                    url = path
                    title = getTitle(nameElement)
                    thumbnail_url = element.select("img").firstOrNull()?.attr("src")
                },
            )
        }
        return resultList
    }


    override suspend fun getEpisodeList(anime: SAnime): List<SEpisode> {
        val animeId = anime.url.substringAfter("#", "")
        val animeUrl = anime.url.substringBefore("#")
        val animeTargetUrl = if (animeUrl.startsWith("http://") || animeUrl.startsWith("https://")) {
            animeUrl
        } else {
            "$baseUrl${if (animeUrl.startsWith("/")) animeUrl else "/$animeUrl"}"
        }

        val id = animeId.ifBlank {
            val response = client.newCall(GET(animeTargetUrl, headers)).awaitSuccess()
            val doc = Jsoup.parse(response.body.string(), baseUrl)
            doc.select("[data-id]").firstOrNull()?.attr("data-id")
                ?: doc.select("[data-tip]").firstOrNull()?.attr("data-tip")
                ?: throw IllegalStateException("Anime ID not found for ${anime.title}")
        }

        val listHeaders = headers.newBuilder().apply {
            add("Accept", "application/json, text/javascript, */*; q=0.01")
            add("Referer", animeTargetUrl)
            add("X-Requested-With", "XMLHttpRequest")
        }.build()

        val vrf = AnimeKaiExtractor.vrfEncrypt(id)
        val response = client.newCall(GET("$baseUrl/ajax/episode/list/$id?vrf=$vrf", listHeaders)).awaitSuccess()
        val resultResponse = effectiveJson.decodeFromString<ResultResponse>(response.body.string())
        val doc = resultResponse.toDocument()

        val animePath = if (animeUrl.startsWith("http://") || animeUrl.startsWith("https://")) {
            runCatching { animeUrl.toHttpUrl().encodedPath }.getOrDefault(animeUrl)
        } else {
            animeUrl
        }
        val baseAnimeUrl = EP_URL_SUFFIX_REGEX.replace(animePath, "")
        val rawEpisodes = doc.select("div.episodes ul > li > a").map { element ->
            val tooltip = element.parent()?.attr("title") ?: ""
            val epNum = element.attr("data-num")
            val ids = element.attr("data-ids")
            val sub = if (element.attr("data-sub").toIntOrNull() == 1) "Sub" else ""
            val dub = if (element.attr("data-dub").toIntOrNull() == 1) "Dub" else ""
            val softSub = if (SOFTSUB_REGEX.containsMatchIn(tooltip)) "SoftSub" else ""

            var name = element.parent()?.select("span.d-title")?.text().orEmpty()
            if (name.isEmpty() && tooltip.isNotEmpty()) {
                name = tooltip.substringBefore("Release:").substringBefore("Softsub").trim()
            }

            val malId = element.attr("data-mal")
            val slug = element.attr("data-slug")
            val timestamp = element.attr("data-timestamp").toLongOrNull()

            val epUrl = buildString {
                append("$ids&epurl=$baseAnimeUrl/ep-$epNum")
                if (malId.isNotEmpty()) append("&mal=$malId")
                if (slug.isNotEmpty()) append("&slug=$slug")
                if (timestamp != null) append("&ts=$timestamp")
            }

            SEpisode.create().apply {
                this.name = "Episode $epNum" + (if (name.isNotEmpty() && name != "Episode $epNum") ": $name" else "")
                this.url = epUrl
                this.episode_number = epNum.toFloatOrNull() ?: 0f
                this.date_upload = timestamp?.let { it * 1000L } ?: 0L
                this.scanlator = listOf(sub, softSub, dub).filter(String::isNotBlank).joinToString(" & ")
            }
        }.reversed() // Ascending order: Episode 1 first

        if (rawEpisodes.isEmpty()) return emptyList()

        return enrichWithKitsuMetadata(rawEpisodes, anime)
    }

    public override fun episodeListRequest(anime: SAnime): Request {
        val kitsuId = anime.getKitsuId() ?: 0L
        return kitsuEpisodeService.episodeListRequest(kitsuId)
    }

    public override fun episodeListParse(response: Response): List<SEpisode> =
        kitsuEpisodeService.parseEpisodePage(response).episodes

    private suspend fun enrichWithKitsuMetadata(
        providerEpisodes: List<SEpisode>,
        anime: SAnime,
    ): List<SEpisode> {
        val kitsuEpisodes = try {
            withTimeoutOrNull(4_000L) {
                kitsuEpisodeService.getEpisodeListForAnime(anime)
            } ?: emptyList()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logcat(LogPriority.WARN, e) { "Failed to resolve Kitsu metadata for anime ${anime.title}" }
            emptyList()
        }

        val isAquarian = anime.title.contains("aquarian", ignoreCase = true)
        val isContaminatedAquarian = kitsuEpisodes.any { ep ->
            val epId = ep.url.removePrefix("kitsu:episode:").toLongOrNull()
            epId in 20896L..20908L ||
                ep.name.contains("Deep Blue Prelude", ignoreCase = true) ||
                ep.name.contains("Burning Premonition", ignoreCase = true)
        }

        if (kitsuEpisodes.isEmpty() || (!isAquarian && isContaminatedAquarian)) {
            if (!isAquarian && isContaminatedAquarian) {
                logcat(LogPriority.ERROR) { "Rejected contaminated Aquarian Age metadata for anime ${anime.title}" }
            }
            return providerEpisodes.map { ep ->
                val memo = buildJsonObject {
                    ep.memo.forEach { (k, v) -> put(k, v) }
                    put("animekai.episode_id", JsonPrimitive(ep.url))
                    put("playback_episode_id", JsonPrimitive(ep.url))
                }
                ep.apply { this.memo = memo }
            }
        }

        val kitsuByNumber = kitsuEpisodes.groupBy { it.episode_number }
        val expectedSeason = when {
            anime.title.contains("Season 2", ignoreCase = true) ||
                anime.title.contains("2nd Season", ignoreCase = true) ||
                anime.title.contains("Second Season", ignoreCase = true) ||
                anime.title.contains("arise from the shadow", ignoreCase = true) -> 2
            anime.title.contains("Season 3", ignoreCase = true) ||
                anime.title.contains("3rd Season", ignoreCase = true) ||
                anime.title.contains("Third Season", ignoreCase = true) -> 3
            anime.title.contains("Season 4", ignoreCase = true) ||
                anime.title.contains("4th Season", ignoreCase = true) ||
                anime.title.contains("Fourth Season", ignoreCase = true) -> 4
            else -> 1
        }

        val kitsuHasExplicitSeasonMismatch = kitsuEpisodes.any {
            val epSeason = it.memo["season_number"]?.jsonPrimitive?.intOrNull
            epSeason != null && epSeason != expectedSeason
        }

        return providerEpisodes.map { providerEp ->
            val matchingKitsuList = if (!kitsuHasExplicitSeasonMismatch) kitsuByNumber[providerEp.episode_number] else null
            val kitsuEp = if (matchingKitsuList != null && matchingKitsuList.size == 1) matchingKitsuList.first() else null
            val kitsuSeason = kitsuEp?.memo?.get("season_number")?.jsonPrimitive?.intOrNull
            val isSeasonMismatch = kitsuHasExplicitSeasonMismatch || (kitsuSeason != null && kitsuSeason != expectedSeason)

            if (kitsuEp != null && !isSeasonMismatch) {
                val kitsuId = kitsuEp.url.removePrefix("kitsu:episode:").trim().takeIf { it.isNotEmpty() }
                    ?: kitsuEp.memo["yakusoku.kitsu_episode_id"]?.jsonPrimitive?.contentOrNull
                    ?: kitsuEp.memo["kitsu_episode_id"]?.jsonPrimitive?.contentOrNull

                val mergedMemo = buildJsonObject {
                    providerEp.memo.forEach { (k, v) -> put(k, v) }
                    kitsuEp.memo.forEach { (k, v) -> put(k, v) }
                    if (kitsuId != null) {
                        put("yakusoku.kitsu_episode_id", JsonPrimitive(kitsuId))
                        put("kitsu_episode_id", JsonPrimitive(kitsuId))
                    }
                    put("animekai.episode_id", JsonPrimitive(providerEp.url))
                    put("playback_episode_id", JsonPrimitive(providerEp.url))
                }

                providerEp.apply {
                    if (kitsuEp.name.isNotBlank()) name = kitsuEp.name
                    if (!kitsuEp.summary.isNullOrBlank()) summary = kitsuEp.summary
                    if (!kitsuEp.preview_url.isNullOrBlank()) preview_url = kitsuEp.preview_url
                    if (kitsuEp.date_upload > 0L) date_upload = kitsuEp.date_upload
                    memo = mergedMemo
                }
            } else {
                if (matchingKitsuList != null && matchingKitsuList.size > 1) {
                    logcat(LogPriority.WARN) {
                        "Ambiguous Kitsu metadata for anime ${anime.title} ep ${providerEp.episode_number}: multiple matches found"
                    }
                }
                val mergedMemo = buildJsonObject {
                    providerEp.memo.forEach { (k, v) -> put(k, v) }
                    put("animekai.episode_id", JsonPrimitive(providerEp.url))
                    put("playback_episode_id", JsonPrimitive(providerEp.url))
                }
                providerEp.apply { memo = mergedMemo }
            }
        }
    }


    override suspend fun getHosterList(episode: SEpisode): List<Hoster> {
        val playbackUrl = resolvePlaybackId(episode)
        val ids = playbackUrl.substringBefore("&")
        val epUrlPart = playbackUrl.substringAfter("epurl=").substringBefore("&")
        val epReferer = if (epUrlPart.startsWith("http://") || epUrlPart.startsWith("https://")) {
            epUrlPart
        } else {
            "$baseUrl${if (epUrlPart.startsWith("/")) epUrlPart else "/$epUrlPart"}"
        }

        val listHeaders = headers.newBuilder().apply {
            add("Accept", "application/json, text/javascript, */*; q=0.01")
            add("Referer", epReferer)
            add("X-Requested-With", "XMLHttpRequest")
        }.build()

        val response = client.newCall(GET("$baseUrl/ajax/server/list?servers=$ids", listHeaders)).awaitSuccess()
        val resultResponse = effectiveJson.decodeFromString<ResultResponse>(response.body.string())
        val doc = resultResponse.toDocument()

        val servers = extractor.parseServerListData(doc)
        val hosters = servers.map { server ->
            Hoster(
                hosterUrl = server.serverId,
                hosterName = server.serverName,
                internalData = "${server.type}${AnimeKaiExtractor.INTERNAL_DATA_SEPARATOR}$epUrlPart",
            )
        }

        val prefType = runCatching {
            getSourcePreferences().getString(AnimeKaiPreferences.PREF_TYPE_KEY, AnimeKaiPreferences.PREF_TYPE_DEFAULT)
        }.getOrNull() ?: AnimeKaiPreferences.PREF_TYPE_DEFAULT

        val prefServer = runCatching {
            getSourcePreferences().getString(AnimeKaiPreferences.PREF_SERVER_KEY, AnimeKaiPreferences.PREF_SERVER_DEFAULT)
        }.getOrNull() ?: AnimeKaiPreferences.PREF_SERVER_DEFAULT

        return sortHosters(hosters, prefType, prefServer)
    }

    public override fun hosterListRequest(episode: SEpisode): Request {
        val playbackUrl = resolvePlaybackId(episode)
        val ids = playbackUrl.substringBefore("&")
        val epUrlPart = playbackUrl.substringAfter("epurl=").substringBefore("&")
        val epReferer = if (epUrlPart.startsWith("http://") || epUrlPart.startsWith("https://")) {
            epUrlPart
        } else {
            "$baseUrl${if (epUrlPart.startsWith("/")) epUrlPart else "/$epUrlPart"}"
        }
        val listHeaders = headers.newBuilder().apply {
            add("Accept", "application/json, text/javascript, */*; q=0.01")
            add("Referer", epReferer)
            add("X-Requested-With", "XMLHttpRequest")
        }.build()
        return GET("$baseUrl/ajax/server/list?servers=$ids", listHeaders)
    }

    public override fun hosterListParse(response: Response): List<Hoster> {
        val resultResponse = effectiveJson.decodeFromString<ResultResponse>(response.body.string())
        val doc = resultResponse.toDocument()
        val referer = response.request.header("Referer").orEmpty()
        val epUrlPart = if (referer.startsWith(baseUrl)) {
            referer.removePrefix(baseUrl)
        } else if (referer.startsWith("http://") || referer.startsWith("https://")) {
            runCatching { referer.toHttpUrl().encodedPath }.getOrDefault(referer)
        } else {
            referer
        }
        val servers = extractor.parseServerListData(doc)
        return servers.map { server ->
            Hoster(
                hosterUrl = server.serverId,
                hosterName = server.serverName,
                internalData = "${server.type}${AnimeKaiExtractor.INTERNAL_DATA_SEPARATOR}$epUrlPart",
            )
        }
    }

    fun sortHosters(
        hosters: List<Hoster>,
        preferredType: String = AnimeKaiPreferences.PREF_TYPE_DEFAULT,
        preferredServer: String = AnimeKaiPreferences.PREF_SERVER_DEFAULT,
    ): List<Hoster> {
        val fallbackTypes = when (preferredType) {
            "Sub" -> listOf("Sub", "SoftSub", "H-Sub")
            "Dub" -> listOf("Dub", "A-Dub")
            "SoftSub" -> listOf("SoftSub", "Sub")
            else -> listOf(preferredType)
        }

        return hosters.sortedWith(
            compareByDescending<Hoster> { hoster ->
                val type = hoster.internalData.substringBefore(AnimeKaiExtractor.INTERNAL_DATA_SEPARATOR)
                fallbackTypes.any { it.equals(type, ignoreCase = true) }
            }.thenByDescending { hoster ->
                when {
                    hoster.hosterName.equals(preferredServer, ignoreCase = true) -> 2
                    hoster.hosterName.contains(preferredServer.trimEnd('-', ' '), ignoreCase = true) -> 1
                    else -> 0
                }
            },
        )
    }


    override suspend fun getVideoList(hoster: Hoster): List<Video> {
        val data = hoster.internalData.split(AnimeKaiExtractor.INTERNAL_DATA_SEPARATOR, limit = 2)
        val serverType = if (data.isNotEmpty()) data[0] else "Sub"
        val epUrl = if (data.size > 1) data[1] else ""
        val server = AnimeKaiExtractor.ServerData(
            type = serverType,
            serverId = hoster.hosterUrl,
            serverName = hoster.hosterName,
        )

        val videos = extractor.extractVideo(server, epUrl)
        val prefQuality = runCatching {
            getSourcePreferences().getString(AnimeKaiPreferences.PREF_QUALITY_KEY, AnimeKaiPreferences.PREF_QUALITY_DEFAULT)
        }.getOrNull() ?: AnimeKaiPreferences.PREF_QUALITY_DEFAULT

        return sortVideos(videos, prefQuality)
    }

    fun sortVideos(videos: List<Video>, preferredQuality: String = AnimeKaiPreferences.PREF_QUALITY_DEFAULT): List<Video> {
        val qualitiesList = AnimeKaiPreferences.PREF_QUALITY_ENTRIES.reversed()
        return videos.sortedWith(
            compareByDescending<Video> { it.videoTitle.contains(preferredQuality) }
                .thenByDescending { video -> qualitiesList.indexOfLast { video.videoTitle.contains(it) } },
        )
    }


    fun resolvePlaybackId(episode: SEpisode): String {
        val url = episode.url
        if (!url.startsWith("kitsu:episode:") && url.contains("&epurl=") && url.isNotBlank()) {
            return url
        }
        val memoPlaybackId = episode.memo["playback_episode_id"]?.jsonPrimitive?.contentOrNull
            ?: episode.memo["animekai.episode_id"]?.jsonPrimitive?.contentOrNull
            ?: episode.memo["animekai_episode_id"]?.jsonPrimitive?.contentOrNull

        if (!memoPlaybackId.isNullOrBlank() && memoPlaybackId.contains("&epurl=")) {
            return memoPlaybackId
        }

        // Check if this was a legacy AniLab or Kitsu-only episode
        throw IllegalArgumentException(
            "Cannot stream episode: episode URL '${episode.url}' is a legacy AniLab or Kitsu metadata identifier without a valid AnimeKai playback URL. Please refresh the anime episode list.",
        )
    }


    override fun setupPreferenceScreen(screen: PreferenceScreen) {
        setupAnimeKaiPreferences(screen)
    }


    private fun parseAnimeFromElement(element: Element): SAnime = SAnime.create().apply {
        element.select("a.name").firstOrNull()?.let { a ->
            val href = a.attr("href").substringBefore("?")
            val path = if (href.startsWith("http://") || href.startsWith("https://")) {
                runCatching { href.toHttpUrl().encodedPath }.getOrDefault(href)
            } else {
                href
            }
            url = EP_URL_SUFFIX_REGEX.replace(path, "")
            title = getTitle(a)
        }
        thumbnail_url = element.select("div.poster img").firstOrNull()?.let {
            it.attr("data-src").ifBlank { it.attr("src") }
        }
    }

    private fun getTitle(element: Element): String {
        val enTitle = element.text().takeIf { it.isNotEmpty() }
        val jpTitle = element.attr("data-jp").trim().takeIf { it.isNotEmpty() }
        return enTitle ?: jpTitle ?: element.text()
    }

    private fun parseStatus(statusString: String): Int = when (statusString.lowercase()) {
        "ongoing anime", "currently airing" -> SAnime.ONGOING
        "finished airing", "completed" -> SAnime.COMPLETED
        else -> SAnime.UNKNOWN
    }

    private fun buildDescription(document: Document, titleElement: Element?): String = buildString {
        val synopsis = document.select("div.synopsis > div.shorting > div.content").firstOrNull()?.text()
        if (!synopsis.isNullOrBlank()) {
            appendLine(synopsis).appendLine()
        }

        val meta = document.select("div.bmeta div.meta > div").mapNotNull { div ->
            val label = div.ownText().removeSuffix(":").trim()
            val value = div.select("span").text()
            if (label.isNotEmpty() && value.isNotEmpty() && label !in META_EXCLUSION_LABELS) {
                "$label: $value"
            } else {
                null
            }
        }
        if (meta.isNotEmpty()) appendLine(meta.joinToString(" | ")).appendLine()

        val studios = document.select("div:contains(Studios) > span > a").joinToString { it.text() }
        val producers = document.select("div:contains(Producers) > span > a").joinToString { it.text() }
        when {
            studios.isNotEmpty() && producers.isNotEmpty() -> appendLine("**Studio:** $studios (**Producers:** $producers)").appendLine()
            studios.isNotEmpty() -> appendLine("**Studio:** $studios").appendLine()
            producers.isNotEmpty() -> appendLine("**Producers:** $producers").appendLine()
        }
    }.trim()

    companion object {
        const val ID = 1571236147208399860L
        const val DEFAULT_BASE_URL = "https://animekaitv.to"

        private const val POPULAR_ANIME_SELECTOR = "div.ani.items > div.item"
        private const val NEXT_PAGE_SELECTOR = "nav > ul.pagination > li.active ~ li"
        private val EP_URL_SUFFIX_REGEX = Regex("""/ep-\d+$""")
        private val SOFTSUB_REGEX = Regex("""\bsoftsub\b""", RegexOption.IGNORE_CASE)
        private val META_EXCLUSION_LABELS = listOf("Genres", "Status", "Studios", "Producers", "MAL")
    }
}
