package eu.kanade.tachiyomi.data.playback

import eu.kanade.tachiyomi.animesource.model.Hoster
import eu.kanade.tachiyomi.animesource.model.Video
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.items.episode.model.Episode

interface PlaybackResolver {
    val providerId: String
    val displayName: String

    suspend fun isAvailable(): Boolean
    suspend fun getHosters(anime: Anime, episode: Episode): List<Hoster>
    suspend fun getVideos(hoster: Hoster): List<Video>
    fun supportsHoster(hoster: Hoster): Boolean = hoster.internalData.startsWith("$providerId:")
}

open class PlaybackException(message: String, cause: Throwable? = null) : Exception(message, cause)

class PlaybackAuthException(
    message: String = "Authentication failed or token expired. Please re-authenticate in Player Settings.",
    cause: Throwable? = null,
) : PlaybackException(message, cause)

class PlaybackConnectionException(
    message: String = "Playback server unreachable. Please check server URL and connection.",
    cause: Throwable? = null,
) : PlaybackException(message, cause)

class PlaybackAmbiguityException(
    message: String,
    val candidateTitles: List<String> = emptyList(),
) : PlaybackException(message)

class PlaybackConfigurationException(
    message: String =
        "Playback provider is not configured. Please configure server URL and credentials in Settings > Player > " +
            "Playback Providers.",
    cause: Throwable? = null,
) : PlaybackException(message, cause)

class PlaybackNotFoundException(
    message: String = "No streams found for this episode on the selected playback provider.",
    cause: Throwable? = null,
) : PlaybackException(message, cause)

class PlaybackAuthorizationException(
    message: String = "Provider requires authorized API credentials or licensing agreement.",
    cause: Throwable? = null,
) : PlaybackException(message, cause)

class PlaybackNetworkException(
    val statusCode: Int? = null,
    message: String = if (statusCode != null) "Playback network error: HTTP $statusCode" else "Playback network error",
    cause: Throwable? = null,
) : PlaybackException(message, cause)

class PlaybackRateLimitException(
    message: String = "Playback provider rate limit exceeded (HTTP 429).",
    cause: Throwable? = null,
) : PlaybackException(message, cause)

class PlaybackDrmUnsupportedException(
    message: String = "DRM-protected streams cannot be played without authorized DRM CDM module.",
    cause: Throwable? = null,
) : PlaybackException(message, cause)
