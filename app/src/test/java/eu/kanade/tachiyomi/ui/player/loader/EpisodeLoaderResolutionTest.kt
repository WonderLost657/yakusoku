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

package eu.kanade.tachiyomi.ui.player.loader

import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.anime.model.franchise.CachedCatalogLayout
import tachiyomi.domain.entries.anime.model.franchise.CatalogLayout
import tachiyomi.domain.entries.anime.model.franchise.FranchiseGraph
import tachiyomi.domain.entries.anime.model.franchise.FranchiseNode
import tachiyomi.domain.entries.anime.model.franchise.GraphIntegrity
import tachiyomi.domain.entries.anime.model.franchise.withCachedCatalogLayout
import tachiyomi.domain.entries.anime.model.franchise.withFranchiseGraph
import tachiyomi.domain.entries.anime.model.withAnilistId
import tachiyomi.domain.items.episode.model.Episode

class EpisodeLoaderResolutionTest {

    private fun episode(id: Long, url: String, number: Double, name: String = "Episode $number") =
        Episode.create().copy(
            id = id,
            animeId = 1L,
            url = url,
            name = name,
            episodeNumber = number,
        )

    private fun node(
        id: Int,
        title: String,
        episodes: Int?,
        prequels: List<Int> = emptyList(),
        sequels: List<Int> = emptyList(),
    ) = FranchiseNode(
        anilistId = id,
        title = title,
        episodes = episodes,
        prequels = prequels,
        sequels = sequels,
    )

    private fun buildGraph(
        canon: List<FranchiseNode>,
        related: List<FranchiseNode> = emptyList(),
        integrity: GraphIntegrity = GraphIntegrity.VALID,
    ) = FranchiseGraph(
        franchiseId = "test-franchise",
        rootAnilistId = canon.firstOrNull()?.anilistId,
        primaryAnilistId = canon.firstOrNull()?.anilistId ?: 1,
        canonSeasons = canon,
        relatedMedia = related,
        integrity = integrity,
        lastUpdatedEpoch = System.currentTimeMillis(),
    )

    @Test
    fun `1 Continuous Part 2 resolves Ep 1 with offset 12 to provider episode 13`() = runBlocking {
        val s1 = node(101, "Frieren Part 1", 12, sequels = listOf(102))
        val s2 = node(102, "Frieren Part 2", 12, prequels = listOf(101))
        val graph = buildGraph(listOf(s1, s2))

        val anime = Anime.create().copy(
            id = 1L,
            url = "provider-frieren-p2",
            title = "Frieren Part 2",
        ).withAnilistId(102).withFranchiseGraph(graph)

        val localEpisodes = (13..24).map { i ->
            episode(i.toLong(), "provider-ep-$i", i.toDouble())
        }

        val clickedEpisode = episode(1L, "clicked-ep-1", 1.0)

        val resolved = EpisodeLoader.resolvePlaybackEpisodeInternal(
            episode = clickedEpisode,
            anime = anime,
            sourceId = "12345",
            localEpisodes = localEpisodes,
        )

        assertEquals("provider-ep-13", resolved.url)
        assertEquals(13.0, resolved.episodeNumber)
    }

    @Test
    fun `2 Merged Season 2 resolves Ep 1 with offset 24 to provider episode 25`() = runBlocking {
        val s1 = node(201, "Attack on Titan Season 1", 24, sequels = listOf(202))
        val s2 = node(202, "Attack on Titan Season 2", 12, prequels = listOf(201))
        val graph = buildGraph(listOf(s1, s2))

        val anime = Anime.create().copy(
            id = 1L,
            url = "provider-aot-s2",
            title = "Attack on Titan Seasons 1-2",
        ).withAnilistId(202).withFranchiseGraph(graph)

        val localEpisodes = (25..36).map { i ->
            episode(i.toLong(), "provider-ep-$i", i.toDouble())
        }

        val clickedEpisode = episode(1L, "clicked-ep-1", 1.0)

        val resolved = EpisodeLoader.resolvePlaybackEpisodeInternal(
            episode = clickedEpisode,
            anime = anime,
            sourceId = "12345",
            localEpisodes = localEpisodes,
        )

        assertEquals("provider-ep-25", resolved.url)
        assertEquals(25.0, resolved.episodeNumber)
    }

    @Test
    fun `3 Merged Season 3 resolves Ep 1 with cumulative offset 36 to provider episode 37`() = runBlocking {
        val s1 = node(301, "Anime Season 1", 24, sequels = listOf(302))
        val s2 = node(302, "Anime Season 2", 12, prequels = listOf(301), sequels = listOf(303))
        val s3 = node(303, "Anime Season 3", 12, prequels = listOf(302))
        val graph = buildGraph(listOf(s1, s2, s3))

        val anime = Anime.create().copy(
            id = 1L,
            url = "provider-s3",
            title = "Anime Seasons 1-3",
        ).withAnilistId(303).withFranchiseGraph(graph)

        val localEpisodes = (37..48).map { i ->
            episode(i.toLong(), "provider-ep-$i", i.toDouble())
        }

        val clickedEpisode = episode(1L, "clicked-ep-1", 1.0)

        val resolved = EpisodeLoader.resolvePlaybackEpisodeInternal(
            episode = clickedEpisode,
            anime = anime,
            sourceId = "12345",
            localEpisodes = localEpisodes,
        )

        assertEquals("provider-ep-37", resolved.url)
        assertEquals(37.0, resolved.episodeNumber)
    }

    @Test
    fun `4 Absolute root resolves Ep 1 with franchise offset 37 to provider episode 38`() = runBlocking {
        val s1 = node(401, "Franchise", 25, sequels = listOf(402))
        val s2 = node(402, "Franchise Season 2", 12, prequels = listOf(401), sequels = listOf(403))
        val s3 = node(403, "Franchise Season 3", 12, prequels = listOf(402))
        val graph = buildGraph(listOf(s1, s2, s3))

        val anime = Anime.create().copy(
            id = 1L,
            url = "provider-franchise-all",
            title = "Franchise",
        ).withAnilistId(403).withFranchiseGraph(graph)

        val localEpisodes = (38..49).map { i ->
            episode(i.toLong(), "provider-ep-$i", i.toDouble())
        }

        val clickedEpisode = episode(1L, "clicked-ep-1", 1.0)

        val resolved = EpisodeLoader.resolvePlaybackEpisodeInternal(
            episode = clickedEpisode,
            anime = anime,
            sourceId = "12345",
            localEpisodes = localEpisodes,
        )

        assertEquals("provider-ep-38", resolved.url)
        assertEquals(38.0, resolved.episodeNumber)
    }

    @Test
    fun `5 Missing local episode safely falls back to clicked episode`() = runBlocking {
        val s1 = node(501, "Anime Part 1", 12, sequels = listOf(502))
        val s2 = node(502, "Anime Part 2", 12, prequels = listOf(501))
        val graph = buildGraph(listOf(s1, s2))

        val anime = Anime.create().copy(
            id = 1L,
            url = "provider-anime-p2",
            title = "Anime Part 2",
        ).withAnilistId(502).withFranchiseGraph(graph)

        // Local episodes only has ep 14..24; ep 13 is missing from local DB
        val localEpisodes = (14..24).map { i ->
            episode(i.toLong(), "provider-ep-$i", i.toDouble())
        }

        val clickedEpisode = episode(1L, "clicked-ep-1", 1.0)

        val resolved = EpisodeLoader.resolvePlaybackEpisodeInternal(
            episode = clickedEpisode,
            anime = anime,
            sourceId = "12345",
            localEpisodes = localEpisodes,
        )

        // Safe fallback to the clicked episode
        assertEquals(clickedEpisode.url, resolved.url)
        assertEquals(clickedEpisode.episodeNumber, resolved.episodeNumber)
    }

    @Test
    fun `6 Ambiguous resolution safely falls back to clicked episode`() = runBlocking {
        val s1 = node(601, "Ambiguous Anime", 24)
        val graph = buildGraph(listOf(s1))

        val anime = Anime.create().copy(
            id = 1L,
            url = "ambiguous-entry",
            title = "Ambiguous Anime",
        ).withAnilistId(601).withFranchiseGraph(graph)

        // Ambiguous candidate episodes with duplicate numbers
        val localEpisodes = listOf(
            episode(1L, "ep-1a", 1.0),
            episode(2L, "ep-1b", 1.0),
        )

        val clickedEpisode = episode(1L, "clicked-ep-1", 1.0)

        val resolved = EpisodeLoader.resolvePlaybackEpisodeInternal(
            episode = clickedEpisode,
            anime = anime,
            sourceId = "12345",
            localEpisodes = localEpisodes,
        )

        assertEquals(clickedEpisode.url, resolved.url)
    }

    @Test
    fun `7 Unresolved layout or unknown offset safely falls back to clicked episode`() = runBlocking {
        // Unknown episode count for preceding installment
        val s1 = node(701, "Part 1", null, sequels = listOf(702))
        val s2 = node(702, "Part 2", 12, prequels = listOf(701))
        val graph = buildGraph(listOf(s1, s2))

        val anime = Anime.create().copy(
            id = 1L,
            url = "provider-p2",
            title = "Part 2",
        ).withAnilistId(702).withFranchiseGraph(graph)

        val localEpisodes = (13..24).map { i ->
            episode(i.toLong(), "provider-ep-$i", i.toDouble())
        }

        val clickedEpisode = episode(1L, "clicked-ep-1", 1.0)

        val resolved = EpisodeLoader.resolvePlaybackEpisodeInternal(
            episode = clickedEpisode,
            anime = anime,
            sourceId = "12345",
            localEpisodes = localEpisodes,
        )

        // Unknown offset yields UNRESOLVED status, fallback to clickedEpisode
        assertEquals(clickedEpisode.url, resolved.url)
        assertEquals(clickedEpisode.episodeNumber, resolved.episodeNumber)
    }

    @Test
    fun `8 Standalone anime without anilist ID returns clicked episode untouched`() = runBlocking {
        val anime = Anime.create().copy(
            id = 1L,
            url = "standalone-anime",
            title = "Standalone Anime",
        ) // No anilist ID or franchise graph

        val localEpisodes = (1..12).map { i ->
            episode(i.toLong(), "provider-ep-$i", i.toDouble())
        }

        val clickedEpisode = episode(1L, "clicked-ep-1", 1.0)

        val resolved = EpisodeLoader.resolvePlaybackEpisodeInternal(
            episode = clickedEpisode,
            anime = anime,
            sourceId = "12345",
            localEpisodes = localEpisodes,
        )

        assertEquals(clickedEpisode.url, resolved.url)
        assertEquals(clickedEpisode.episodeNumber, resolved.episodeNumber)
    }

    @Test
    fun `cross anime local episode rows cannot redirect playback`() {
        val anime = Anime.create().copy(id = 1L)
        val clicked = episode(1L, "clicked", 1.0)
        val unrelated = episode(2L, "unrelated", 1.0).copy(animeId = 2L)
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException::class.java) {
            runBlocking { EpisodeLoader.resolvePlaybackEpisodeInternal(clicked, anime, "fixture", listOf(unrelated)) }
        }
    }

    @Test
    fun `stale cross franchise association cannot redirect playback through cached layout`() {
        val g = buildGraph(listOf(node(213477, "Classroom of the Elite Season 5", 12)))
        val anime = Anime.create().copy(id = 1L, url = "fixture/rent-s5", title = "Rent-a-Girlfriend Season 5")
            .withAnilistId(213477).withFranchiseGraph(g).withCachedCatalogLayout(
                CachedCatalogLayout(
                    providerId = "fixture",
                    providerEntryId = "fixture/rent-s5",
                    anilistId = 213477,
                    layout = CatalogLayout.EXACT_PART,
                    timestamp = System.currentTimeMillis(),
                ),
            )
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                EpisodeLoader.resolvePlaybackEpisodeInternal(
                    episode(1L, "clicked", 1.0),
                    anime,
                    "fixture",
                    listOf(episode(2L, "wrong", 1.0)),
                )
            }
        }
    }
}
