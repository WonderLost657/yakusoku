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

package eu.kanade.tachiyomi.ui.player

import eu.kanade.tachiyomi.ui.player.settings.PlayerPreferences
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
private data class StoredStreamSelections(
    val selections: List<StreamSelectionIdentity> = emptyList(),
)

/**
 * JSON codec for the remembered selections.
 *
 * Kept separate from [StreamSelectionMemory] so it can be exercised without an
 * Android preference store.
 */
object StreamSelectionCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(selections: List<StreamSelectionIdentity>): String =
        json.encodeToString(StoredStreamSelections(selections))

    fun decode(raw: String): List<StreamSelectionIdentity> {
        if (raw.isBlank()) return emptyList()
        return runCatching { json.decodeFromString<StoredStreamSelections>(raw).selections }
            .getOrDefault(emptyList())
    }
}

/**
 * Local, per-device memory of the stream variant the user confirmed for an
 * episode.
 *
 * Only the stable metadata captured in [StreamSelectionIdentity] is stored. The
 * resolved URL, headers, cookies and tokens are never persisted, so a stale
 * entry can only ever be used to find a freshly resolved variant again.
 */
class StreamSelectionMemory(
    private val preferences: PlayerPreferences,
) {
    fun isEnabled(): Boolean = preferences.rememberStreamSelection().get()

    fun get(episodeId: Long, sourceId: Long): StreamSelectionIdentity? {
        if (!isEnabled()) return null
        return synchronized(lock) {
            StreamSelectionCodec.decode(preferences.streamSelectionMemory().get())
                .firstOrNull { it.episodeId == episodeId && it.sourceId == sourceId }
        }
    }

    fun save(identity: StreamSelectionIdentity) {
        if (!isEnabled()) return
        synchronized(lock) {
            val current = StreamSelectionCodec.decode(preferences.streamSelectionMemory().get())
                .filterNot { it.episodeId == identity.episodeId && it.sourceId == identity.sourceId }
            val updated = current + identity.copy(savedAt = System.currentTimeMillis())
            preferences.streamSelectionMemory().set(StreamSelectionCodec.encode(updated))
        }
    }

    fun clear() {
        synchronized(lock) {
            preferences.streamSelectionMemory().set("")
        }
    }

    companion object {
        private val lock = Any()
    }
}
