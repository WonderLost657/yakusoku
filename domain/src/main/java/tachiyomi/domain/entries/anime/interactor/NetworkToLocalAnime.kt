package tachiyomi.domain.entries.anime.interactor

import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.anime.model.AnimeUpdate
import tachiyomi.domain.entries.anime.model.getAnilistId
import tachiyomi.domain.entries.anime.model.withAnilistId
import tachiyomi.domain.entries.anime.repository.AnimeRepository
import tachiyomi.domain.source.anime.service.AnimeSourceManager

class NetworkToLocalAnime(
    private val animeRepository: AnimeRepository,
    private val sourceManager: AnimeSourceManager,
) {

    suspend fun await(anime: Anime): Anime {
        val localAnime = getAnime(anime.url, anime.source)
        return when {
            localAnime == null -> {
                val id = insertAnime(anime)
                anime.copy(id = id!!)
            }
            else -> {
                // Preserve confirmed AniList ID from local if present, or inherit incoming confirmed ID if local has none
                val localAnilistId = localAnime.getAnilistId()
                val incomingAnilistId = anime.getAnilistId()
                require(localAnilistId == null || incomingAnilistId == null || localAnilistId == incomingAnilistId) {
                    "Provider catalog entry ${anime.source}:${anime.url} has conflicting confirmed AniList identities"
                }
                val target = if (localAnilistId == null && incomingAnilistId != null) {
                    val merged = localAnime.withAnilistId(incomingAnilistId)
                    try {
                        val success = animeRepository.updateAnime(AnimeUpdate(id = merged.id, memo = merged.memo))
                        if (!success) {
                            logcat(LogPriority.WARN) {
                                "Failed to durably save inherited AniList ID $incomingAnilistId to database for anime ${merged.id}"
                            }
                        }
                    } catch (e: Exception) {
                        logcat(LogPriority.ERROR, e) {
                            "Error persisting inherited AniList ID $incomingAnilistId for anime ${merged.id}"
                        }
                    }
                    merged
                } else {
                    localAnime
                }

                if (!target.favorite) {
                    // if the anime isn't a favorite, set its display title from source
                    // if it later becomes a favorite, updated title will go to db
                    target.copy(title = anime.title)
                } else {
                    target
                }
            }
        }
    }

    private suspend fun getAnime(url: String, sourceId: Long): Anime? {
        return animeRepository.getAnimeByUrlAndSourceId(url, sourceId)
    }

    private suspend fun insertAnime(anime: Anime): Long? {
        return animeRepository.insertAnime(anime)
    }
}
