package eu.kanade.tachiyomi.ui.discovery

import eu.kanade.tachiyomi.metadata.anilist.AnilistRecommendation
import eu.kanade.tachiyomi.ui.stats.EraBucket
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MoreLikeThisRankerTest {

    private fun rec(
        id: Int,
        rating: Int,
        genres: List<String> = emptyList(),
        format: String? = "TV",
        isAdult: Boolean = false,
        averageScore: Int? = 80,
        type: String = "ANIME",
        seasonYear: Int? = null,
    ) = AnilistRecommendation(
        id = id,
        preferredTitle = "Title $id",
        coverImageUrl = "https://example.com/$id.jpg",
        genres = genres,
        averageScore = averageScore,
        format = format,
        type = type,
        isAdult = isAdult,
        rating = rating,
        seasonYear = seasonYear,
    )

    @Test
    fun `ytie affinity boosts matching genres above slightly higher raw rating`() {
        val candidates = listOf(
            rec(id = 1, rating = 100, genres = listOf("Mecha")),
            rec(id = 2, rating = 75, genres = listOf("Mystery", "Thriller")),
        )
        val affinities = mapOf("mystery" to 10.0, "thriller" to 10.0)

        val ranked = MoreLikeThisRanker.rank(
            sourceMediaId = 999,
            type = "ANIME",
            candidates = candidates,
            genreAffinities = affinities,
            ytieEnabled = true,
        )

        assertEquals(listOf(2, 1), ranked.map { it.item.id })
        assertNotNull(ranked.first().matchPercent)
        assertNull(ranked.last().matchPercent)
    }

    @Test
    fun `cold start and disabled ytie fall back cleanly to AniList rating order`() {
        val candidates = listOf(
            rec(id = 1, rating = 40, genres = listOf("Mystery")),
            rec(id = 2, rating = 95, genres = listOf("Slice of Life")),
            rec(id = 3, rating = 70, genres = listOf("Mystery")),
        )

        val coldStart = MoreLikeThisRanker.rank(
            sourceMediaId = 999,
            type = "ANIME",
            candidates = candidates,
            genreAffinities = emptyMap(),
            ytieEnabled = true,
        )
        assertEquals(listOf(2, 3, 1), coldStart.map { it.item.id })
        assertTrue(coldStart.all { it.matchPercent == null })

        val disabled = MoreLikeThisRanker.rank(
            sourceMediaId = 999,
            type = "ANIME",
            candidates = candidates,
            genreAffinities = mapOf("mystery" to 100.0),
            ytieEnabled = false,
        )
        assertEquals(listOf(2, 3, 1), disabled.map { it.item.id })
        assertTrue(disabled.all { it.matchPercent == null })
    }

    @Test
    fun `filters adult self manga novels deduplicates and caps at 12`() {
        val candidates = mutableListOf(
            rec(id = 100, rating = 200, type = "MANGA", format = "MANGA"), // self
            rec(id = 101, rating = 190, type = "MANGA", format = "MANGA", isAdult = true),
            rec(id = 102, rating = 180, type = "MANGA", format = "NOVEL"),
            rec(id = 1, rating = 10, type = "MANGA", format = "MANGA"),
            rec(id = 1, rating = 150, type = "MANGA", format = "MANGA"), // higher dup
        )
        for (i in 2..20) {
            candidates.add(rec(id = i, rating = 50 + i, type = "MANGA", format = "MANGA"))
        }

        val ranked = MoreLikeThisRanker.rank(
            sourceMediaId = 100,
            type = "MANGA",
            candidates = candidates,
            genreAffinities = emptyMap(),
            ytieEnabled = true,
        )

        assertEquals(12, ranked.size)
        assertEquals(1, ranked.first().item.id)
        assertEquals(150, ranked.first().item.rating)
        assertTrue(ranked.none { it.item.id == 100 || it.item.id == 101 || it.item.id == 102 })
        assertEquals(ranked.size, ranked.map { it.item.id }.distinct().size)
    }

    @Test
    fun `era affinity gently favors preferred release era and stays safe when years are absent`() {
        val candidates = listOf(
            rec(id = 1, rating = 90, genres = listOf("Drama"), seasonYear = 2024),
            rec(id = 2, rating = 88, genres = listOf("Drama"), seasonYear = 2004),
            rec(id = 3, rating = 85, genres = listOf("Drama"), seasonYear = null),
        )
        val ranked = MoreLikeThisRanker.rank(
            sourceMediaId = 999,
            type = "ANIME",
            candidates = candidates,
            genreAffinities = mapOf("drama" to 5.0),
            ytieEnabled = true,
            eraAffinities = mapOf(EraBucket.ERA_2000S to 0.85, EraBucket.MODERN to 0.15),
        )

        assertEquals(listOf(2, 1, 3), ranked.map { it.item.id })
        assertNotNull(ranked.first().matchPercent)

        val disabled = MoreLikeThisRanker.rank(
            sourceMediaId = 999,
            type = "ANIME",
            candidates = candidates,
            genreAffinities = mapOf("drama" to 5.0),
            ytieEnabled = false,
            eraAffinities = mapOf(EraBucket.ERA_2000S to 1.0),
        )
        assertEquals(listOf(1, 2, 3), disabled.map { it.item.id })
        assertTrue(disabled.all { it.matchPercent == null })
    }
}
