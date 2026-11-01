/*
 * Copyright 2024-2026 Yuzono / Aniyomi Contributors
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

import eu.kanade.tachiyomi.animesource.model.Track
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

data class HlsVariantStream(
    val url: String,
    val bandwidth: Long? = null,
    val resolution: String? = null,
    val frameRate: Double? = null,
    val audioGroupId: String? = null,
    val subtitlesGroupId: String? = null,
    val audioTracks: List<Track> = emptyList(),
    val subtitleTracks: List<Track> = emptyList(),
    val attributes: Map<String, String> = emptyMap(),
)

class HlsPlaylistParser {

    /**
     * Parses the video variants of an HLS master playlist, or returns null if the playlist
     * is not a master playlist (e.g. contains no #EXT-X-STREAM-INF).
     */
    fun parseMasterPlaylist(masterUrl: String, playlistContent: String): List<HlsVariantStream>? {
        if (!playlistContent.contains(STREAM_INF_TAG)) return null

        val mediaRenditions = playlistContent.lineSequence()
            .map(String::trim)
            .filter { it.startsWith(MEDIA_TAG) }
            .map { it.substringAfter(':').hlsAttributes() }
            .toList()

        val streams = playlistContent.substringAfter(STREAM_INF_TAG)
            .split(STREAM_INF_TAG)
            .map { streamChunk ->
                val attributeLine = streamChunk.substringBefore('\n').trim()
                val attributes = attributeLine.hlsAttributes()
                streamChunk to attributes
            }

        val allVariantAttributes = streams.map { it.second }
        val audioTrackResolver = buildTrackResolver("AUDIO", mediaRenditions, allVariantAttributes, masterUrl)
        val subtitleTrackResolver = buildTrackResolver("SUBTITLES", mediaRenditions, allVariantAttributes, masterUrl)

        val variants = streams.mapNotNull { (streamChunk, attributes) ->
            // Skip audio-only variants if CODECS are present and contain only audio codecs
            val codecs = attributes["CODECS"]
            if (!codecs.isNullOrBlank() && codecs.split(',').all { it.trim().substringBefore('.') in AUDIO_CODECS }) {
                return@mapNotNull null
            }

            val uri = streamChunk.lineSequence()
                .drop(1)
                .map(String::trim)
                .firstOrNull { it.isNotEmpty() && !it.startsWith('#') }
                ?: return@mapNotNull null

            val resolvedUrl = resolveHlsUri(masterUrl, uri) ?: return@mapNotNull null
            val audioGroup = attributes["AUDIO"]
            val subsGroup = attributes["SUBTITLES"]

            HlsVariantStream(
                url = resolvedUrl,
                bandwidth = attributes["AVERAGE-BANDWIDTH"]?.toLongOrNull() ?: attributes["BANDWIDTH"]?.toLongOrNull(),
                resolution = attributes["RESOLUTION"],
                frameRate = attributes["FRAME-RATE"]?.toDoubleOrNull(),
                audioGroupId = audioGroup,
                subtitlesGroupId = subsGroup,
                audioTracks = audioTrackResolver(audioGroup),
                subtitleTracks = subtitleTrackResolver(subsGroup),
                attributes = attributes,
            )
        }

        return variants.sortedByDescending { it.bandwidth ?: 0L }
    }

    private fun buildTrackResolver(
        type: String,
        renditions: List<Map<String, String>>,
        variants: List<Map<String, String>>,
        masterUrl: String,
    ): (String?) -> List<Track> {
        val ofType = renditions.filter { it["TYPE"]?.equals(type, ignoreCase = true) == true }.let { tracks ->
            if (type == "AUDIO") {
                tracks.sortedWith(
                    compareByDescending<Map<String, String>> { it["DEFAULT"]?.equals("YES", ignoreCase = true) == true }
                        .thenByDescending { it["AUTOSELECT"]?.equals("YES", ignoreCase = true) == true },
                )
            } else {
                tracks
            }
        }

        val referencedGroups = variants.mapNotNullTo(mutableSetOf()) { it[type] }

        fun List<Map<String, String>>.toTracks(): List<Track> = mapNotNull { attr ->
            val uri = attr["URI"] ?: return@mapNotNull null
            val resolvedUri = resolveHlsUri(masterUrl, uri) ?: return@mapNotNull null
            val name = attr["NAME"] ?: attr["LANGUAGE"] ?: attr["GROUP-ID"] ?: type
            Track(url = resolvedUri, lang = name)
        }.distinctBy { it.url }

        val allTracks = ofType.toTracks()
        val byGroup = ofType.mapNotNullTo(mutableSetOf()) { it["GROUP-ID"] }
            .filter { it in referencedGroups }
            .associateWith { groupId ->
                val groupMatches = ofType.filter { it["GROUP-ID"] == groupId }
                val unreferenced = ofType.filter { it["GROUP-ID"] !in referencedGroups }
                (groupMatches + unreferenced).toTracks()
            }

        return { groupId ->
            if (groupId != null) {
                byGroup[groupId] ?: allTracks
            } else {
                allTracks
            }
        }
    }

    fun resolveHlsUri(masterUrl: String, uri: String): String? {
        val trimmed = uri.trim()
        if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
            return trimmed
        }
        val masterHttpUrl = masterUrl.toHttpUrlOrNull()
        if (masterHttpUrl != null) {
            val resolved = masterHttpUrl.resolve(trimmed)
            if (resolved != null) return resolved.toString()
        }
        // Fallback for non-standard schemes or paths
        val baseWithoutQuery = masterUrl.substringBefore('?').substringBefore('#')
        val lastSlash = baseWithoutQuery.lastIndexOf('/')
        return if (trimmed.startsWith('/')) {
            val schemeEnd = masterUrl.indexOf("://")
            val hostPortion = if (schemeEnd != -1) {
                val nextSlash = masterUrl.indexOf('/', schemeEnd + 3)
                if (nextSlash != -1) masterUrl.substring(0, nextSlash) else masterUrl
            } else ""
            "$hostPortion$trimmed"
        } else if (lastSlash != -1) {
            "${baseWithoutQuery.substring(0, lastSlash + 1)}$trimmed"
        } else {
            "$masterUrl/$trimmed"
        }
    }

    private fun String.hlsAttributes(): Map<String, String> =
        HLS_ATTRIBUTE_REGEX.findAll(this).associate {
            it.groupValues[1] to (it.groups[2]?.value ?: it.groupValues[3].trim())
        }

    companion object {
        private const val STREAM_INF_TAG = "#EXT-X-STREAM-INF:"
        private const val MEDIA_TAG = "#EXT-X-MEDIA:"

        private val HLS_ATTRIBUTE_REGEX = Regex("""([A-Z0-9-]+)=(?:"([^"]*)"|([^,\r\n]*))""")
        private val AUDIO_CODECS = setOf("mp4a", "opus", "vorbis", "ac-3", "ec-3", "flac", "alac")
    }
}
