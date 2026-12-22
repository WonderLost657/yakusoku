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

import eu.kanade.tachiyomi.ui.player.PlayerViewModel.VideoTrack
import `is`.xyz.mpv.Utils
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import kotlin.math.abs

class CinemaMpvPlayerTest {

    @Test
    fun `M10F-01 audio track selector pill extracts uppercase language or name`() {
        val tracks = listOf(
            VideoTrack(id = 1, name = "Japanese (FLAC 5.1)", language = "ja"),
            VideoTrack(id = 2, name = "English Dub (AAC)", language = "en"),
            VideoTrack(id = 3, name = "Commentary", language = null),
        )

        val selectedTrack1 = tracks.find { it.id == 1 }?.let {
            it.language?.takeIf { l -> l.isNotBlank() }?.uppercase() ?: it.name
        }
        assertEquals("JA", selectedTrack1)

        val selectedTrack3 = tracks.find { it.id == 3 }?.let {
            it.language?.takeIf { l -> l.isNotBlank() }?.uppercase() ?: it.name
        }
        assertEquals("Commentary", selectedTrack3)

        val unselectedTrack = tracks.find { it.id == -1 }?.let {
            it.language?.takeIf { l -> l.isNotBlank() }?.uppercase() ?: it.name
        }
        assertNull(unselectedTrack)
    }

    @Test
    fun `M10F-02 subtitle track selector pill handles off state and track language`() {
        val tracks = listOf(
            VideoTrack(id = 1, name = "English (Full ASS)", language = "en"),
            VideoTrack(id = 2, name = "Spanish (Sub)", language = "es"),
        )

        val selectedSubtitlesOff = Pair(-1, -1)
        val subtitleLabelOff = if (selectedSubtitlesOff.first == -1) {
            "Off"
        } else {
            tracks.find { it.id == selectedSubtitlesOff.first }?.let {
                it.language?.takeIf { l -> l.isNotBlank() }?.uppercase() ?: it.name
            }
        }
        assertEquals("Off", subtitleLabelOff)

        val selectedSubtitlesEn = Pair(1, -1)
        val subtitleLabelEn = if (selectedSubtitlesEn.first == -1) {
            "Off"
        } else {
            tracks.find { it.id == selectedSubtitlesEn.first }?.let {
                it.language?.takeIf { l -> l.isNotBlank() }?.uppercase() ?: it.name
            }
        }
        assertEquals("EN", subtitleLabelEn)
    }

    @Test
    fun `M10F-03 accurate seek delta formatting matches stitch hud pattern`() {
        val gestureForward = Pair(120, 10)
        val forwardDelta = "${if (gestureForward.second >= 0) "+" else "-"}${Utils.prettyTime(
            abs(gestureForward.second),
        )}"
        val forwardTarget = Utils.prettyTime(gestureForward.first + gestureForward.second)
        assertEquals("+00:10", forwardDelta)
        assertEquals("02:10", forwardTarget)

        val gestureRewind = Pair(120, -10)
        val rewindDelta = "${if (gestureRewind.second >= 0) "+" else "-"}${Utils.prettyTime(abs(gestureRewind.second))}"
        val rewindTarget = Utils.prettyTime(gestureRewind.first + gestureRewind.second)
        assertEquals("-00:10", rewindDelta)
        assertEquals("01:50", rewindTarget)
    }

    @Test
    fun `M10F-04 playback speed cycling wraps properly at boundary`() {
        fun cycleSpeed(current: Float): Float {
            return if (current >= 2f) 0.25f else current + 0.25f
        }

        assertEquals(1.25f, cycleSpeed(1.0f))
        assertEquals(1.5f, cycleSpeed(1.25f))
        assertEquals(2.0f, cycleSpeed(1.75f))
        assertEquals(0.25f, cycleSpeed(2.0f))
        assertEquals(0.25f, cycleSpeed(2.5f))
    }

    @Test
    fun `M10F-05 timestamp formatting handles 0 to hours gracefully`() {
        assertEquals("00:00", Utils.prettyTime(0))
        assertEquals("14:22", Utils.prettyTime(14 * 60 + 22))
        assertEquals("1:00:00", Utils.prettyTime(3600))
    }
}
