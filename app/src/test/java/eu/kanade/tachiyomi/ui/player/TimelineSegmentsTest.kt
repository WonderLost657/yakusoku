package eu.kanade.tachiyomi.ui.player

import dev.vivvvek.seeker.Segment
import eu.kanade.tachiyomi.ui.player.controls.components.timelineSegments
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class TimelineSegmentsTest {
    @Test
    fun addsOneLeadingSegmentAndDropsMarkersOutsideDuration() {
        val chapters = listOf(Segment("Part two", 24f), Segment("Part one", 12f), Segment("Outside", 65f))
        assertEquals(listOf(0f, 12f, 24f), timelineSegments(chapters, 60f).map { it.start })
    }

    @Test
    fun keepsExistingZeroAndLeavesAnUnchapteredTimelineEmpty() {
        val chapters = listOf(Segment("Opening", 0f), Segment("Part one", 12f))
        assertEquals(chapters, timelineSegments(chapters, 60f))
        assertEquals(emptyList<Segment>(), timelineSegments(emptyList(), 60f))
    }
}
