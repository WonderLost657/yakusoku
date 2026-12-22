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

class EpisodeReconcilerTest {

    private val baseAnime = Anime.create().copy(
        id = 1L,
        title = "Attack on Titan",
        url = "/anime/9541",
        seasonNumber = 1.0,
    )

    private fun ep(
        id: Long,
        url: String,
        number: Double,
        name: String = "Episode $number",
        memo: JsonObject = JsonObject(emptyMap()),
        seen: Boolean = false,
        bookmark: Boolean = false,
        lastSecondSeen: Long = 0L,
    ) = Episode.create().copy(
        id = id,
        animeId = baseAnime.id,
        url = url,
        episodeNumber = number,
        name = name,
        memo = memo,
        seen = seen,
        bookmark = bookmark,
        lastSecondSeen = lastSecondSeen,
    )

    @Test
    fun `Tier 1 - exact Kitsu episode ID matches from URL or memo`() {
        val legacyDbWithKitsuMemo = ep(
            id = 10L,
            url = "/legacy/ep1",
            number = 1.0,
            memo = buildJsonObject { put("kitsu_episode_id", JsonPrimitive("998877")) },
            seen = true,
        )
        val incomingKitsuEp = ep(
            id = -1L,
            url = "kitsu:episode:998877",
            number = 1.0,
        )

        val result = EpisodeReconciler.reconcile(
            dbEpisodes = listOf(legacyDbWithKitsuMemo),
            sourceEpisodes = listOf(incomingKitsuEp),
            anime = baseAnime,
        )

        assertEquals(1, result.matches.size)
        assertEquals(10L, result.matches[incomingKitsuEp.url]?.id)
    }

    @Test
    fun `Tier 2 - exact stable provider identity stored in memo matches`() {
        val dbEp = ep(
            id = 20L,
            url = "/legacy/anidb/123",
            number = 1.0,
            memo = buildJsonObject { put("anidb.episode_id", JsonPrimitive("ep_456")) },
            lastSecondSeen = 500L,
        )
        val srcEp = ep(
            id = -1L,
            url = "kitsu:episode:5555",
            number = 1.0,
            memo = buildJsonObject { put("anidb.episode_id", JsonPrimitive("ep_456")) },
        )

        val result = EpisodeReconciler.reconcile(
            dbEpisodes = listOf(dbEp),
            sourceEpisodes = listOf(srcEp),
            anime = baseAnime,
        )

        assertEquals(1, result.matches.size)
        assertEquals(20L, result.matches[srcEp.url]?.id)
    }

    @Test
    fun `Tier 3 - confirmed season and episode number matches correctly across seasons`() {
        // Season 2 Anime
        val s2Anime = baseAnime.copy(seasonNumber = 2.0)

        val s2Ep1Db = ep(
            id = 31L,
            url = "/legacy/s2/ep1",
            number = 1.0,
            memo = buildJsonObject { put("season_number", JsonPrimitive(2)) },
            seen = true,
        )
        val s1Ep1Src = ep(
            id = -1L,
            url = "kitsu:episode:1001",
            number = 1.0,
            memo = buildJsonObject {
                put("season_number", JsonPrimitive(1))
                put("relative_number", JsonPrimitive(1))
            },
        )
        val s2Ep1Src = ep(
            id = -1L,
            url = "kitsu:episode:2001",
            number = 26.0,
            memo = buildJsonObject {
                put("season_number", JsonPrimitive(2))
                put("relative_number", JsonPrimitive(1))
            },
        )

        val result = EpisodeReconciler.reconcile(
            dbEpisodes = listOf(s2Ep1Db),
            sourceEpisodes = listOf(s1Ep1Src, s2Ep1Src),
            anime = s2Anime,
        )

        // Must match s2Ep1Src (season 2), NEVER s1Ep1Src (season 1)!
        assertEquals(1, result.matches.size)
        assertEquals(31L, result.matches[s2Ep1Src.url]?.id)
        assertNull(result.matches[s1Ep1Src.url])
    }

    @Test
    fun `Tier 3 - rejects cross-season match when season numbers conflict`() {
        val s1Anime = baseAnime.copy(seasonNumber = 1.0)
        val s1DbEp =
            ep(
                id = 41L,
                url = "/legacy/s1/ep1",
                number = 1.0,
                memo = buildJsonObject {
                    put("season_number", JsonPrimitive(1))
                },
            )
        val s2SrcEp =
            ep(
                id = -1L,
                url = "kitsu:episode:2001",
                number = 1.0,
                memo = buildJsonObject {
                    put("season_number", JsonPrimitive(2))
                },
            )

        val result = EpisodeReconciler.reconcile(
            dbEpisodes = listOf(s1DbEp),
            sourceEpisodes = listOf(s2SrcEp),
            anime = s1Anime,
        )

        // Different seasons: no match allowed
        assertTrue(result.matches.isEmpty())
    }

    @Test
    fun `Tier 4 - fractional episode numbers match precisely`() {
        val dbEp = ep(id = 51L, url = "/legacy/ep12.5", number = 12.5, seen = true)
        val srcEp = ep(id = -1L, url = "kitsu:episode:125", number = 12.5)

        val result = EpisodeReconciler.reconcile(
            dbEpisodes = listOf(dbEp),
            sourceEpisodes = listOf(srcEp),
            anime = baseAnime,
        )

        assertEquals(1, result.matches.size)
        assertEquals(51L, result.matches[srcEp.url]?.id)
    }

    @Test
    fun `Tier 4 - duplicate episode numbers in DB are rejected as ambiguous`() {
        val dbEp1 = ep(id = 61L, url = "/legacy/1a", number = 1.0, seen = true)
        val dbEp2 = ep(id = 62L, url = "/legacy/1b", number = 1.0)
        val srcEp = ep(id = -1L, url = "kitsu:episode:1", number = 1.0)

        val result = EpisodeReconciler.reconcile(
            dbEpisodes = listOf(dbEp1, dbEp2),
            sourceEpisodes = listOf(srcEp),
            anime = baseAnime,
        )

        assertTrue(result.matches.isEmpty())
        assertTrue(result.ambiguousSourceUrls.contains(srcEp.url))
    }

    @Test
    fun `Tier 4 - duplicate episode numbers in remote are rejected as ambiguous`() {
        val dbEp = ep(id = 71L, url = "/legacy/1", number = 1.0, seen = true)
        val srcEp1 = ep(id = -1L, url = "kitsu:episode:1a", number = 1.0)
        val srcEp2 = ep(id = -1L, url = "kitsu:episode:1b", number = 1.0)

        val result = EpisodeReconciler.reconcile(
            dbEpisodes = listOf(dbEp),
            sourceEpisodes = listOf(srcEp1, srcEp2),
            anime = baseAnime,
        )

        assertTrue(result.matches.isEmpty())
        assertTrue(result.ambiguousSourceUrls.contains(srcEp1.url))
        assertTrue(result.ambiguousSourceUrls.contains(srcEp2.url))
    }

    @Test
    fun `Tier 4 - unnumbered specials and OVAs with negative numbers are not matched by number`() {
        val dbSpecial = ep(id = 81L, url = "/legacy/special", number = -1.0, name = "Special 1", seen = true)
        val srcSpecial = ep(id = -1L, url = "kitsu:episode:sp1", number = -1.0, name = "Special 1")

        val result = EpisodeReconciler.reconcile(
            dbEpisodes = listOf(dbSpecial, ep(id = 82L, url = "/legacy/ep1", number = 1.0)),
            sourceEpisodes = listOf(srcSpecial, ep(id = -1L, url = "kitsu:episode:ep1", number = 1.0)),
            anime = baseAnime,
        )

        // Regular ep 1 matches, special remains unmatched to avoid false positive
        assertEquals(1, result.matches.size)
        assertEquals(82L, result.matches["kitsu:episode:ep1"]?.id)
        assertNull(result.matches["kitsu:episode:sp1"])
    }

    @Test
    fun `Movie and single entry anime matches unambiguously`() {
        val movieAnime = baseAnime.copy(title = "Your Name", seasonNumber = 0.0)
        val dbMovie = ep(id = 91L, url = "/legacy/movie", number = 1.0, name = "Your Name", seen = true)
        val srcMovie = ep(id = -1L, url = "kitsu:episode:movie1", number = 1.0, name = "Your Name (Movie)")

        val result = EpisodeReconciler.reconcile(
            dbEpisodes = listOf(dbMovie),
            sourceEpisodes = listOf(srcMovie),
            anime = movieAnime,
        )

        assertEquals(1, result.matches.size)
        assertEquals(91L, result.matches[srcMovie.url]?.id)
    }

    @Test
    fun `Missing season metadata handles graceful fallback`() {
        val unseasonedAnime = baseAnime.copy(seasonNumber = 0.0)
        val dbEp = ep(id = 101L, url = "/legacy/ep1", number = 1.0, seen = true)
        val srcEp = ep(id = -1L, url = "kitsu:episode:1", number = 1.0)

        val result = EpisodeReconciler.reconcile(
            dbEpisodes = listOf(dbEp),
            sourceEpisodes = listOf(srcEp),
            anime = unseasonedAnime,
        )

        assertEquals(1, result.matches.size)
        assertEquals(101L, result.matches[srcEp.url]?.id)
    }

    @Test
    fun `confirmedSeason correctly resolves Season 3 Part 2 to Season 3, not Season 2`() {
        val s3p2Anime = baseAnime.copy(title = "Attack on Titan Season 3 Part 2", seasonNumber = 0.0)
        val s3p2OrdinalAnime = baseAnime.copy(title = "Attack on Titan 3rd Season Part 2", seasonNumber = 0.0)
        val dummyEp = ep(id = 1L, url = "/ep1", number = 1.0)

        assertEquals(3, EpisodeReconciler.confirmedSeason(dummyEp, s3p2Anime))
        assertEquals(3, EpisodeReconciler.confirmedSeason(dummyEp, s3p2OrdinalAnime))
    }

    @Test
    fun `confirmedSeason correctly identifies Season 5 and higher`() {
        val s5Anime = baseAnime.copy(title = "Kingdom 5th Season", seasonNumber = 0.0)
        val s7Anime = baseAnime.copy(title = "My Hero Academia Season 7", seasonNumber = 0.0)
        val dummyEp = ep(id = 1L, url = "/ep1", number = 1.0)

        assertEquals(5, EpisodeReconciler.confirmedSeason(dummyEp, s5Anime))
        assertEquals(7, EpisodeReconciler.confirmedSeason(dummyEp, s7Anime))
    }

    @Test
    fun `confirmedSeason returns null for unnumbered sequels and arc installments`() {
        val unnumberedSequel = baseAnime.copy(title = "Jujutsu Kaisen: Shibuya Incident", seasonNumber = 0.0)
        val movieArc = baseAnime.copy(title = "Demon Slayer: Mugen Train Arc", seasonNumber = 0.0)
        val dummyEp = ep(id = 1L, url = "/ep1", number = 1.0)

        assertNull(EpisodeReconciler.confirmedSeason(dummyEp, unnumberedSequel))
        assertNull(EpisodeReconciler.confirmedSeason(dummyEp, movieArc))
    }

    @Test
    fun `confirmedSeason returns null for titles with conflicting season tokens`() {
        val conflictingAnime = baseAnime.copy(title = "Attack on Titan Season 2 vs Season 3", seasonNumber = 0.0)
        val dummyEp = ep(id = 1L, url = "/ep1", number = 1.0)

        assertNull(EpisodeReconciler.confirmedSeason(dummyEp, conflictingAnime))
    }
}
