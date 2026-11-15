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
import coil3.request.ImageRequest
import coil3.request.Priority
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.tachiyomi.metadata.anilist.AnilistMetadataService
import eu.kanade.tachiyomi.ui.home.HomeMediaItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.launch
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap

/**
 * Bounded, Context-Aware Prefetch Manager.
 *
 * Accelerates perceived navigation latency by prefetching near-visible artwork
 * and metadata for likely next-screen navigations (e.g. spotlight hero, top search results).
 *
 * Guardrails:
 * - Limited background parallelism (max 2 concurrent jobs) to prevent UI thread starvation
 * - In-flight deduplication (never duplicate requests)
 * - Data Saver compliance (suppresses poster preloading on metered or data saver modes)
 * - Non-blocking speculative execution (failures are silently dropped, never impacting UI)
 * - Unavailable images / IDs tracked in bounded negative caches to prevent repeated retries
 * - Cancelable on navigation / screen exit
 */
class PrefetchManager(
    private val context: Context,
    private val imageLoader: ImageLoader = Injekt.get(),
    private val anilistMetadataService: AnilistMetadataService = Injekt.get(),
    private val sourcePreferences: SourcePreferences = Injekt.get(),
    dispatcher: CoroutineDispatcher = Dispatchers.IO.limitedParallelism(2),
) {

    private val prefetchScope = CoroutineScope(SupervisorJob() + dispatcher)
    private val inFlightPrefetches = ConcurrentHashMap<String, Job>()
    private val failedImageUrls = Collections.newSetFromMap(ConcurrentHashMap<String, Boolean>())
    private val failedAnilistIds = Collections.newSetFromMap(ConcurrentHashMap<Int, Boolean>())

    /**
     * Prefetch metadata and poster artwork for top Home spotlight and search candidates.
     */
    fun prefetchMediaItems(items: List<HomeMediaItem>, limit: Int = 4) {
        if (items.isEmpty()) return

        val dataSaverActive = sourcePreferences.dataSaver().get() != SourcePreferences.DataSaver.NONE
        val targetItems = items.take(limit)

        for (item in targetItems) {
            val key = "item_${item.id}"
            if (inFlightPrefetches.containsKey(key)) continue

            val job = prefetchScope.launch {
                try {
                    // 1. Speculatively prefetch poster into Coil disk/memory cache if data saver is off
                    val coverUrl = item.coverUrl
                    if (!dataSaverActive && !coverUrl.isNullOrBlank() && !failedImageUrls.contains(coverUrl)) {
                        val request = ImageRequest.Builder(context)
                            .data(coverUrl)
                            .priority(Priority.LOW)
                            .listener(
                                onError = { _, result ->
                                    if (failedImageUrls.size < 500) {
                                        failedImageUrls.add(coverUrl)
                                    }
                                    logcat(LogPriority.DEBUG, result.throwable) {
                                        "Speculative image prefetch failed for ${item.title}"
                                    }
                                },
                            )
                            .build()
                        imageLoader.enqueue(request)
                    }

                    // 2. Speculatively warm AniList metadata if anilistId is known and hasn't failed
                    val anilistId = item.anilistId
                    if (anilistId != null && anilistId > 0 && !failedAnilistIds.contains(anilistId)) {
                        try {
                            anilistMetadataService.getAnimeById(anilistId)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            if (failedAnilistIds.size < 500) {
                                failedAnilistIds.add(anilistId)
                            }
                            logcat(LogPriority.DEBUG, e) {
                                "Speculative AniList metadata prefetch failed for id $anilistId"
                            }
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    logcat(LogPriority.DEBUG, e) { "Speculative prefetch skipped for ${item.title}" }
                } finally {
                    inFlightPrefetches.remove(key)
                }
            }

            inFlightPrefetches[key] = job
        }
    }

    /**
     * Cancel all speculative background prefetching when the user navigates away.
     */
    fun cancelAll() {
        prefetchScope.coroutineContext[Job]?.cancelChildren()
        inFlightPrefetches.clear()
    }

    internal fun inFlightCount(): Int = inFlightPrefetches.size
    internal fun failedImagesCount(): Int = failedImageUrls.size
    internal fun failedAnilistIdsCount(): Int = failedAnilistIds.size
}
