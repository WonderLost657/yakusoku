package eu.kanade.tachiyomi.ui.player

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class PipAspectRegressionTest {
    @Test fun `missing invalid and extreme MPV dimensions leave system PiP sizing intact`() {
        assertNull(pipVideoDimensions(1080, null))
        assertNull(pipVideoDimensions(null, 1.0))
        assertNull(pipVideoDimensions(0, 1.0))
        assertNull(pipVideoDimensions(1080, Double.NaN))
        assertNull(pipVideoDimensions(1080, Double.POSITIVE_INFINITY))
        assertNull(pipVideoDimensions(1080, 10.0))
        assertEquals(1920 to 1080, pipVideoDimensions(1080, 1920.0 / 1080))
    }
}
