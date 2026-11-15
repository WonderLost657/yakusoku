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

/**
 * Playback engine types supported or evaluated in Yakusoku architecture.
 */
enum class PlaybackEngineType {
    MPV,
    MEDIA3,
}

/**
 * Degree of adaptive bitrate streaming supported by a playback engine.
 */
enum class AdaptiveBitrateMode {
    /** No manifest variant parsing or adaptation. */
    NONE,

    /**
     * Engine can parse multivariant manifests (HLS master playlist, DASH MPD)
     * and select a rendition at stream initialization, but cannot perform
     * real-time dynamic switching between variants during active playback.
     */
    STATIC_RENDITION_SELECTION,

    /**
     * Engine continuously monitors network throughput and buffer health,
     * dynamically switching stream renditions mid-playback (e.g. ExoPlayer AdaptiveTrackSelection).
     */
    DYNAMIC_RUNTIME_ADAPTATION,
}

/**
 * Capability matrix for playback engines.
 */
data class PlaybackEngineCapabilities(
    val engineType: PlaybackEngineType,
    val adaptiveBitrateMode: AdaptiveBitrateMode,
    val supportsDynamicBitrateAdaptation: Boolean,
    val supportsFixedRenditionSelection: Boolean,
    val supportsManualTrackSelection: Boolean,
    val supportsMultivariantHls: Boolean,
    val supportsDashManifest: Boolean,
)

/**
 * Classification and safe configuration helper for playback engines.
 */
object PlaybackEngineClassifier {

    val MPV_CAPABILITIES = PlaybackEngineCapabilities(
        engineType = PlaybackEngineType.MPV,
        adaptiveBitrateMode = AdaptiveBitrateMode.STATIC_RENDITION_SELECTION,
        supportsDynamicBitrateAdaptation = false,
        supportsFixedRenditionSelection = true,
        supportsManualTrackSelection = true,
        supportsMultivariantHls = true,
        supportsDashManifest = true,
    )

    val MEDIA3_CAPABILITIES = PlaybackEngineCapabilities(
        engineType = PlaybackEngineType.MEDIA3,
        adaptiveBitrateMode = AdaptiveBitrateMode.DYNAMIC_RUNTIME_ADAPTATION,
        supportsDynamicBitrateAdaptation = true,
        supportsFixedRenditionSelection = true,
        supportsManualTrackSelection = true,
        supportsMultivariantHls = true,
        supportsDashManifest = true,
    )

    fun getCapabilities(engine: PlaybackEngineType = PlaybackEngineType.MPV): PlaybackEngineCapabilities {
        return when (engine) {
            PlaybackEngineType.MPV -> MPV_CAPABILITIES
            PlaybackEngineType.MEDIA3 -> MEDIA3_CAPABILITIES
        }
    }

    /**
     * Builds safe, validated libmpv and FFmpeg (libavformat) demuxer options.
     *
     * Guards:
     * - Never sets `hls-bitrate=max`, which misled users by falsely claiming ABR while
     *   actually forcing the heaviest rendition and causing stalls on constrained links.
     * - Uses validated libavformat HTTP options (reconnect=1, reconnect_streamed=1, reconnect_delay_max=5)
     *   instead of unsupported flags like `http_persistent=1`.
     * - Binds demuxer read-ahead (32 MiB) and back-buffer (16 MiB) to avoid out-of-memory crashes.
     */
    fun buildSafeMpvDemuxerOptions(
        videoUrl: String,
        readAheadBytes: Long = 32L * 1024 * 1024,
        backBufferBytes: Long = 16L * 1024 * 1024,
    ): Map<String, String> {
        val options = mutableMapOf<String, String>()

        val isAdaptiveStream = videoUrl.contains(".m3u8", ignoreCase = true) ||
            videoUrl.contains(".mpd", ignoreCase = true)

        if (isAdaptiveStream) {
            // Validated FFmpeg libavformat protocol options for stream reconnection
            options["demuxer-lavf-o"] = "reconnect=1,reconnect_streamed=1,reconnect_delay_max=5"
        }

        options["demuxer-max-bytes"] = readAheadBytes.toString()
        options["demuxer-max-back-bytes"] = backBufferBytes.toString()

        return options
    }
}
