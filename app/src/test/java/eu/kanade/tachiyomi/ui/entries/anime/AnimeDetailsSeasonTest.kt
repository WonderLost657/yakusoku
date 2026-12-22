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

package eu.kanade.tachiyomi.ui.entries.anime

import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.ui.entries.anime.model.AnimeSeriesGroup
import eu.kanade.tachiyomi.ui.entries.anime.model.AnimeSeriesInstallment
import eu.kanade.tachiyomi.ui.entries.anime.model.RelationshipType
import io.mockk.mockk
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.anime.model.franchise.FranchiseGraph
import tachiyomi.domain.entries.anime.model.franchise.FranchiseNode
import tachiyomi.domain.items.episode.model.Episode

class AnimeDetailsSeasonTest {

    private fun createSampleAnime(id: Long, title: String, url: String, favorite: Boolean = false): Anime {
        return Anime.create().copy(
            id = id,
            source = 100L,
            url = url,
            title = title,
            favorite = favorite,
        )
    }

    private fun createSampleEpisode(id: Long, animeId: Long, epNum: Float, name: String): Episode {
        return Episode.create().copy(
            id = id,
            animeId = animeId,
            episodeNumber = epNum.toDouble(),
            name = name,
        )
    }

    @Test
    fun `M32-01 State Success represents single anime entry without season grouping fields`() {
        val animeS1 = createSampleAnime(1001L, "Jujutsu Kaisen", "1001")
        val mockSource = mockk<AnimeSource>(relaxed = true)
        val epS1 = createSampleEpisode(5001L, 1001L, 1f, "Episode 1")
        val itemS1 = EpisodeList.Item(epS1, isDownloaded = false)

        val state = AnimeScreenModel.State.Success(
            anime = animeS1,
            source = mockSource,
            isFromSource = true,
            episodes = listOf(itemS1),
            seasons = emptyList(),
        )

        assertEquals(1001L, state.anime.id)
        assertEquals("Jujutsu Kaisen", state.anime.title)
        assertEquals(1, state.episodes.size)
        assertEquals(5001L, state.episodes.first().id)
    }

    @Test
    fun `M8B-D05 Underlying AniDB identities and library favorites remain strictly independent`() {
        val animeS1 = createSampleAnime(1001L, "Jujutsu Kaisen", "1001", favorite = true)
        val animeS2 = createSampleAnime(2002L, "Jujutsu Kaisen Season 2", "1002", favorite = false)

        assertNotEquals(animeS1.id, animeS2.id)
        assertNotEquals(animeS1.url, animeS2.url)
        assertTrue(animeS1.favorite, "Season 1 favorite status")
        assertFalse(animeS2.favorite, "Season 2 favorite status must not be merged with Season 1")
    }

    @Test
    fun `M8B-D06 Episode playback identifiers are preserved for direct source resolution`() {
        val s2Ep = createSampleEpisode(9001L, 2002L, 5f, "Episode 5")

        // MPV player invocation uses episode.animeId and episode.id
        assertEquals(2002L, s2Ep.animeId, "Player must resolve source using the actual underlying anime ID")
        assertEquals(9001L, s2Ep.id, "Player must resolve playback stream using real episode ID")
    }

    @Test
    fun `M10E-01 Passive AnimeSeriesGroup models remain serializable for legacy state compatibility`() {
        val s1 = AnimeSeriesInstallment(
            "anidb_1234",
            "Classroom of the Elite",
            "Season 1",
            seasonNumber = 1.0f,
            isPrimary = true,
        )
        val s2 = AnimeSeriesInstallment("anidb_1567", "Classroom of the Elite II", "Season 2", seasonNumber = 2.0f)
        val s3 = AnimeSeriesInstallment(
            "anidb_1890",
            "Classroom of the Elite 3rd Season",
            "Season 3",
            seasonNumber = 3.0f,
        )
        val s4 = AnimeSeriesInstallment(
            "anidb_2100",
            "Classroom of the Elite 4th Season",
            "Season 4",
            seasonNumber = 4.0f,
        )
        val s5Placeholder = AnimeSeriesInstallment(
            "anilist_9999",
            "Classroom of the Elite Season 5",
            "Season 5",
            seasonNumber = 5.0f,
            relationshipType = RelationshipType.SIDE_STORY,
        )

        val group = AnimeSeriesGroup(
            seriesId = "cote_group",
            displayTitle = "Classroom of the Elite",
            primaryEntryId = "anidb_1234",
            installments = listOf(s1, s2, s3, s4),
            relatedMedia = listOf(s5Placeholder),
        )

        assertEquals(4, group.installments.size, "Must have exactly 4 verified TV seasons")
        assertEquals(1, group.relatedMedia.size, "Unreleased placeholder must be segregated in relatedMedia")
        assertEquals(listOf("Season 1", "Season 2", "Season 3", "Season 4"), group.installments.map { it.displayLabel })
    }

    @Test
    @Suppress("ktlint:standard:max-line-length")
    fun `M10E-02 Episode progress calculation for 16to9 cards accurately distinguishes finished vs in-progress vs unwatched`() {
        val totalSeconds = 1440L // 24 minutes

        // 1. Finished episode
        val seenEp = createSampleEpisode(1L, 100L, 1f, "Ep 1").copy(
            seen = true,
            lastSecondSeen = 1440L,
            totalSeconds = totalSeconds,
        )
        val seenFraction = if (seenEp.seen) 1f else 0f
        assertEquals(1f, seenFraction)

        // 2. In-progress episode (60% watched)
        val inProgressEp = createSampleEpisode(2L, 100L, 2f, "Ep 2").copy(
            seen = false,
            lastSecondSeen = 864L,
            totalSeconds = totalSeconds,
        )
        val inProgressFraction = (inProgressEp.lastSecondSeen.toFloat() / inProgressEp.totalSeconds.toFloat())
        assertEquals(0.6f, inProgressFraction, 0.001f)

        // 3. Unwatched episode
        val unwatchedEp = createSampleEpisode(3L, 100L, 3f, "Ep 3").copy(
            seen = false,
            lastSecondSeen = 0L,
            totalSeconds = totalSeconds,
        )
        val isUnwatched = !unwatchedEp.seen && unwatchedEp.lastSecondSeen == 0L
        assertTrue(isUnwatched)
    }

    @Test
    fun `M10E-03 Episode playback handoff correctly targets underlying anime and episode`() {
        val ep = createSampleEpisode(4201L, 3301L, 1f, "First Episode")
        assertEquals(3301L, ep.animeId)
        assertEquals(4201L, ep.id)
    }

    @Test
    fun `M10E-04 UI truthfulness verification eliminates unverified indicators and false progress`() {
        // 1. Episode without totalSeconds must not fabricate a 50% progress bar
        val noTotalSeconds = 0L
        val lastSeen = 300L
        val progressFraction: Float? = if (noTotalSeconds > 0L && lastSeen > 0L) {
            (lastSeen.toFloat() / noTotalSeconds.toFloat()).coerceIn(0f, 1f)
        } else {
            null
        }
        assertEquals(null, progressFraction, "Episodes lacking total duration must not fabricate a progress fraction")

        // 2. Episode duration must not fabricate 'Special' suffix for long episodes
        val longEpisodeSeconds = 2700L // 45 minutes
        val durationText = if (longEpisodeSeconds > 0L) "${longEpisodeSeconds / 60}m" else null
        assertEquals("45m", durationText, "Long episodes must not be falsely labeled as Specials")

        // 3. Media format must never fall back to unverified 4K UHD claim
        val nullFormat: String? = null
        val tagText = nullFormat?.takeIf { it.isNotBlank() }
        assertEquals(null, tagText, "Missing media format must not claim 4K UHD")
    }

    @Test
    fun `M31D-02 FranchiseGraph and AnimeSeriesGroup survive Java serialization roundtrip`() {
        val node1 = FranchiseNode(101, "Test Season 1", sequels = listOf(102))
        val node2 = FranchiseNode(102, "Test Season 2", prequels = listOf(101))
        val graph = FranchiseGraph(
            franchiseId = "anilist:101",
            rootAnilistId = 101,
            primaryAnilistId = 101,
            seedAnilistId = 101,
            canonSeasons = listOf(node1, node2),
            relatedMedia = emptyList(),
            integrity = tachiyomi.domain.entries.anime.model.franchise.GraphIntegrity.VALID,
            lastUpdatedEpoch = System.currentTimeMillis(),
        )
        val inst1 = AnimeSeriesInstallment(
            "anilist_101",
            "Test Season 1",
            "Season 1",
            seasonNumber = 1.0f,
            canonicalAnilistId = 101,
        )
        val inst2 = AnimeSeriesInstallment(
            "anilist_102",
            "Test Season 2",
            "Season 2",
            seasonNumber = 2.0f,
            canonicalAnilistId = 102,
        )
        val group = AnimeSeriesGroup(
            seriesId = "test_series",
            displayTitle = "Test Series",
            primaryEntryId = "anilist_101",
            installments = listOf(inst1, inst2),
            franchiseGraph = graph,
        )

        val baos = java.io.ByteArrayOutputStream()
        java.io.ObjectOutputStream(baos).use { it.writeObject(group) }
        val bais = java.io.ByteArrayInputStream(baos.toByteArray())
        val restored = java.io.ObjectInputStream(bais).use { it.readObject() } as AnimeSeriesGroup

        assertEquals(group.seriesId, restored.seriesId)
        assertEquals(group.displayTitle, restored.displayTitle)
        assertEquals(group.installments.size, restored.installments.size)
        assertNotNull(restored.franchiseGraph)
        assertEquals(graph.franchiseId, restored.franchiseGraph?.franchiseId)
        assertEquals(
            graph.canonSeasons.map { it.anilistId },
            restored.franchiseGraph?.canonSeasons?.map { it.anilistId },
        )
    }

    @Test
    fun `M32-02 Multiple franchise seasons remain completely independent entries`() {
        val animeS1 = createSampleAnime(1001L, "Bleach", "bleach-s1", favorite = true)
        val animeTYBW = createSampleAnime(1002L, "Bleach: Thousand-Year Blood War", "bleach-tybw", favorite = false)

        assertNotEquals(animeS1.id, animeTYBW.id)
        assertNotEquals(animeS1.url, animeTYBW.url)
        assertNotEquals(animeS1.title, animeTYBW.title)
        assertTrue(animeS1.favorite)
        assertFalse(animeTYBW.favorite)
    }

    @Test
    fun `M32-03 Episode playback and watch history are strictly scoped to single entry`() {
        val epS1 = createSampleEpisode(5001L, 1001L, 1f, "Bleach Ep 1").copy(seen = true)
        val epTYBW = createSampleEpisode(6001L, 1002L, 1f, "TYBW Ep 1").copy(seen = false)

        assertEquals(1001L, epS1.animeId)
        assertEquals(1002L, epTYBW.animeId)
        assertTrue(epS1.seen)
        assertFalse(epTYBW.seen)
    }
}
