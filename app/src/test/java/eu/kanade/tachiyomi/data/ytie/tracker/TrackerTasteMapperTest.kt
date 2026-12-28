package eu.kanade.tachiyomi.data.ytie.tracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackerTasteMapperTest {

    private fun entry(
        remoteId: Long,
        mediaType: TrackerMediaType = TrackerMediaType.ANIME,
        trackerId: Long = 2L,
        anilistId: Long? = null,
        malId: Long? = null,
        title: String = "Show $remoteId",
        status: TrackerTasteStatus = TrackerTasteStatus.COMPLETED,
        score: Double? = null,
        progress: Int = 12,
        genres: List<String> = emptyList(),
        tags: List<String> = emptyList(),
        format: String? = "TV",
        updatedAtUtcMs: Long? = 1_700_000_000_000L,
    ) = TrackerTasteEntry(
        trackerId = trackerId,
        trackerName = "Tracker",
        mediaType = mediaType,
        remoteId = remoteId,
        anilistId = anilistId,
        malId = malId,
        title = title,
        status = status,
        normalizedScore = score,
        progress = progress,
        genres = genres,
        tags = tags,
        format = format,
        updatedAtUtcMs = updatedAtUtcMs,
    )

    @Test
    fun `calibrateScores uses raw normalized score when fewer than 5 rated entries`() {
        val entries = listOf(
            entry(1, anilistId = 101, score = 80.0),
            entry(2, anilistId = 102, score = 40.0),
            entry(3, anilistId = 103, score = 0.0), // unrated
            entry(4, anilistId = 104, score = null), // unrated
        )

        val calibrated = TrackerTasteMapper.calibrateScores(entries)

        assertEquals(2, calibrated.size)
        assertEquals(0.80, calibrated.getValue("anilist:101"), 1e-6)
        assertEquals(0.40, calibrated.getValue("anilist:102"), 1e-6)
        assertNull(calibrated["anilist:103"])
        assertNull(calibrated["anilist:104"])
    }

    @Test
    fun `calibrateScores boosts harsh rater high score and keeps low score negative`() {
        // Strict rater averaging ~58.57/100; 75/100 should be boosted well above 0.75 while 35/100 stays negative
        val entries = listOf(
            entry(1, anilistId = 1, score = 60.0),
            entry(2, anilistId = 2, score = 60.0),
            entry(3, anilistId = 3, score = 60.0),
            entry(4, anilistId = 4, score = 60.0),
            entry(5, anilistId = 5, score = 60.0),
            entry(6, anilistId = 6, score = 75.0),
            entry(7, anilistId = 7, score = 35.0),
        )

        val calibrated = TrackerTasteMapper.calibrateScores(entries)

        assertEquals(7, calibrated.size)
        val high = calibrated.getValue("anilist:6")
        val low = calibrated.getValue("anilist:7")
        assertTrue("Expected 75/100 for harsh rater to boost above raw 0.75, got $high", high > 0.80)
        assertTrue("Expected 35/100 to remain strongly negative <= 0.40, got $low", low <= 0.40)
        assertTrue(calibrated.values.all { it in 0.0..1.0 })
    }

    @Test
    fun `toAnimeColdStartRecords enforces canonical key priority and status flags`() {
        val entries = listOf(
            entry(
                remoteId = 1,
                anilistId = 100,
                malId = 200,
                status = TrackerTasteStatus.REPEATING,
                score = 70.0,
                genres = listOf("Action", "Fantasy"),
                tags = listOf("fantasy", "Time Travel"),
            ),
            entry(
                remoteId = 2,
                anilistId = null,
                malId = 300,
                status = TrackerTasteStatus.DROPPED,
                score = 30.0,
                genres = listOf("Horror"),
            ),
            entry(
                remoteId = 3,
                trackerId = 5L,
                anilistId = null,
                malId = null,
                status = TrackerTasteStatus.PLANNING,
                score = null,
                progress = 4, // stale progress must remain neutral for unrated PLANNING
                genres = listOf("Romance"),
            ),
        )

        val records = TrackerTasteMapper.toAnimeColdStartRecords(entries)

        assertEquals(listOf("anilist:100", "mal:300", "tracker:5:3"), records.map { it.canonicalAnimeKey })

        val repeating = records[0]
        assertTrue(repeating.isFavorite)
        assertTrue(repeating.isCompleted)
        assertFalse(repeating.isDropped)
        assertEquals(listOf("Action", "Fantasy", "Time Travel"), repeating.genres)

        val dropped = records[1]
        assertFalse(dropped.isFavorite)
        assertFalse(dropped.isCompleted)
        assertTrue(dropped.isDropped)
        assertEquals(0.30, dropped.explicitRatingNormalized!!, 1e-6)

        val planning = records[2]
        assertFalse(planning.isFavorite)
        assertFalse(planning.isCompleted)
        assertFalse(planning.isDropped)
        assertNull(planning.explicitRatingNormalized)
        assertEquals(0, planning.seenEpisodesCount)
    }

    @Test
    fun `toMangaColdStartRecords uses manga canonical keys`() {
        val entries = listOf(
            entry(remoteId = 1, mediaType = TrackerMediaType.MANGA, anilistId = 10, malId = 20),
            entry(remoteId = 2, mediaType = TrackerMediaType.MANGA, anilistId = null, malId = 30),
            entry(remoteId = 3, mediaType = TrackerMediaType.MANGA, trackerId = 7L, anilistId = null, malId = null),
        )

        val records = TrackerTasteMapper.toMangaColdStartRecords(entries)

        assertEquals(
            listOf("anilist_manga:10", "mal_manga:30", "tracker_manga:7:3"),
            records.map { it.canonicalAnimeKey },
        )
    }

    @Test
    fun `extractExplicitSignals classifies favorites likes and dislikes`() {
        val entries = listOf(
            entry(1, anilistId = 1, status = TrackerTasteStatus.REPEATING, score = 70.0),
            entry(2, anilistId = 2, status = TrackerTasteStatus.COMPLETED, score = 88.0),
            entry(3, anilistId = 3, status = TrackerTasteStatus.COMPLETED, score = 80.0),
            entry(4, anilistId = 4, status = TrackerTasteStatus.DROPPED, score = null),
            entry(5, anilistId = 5, status = TrackerTasteStatus.COMPLETED, score = 35.0),
            entry(6, anilistId = 6, status = TrackerTasteStatus.PLANNING, score = null),
        )

        val signals = TrackerTasteMapper.extractExplicitSignals(entries, TrackerTasteMapper::canonicalAnimeKey)

        // < 5 rated entries (4 rated: 70, 88, 80, 35) -> raw score / 100
        assertEquals(setOf("anilist:1", "anilist:2"), signals.favoriteKeys)
        assertEquals(setOf("anilist:1", "anilist:2", "anilist:3"), signals.likes)
        assertEquals(setOf("anilist:4", "anilist:5"), signals.dislikes)
    }

    @Test
    fun `buildExclusionSet includes active finished dropped repeating and keeps planning paused`() {
        val entries = listOf(
            entry(1, anilistId = 11, malId = 111, title = "Completed Show!", status = TrackerTasteStatus.COMPLETED),
            entry(2, anilistId = 12, malId = 112, title = "Watching Now", status = TrackerTasteStatus.CURRENT),
            entry(3, anilistId = 13, malId = 113, title = "Dropped Show", status = TrackerTasteStatus.DROPPED),
            entry(4, anilistId = 14, malId = 114, title = "Rewatch Fav", status = TrackerTasteStatus.REPEATING),
            entry(5, anilistId = 15, malId = 115, title = "Plan To Watch", status = TrackerTasteStatus.PLANNING),
            entry(6, anilistId = 16, malId = 116, title = "On Hold Show", status = TrackerTasteStatus.PAUSED),
        )

        val exclusions = TrackerTasteMapper.buildExclusionSet(entries)

        assertEquals(setOf(11L, 12L, 13L, 14L), exclusions.anilistIds)
        assertEquals(setOf(111L, 112L, 113L, 114L), exclusions.malIds)
        assertEquals(
            setOf("completedshow", "watchingnow", "droppedshow", "rewatchfav"),
            exclusions.normalizedTitles,
        )
        assertFalse(15L in exclusions.anilistIds)
        assertFalse(16L in exclusions.anilistIds)
        assertFalse("plantowatch" in exclusions.normalizedTitles)
        assertFalse("onholdshow" in exclusions.normalizedTitles)
    }
}
