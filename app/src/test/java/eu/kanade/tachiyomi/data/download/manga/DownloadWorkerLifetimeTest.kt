package eu.kanade.tachiyomi.data.download.manga

import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.advanceTimeBy
import org.junit.Assert.*
import org.junit.Test

class DownloadWorkerLifetimeTest {
    @Test fun queueDrainReleasesNetworkObserver() = runTest {
        var running = true
        var released = false
        val worker = launch {
            awaitDownloadCompletion(flow {
                try { emit(true); awaitCancellation() } finally { released = true }
            }) { running }
        }
        runCurrent()
        assertTrue(worker.isActive)
        running = false
        advanceTimeBy(251); runCurrent()
        assertTrue(worker.isCompleted)
        assertTrue(released)
    }
    @Test fun cancellationReleasesObserver() = runTest {
        var released = false
        val worker = launch {
            awaitDownloadCompletion(flow {
                try { emit(true); awaitCancellation() } finally { released = true }
            }) { true }
        }
        runCurrent(); worker.cancel(); runCurrent()
        assertTrue(released)
    }
    @Test fun networkDisallowCompletesWorker() = runTest {
        val worker = launch { awaitDownloadCompletion(flow { emit(false); awaitCancellation() }) { true } }
        advanceTimeBy(251); runCurrent()
        assertTrue(worker.isCompleted)
    }
}
