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

import kotlinx.serialization.Serializable

@Serializable
data class DeviceRegistrationPayload(
    val device_token: String,
    val platform: String = "android",
)

@Serializable
data class NotificationPreferencesPayload(
    val episode_notifications: Boolean? = null,
    val upcoming_anime_notifications: Boolean? = null,
    val personalized_discovery_notifications: Boolean? = null,
    val quiet_hours_start: String? = null,
    val quiet_hours_end: String? = null,
    val timezone: String? = null,
    val max_notifications_per_day: Int? = null,
)

@Serializable
data class SmartNotificationItem(
    val id: String,
    val notification_type: String,
    val title: String,
    val body: String,
    val anime_key: String? = null,
    val episode_key: String? = null,
    val is_read: Boolean = false,
    val created_at: String,
)

@Serializable
data class SmartNotificationHistoryResponse(
    val items: List<SmartNotificationItem> = emptyList(),
    val unread_count: Int = 0,
)

@Serializable
data class MarkReadPayload(
    val notification_ids: List<String>,
)
