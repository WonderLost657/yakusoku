package eu.kanade.tachiyomi.data.library

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class UpdateFailureTest {
    @Test fun stoppedTransportsNeverReportTitleFailures() = runTest {
        var reported = 0
        repeat(100) {
            launch {
                cancel()
                IOException().checkUpdateCancellation()
                reported++
            }.join()
            var cancelled = false
            try {
                CancellationException().checkUpdateCancellation()
            } catch (e: CancellationException) {
                cancelled = true
            }
            assertTrue(cancelled)
            IOException().checkUpdateCancellation()
            reported++
        }
        assertEquals(100, reported)
    }
}
