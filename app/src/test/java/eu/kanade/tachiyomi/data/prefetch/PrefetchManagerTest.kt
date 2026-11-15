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

import android.content.Context
import coil3.ImageLoader
import coil3.request.Disposable
import coil3.request.ImageRequest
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
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.Preference

@OptIn(ExperimentalCoroutinesApi::class)
class PrefetchManagerTest {

    private val testDispatcher = StandardTestDispatcher()
    private val mockContext = mockk<Context>(relaxed = true)
    private val mockImageLoader = mockk<ImageLoader>()
    private val mockMetadataService = mockk<AnilistMetadataService>()
    private val mockSourcePreferences = mockk<SourcePreferences>()
    private val mockDataSaverPreference = mockk<Preference<SourcePreferences.DataSaver>>()

    @BeforeEach
    fun setUp() {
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
        every { mockDataSaverPreference.get() } returns SourcePreferences.DataSaver.ALWAYS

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

        advanceUntilIdle()

        assertEquals(1, manager.inFlightCount(), "Duplicate in-flight item must be deduplicated")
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
}
