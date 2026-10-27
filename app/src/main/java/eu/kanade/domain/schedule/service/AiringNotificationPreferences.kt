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

package eu.kanade.domain.schedule.service

import tachiyomi.core.common.preference.PreferenceStore

class AiringNotificationPreferences(
    private val preferenceStore: PreferenceStore,
) {
    /**
     * Master switch for episode airing notifications. Disabled by default.
     */
    fun airingNotificationsEnabled() = preferenceStore.getBoolean(
        "pref_airing_notifications_enabled",
        false,
    )

    /**
     * Set of deterministic deduplication keys ("${mediaId}:${episodeNumber}")
     * for episodes that have already triggered a notification.
     */
    fun notifiedEpisodeKeys() = preferenceStore.getStringSet(
        "pref_notified_airing_episode_keys",
        emptySet(),
    )

    /**
     * Last background check timestamp in epoch seconds.
     */
    fun lastAiringCheckTimestamp() = preferenceStore.getLong(
        "pref_last_airing_check_timestamp",
        0L,
    )
}
