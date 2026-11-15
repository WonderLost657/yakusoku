package eu.kanade.tachiyomi.data.sync

import org.junit.Assert.*
import org.junit.Test

class SyncTimestampTest {
    @Test fun historicalUnitsNormalizeWithoutDoubleConversion() {
        assertEquals(1_800_000_000_000L, SyncTimestamp.epochMillis(1_800_000_000L))
        assertEquals(1_800_000_000_000L, SyncTimestamp.epochMillis(1_800_000_000_000L))
        assertEquals(0L, SyncTimestamp.epochMillis(0))
    }
    @Test fun consecutiveCyclesIncludeAnEditInTheCursorSecond() {
        assertTrue(SyncTimestamp.modifiedSince(1_800_000_000L, 1_800_000_000_900L))
        assertTrue(SyncTimestamp.modifiedSince(1_800_000_001L, 1_800_000_000_900L))
        assertFalse(SyncTimestamp.modifiedSince(1_799_999_999L, 1_800_000_000_900L))
    }
}
