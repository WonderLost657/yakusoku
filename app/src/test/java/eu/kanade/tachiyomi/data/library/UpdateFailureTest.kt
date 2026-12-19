package eu.kanade.tachiyomi.data.library

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.io.IOException
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class UpdateFailureTest {
    @Test fun stoppedTransportsNeverReportTitleFailures() = runTest {
        var reported = 0
        repeat(100) {
            launch {
                cancel()
                IOException().checkUpdateCancellation()
                reported++
            }.join()
            assertFailsWith<CancellationException> { CancellationException().checkUpdateCancellation() }
            IOException().checkUpdateCancellation()
            reported++
        }
        assertEquals(100, reported)
    }
}
