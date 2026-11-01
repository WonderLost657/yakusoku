package eu.kanade.domain.items.episode.interactor

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.items.episode.model.Episode

class SoloLevelingSeasonMetadataTest {

    private val soloLevelingS1 = Anime.create().copy(
        id = 1001L,
        title = "Solo Leveling",
        url = "/watch/solo-leveling-0248",
        seasonNumber = 0.0,
    )

    private val soloLevelingS2 = Anime.create().copy(
        id = 1002L,
        title = "Solo Leveling Season 2 -Arise from the Shadow-",
        url = "/watch/solo-leveling-season-2-3eukp",
        seasonNumber = 2.0,
    )

    private fun ep(
        id: Long,
        url: String,
        number: Double,
        name: String = "Episode $number",
        memo: JsonObject = JsonObject(emptyMap()),
    ) = Episode.create().copy(
        id = id,
        animeId = soloLevelingS1.id,
        url = url,
        episodeNumber = number,
        name = name,
        memo = memo,
    )

    @Test
    fun `Solo Leveling Season 1 rejects Kitsu Season 2 episodes during reconciliation`() {
        val s1DbEpisodes = listOf(
            ep(1L, "https://animekaitv.to/watch/solo-leveling-0248/ep-1", 1.0, "Episode 1"),
            ep(2L, "https://animekaitv.to/watch/solo-leveling-0248/ep-2", 2.0, "Episode 2"),
        )

        // Incoming Kitsu episodes from Season 2
        val s2KitsuEpisodes = listOf(
            ep(
                id = 0L,
                url = "kitsu:episode:99901",
                number = 1.0,
                name = "You Aren't E-Rank, Are You?",
                memo = buildJsonObject {
                    put("kitsu_episode_id", JsonPrimitive("99901"))
                    put("season_number", JsonPrimitive(2))
                },
            ),
            ep(
                id = 0L,
                url = "kitsu:episode:99902",
                number = 2.0,
                name = "I Suppose You Aren't Aware",
                memo = buildJsonObject {
                    put("kitsu_episode_id", JsonPrimitive("99902"))
                    put("season_number", JsonPrimitive(2))
                },
            ),
        )

        val result = EpisodeReconciler.reconcile(
            dbEpisodes = s1DbEpisodes,
            sourceEpisodes = s2KitsuEpisodes,
            anime = soloLevelingS1,
        )

        // Must reject Season 2 episodes from mapping to Season 1 DB entries
        assertTrue(result.matches.isEmpty(), "Season 2 Kitsu episodes must not match Season 1 DB episodes")
    }

    @Test
    fun `Solo Leveling Season 1 successfully matches Season 1 Kitsu episodes`() {
        val s1DbEpisodes = listOf(
            ep(1L, "https://animekaitv.to/watch/solo-leveling-0248/ep-1", 1.0, "Episode 1"),
            ep(2L, "https://animekaitv.to/watch/solo-leveling-0248/ep-2", 2.0, "Episode 2"),
        )

        val s1KitsuEpisodes = listOf(
            ep(
                id = 0L,
                url = "kitsu:episode:88801",
                number = 1.0,
                name = "I'm Used to It",
                memo = buildJsonObject {
                    put("kitsu_episode_id", JsonPrimitive("88801"))
                    put("season_number", JsonPrimitive(1))
                },
            ),
            ep(
                id = 0L,
                url = "kitsu:episode:88802",
                number = 2.0,
                name = "If I Had One More Chance",
                memo = buildJsonObject {
                    put("kitsu_episode_id", JsonPrimitive("88802"))
                    put("season_number", JsonPrimitive(1))
                },
            ),
        )

        val result = EpisodeReconciler.reconcile(
            dbEpisodes = s1DbEpisodes,
            sourceEpisodes = s1KitsuEpisodes,
            anime = soloLevelingS1,
        )

        assertEquals(2, result.matches.size)
        assertEquals(1L, result.matches["kitsu:episode:88801"]?.id)
        assertEquals(2L, result.matches["kitsu:episode:88802"]?.id)
    }

    @Test
    fun `confirmedSeason correctly identifies Solo Leveling as Season 1`() {
        val ep = ep(1L, "https://animekaitv.to/watch/solo-leveling-0248/ep-1", 1.0)
        val season = EpisodeReconciler.confirmedSeason(ep, soloLevelingS1)
        assertEquals(1, season)
    }

    @Test
    fun `confirmedSeason correctly identifies Solo Leveling Season 2 as Season 2`() {
        val ep = ep(1L, "https://animekaitv.to/watch/solo-leveling-season-2-3eukp/ep-1", 1.0)
        val season = EpisodeReconciler.confirmedSeason(ep, soloLevelingS2)
        assertEquals(2, season)
    }
}
