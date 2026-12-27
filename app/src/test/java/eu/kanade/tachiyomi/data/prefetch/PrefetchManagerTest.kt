/*
 * Copyright 2026 Yakusoku Contributors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package eu.kanade.tachiyomi.data.prefetch

import android.app.ActivityManager
import android.content.Context
import android.net.ConnectivityManager
import coil3.ImageLoader
import coil3.request.Disposable
import coil3.request.ImageRequest
import coil3.size.Dimension
import coil3.size.Precision
import coil3.size.Size
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.tachiyomi.metadata.anilist.AnilistMedia
import eu.kanade.tachiyomi.metadata.anilist.AnilistMetadataService
import eu.kanade.tachiyomi.ui.home.HomeMediaItem
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.Preference

@OptIn(ExperimentalCoroutinesApi::class)
class PrefetchManagerTest {

    private val testDispatcher = StandardTestDispatcher()
    private val mockContext = mockk<Context>(relaxed = true)
    private val mockActivityManager = mockk<ActivityManager>(relaxed = true)
    private val mockConnectivityManager = mockk<ConnectivityManager>(relaxed = true)
    private val mockImageLoader = mockk<ImageLoader>()
    private val mockMetadataService = mockk<AnilistMetadataService>()
    private val mockSourcePreferences = mockk<SourcePreferences>()
    private val mockDataSaverPreference = mockk<Preference<SourcePreferences.DataSaver>>()

    @BeforeEach
    fun setUp() {
        every { mockContext.getSystemService(ActivityManager::class.java) } returns mockActivityManager
        every { mockContext.getSystemService(Context.ACTIVITY_SERVICE) } returns mockActivityManager
        every { mockContext.getSystemService(Context.CONNECTIVITY_SERVICE) } returns mockConnectivityManager
        every { mockActivityManager.getMemoryInfo(any()) } answers {
            firstArg<ActivityManager.MemoryInfo>().totalMem = 4L * 1024 * 1024 * 1024
        }
        every { mockConnectivityManager.restrictBackgroundStatus } returns
            ConnectivityManager.RESTRICT_BACKGROUND_STATUS_DISABLED
        every { mockSourcePreferences.dataSaver() } returns mockDataSaverPreference
        every { mockDataSaverPreference.get() } returns SourcePreferences.DataSaver.NONE
        val mockDisposable = mockk<Disposable>()
        every { mockImageLoader.enqueue(any()) } returns mockDisposable
    }

    private fun createItem(id: String, title: String, anilistId: Int? = null): HomeMediaItem {
        return HomeMediaItem(
            id = id,
            title = title,
            coverUrl = "https://cdn.example.com/$id.jpg",
            bannerUrl = null,
            description = null,
            score = null,
            format = "TV",
            year = "2024",
            status = "Completed",
            anilistId = anilistId,
        )
    }

    @Test
    fun `M31D27-P5-01 Prefetch manager bounds candidate limit to 4`() = runTest(testDispatcher) {
        val items = (1..10).map { createItem("id_$it", "Anime $it", 1000 + it) }
        val requestedImages = mutableListOf<String>()

        every { mockImageLoader.enqueue(any()) } answers {
            val req = firstArg<ImageRequest>()
            requestedImages.add(req.data.toString())
            mockk(relaxed = true)
        }
        coEvery { mockMetadataService.getAnimeById(any()) } returns mockk(relaxed = true)

        val manager = PrefetchManager(
            context = mockContext,
            imageLoader = mockImageLoader,
            anilistMetadataService = mockMetadataService,
            sourcePreferences = mockSourcePreferences,
            dispatcher = testDispatcher,
        )

        manager.prefetchMediaItems(items, limit = 4)
        advanceUntilIdle()

        assertEquals(4, requestedImages.size, "Must not prefetch more than specified limit (4)")
        coVerify(exactly = 4) { mockMetadataService.getAnimeById(any()) }
    }

    @Test
    fun `M31D27-P5-02 Data saver active suppresses poster preloading`() = runTest(testDispatcher) {
        every { mockDataSaverPreference.get() } returns SourcePreferences.DataSaver.BANDWIDTH_HERO

        val items = listOf(createItem("id_1", "Anime 1", 1001))
        coEvery { mockMetadataService.getAnimeById(any()) } returns mockk(relaxed = true)

        val manager = PrefetchManager(
            context = mockContext,
            imageLoader = mockImageLoader,
            anilistMetadataService = mockMetadataService,
            sourcePreferences = mockSourcePreferences,
            dispatcher = testDispatcher,
        )

        manager.prefetchMediaItems(items, limit = 4)
        advanceUntilIdle()

        verify(exactly = 0) { mockImageLoader.enqueue(any()) }
        coVerify(exactly = 1) { mockMetadataService.getAnimeById(1001) }
    }

    @Test
    fun `M31D27-P5-03 In-flight deduplication prevents redundant prefetch executions`() = runTest(testDispatcher) {
        val items = listOf(createItem("id_1", "Anime 1", 1001))
        val slot = slot<ImageRequest>()
        every { mockImageLoader.enqueue(capture(slot)) } returns mockk(relaxed = true)
        coEvery { mockMetadataService.getAnimeById(1001) } returns mockk(relaxed = true)

        val manager = PrefetchManager(
            context = mockContext,
            imageLoader = mockImageLoader,
            anilistMetadataService = mockMetadataService,
            sourcePreferences = mockSourcePreferences,
            dispatcher = testDispatcher,
        )

        // Call prefetch twice before advancing dispatcher
        manager.prefetchMediaItems(items, limit = 4)
        manager.prefetchMediaItems(items, limit = 4)

        // In-flight tracking must record 1 job (deduplicated) before completion
        assertEquals(1, manager.inFlightCount(), "Duplicate in-flight item must be deduplicated")

        advanceUntilIdle()

        // After completion, in-flight job removes itself
        assertEquals(0, manager.inFlightCount(), "In-flight job must be cleaned up on completion")
        verify(exactly = 1) { mockImageLoader.enqueue(any()) }
        coVerify(exactly = 1) { mockMetadataService.getAnimeById(1001) }
    }

    @Test
    fun `M31D27-P5-04 cancelAll clears in-flight jobs without leaking`() = runTest(testDispatcher) {
        val items = (1..4).map { createItem("id_$it", "Anime $it", 2000 + it) }
        coEvery { mockMetadataService.getAnimeById(any()) } returns mockk(relaxed = true)

        val manager = PrefetchManager(
            context = mockContext,
            imageLoader = mockImageLoader,
            anilistMetadataService = mockMetadataService,
            sourcePreferences = mockSourcePreferences,
            dispatcher = testDispatcher,
        )

        manager.prefetchMediaItems(items, limit = 4)
        manager.cancelAll()
        advanceUntilIdle()

        assertEquals(0, manager.inFlightCount())
    }

    @Test
    fun `M31D27-P5-05 Negative caching distinguishes permanent 404 from temporary timeout and expires`() = runTest(
        testDispatcher,
    ) {
        var fakeTime = 1_000_000L
        val manager = PrefetchManager(
            context = mockContext,
            imageLoader = mockImageLoader,
            anilistMetadataService = mockMetadataService,
            sourcePreferences = mockSourcePreferences,
            dispatcher = testDispatcher,
            timeProvider = { fakeTime },
        )

        // Permanent error (404)
        val notFoundEx = java.io.IOException("HTTP 404 Not Found")
        assertTrue(manager.isPermanentError(notFoundEx))

        // Temporary error (timeout)
        val timeoutEx = java.net.SocketTimeoutException("Connect timed out")
        assertFalse(manager.isPermanentError(timeoutEx))

        // Trigger failing AniList prefetch with 404
        val permItem = listOf(createItem("perm_1", "Missing Anime", 9001))
        coEvery { mockMetadataService.getAnimeById(9001) } throws notFoundEx

        manager.prefetchMediaItems(permItem, limit = 4)
        advanceUntilIdle()

        val permEntry = manager.getAnilistNegativeCacheEntry(9001)
        assertNotNull(permEntry)
        assertTrue(permEntry!!.isPermanent)
        assertEquals(fakeTime + PrefetchManager.PERMANENT_ERROR_TTL_MS, permEntry.expireAtTimestampMs)

        // Second prefetch attempt during TTL must be skipped
        manager.prefetchMediaItems(permItem, limit = 4)
        advanceUntilIdle()
        coVerify(exactly = 1) { mockMetadataService.getAnimeById(9001) }

        // Advance time past TTL (10m + 1s)
        fakeTime += PrefetchManager.PERMANENT_ERROR_TTL_MS + 1000L
        coEvery { mockMetadataService.getAnimeById(9001) } returns mockk(relaxed = true)

        // Now prefetch should retry because negative entry expired
        manager.prefetchMediaItems(permItem, limit = 4)
        advanceUntilIdle()
        coVerify(exactly = 2) { mockMetadataService.getAnimeById(9001) }
    }

    @Test
    fun `Prefetch poster requests are bounded to 360x540 with INEXACT precision`() = runTest(testDispatcher) {
        val requestSlot = slot<ImageRequest>()
        every { mockImageLoader.enqueue(capture(requestSlot)) } returns mockk(relaxed = true)
        coEvery { mockMetadataService.getAnimeById(any()) } returns mockk(relaxed = true)

        val manager = PrefetchManager(
            context = mockContext,
            imageLoader = mockImageLoader,
            anilistMetadataService = mockMetadataService,
            sourcePreferences = mockSourcePreferences,
            dispatcher = testDispatcher,
        )

        manager.prefetchMediaItems(listOf(createItem("id_1", "Anime 1", 1001)), limit = 1)
        advanceUntilIdle()

        val captured = requestSlot.captured
        assertEquals(Precision.INEXACT, captured.precision)
        assertEquals(
            Size(
                Dimension(PrefetchManager.PREFETCH_IMAGE_WIDTH_PX),
                Dimension(PrefetchManager.PREFETCH_IMAGE_HEIGHT_PX),
            ),
            captured.sizeResolver.size(),
        )
    }

    @Test
    fun `Low-RAM device skips speculative image prefetching`() = runTest(testDispatcher) {
        every { mockActivityManager.getMemoryInfo(any()) } answers {
            firstArg<ActivityManager.MemoryInfo>().totalMem = 2L * 1024 * 1024 * 1024
        }
        coEvery { mockMetadataService.getAnimeById(1001) } returns mockk(relaxed = true)

        val manager = PrefetchManager(
            context = mockContext,
            imageLoader = mockImageLoader,
            anilistMetadataService = mockMetadataService,
            sourcePreferences = mockSourcePreferences,
            dispatcher = testDispatcher,
        )

        manager.prefetchMediaItems(listOf(createItem("id_1", "Anime 1", 1001)), limit = 4)
        advanceUntilIdle()

        verify(exactly = 0) { mockImageLoader.enqueue(any()) }
        coVerify(exactly = 1) { mockMetadataService.getAnimeById(1001) }
    }

    @Test
    fun `System Data Saver skips speculative image prefetching`() = runTest(testDispatcher) {
        every { mockConnectivityManager.restrictBackgroundStatus } returns
            ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED
        coEvery { mockMetadataService.getAnimeById(1001) } returns mockk(relaxed = true)

        val manager = PrefetchManager(
            context = mockContext,
            imageLoader = mockImageLoader,
            anilistMetadataService = mockMetadataService,
            sourcePreferences = mockSourcePreferences,
            dispatcher = testDispatcher,
        )

        manager.prefetchMediaItems(listOf(createItem("id_1", "Anime 1", 1001)), limit = 4)
        advanceUntilIdle()

        verify(exactly = 0) { mockImageLoader.enqueue(any()) }
        coVerify(exactly = 1) { mockMetadataService.getAnimeById(1001) }
    }

    @Test
    fun `Hung AniList metadata prefetch times out and records temporary negative cache`() = runTest(testDispatcher) {
        val fakeTime = 1_000_000L
        coEvery { mockMetadataService.getAnimeById(7001) } coAnswers {
            delay(PrefetchManager.ANILIST_PREFETCH_TIMEOUT_MS + 5_000L)
            mockk(relaxed = true)
        }

        val manager = PrefetchManager(
            context = mockContext,
            imageLoader = mockImageLoader,
            anilistMetadataService = mockMetadataService,
            sourcePreferences = mockSourcePreferences,
            dispatcher = testDispatcher,
            timeProvider = { fakeTime },
        )

        manager.prefetchMediaItems(listOf(createItem("slow_1", "Slow Anime", 7001)), limit = 1)
        advanceUntilIdle()

        assertEquals(0, manager.inFlightCount())
        val entry = manager.getAnilistNegativeCacheEntry(7001)
        assertNotNull(entry)
        assertFalse(entry!!.isPermanent)
        assertEquals(fakeTime + PrefetchManager.TEMPORARY_ERROR_TTL_MS, entry.expireAtTimestampMs)
    }

    @Test
    fun `clearMemoryCaches cancels in-flight jobs and clears negative caches`() = runTest(testDispatcher) {
        coEvery { mockMetadataService.getAnimeById(9001) } throws java.io.IOException("HTTP 404 Not Found")
        every { mockImageLoader.enqueue(any()) } answers {
            val req = firstArg<ImageRequest>()
            req.listener?.onError(
                req,
                mockk(relaxed = true) {
                    every { throwable } returns java.io.IOException("HTTP 404 Not Found")
                },
            )
            mockk(relaxed = true)
        }

        val manager = PrefetchManager(
            context = mockContext,
            imageLoader = mockImageLoader,
            anilistMetadataService = mockMetadataService,
            sourcePreferences = mockSourcePreferences,
            dispatcher = testDispatcher,
        )

        manager.prefetchMediaItems(listOf(createItem("id_9001", "Missing Anime", 9001)), limit = 1)
        advanceUntilIdle()

        assertEquals(1, manager.failedImagesCount())
        assertEquals(1, manager.failedAnilistIdsCount())

        manager.prefetchMediaItems(listOf(createItem("id_9002", "Another Anime", 9002)), limit = 1)
        manager.clearMemoryCaches()

        assertEquals(0, manager.inFlightCount())
        assertEquals(0, manager.failedImagesCount())
        assertEquals(0, manager.failedAnilistIdsCount())
    }
}
