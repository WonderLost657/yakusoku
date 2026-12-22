package eu.kanade.tachiyomi.metadata.anilist

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class MatchingRegexRegressionTest {
    @Test fun `season part roman boundaries and counts are parsed as regex tokens`() {
        assertEquals(2, AnilistMatchingHelper.extractSeasonOrdinal("Solo Leveling Season 2"))
        assertEquals(20, AnilistMatchingHelper.extractSeasonOrdinal("Show Season 20"))
        assertEquals(2, AnilistMatchingHelper.extractSeasonOrdinal("Show Part 2"))
        assertEquals(2, AnilistMatchingHelper.extractSeasonOrdinal("Show II"))
        assertNull(AnilistMatchingHelper.extractSeasonOrdinal("sakamoto days"))
        assertEquals(366, AnilistMatchingHelper.extractEpisodeCount("bleach 366 episodes"))
        assertEquals("OVA", AnilistMatchingHelper.inferQueryFormat("show sp"))
        assertNull(AnilistMatchingHelper.inferQueryFormat("space"))
    }
}
