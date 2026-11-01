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

package eu.kanade.tachiyomi.animesource.builtin.animekai

import androidx.preference.ListPreference
import eu.kanade.tachiyomi.animesource.PreferenceScreen

actual fun setupAnimeKaiPreferences(screen: PreferenceScreen) {
    ListPreference(screen.context).apply {
        key = AnimeKaiPreferences.PREF_QUALITY_KEY
        title = "Preferred Quality"
        entries = AnimeKaiPreferences.PREF_QUALITY_DISPLAY_ENTRIES
        entryValues = AnimeKaiPreferences.PREF_QUALITY_ENTRIES
        setDefaultValue(AnimeKaiPreferences.PREF_QUALITY_DEFAULT)
        summary = "%s"
        screen.addPreference(this)
    }

    ListPreference(screen.context).apply {
        key = AnimeKaiPreferences.PREF_TYPE_KEY
        title = "Preferred Type"
        entries = AnimeKaiPreferences.PREF_TYPE_ENTRIES
        entryValues = AnimeKaiPreferences.PREF_TYPE_ENTRIES
        setDefaultValue(AnimeKaiPreferences.PREF_TYPE_DEFAULT)
        summary = "%s"
        screen.addPreference(this)
    }

    ListPreference(screen.context).apply {
        key = AnimeKaiPreferences.PREF_SERVER_KEY
        title = "Preferred Server"
        entries = AnimeKaiPreferences.PREF_SERVER_ENTRIES
        entryValues = AnimeKaiPreferences.PREF_SERVER_ENTRIES
        setDefaultValue(AnimeKaiPreferences.PREF_SERVER_DEFAULT)
        summary = "%s"
        screen.addPreference(this)
    }

    ListPreference(screen.context).apply {
        key = AnimeKaiPreferences.PREF_TITLE_LANG_KEY
        title = "Preferred Title Language"
        entries = AnimeKaiPreferences.PREF_TITLE_LANG_ENTRIES
        entryValues = AnimeKaiPreferences.PREF_TITLE_LANG_ENTRIES
        setDefaultValue(AnimeKaiPreferences.PREF_TITLE_LANG_DEFAULT)
        summary = "%s"
        screen.addPreference(this)
    }
}
