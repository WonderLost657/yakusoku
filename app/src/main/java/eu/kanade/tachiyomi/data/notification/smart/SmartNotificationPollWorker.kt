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

package eu.kanade.tachiyomi.data.notification.smart

import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import eu.kanade.domain.auth.service.AuthPreferences
import eu.kanade.tachiyomi.data.auth.storage.TokenStorage
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.notification.NotificationHandler
import eu.kanade.tachiyomi.data.notification.Notifications
import eu.kanade.tachiyomi.network.NetworkHelper
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.util.concurrent.TimeUnit

class SmartNotificationPollWorker(
    private val context: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(context, workerParams) {

    override suspend fun doWork(): Result {
        val authPreferences = Injekt.get<AuthPreferences>()
        val tokenStorage = Injekt.get<TokenStorage>()
        val tokens = tokenStorage.getTokens()
        val token = tokens?.accessToken.orEmpty()
        if (token.isBlank()) {
            return Result.success() // Unauthenticated user, nothing to poll
        }

        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) {
            return Result.success()
        }

        return try {
            val networkHelper = Injekt.get<NetworkHelper>()
            val client = SmartNotificationClient(networkHelper.client, authPreferences)
            val historyResult = client.getHistory(token = token, limit = 10, unreadOnly = true)

            historyResult.onSuccess { response ->
                for (item in response.items) {
                    showLocalNotification(context, item)
                }
                if (response.items.isNotEmpty()) {
                    client.markAsRead(token, response.items.map { it.id })
                }
            }

            Result.success()
        } catch (e: Exception) {
            logcat(LogPriority.WARN, e) { "SmartNotificationPollWorker encountered an error" }
            Result.retry()
        }
    }

    private fun showLocalNotification(context: Context, item: SmartNotificationItem) {
        val channelId = when (item.notification_type) {
            "new_episode" -> Notifications.CHANNEL_NEW_CHAPTERS_EPISODES
            else -> Notifications.CHANNEL_AIRING_EPISODES
        }

        val notificationId = item.id.hashCode()

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_yakusoku_logo)
            .setContentTitle(item.title)
            .setContentText(item.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(item.body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(NotificationHandler.openMainActivityPendingActivity(context))

        NotificationManagerCompat.from(context).notify(notificationId, builder.build())
    }

    companion object {
        private const val WORK_NAME = "SmartNotificationPollWorker"

        fun setupPeriodicWork(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = PeriodicWorkRequestBuilder<SmartNotificationPollWorker>(
                1, TimeUnit.HOURS,
                15, TimeUnit.MINUTES,
            )
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 5, TimeUnit.MINUTES)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }
    }
}
