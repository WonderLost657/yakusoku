/*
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

package eu.kanade.tachiyomi.data.notification.airing

import android.app.PendingIntent
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import eu.kanade.domain.base.BasePreferences
import eu.kanade.domain.schedule.service.AiringNotificationPreferences
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.notification.NotificationReceiver
import eu.kanade.tachiyomi.data.notification.Notifications
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.metadata.anilist.AnilistAiringEpisode
import eu.kanade.tachiyomi.metadata.anilist.AnilistMetadataService
import eu.kanade.tachiyomi.ui.home.LocalAnimeRecommendationEngine
import eu.kanade.tachiyomi.util.system.notificationManager
import eu.kanade.tachiyomi.util.system.workManager
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.entries.anime.interactor.GetLibraryAnime
import tachiyomi.domain.track.anime.interactor.GetAnimeTracks
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.TimeUnit

class EpisodeAiringNotificationJob(
    private val context: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(context, workerParams) {

    override suspend fun doWork(): Result {
        if (runAttemptCount > 3) {
            logcat(LogPriority.WARN) { "Airing notification job exceeded retry attempts" }
            return Result.failure()
        }

        val preferences = Injekt.get<AiringNotificationPreferences>()
        if (!preferences.airingNotificationsEnabled().get()) {
            return Result.success()
        }

        val basePreferences = Injekt.get<BasePreferences>()
        if (basePreferences.incognitoMode().get()) {
            return Result.success()
        }

        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) {
            logcat(LogPriority.WARN) { "System notification permission denied; skipping airing notifications" }
            return Result.success()
        }

        return try {
            val notifiedCount = executeCheck(
                context = context,
                preferences = preferences,
                anilistMetadataService = Injekt.get(),
                getLibraryAnime = Injekt.get(),
                getAnimeTracks = Injekt.get(),
            )
            logcat(LogPriority.INFO) { "Airing notification check finished, notified $notifiedCount episodes" }
            Result.success()
        } catch (e: Exception) {
            logcat(LogPriority.ERROR, e) { "Failed to execute airing notification check" }
            Result.retry()
        }
    }

    companion object {
        const val TAG = "EpisodeAiringNotificationJob"
        const val WORK_NAME = "EpisodeAiringNotificationJob"
        const val LOOKAHEAD_SECONDS = 86400L // 24 hours
        private const val MAX_NOTIFIED_KEYS_CACHE = 500
        private const val PRUNED_NOTIFIED_KEYS_CACHE = 300

        fun setupTask(
            context: Context,
            enabled: Boolean? = null,
            workManager: WorkManager? = null,
            preferences: AiringNotificationPreferences? = null,
        ) {
            val prefs = preferences ?: try {
                Injekt.get<AiringNotificationPreferences>()
            } catch (e: Exception) {
                null
            }
            val isEnabled = enabled ?: prefs?.airingNotificationsEnabled()?.get() ?: false
            val wm = workManager ?: try {
                context.workManager
            } catch (e: Exception) {
                logcat(LogPriority.WARN, e) { "WorkManager unavailable during setupTask" }
                return
            }

            if (isEnabled) {
                val constraints = Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .setRequiresBatteryNotLow(true)
                    .build()

                val request = PeriodicWorkRequestBuilder<EpisodeAiringNotificationJob>(
                    3,
                    TimeUnit.HOURS,
                    15,
                    TimeUnit.MINUTES,
                )
                    .addTag(TAG)
                    .setConstraints(constraints)
                    .setBackoffCriteria(BackoffPolicy.LINEAR, 10, TimeUnit.MINUTES)
                    .build()

                wm.enqueueUniquePeriodicWork(
                    WORK_NAME,
                    ExistingPeriodicWorkPolicy.UPDATE,
                    request,
                )
            } else {
                wm.cancelUniqueWork(WORK_NAME)
            }
        }

        fun startNow(context: Context): Boolean {
            val wm = context.workManager
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = OneTimeWorkRequestBuilder<EpisodeAiringNotificationJob>()
                .addTag(TAG)
                .setConstraints(constraints)
                .build()

            wm.enqueueUniqueWork(
                "${WORK_NAME}_NOW",
                ExistingWorkPolicy.REPLACE,
                request,
            )
            return true
        }

        suspend fun executeCheck(
            context: Context,
            preferences: AiringNotificationPreferences,
            anilistMetadataService: AnilistMetadataService,
            getLibraryAnime: GetLibraryAnime,
            getAnimeTracks: GetAnimeTracks,
            nowEpoch: Long = Instant.now().epochSecond,
            zoneId: ZoneId = ZoneId.systemDefault(),
            pendingIntentProvider: (Context, Long) -> PendingIntent = { ctx, animeId ->
                NotificationReceiver.openAnimeEntryPendingActivity(ctx, animeId)
            },
            notificationPoster: (
                notificationId: Int,
                title: String,
                content: String,
                pendingIntent: PendingIntent,
            ) -> Unit =
                { id, title, content, intent ->
                    postNotification(context, id, title, content, intent)
                },
        ): Int {
            if (!preferences.airingNotificationsEnabled().get()) {
                return 0
            }

            val libraryAnime = getLibraryAnime.await()
            if (libraryAnime.isEmpty()) {
                return 0
            }

            // Build local library matching maps
            val libraryByAnilistId = mutableMapOf<Long, Long>()
            val libraryByNormalizedTitle = mutableMapOf<String, Long>()
            val recommendationEngine = LocalAnimeRecommendationEngine()

            for (item in libraryAnime) {
                val animeId = item.anime.id
                val tracks = getAnimeTracks.await(animeId)
                val anilistTrack = tracks.firstOrNull { it.trackerId == TrackerManager.ANILIST }
                if (anilistTrack != null && anilistTrack.remoteId > 0) {
                    libraryByAnilistId[anilistTrack.remoteId] = animeId
                }

                val normTitle = recommendationEngine.normalizeTitle(item.anime.title)
                if (normTitle.isNotBlank()) {
                    libraryByNormalizedTitle[normTitle] = animeId
                }
            }

            // Query public AniList schedule for releases within lookahead window
            val schedule = anilistMetadataService.getAiringSchedule(
                airingAtGreater = nowEpoch,
                airingAtLesser = nowEpoch + LOOKAHEAD_SECONDS,
                page = 1,
                perPage = 50,
            )

            val alreadyNotified = preferences.notifiedEpisodeKeys().get().toMutableSet()
            var newlyNotifiedCount = 0
            val timeFormatter = DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())

            for (airing in schedule) {
                // Exclude invalid or past timestamps
                if (airing.airingAtEpoch <= nowEpoch) continue
                if (airing.episode <= 0) continue

                val deduplicationKey = "${airing.media.id}:${airing.episode}"
                if (deduplicationKey in alreadyNotified) continue

                // Match against user's local library only
                val matchedAnimeId: Long? = libraryByAnilistId[airing.media.id.toLong()]
                    ?: airing.media.allTitles().firstNotNullOfOrNull { title ->
                        libraryByNormalizedTitle[recommendationEngine.normalizeTitle(title)]
                    }

                if (matchedAnimeId == null) {
                    // Not in local library, strictly ignore
                    continue
                }

                val zonedDateTime = Instant.ofEpochSecond(airing.airingAtEpoch).atZone(zoneId)
                val formattedTime = zonedDateTime.format(timeFormatter)
                val title = "${airing.media.preferredTitle} Episode ${airing.episode}"
                val content = "Scheduled to air at $formattedTime"

                val pendingIntent = pendingIntentProvider(context, matchedAnimeId)
                val notificationId = ((airing.media.id.toLong() * 31 + airing.episode) % Int.MAX_VALUE).toInt()

                notificationPoster(notificationId, title, content, pendingIntent)

                alreadyNotified.add(deduplicationKey)
                newlyNotifiedCount++
            }

            // Keep cache size bounded
            val finalNotifiedSet = if (alreadyNotified.size > MAX_NOTIFIED_KEYS_CACHE) {
                alreadyNotified.toList().takeLast(PRUNED_NOTIFIED_KEYS_CACHE).toSet()
            } else {
                alreadyNotified
            }

            preferences.notifiedEpisodeKeys().set(finalNotifiedSet)
            preferences.lastAiringCheckTimestamp().set(nowEpoch)

            return newlyNotifiedCount
        }

        private fun postNotification(
            context: Context,
            notificationId: Int,
            title: String,
            content: String,
            pendingIntent: PendingIntent,
        ) {
            val builder = NotificationCompat.Builder(context, Notifications.CHANNEL_AIRING_EPISODES)
                .setContentTitle(title)
                .setContentText(content)
                .setSmallIcon(R.drawable.ic_ani)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)

            try {
                context.notificationManager.notify(notificationId, builder.build())
            } catch (e: SecurityException) {
                logcat(LogPriority.WARN, e) { "Permission denied while posting airing notification" }
            }
        }
    }
}
