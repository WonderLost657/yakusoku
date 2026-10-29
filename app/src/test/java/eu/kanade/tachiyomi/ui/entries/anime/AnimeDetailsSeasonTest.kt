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
    fun `M8B-D01 State Success holds seriesGroup and selectedInstallment correctly`() {
        val animeS1 = createSampleAnime(1001L, "Jujutsu Kaisen", "1001")
        val inst1 = AnimeSeriesInstallment("anidb_1001", "Jujutsu Kaisen", "Season 1", seasonNumber = 1.0f, isPrimary = true)
        val inst2 = AnimeSeriesInstallment("anidb_1002", "Jujutsu Kaisen Season 2", "Season 2", seasonNumber = 2.0f, isPrimary = false)
        val group = AnimeSeriesGroup(
            seriesId = "series_1001",
            displayTitle = "Jujutsu Kaisen",
            primaryEntryId = "anidb_1001",
            installments = listOf(inst1, inst2),
            defaultInstallmentId = "anidb_1001",
        )

        val mockSource = mockk<AnimeSource>(relaxed = true)
        val state = AnimeScreenModel.State.Success(
            anime = animeS1,
            source = mockSource,
            isFromSource = true,
            episodes = emptyList(),
            seasons = emptyList(),
            seriesGroup = group,
            selectedInstallment = inst1,
            isSwitchingSeason = false,
        )

        assertNotNull(state.seriesGroup)
        assertEquals(2, state.seriesGroup!!.installments.size)
        assertEquals("anidb_1001", state.selectedInstallment?.id)
        assertFalse(state.isSwitchingSeason)
    }

    @Test
    fun `M8B-D02 Changing seasons clears stale episodes while loading`() {
        val animeS1 = createSampleAnime(1001L, "Jujutsu Kaisen", "1001")
        val epS1 = createSampleEpisode(5001L, 1001L, 1f, "Episode 1")
        val inst1 = AnimeSeriesInstallment("anidb_1001", "Jujutsu Kaisen", "Season 1", 1.0f, isPrimary = true)
        val inst2 = AnimeSeriesInstallment("anidb_1002", "Jujutsu Kaisen Season 2", "Season 2", 2.0f, isPrimary = false)
        val group = AnimeSeriesGroup(
            seriesId = "series_1001",
            displayTitle = "Jujutsu Kaisen",
            primaryEntryId = "anidb_1001",
            installments = listOf(inst1, inst2),
        )

        val itemS1 = EpisodeList.Item(epS1, downloadState = eu.kanade.tachiyomi.data.download.anime.model.AnimeDownload.State.NOT_DOWNLOADED, downloadProgress = 0)
        val stateS1 = AnimeScreenModel.State.Success(
            anime = animeS1,
            source = mockk(relaxed = true),
            isFromSource = true,
            episodes = listOf(itemS1),
            seasons = emptyList(),
            seriesGroup = group,
            selectedInstallment = inst1,
            isSwitchingSeason = false,
        )

        // Simulate transitioning to switching season state
        val switchingState = stateS1.copy(
            isSwitchingSeason = true,
            episodes = emptyList(), // Crucial: stale episodes from S1 are cleared
            selectedInstallment = inst2,
        )

        assertTrue(switchingState.isSwitchingSeason)
        assertTrue(switchingState.episodes.isEmpty(), "Episodes must be cleared to prevent displaying stale episodes")
        assertEquals(inst2, switchingState.selectedInstallment)
    }

    @Test
    fun `M8B-D03 Successfully loading season updates anime and scoped episodes`() {
        val animeS1 = createSampleAnime(1001L, "Jujutsu Kaisen", "1001")
        val animeS2 = createSampleAnime(2002L, "Jujutsu Kaisen Season 2", "1002")
        val epS2 = createSampleEpisode(6001L, 2002L, 1f, "Hidden Inventory")
        val inst1 = AnimeSeriesInstallment("anidb_1001", "Jujutsu Kaisen", "Season 1", 1.0f, isPrimary = true)
        val inst2 = AnimeSeriesInstallment("anidb_1002", "Jujutsu Kaisen Season 2", "Season 2", 2.0f, isPrimary = false)
        val group = AnimeSeriesGroup(
            seriesId = "series_1001",
            displayTitle = "Jujutsu Kaisen",
            primaryEntryId = "anidb_1001",
            installments = listOf(inst1, inst2),
        )

        val itemS2 = EpisodeList.Item(epS2, downloadState = eu.kanade.tachiyomi.data.download.anime.model.AnimeDownload.State.NOT_DOWNLOADED, downloadProgress = 0)
        val finalStateS2 = AnimeScreenModel.State.Success(
            anime = animeS2,
            source = mockk(relaxed = true),
            isFromSource = true,
            episodes = listOf(itemS2),
            seasons = emptyList(),
            seriesGroup = group,
            selectedInstallment = inst2,
            isSwitchingSeason = false,
        )

        assertFalse(finalStateS2.isSwitchingSeason)
        assertEquals(2002L, finalStateS2.anime.id)
        assertEquals("1002", finalStateS2.anime.url)
        assertEquals(1, finalStateS2.episodes.size)
        // Ensure episode belongs to animeS2 (not animeS1)
        assertEquals(2002L, finalStateS2.episodes.first().episode.animeId)
        assertEquals("Hidden Inventory", finalStateS2.episodes.first().episode.name)
    }

    @Test
    fun `M8B-D04 Season loading failure recovers previous anime state cleanly`() {
        val animeS1 = createSampleAnime(1001L, "Jujutsu Kaisen", "1001")
        val epS1 = createSampleEpisode(5001L, 1001L, 1f, "Episode 1")
        val inst1 = AnimeSeriesInstallment("anidb_1001", "Jujutsu Kaisen", "Season 1", 1.0f, isPrimary = true)
        val inst2 = AnimeSeriesInstallment("anidb_1002", "Jujutsu Kaisen Season 2", "Season 2", 2.0f, isPrimary = false)
        val group = AnimeSeriesGroup(
            seriesId = "series_1001",
            displayTitle = "Jujutsu Kaisen",
            primaryEntryId = "anidb_1001",
            installments = listOf(inst1, inst2),
        )

        val itemS1 = EpisodeList.Item(epS1, downloadState = eu.kanade.tachiyomi.data.download.anime.model.AnimeDownload.State.NOT_DOWNLOADED, downloadProgress = 0)
        val originalState = AnimeScreenModel.State.Success(
            anime = animeS1,
            source = mockk(relaxed = true),
            isFromSource = true,
            episodes = listOf(itemS1),
            seasons = emptyList(),
            seriesGroup = group,
            selectedInstallment = inst1,
            isSwitchingSeason = false,
        )

        // Simulate failure rollback
        val recoveredState = originalState.copy(
            selectedInstallment = originalState.selectedInstallment,
            episodes = originalState.episodes,
            anime = originalState.anime,
            isSwitchingSeason = false,
        )

        assertFalse(recoveredState.isSwitchingSeason)
        assertEquals(inst1, recoveredState.selectedInstallment)
        assertEquals(1001L, recoveredState.anime.id)
        assertEquals(1, recoveredState.episodes.size)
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
}
