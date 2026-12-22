package eu.kanade.tachiyomi.ui.stats

import eu.kanade.tachiyomi.data.viewing.ViewingSection
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDate

class StatisticsPresentationTest {
    @Test
    fun `all detailed reports have exactly one destination`() {
        val destinations = StatisticsGroup.entries.flatMap { it.sections }
        assertEquals(ViewingSection.entries.drop(1).toSet(), destinations.toSet())
        assertEquals(destinations.size, destinations.distinct().size)
    }

    @Test
    fun `activity preview includes gaps and limits span to 28 days`() {
        val last = LocalDate.of(2026, 12, 31)
        assertTrue(activityPreviewDates(emptySet()).isEmpty())
        assertEquals(
            listOf(last.minusDays(2), last.minusDays(1), last),
            activityPreviewDates(setOf(last.minusDays(2), last)),
        )
        assertEquals(28, activityPreviewDates(setOf(last.minusDays(100), last)).size)
    }

    @Test
    fun `activity scale remains finite for zero and missing values`() {
        assertEquals(1L, activityChartMaximum(emptyList()))
        assertEquals(1L, activityChartMaximum(listOf(0L, 0L)))
        assertEquals(9L, activityChartMaximum(listOf(0L, 9L, 3L)))
    }
}
