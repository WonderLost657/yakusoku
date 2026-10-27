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

package eu.kanade.tachiyomi.animesource.builtin.anidb

import androidx.preference.ListPreference
import eu.kanade.tachiyomi.animesource.PreferenceScreen

actual fun setupAniDbPreferences(screen: PreferenceScreen) {
    ListPreference(screen.context).apply {
        key = AniDbPlaybackService.PREF_QUALITY_KEY
        title = "Preferred Quality"
        entries = AniDbPlaybackService.PREF_QUALITY_ENTRIES.toTypedArray()
        entryValues = AniDbPlaybackService.PREF_QUALITY_ENTRIES.toTypedArray()
        setDefaultValue(AniDbPlaybackService.PREF_QUALITY_DEFAULT)
        summary = "%s"
        screen.addPreference(this)
    }

    ListPreference(screen.context).apply {
        key = AniDbPlaybackService.PREF_LANG_KEY
        title = "Preferred Language"
        entries = AniDbPlaybackService.LANGUAGES.values.toTypedArray()
        entryValues = AniDbPlaybackService.LANGUAGES.keys.toTypedArray()
        setDefaultValue(AniDbPlaybackService.PREF_LANG_DEFAULT)
        summary = "%s"
        screen.addPreference(this)
    }
}
