package eu.kanade.domain.track.anime.interactor

import android.content.Context
import eu.kanade.domain.base.BasePreferences
import eu.kanade.domain.track.anime.model.toDbTrack
import eu.kanade.domain.track.anime.model.toDomainTrack
import eu.kanade.domain.track.anime.service.DelayedAnimeTrackingUpdateJob
import eu.kanade.domain.track.anime.store.DelayedAnimeTrackingStore
import eu.kanade.domain.track.service.TrackPreferences
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.data.track.anilist.Anilist
import eu.kanade.tachiyomi.data.track.anilist.AnilistTrackMutationResult
import eu.kanade.tachiyomi.util.system.isOnline
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import logcat.LogPriority
import tachiyomi.core.common.util.lang.withNonCancellableContext
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.entries.anime.interactor.GetAnime
import tachiyomi.domain.entries.anime.model.franchise.CachedCatalogLayout
import tachiyomi.domain.entries.anime.model.franchise.CatalogLayout
import tachiyomi.domain.entries.anime.model.franchise.getCachedCatalogLayout
import tachiyomi.domain.entries.anime.model.getAnilistId
import tachiyomi.domain.track.anime.interactor.GetAnimeTracks
import tachiyomi.domain.track.anime.interactor.InsertAnimeTrack
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

class TrackEpisode(
    private val getTracks: GetAnimeTracks,
    private val trackerManager: TrackerManager,
    private val insertTrack: InsertAnimeTrack,
    private val delayedTrackingStore: DelayedAnimeTrackingStore,
    private val getAnime: GetAnime = Injekt.get(),
    private val basePreferences: BasePreferences = Injekt.get(),
    private val trackPreferences: TrackPreferences = Injekt.get(),
) {

    companion object {
        fun computeCanonicalEpisodeNumber(
            episodeNumber: Double,
            cachedLayout: CachedCatalogLayout?,
            targetAnilistId: Int?,
        ): Double {
            if (cachedLayout == null || targetAnilistId == null || cachedLayout.anilistId != targetAnilistId) {
                return episodeNumber
            }

            val offset = when (cachedLayout.layout) {
                CatalogLayout.EXACT_PART -> 0
                CatalogLayout.CONTINUOUS_PART -> cachedLayout.appliedCourOffset
                CatalogLayout.MERGED_SEASON -> cachedLayout.appliedMergedOffset ?: cachedLayout.appliedAbsoluteOffset
                CatalogLayout.ABSOLUTE_ROOT -> cachedLayout.appliedAbsoluteOffset
            }

            return if (offset != null && offset > 0 && episodeNumber > offset) {
                episodeNumber - offset
            } else {
                episodeNumber
            }
        }
    }

    suspend fun await(context: Context, animeId: Long, episodeNumber: Double, setupJobOnFailure: Boolean = true) {
        withNonCancellableContext {
            val tracks = getTracks.await(animeId)
            if (tracks.isEmpty()) return@withNonCancellableContext

            val activeTracker = trackerManager.activeTracker()

            tracks.mapNotNull { track ->
                val service = trackerManager.get(track.trackerId)
                if (service == null || !service.isLoggedIn || episodeNumber <= track.lastEpisodeSeen) {
                    return@mapNotNull null
                }

                if (activeTracker != null && activeTracker.id != service.id) {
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

                                val canonicalEpisodeNumber = computeCanonicalEpisodeNumber(
                                    episodeNumber = episodeNumber,
                                    cachedLayout = cachedLayout,
                                    targetAnilistId = anilistId,
                                )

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
                                if (basePreferences.incognitoMode().get() ||
                                    !trackPreferences.autoUpdateTrack().get()
                                ) {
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

                                val canonicalEpisodeNumber = computeCanonicalEpisodeNumber(
                                    episodeNumber = episodeNumber,
                                    cachedLayout = cachedLayout,
                                    targetAnilistId = anilistId,
                                )

                                if (anilistId != null &&
                                    anilistId > 0 &&
                                    track.remoteId > 0 &&
                                    canonicalEpisodeNumber > 0
                                ) {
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
