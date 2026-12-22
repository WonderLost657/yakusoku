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

import eu.kanade.tachiyomi.animesource.model.Video
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class StreamSelectorTest {

    private fun video(title: String, resolution: Int? = null) = Video(
        videoUrl = "https://example.test/$title",
        videoTitle = title,
        resolution = resolution,
        initialized = true,
    )

    private fun variants(vararg hosters: Pair<String, List<Video>>): List<StreamVariant> =
        StreamSelector.buildVariants(
            hosters.mapIndexed { index, (name, videos) -> HosterVariants(index, name, videos) },
        )

    @Test
    fun `classifies explicit dub and sub labels`() {
        assertEquals(StreamGroup.EnglishDub, StreamSelector.classify("Server", video("Episode 1 (English Dub)")))
        assertEquals(StreamGroup.JapaneseSub, StreamSelector.classify("Server", video("Episode 1 (Sub)")))
        assertEquals(StreamGroup.JapaneseSub, StreamSelector.classify("Server", video("Episode 1 (Japanese)")))
    }

    @Test
    fun `uses hoster name when the video title has no label`() {
        assertEquals(StreamGroup.EnglishDub, StreamSelector.classify("English Dub 1080p", video("Episode 1")))
        assertEquals(StreamGroup.JapaneseSub, StreamSelector.classify("Sub Server", video("Episode 1")))
    }

    @Test
    fun `other languages are never reported as english dub`() {
        assertEquals(StreamGroup.OtherLanguage, StreamSelector.classify("Server", video("Episodio 1 Latino")))
        assertEquals(StreamGroup.OtherLanguage, StreamSelector.classify("Server", video("Ep 1 Portuguese Dub")))
        assertEquals(StreamGroup.OtherLanguage, StreamSelector.classify("Server", video("Ep 1 Japanese Dub")))
    }

    @Test
    fun `unlabelled variants stay unclassified`() {
        assertEquals(StreamGroup.Unclassified, StreamSelector.classify("Server 3", video("Episode 1")))
    }

    @Test
    fun `reads resolution from the video field and falls back to the title`() {
        assertEquals(1080, StreamSelector.resolutionHeight(video("Episode 1", 1080)))
        assertEquals(720, StreamSelector.resolutionHeight(video("Episode 1 720p")))
        assertEquals(null, StreamSelector.resolutionHeight(video("Episode 1")))
    }

    @Test
    fun `groups dub before sub before other before unclassified and sorts by resolution`() {
        val built = variants(
            "Sub Server" to listOf(video("Ep 1 480p Sub", 480), video("Ep 1 1080p Sub", 1080)),
            "Dub Server" to listOf(video("Ep 1 720p Dub", 720)),
            "Latino Server" to listOf(video("Ep 1 Latino", 720)),
            "Mystery" to listOf(video("Ep 1")),
        )

        assertEquals(
            listOf(
                StreamGroup.EnglishDub,
                StreamGroup.JapaneseSub,
                StreamGroup.JapaneseSub,
                StreamGroup.OtherLanguage,
                StreamGroup.Unclassified,
            ),
            built.map { it.group },
        )
        assertEquals(
            listOf(1080, 480),
            built.filter {
                it.group == StreamGroup.JapaneseSub
            }.map { it.resolutionHeight },
        )
    }

    @Test
    fun `keeps hoster and video indices so the exact variant can be played`() {
        val built = variants(
            "Sub Server" to listOf(video("Ep 1 Sub A"), video("Ep 1 Sub B")),
            "Dub Server" to listOf(video("Ep 1 Dub")),
        )

        val dub = built.first { it.group == StreamGroup.EnglishDub }
        assertEquals(1, dub.hosterIndex)
        assertEquals(0, dub.videoIndex)
        assertEquals("Ep 1 Dub", dub.video.videoTitle)
    }

    @Test
    fun `pickBest prefers the requested language then the requested quality`() {
        val built = variants(
            "Sub Server" to listOf(video("Ep 1 1080p Sub", 1080)),
            "Dub Server" to listOf(video("Ep 1 720p Dub", 720), video("Ep 1 1080p Dub", 1080)),
        )

        val best = StreamSelector.pickBest(built, StreamLanguage.EnglishDub, StreamQuality.P1080)
        assertEquals(StreamGroup.EnglishDub, built[best].group)
        assertEquals(1080, built[best].resolutionHeight)
    }

    @Test
    fun `pickBest falls back when the preferred language is missing`() {
        val built = variants("Sub Server" to listOf(video("Ep 1 720p Sub", 720)))

        val best = StreamSelector.pickBest(built, StreamLanguage.EnglishDub, StreamQuality.P1080)
        assertEquals(StreamGroup.JapaneseSub, built[best].group)
        assertEquals(720, built[best].resolutionHeight)
    }

    @Test
    fun `pickBest takes the smallest quality at or above the target`() {
        val built = variants(
            "Dub Server" to listOf(
                video("Ep 1 480p Dub", 480),
                video("Ep 1 720p Dub", 720),
                video("Ep 1 2160p Dub", 2160),
            ),
        )

        val best = StreamSelector.pickBest(built, StreamLanguage.EnglishDub, StreamQuality.P1080)
        assertEquals(2160, built[best].resolutionHeight)
    }

    @Test
    fun `pickBest never fails on an empty list`() {
        assertTrue(StreamSelector.pickBest(emptyList(), StreamLanguage.EnglishDub, StreamQuality.P1080) == -1)
    }

    @Test
    fun `remembered selection requires one exact matching server and variant`() {
        val original = variants("Server A" to listOf(video("1080p Sub", 1080))).single()
        val identity = StreamSelector.identityOf(original, 42L, 7L)
        val fresh = variants(
            "Server B" to listOf(video("1080p Sub", 1080)),
            "Server A" to listOf(video("1080p Sub", 1080)),
        )
        assertEquals("Server A", StreamSelector.matchRemembered(fresh, identity)?.hosterName)
        assertEquals(null, StreamSelector.matchRemembered(fresh.filter { it.hosterName == "Server B" }, identity))
        assertEquals(
            null,
            StreamSelector.matchRemembered(variants("Server A" to listOf(video("720p Sub", 720))), identity),
        )
        assertEquals(
            null,
            StreamSelector.matchRemembered(
                variants("Server A" to listOf(video("1080p Sub", 1080), video("1080p Sub", 1080))),
                identity,
            ),
        )
        val changedUrl =
            Video(videoUrl = "https://example.test/new?token=secret", videoTitle = "1080p Sub", resolution = 1080)
        assertEquals(
            changedUrl,
            StreamSelector.matchRemembered(variants("Server A" to listOf(changedUrl)), identity)?.video,
        )
        val encoded = StreamSelectionCodec.encode(listOf(identity))
        assertTrue(!encoded.contains("https://") && !encoded.contains("token"))
        assertEquals(identity, StreamSelectionCodec.decode(encoded).single())
        assertEquals(emptyList<StreamSelectionIdentity>(), StreamSelectionCodec.decode("invalid"))
    }

    @Test
    fun `preferredAudioLanguage SUB prioritizes sub, jpn, softsub, hardsub and non-dub without hiding dub`() {
        val hosters = listOf(
            HosterVariants(0, "Dub Server", listOf(video("Ep 1 1080p English Dub", 1080))),
            HosterVariants(1, "Softsub Server", listOf(video("Ep 1 720p Softsub", 720))),
            HosterVariants(2, "JPN Server", listOf(video("Ep 1 1080p JPN", 1080))),
            HosterVariants(3, "Hardsub Server", listOf(video("Ep 1 480p Hardsub", 480))),
        )
        val built = StreamSelector.buildVariants(hosters, PreferredAudioLanguage.SUB)
        assertEquals(4, built.size)
        assertEquals(StreamGroup.JapaneseSub, built.first().group)
        assertEquals(StreamGroup.EnglishDub, built.last().group)

        val best = StreamSelector.pickBest(
            built,
            StreamLanguage.EnglishDub,
            StreamQuality.P1080,
            PreferredAudioLanguage.SUB,
        )
        assertEquals("Ep 1 1080p JPN", built[best].video.videoTitle)

        // When no explicit sub tag exists, non-dub unclassified beats dub-only.
        val fallbackHosters = listOf(
            HosterVariants(0, "Server A", listOf(video("Ep 1 1080p Dub", 1080))),
            HosterVariants(1, "Server B", listOf(video("Ep 1 1080p", 1080))),
        )
        val fallbackBuilt = StreamSelector.buildVariants(fallbackHosters, PreferredAudioLanguage.SUB)
        val fallbackBest = StreamSelector.pickBest(
            fallbackBuilt,
            StreamLanguage.EnglishDub,
            StreamQuality.P1080,
            PreferredAudioLanguage.SUB,
        )
        assertEquals("Ep 1 1080p", fallbackBuilt[fallbackBest].video.videoTitle)
    }

    @Test
    fun `preferredAudioLanguage DUB prioritizes dub, eng dub and dual audio without hiding sub`() {
        val hosters = listOf(
            HosterVariants(0, "Sub Server", listOf(video("Ep 1 1080p Sub", 1080))),
            HosterVariants(1, "Mirror", listOf(video("Ep 1 1080p Dual Audio", 1080))),
            HosterVariants(2, "Alt", listOf(video("Ep 1 720p Eng Dub", 720))),
        )
        val built = StreamSelector.buildVariants(hosters, PreferredAudioLanguage.DUB)
        assertEquals(3, built.size)
        assertEquals(StreamGroup.JapaneseSub, built.last().group)

        val best = StreamSelector.pickBest(
            built,
            StreamLanguage.JapaneseSub,
            StreamQuality.P1080,
            PreferredAudioLanguage.DUB,
        )
        assertEquals("Ep 1 1080p Dual Audio", built[best].video.videoTitle)

        val best720 = StreamSelector.pickBest(
            built,
            StreamLanguage.JapaneseSub,
            StreamQuality.P720,
            PreferredAudioLanguage.DUB,
        )
        assertEquals("Ep 1 720p Eng Dub", built[best720].video.videoTitle)
    }

    @Test
    fun `preferredAudioLanguage NO_PREFERENCE preserves existing recommendation behavior`() {
        val hosters = listOf(
            HosterVariants(0, "Sub Server", listOf(video("Ep 1 1080p Sub", 1080))),
            HosterVariants(1, "Dub Server", listOf(video("Ep 1 1080p Dub", 1080))),
        )
        val defaultBuilt = StreamSelector.buildVariants(hosters)
        val noPrefBuilt = StreamSelector.buildVariants(hosters, PreferredAudioLanguage.NO_PREFERENCE)
        assertEquals(defaultBuilt.map { it.video.videoTitle }, noPrefBuilt.map { it.video.videoTitle })

        val defaultBest = StreamSelector.pickBest(defaultBuilt, StreamLanguage.EnglishDub, StreamQuality.P1080)
        val noPrefBest = StreamSelector.pickBest(
            noPrefBuilt,
            StreamLanguage.EnglishDub,
            StreamQuality.P1080,
            PreferredAudioLanguage.NO_PREFERENCE,
        )
        assertEquals(defaultBest, noPrefBest)
    }
}
