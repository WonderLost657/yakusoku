package eu.kanade.domain.track.anime.interactor

import android.content.Context
import tachiyomi.domain.entries.anime.interactor.GetAnime
import eu.kanade.domain.track.anime.model.toDbTrack
import eu.kanade.domain.track.anime.model.toDomainTrack
import eu.kanade.domain.track.anime.service.DelayedAnimeTrackingUpdateJob
import eu.kanade.domain.track.anime.store.DelayedAnimeTrackingStore
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.data.track.anilist.Anilist
import eu.kanade.tachiyomi.data.track.anilist.AnilistTrackMutationResult
import eu.kanade.tachiyomi.util.system.isOnline
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import logcat.LogPriority
import tachiyomi.core.common.util.lang.withNonCancellableContext
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.track.anime.interactor.GetAnimeTracks
import tachiyomi.domain.track.anime.interactor.InsertAnimeTrack
import eu.kanade.domain.base.BasePreferences
import eu.kanade.domain.track.service.TrackPreferences
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

import tachiyomi.domain.entries.anime.model.getAnilistId
import tachiyomi.domain.entries.anime.model.franchise.getCachedCatalogLayout

class TrackEpisode(
    private val getTracks: GetAnimeTracks,
    private val trackerManager: TrackerManager,
    private val insertTrack: InsertAnimeTrack,
    private val delayedTrackingStore: DelayedAnimeTrackingStore,
    private val getAnime: GetAnime = Injekt.get(),
    private val basePreferences: BasePreferences = Injekt.get(),
    private val trackPreferences: TrackPreferences = Injekt.get(),
) {

    suspend fun await(context: Context, animeId: Long, episodeNumber: Double, setupJobOnFailure: Boolean = true) {
        withNonCancellableContext {
            val tracks = getTracks.await(animeId)
            if (tracks.isEmpty()) return@withNonCancellableContext

            tracks.mapNotNull { track ->
                val service = trackerManager.get(track.trackerId)
                if (service == null || !service.isLoggedIn || episodeNumber <= track.lastEpisodeSeen) {
                    return@mapNotNull null
                }

                async {
                    runCatching {
                        if (context.isOnline()) {
                            if (service.id == TrackerManager.ANILIST && service is Anilist) {
                                val anime = getAnime.await(animeId) ?: return@runCatching
                                val anilistId = anime.getAnilistId()
                                val cachedLayout = anime.getCachedCatalogLayout(
                                    expectedProviderId = anime.source.toString(),
                                    expectedProviderEntryId = anime.url,
                                ) ?: anime.memo.getCachedCatalogLayout(
                                    expectedProviderId = anime.source.toString(),
                                    expectedAnilistId = anilistId ?: -1,
                                )

                                val canonicalEpisodeNumber = if (cachedLayout != null && cachedLayout.anilistId == anilistId) {
                                    when (cachedLayout.layout) {
                                        tachiyomi.domain.entries.anime.model.franchise.CatalogLayout.CONTINUOUS_PART,
                                        tachiyomi.domain.entries.anime.model.franchise.CatalogLayout.MERGED_SEASON -> {
                                            val offset = cachedLayout.appliedCourOffset
                                            if (offset > 0 && episodeNumber > offset) {
                                                episodeNumber - offset
                                            } else {
                                                episodeNumber
                                            }
                                        }
                                        tachiyomi.domain.entries.anime.model.franchise.CatalogLayout.ABSOLUTE_ROOT -> {
                                            val offset = cachedLayout.appliedAbsoluteOffset ?: 0
                                            if (offset > 0 && episodeNumber > offset) {
                                                episodeNumber - offset
                                            } else {
                                                episodeNumber
                                            }
                                        }
                                        else -> episodeNumber
                                    }
                                } else {
                                    episodeNumber
                                }

                                val result = service.updateProgressFromPlayback(
                                    anime = anime,
                                    episodeNumber = canonicalEpisodeNumber,
                                    getTracks = getTracks,
                                    insertTrack = insertTrack,
                                    basePreferences = basePreferences,
                                    trackPreferences = trackPreferences,
                                    delayedTrackingStore = delayedTrackingStore,
                                )
                                if (result is AnilistTrackMutationResult.Error && result.isRetryable) {
                                    if (setupJobOnFailure) {
                                        DelayedAnimeTrackingUpdateJob.setupTask(context)
                                    }
                                }
                            } else {
                                val updatedTrack = service.animeService.refresh(track.toDbTrack())
                                    .toDomainTrack(idRequired = true)!!
                                    .copy(lastEpisodeSeen = episodeNumber)
                                val remoteTrack = service.animeService.update(updatedTrack.toDbTrack(), true)
                                val finalDomainTrack = remoteTrack.toDomainTrack(idRequired = true) ?: updatedTrack
                                insertTrack.await(finalDomainTrack)
                                delayedTrackingStore.removeAnimeItem(track.id)
                            }
                        } else {
                            if (service.id == TrackerManager.ANILIST) {
                                if (basePreferences.incognitoMode().get() || !trackPreferences.autoUpdateTrack().get()) {
                                    return@runCatching
                                }
                                val anime = getAnime.await(animeId)
                                val anilistId = anime?.getAnilistId() ?: track.remoteId.toInt().takeIf { it > 0 }
                                val cachedLayout = anime?.getCachedCatalogLayout(
                                    expectedProviderId = anime.source.toString(),
                                    expectedProviderEntryId = anime.url,
                                ) ?: anime?.memo?.getCachedCatalogLayout(
                                    expectedProviderId = anime.source.toString(),
                                    expectedAnilistId = anilistId ?: -1,
                                )

                                val canonicalEpisodeNumber = if (cachedLayout != null && cachedLayout.anilistId == anilistId) {
                                    when (cachedLayout.layout) {
                                        tachiyomi.domain.entries.anime.model.franchise.CatalogLayout.CONTINUOUS_PART,
                                        tachiyomi.domain.entries.anime.model.franchise.CatalogLayout.MERGED_SEASON -> {
                                            val offset = cachedLayout.appliedCourOffset
                                            if (offset > 0 && episodeNumber > offset) {
                                                episodeNumber - offset
                                            } else {
                                                episodeNumber
                                            }
                                        }
                                        tachiyomi.domain.entries.anime.model.franchise.CatalogLayout.ABSOLUTE_ROOT -> {
                                            val offset = cachedLayout.appliedAbsoluteOffset ?: 0
                                            if (offset > 0 && episodeNumber > offset) {
                                                episodeNumber - offset
                                            } else {
                                                episodeNumber
                                            }
                                        }
                                        else -> episodeNumber
                                    }
                                } else {
                                    episodeNumber
                                }

                                if (anilistId != null && anilistId > 0 && track.remoteId > 0 && canonicalEpisodeNumber > 0) {
                                    delayedTrackingStore.addAnime(
                                        trackId = track.id,
                                        lastEpisodeSeen = canonicalEpisodeNumber,
                                        animeId = animeId,
                                        mediaId = anilistId.toLong(),
                                        accountId = service.getUsername(),
                                    )
                                    if (setupJobOnFailure) {
                                        DelayedAnimeTrackingUpdateJob.setupTask(context)
                                    }
                                }
                            } else {
                                delayedTrackingStore.addAnime(track.id, episodeNumber)
                                if (setupJobOnFailure) {
                                    DelayedAnimeTrackingUpdateJob.setupTask(context)
                                }
                            }
                        }
                    }
                }
            }
                .awaitAll()
                .mapNotNull { it.exceptionOrNull() }
                .forEach { logcat(LogPriority.INFO, it) }
        }
    }
}
