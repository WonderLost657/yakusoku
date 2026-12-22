package eu.kanade.tachiyomi.data.playback.jellyfin

import eu.kanade.tachiyomi.animesource.model.Hoster
import eu.kanade.tachiyomi.animesource.model.Track
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.data.playback.PlaybackAuthException
import eu.kanade.tachiyomi.data.playback.PlaybackConfigurationException
import eu.kanade.tachiyomi.data.playback.PlaybackPreferences
import eu.kanade.tachiyomi.data.playback.PlaybackResolver
import kotlinx.serialization.json.Json
import okhttp3.Headers
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.items.episode.model.Episode

class JellyfinPlaybackResolver(
    private val apiClient: JellyfinApiClient,
    private val preferences: PlaybackPreferences,
    private val tokenStorage: JellyfinTokenStorage,
    private val json: Json = Json { ignoreUnknownKeys = true },
) : PlaybackResolver {

    override val providerId: String = "jellyfin"
    override val displayName: String = "Jellyfin"

    override suspend fun isAvailable(): Boolean {
        val serverUrl = preferences.jellyfinServerUrl().get()
        val userId = preferences.jellyfinUserId().get()
        val token = tokenStorage.getToken()
        return serverUrl.isNotBlank() && userId.isNotBlank() && !token.isNullOrBlank()
    }

    private fun getManualMappings(): Map<String, String> {
        val raw = preferences.jellyfinManualMappings().get()
        return try {
            json.decodeFromString<Map<String, String>>(raw)
        } catch (e: Exception) {
            emptyMap()
        }
    }

    override suspend fun getHosters(anime: Anime, episode: Episode): List<Hoster> {
        if (!isAvailable()) {
            throw PlaybackConfigurationException(
                "Jellyfin is not configured. Please configure server URL and credentials in Settings > Player > " +
                    "Playback Providers.",
            )
        }

        val serverUrl = preferences.jellyfinServerUrl().get().trim().trimEnd('/')
        val userId = preferences.jellyfinUserId().get().trim()
        val token = tokenStorage.getToken() ?: return emptyList()

        // 1. Search candidates with explicit error propagation
        val candidates = try {
            apiClient.searchItems(serverUrl, token, userId, anime.title).getOrThrow()
        } catch (e: PlaybackAuthException) {
            tokenStorage.clearToken()
            throw e
        }

        val matchedAnime = JellyfinIdentityMatcher.matchAnime(
            anime = anime,
            candidates = candidates,
            manualMappings = getManualMappings(),
        ) ?: return emptyList()

        // 2. Resolve target playable item
        val playableItem: JellyfinItemDto = if (matchedAnime.type.equals("Movie", ignoreCase = true)) {
            matchedAnime
        } else {
            val episodes = apiClient.getShowEpisodes(serverUrl, token, userId, matchedAnime.id).getOrThrow()

            JellyfinIdentityMatcher.matchEpisode(
                episode = episode,
                episodes = episodes,
                seasonNumber = anime.seasonNumber.takeIf { it > 0 },
            ) ?: return emptyList()
        }

        // 3. Extract or fetch MediaSources
        val mediaSources = playableItem.mediaSources?.takeIf { it.isNotEmpty() }
            ?: runCatching {
                apiClient.getPlaybackInfo(
                    serverUrl,
                    token,
                    userId,
                    playableItem.id,
                ).getOrThrow().mediaSources
            }
                .getOrNull()?.takeIf { it.isNotEmpty() }
            ?: listOf(
                JellyfinMediaSourceDto(
                    id = playableItem.id,
                    name = "Default",
                    container = "mkv",
                    supportsDirectStream = true,
                    supportsDirectPlay = true,
                    mediaStreams = playableItem.mediaStreams.orEmpty(),
                ),
            )

        val preferDirect = preferences.jellyfinDirectStream().get()
        val headers = Headers.Builder().add("X-Emby-Token", token).build()

        return mediaSources.map { ms ->
            val directUrl =
                "$serverUrl/Videos/${playableItem.id}/stream?static=true&mediaSourceId=${ms.id}&api_key=$token"
            val hlsUrl = "$serverUrl/Videos/${playableItem.id}/master.m3u8?mediaSourceId=${ms.id}&api_key=$token"

            val streams = ms.mediaStreams.ifEmpty { playableItem.mediaStreams.orEmpty() }

            val subtitles = streams.filter { it.type.equals("Subtitle", ignoreCase = true) }.map { sub ->
                val subUrl =
                    "$serverUrl/Videos/${playableItem.id}/${ms.id}/Subtitles/${sub.index}/" +
                        "Stream.${sub.codec ?: "vtt"}?api_key=$token"
                val lang = sub.displayTitle ?: sub.language ?: "Subtitle ${sub.index}"
                Track(url = subUrl, lang = lang)
            }

            val audios = streams.filter { it.type.equals("Audio", ignoreCase = true) }.map { aud ->
                val lang = aud.displayTitle ?: aud.language ?: "Audio ${aud.index}"
                Track(url = directUrl, lang = lang)
            }

            val videos = listOf(
                Video(
                    videoUrl = directUrl,
                    videoTitle = "Direct Stream (${(ms.container ?: "MKV").uppercase()})",
                    bitrate = ms.bitrate,
                    headers = headers,
                    subtitleTracks = subtitles,
                    audioTracks = audios,
                    preferred = preferDirect,
                    initialized = true,
                ),
                Video(
                    videoUrl = hlsUrl,
                    videoTitle = "HLS Stream (Transcode)",
                    headers = headers,
                    subtitleTracks = subtitles,
                    audioTracks = audios,
                    preferred = !preferDirect,
                    initialized = true,
                ),
            )

            Hoster(
                hosterName = "Jellyfin [${ms.name ?: "Direct"}]",
                hosterUrl = directUrl,
                videoList = videos,
                internalData = "$providerId:${playableItem.id}:${ms.id}",
                lazy = false,
            )
        }
    }

    override suspend fun getVideos(hoster: Hoster): List<Video> {
        return hoster.videoList.orEmpty()
    }
}
