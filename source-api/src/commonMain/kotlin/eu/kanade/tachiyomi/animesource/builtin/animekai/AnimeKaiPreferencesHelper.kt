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

import eu.kanade.tachiyomi.animesource.PreferenceScreen

object AnimeKaiPreferences {
    const val PREF_TITLE_LANG_KEY = "preferred_title_lang"
    const val PREF_TITLE_LANG_DEFAULT = "English"
    val PREF_TITLE_LANG_ENTRIES = arrayOf("English", "Japanese")

    const val PREF_QUALITY_KEY = "preferred_quality"
    val PREF_QUALITY_ENTRIES = arrayOf("1080", "720", "480", "360")
    val PREF_QUALITY_DISPLAY_ENTRIES = arrayOf("1080p", "720p", "480p", "360p")
    const val PREF_QUALITY_DEFAULT = "1080"

    const val PREF_SERVER_KEY = "preferred_server"
    const val PREF_SERVER_DEFAULT = "HD-1"
    val PREF_SERVER_ENTRIES = arrayOf("HD-1", "Vidstream-2", "VidCloud-1", "Kiwi-Stream", "VidPlay-1")

    const val PREF_TYPE_KEY = "preferred_language"
    const val PREF_TYPE_DEFAULT = "Sub"
    val PREF_TYPE_ENTRIES = arrayOf("Sub", "Dub", "SoftSub", "H-Sub", "A-Dub")
}

expect fun setupAnimeKaiPreferences(screen: PreferenceScreen)
