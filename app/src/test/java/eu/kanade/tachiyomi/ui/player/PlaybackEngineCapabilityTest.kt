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

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PlaybackEngineCapabilityTest {

    @Test
    fun `M31D27-P1-01 MPV engine classification correctly reflects static rendition selection`() {
        val mpvCaps = PlaybackEngineClassifier.getCapabilities(PlaybackEngineType.MPV)

        assertEquals(PlaybackEngineType.MPV, mpvCaps.engineType)
        assertEquals(AdaptiveBitrateMode.STATIC_RENDITION_SELECTION, mpvCaps.adaptiveBitrateMode)
        assertFalse(mpvCaps.supportsDynamicBitrateAdaptation, "MPV must not claim dynamic runtime ABR")
        assertTrue(mpvCaps.supportsFixedRenditionSelection, "MPV supports fixed rendition selection on open")
        assertTrue(mpvCaps.supportsManualTrackSelection)
        assertTrue(mpvCaps.supportsMultivariantHls)
        assertTrue(mpvCaps.supportsDashManifest)
    }

    @Test
    fun `M31D27-P1-02 Media3 engine classification correctly reflects dynamic runtime adaptation`() {
        val media3Caps = PlaybackEngineClassifier.getCapabilities(PlaybackEngineType.MEDIA3)

        assertEquals(PlaybackEngineType.MEDIA3, media3Caps.engineType)
        assertEquals(AdaptiveBitrateMode.DYNAMIC_RUNTIME_ADAPTATION, media3Caps.adaptiveBitrateMode)
        assertTrue(media3Caps.supportsDynamicBitrateAdaptation)
        assertTrue(media3Caps.supportsFixedRenditionSelection)
        assertTrue(media3Caps.supportsManualTrackSelection)
        assertTrue(media3Caps.supportsMultivariantHls)
        assertTrue(media3Caps.supportsDashManifest)
    }

    @Test
    fun `M31D27-P1-03 HLS stream options omit misleading hls-bitrate=max and apply valid demuxer flags`() {
        val hlsUrl = "https://stream.example.com/anime/master.m3u8"
        val options = PlaybackEngineClassifier.buildSafeMpvDemuxerOptions(hlsUrl)

        // Must NOT force maximum bitrate
        assertNull(options["hls-bitrate"], "hls-bitrate=max must not be set")

        // Validated FFmpeg demuxer reconnection options
        val demuxerOpts = options["demuxer-lavf-o"]
        assertTrue(demuxerOpts != null && demuxerOpts.contains("reconnect=1"))
        assertTrue(demuxerOpts != null && demuxerOpts.contains("reconnect_streamed=1"))
        assertTrue(demuxerOpts != null && demuxerOpts.contains("reconnect_delay_max=5"))
        assertFalse(
            demuxerOpts != null && demuxerOpts.contains("http_persistent"),
            "Invalid AVOption http_persistent must be absent",
        )

        // Demuxer buffer bounds
        assertEquals("${32 * 1024 * 1024}", options["demuxer-max-bytes"])
        assertEquals("${16 * 1024 * 1024}", options["demuxer-max-back-bytes"])
    }

    @Test
    fun `M31D27-P1-04 DASH stream options omit misleading hls-bitrate=max and apply valid demuxer flags`() {
        val dashUrl = "https://stream.example.com/manifest.mpd"
        val options = PlaybackEngineClassifier.buildSafeMpvDemuxerOptions(dashUrl)

        assertNull(options["hls-bitrate"])
        val demuxerOpts = options["demuxer-lavf-o"]
        assertTrue(demuxerOpts != null && demuxerOpts.contains("reconnect=1"))
        assertEquals("${32 * 1024 * 1024}", options["demuxer-max-bytes"])
        assertEquals("${16 * 1024 * 1024}", options["demuxer-max-back-bytes"])
    }

    @Test
    fun `M31D27-P1-05 MP4 direct file options skip adaptive reconnection demuxer flags`() {
        val mp4Url = "https://cdn.example.com/episode1.mp4"
        val options = PlaybackEngineClassifier.buildSafeMpvDemuxerOptions(mp4Url)

        assertNull(options["demuxer-lavf-o"], "Standard MP4 stream does not require live HLS reconnection flags")
        assertEquals("${32 * 1024 * 1024}", options["demuxer-max-bytes"])
        assertEquals("${16 * 1024 * 1024}", options["demuxer-max-back-bytes"])
    }
}
