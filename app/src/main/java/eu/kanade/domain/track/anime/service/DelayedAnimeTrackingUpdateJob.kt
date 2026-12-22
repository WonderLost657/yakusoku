package eu.kanade.domain.track.anime.service

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkerParameters
import eu.kanade.domain.base.BasePreferences
import eu.kanade.domain.track.anime.interactor.TrackEpisode
import eu.kanade.domain.track.anime.store.DelayedAnimeTrackingStore
import eu.kanade.domain.track.service.TrackPreferences
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.data.track.anilist.Anilist
import eu.kanade.tachiyomi.data.track.anilist.AnilistQueueProcessResult
import eu.kanade.tachiyomi.util.system.workManager
import logcat.LogPriority
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.track.anime.interactor.GetAnimeTracks
import tachiyomi.domain.track.anime.interactor.InsertAnimeTrack
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import kotlin.time.Duration.Companion.minutes
import kotlin.time.toJavaDuration

class DelayedAnimeTrackingUpdateJob(private val context: Context, workerParams: WorkerParameters) :
    CoroutineWorker(context, workerParams) {

    override suspend fun doWork(): Result {
        if (runAttemptCount > 3) {
            return Result.failure()
        }

        val delayedTrackingStore = Injekt.get<DelayedAnimeTrackingStore>()
        if (delayedTrackingStore.getAnimeItems().isEmpty()) {
            return Result.success()
        }

        val basePreferences = Injekt.get<BasePreferences>()
        if (basePreferences.incognitoMode().get()) {
            return Result.success()
        }

        val trackPreferences = Injekt.get<TrackPreferences>()
        if (!trackPreferences.autoUpdateTrack().get()) {
            return Result.success()
        }

        val getTracks = Injekt.get<GetAnimeTracks>()
        val trackerManager = Injekt.get<TrackerManager>()
        val trackEpisode = Injekt.get<TrackEpisode>()
        val insertTrack = Injekt.get<InsertAnimeTrack>()

        val success = processQueue(
            context = context,
            delayedTrackingStore = delayedTrackingStore,
            getTracks = getTracks,
            trackerManager = trackerManager,
            trackEpisode = trackEpisode,
            insertTrack = insertTrack,
            basePreferences = basePreferences,
            trackPreferences = trackPreferences,
        )

        return if (success) Result.success() else Result.retry()
    }

    companion object {
        private const val TAG = "DelayedAnimeTrackingUpdate"

        suspend fun processQueue(
            context: Context,
            delayedTrackingStore: DelayedAnimeTrackingStore,
            getTracks: GetAnimeTracks,
            trackerManager: TrackerManager,
            trackEpisode: TrackEpisode,
            insertTrack: InsertAnimeTrack,
            basePreferences: BasePreferences,
            trackPreferences: TrackPreferences,
        ): Boolean {
            val items = delayedTrackingStore.getAnimeItems()
            if (items.isEmpty()) return true

            if (basePreferences.incognitoMode().get() || !trackPreferences.autoUpdateTrack().get()) {
                return true
            }

            var hasRetryableError = false

            withIOContext {
                for (item in items) {
                    val track = getTracks.awaitOne(item.trackId)
                    if (track == null) {
                        delayedTrackingStore.removeAnimeItem(item.trackId)
                        continue
                    }

                    val service = trackerManager.get(track.trackerId)
                    if (service == null) {
                        delayedTrackingStore.removeAnimeItem(item.trackId)
                        continue
                    }

                    if (service.id == TrackerManager.ANILIST && service is Anilist) {
                        val result = service.reconcileQueuedPlaybackProgress(
                            item = item,
                            track = track,
                            getTracks = getTracks,
                            insertTrack = insertTrack,
                            basePreferences = basePreferences,
                            trackPreferences = trackPreferences,
                        )
                        when (result) {
                            is AnilistQueueProcessResult.Success,
                            is AnilistQueueProcessResult.ReconciledNoOp,
                            -> {
                                delayedTrackingStore.removeAnimeItem(item.trackId)
                            }
                            is AnilistQueueProcessResult.PermanentError -> {
                                delayedTrackingStore.removeAnimeItem(item.trackId)
                            }
                            is AnilistQueueProcessResult.RetryableError -> {
                                delayedTrackingStore.updateRetry(item.trackId, item.retryCount + 1)
                                hasRetryableError = true
                            }
                        }
                    } else {
                        trackEpisode.await(
                            context,
                            track.animeId,
                            item.lastEpisodeSeen.toDouble(),
                            setupJobOnFailure = false,
                        )
                    }
                }
            }

            return !hasRetryableError && delayedTrackingStore.getAnimeItems().isEmpty()
        }

        fun setupTask(context: Context) {
            val constraints = Constraints(
                requiredNetworkType = NetworkType.CONNECTED,
            )

            val request = OneTimeWorkRequestBuilder<DelayedAnimeTrackingUpdateJob>()
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 5.minutes.toJavaDuration())
                .addTag(TAG)
                .build()

            context.workManager.enqueueUniqueWork(TAG, ExistingWorkPolicy.REPLACE, request)
        }
    }
}
