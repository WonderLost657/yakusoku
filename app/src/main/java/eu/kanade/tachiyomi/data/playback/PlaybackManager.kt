package eu.kanade.tachiyomi.data.playback

import eu.kanade.tachiyomi.animesource.model.Hoster
import eu.kanade.tachiyomi.animesource.model.Video
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.items.episode.model.Episode

class PlaybackManager(
    private val playbackPreferences: PlaybackPreferences,
    private val resolvers: List<PlaybackResolver>,
) {
    fun isCustomResolverActive(): Boolean {
        val activeId = playbackPreferences.activePlaybackProvider().get()
        return activeId.isNotBlank() && activeId != PROVIDER_DEFAULT
    }

    fun getActiveResolver(): PlaybackResolver? {
        val activeId = playbackPreferences.activePlaybackProvider().get()
        if (activeId == PROVIDER_DEFAULT || activeId.isBlank()) return null
        return resolvers.firstOrNull { it.providerId == activeId }
    }

    suspend fun getHosters(anime: Anime, episode: Episode): List<Hoster>? {
        val activeId = playbackPreferences.activePlaybackProvider().get()
        if (activeId == PROVIDER_DEFAULT || activeId.isBlank()) return null

        val resolver = resolvers.firstOrNull { it.providerId == activeId }
            ?: throw PlaybackException("Unknown playback provider: $activeId")

        if (!resolver.isAvailable()) {
            throw PlaybackConfigurationException(
                "${resolver.displayName} is selected as playback provider but is not configured. Please configure server URL and credentials in Settings > Player > Playback Providers.",
            )
        }

        val hosters = resolver.getHosters(anime, episode)
        if (hosters.isEmpty()) {
            throw PlaybackNotFoundException(
                "No matching media found on ${resolver.displayName} for '${anime.title}' (${episode.name}).",
            )
        }
        return hosters
    }

    suspend fun getVideos(hoster: Hoster): List<Video>? {
        val resolver = resolvers.firstOrNull { it.supportsHoster(hoster) } ?: getActiveResolver() ?: return null
        val videos = resolver.getVideos(hoster)
        return videos.ifEmpty { null }
    }

    fun supportsHoster(hoster: Hoster): Boolean {
        return resolvers.any { it.supportsHoster(hoster) }
    }

    companion object {
        const val PROVIDER_DEFAULT = "default"
        const val PROVIDER_JELLYFIN = "jellyfin"
    }
}
