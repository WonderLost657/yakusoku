package tachiyomi.domain.viewingintelligence

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.ZoneId

class ViewingDateRangeTest {
    @Test
    fun `local date boundaries honor daylight saving and exclude next day`() {
        val day = LocalDate.of(2024, 3, 10)
        val range = ViewingDateRange.fromLocalDates(day, day, ZoneId.of("America/New_York"))
        assertEquals(23 * 60 * 60 * 1000L, range.endExclusiveUtcMs - range.startUtcMs)
        assertTrue(range.contains(range.startUtcMs))
        assertFalse(range.contains(range.endExclusiveUtcMs))
    }

    @Test
    fun `reversed dates are rejected`() {
        val day = LocalDate.of(2024, 1, 1)
        assertThrows(IllegalArgumentException::class.java) {
            ViewingDateRange.fromLocalDates(day, day.minusDays(1), ZoneId.of("UTC"))
        }
    }
}
