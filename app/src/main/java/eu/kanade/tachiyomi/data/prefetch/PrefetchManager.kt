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
import android.net.ConnectivityManager
import coil3.ImageLoader
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.size.Precision
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.tachiyomi.metadata.anilist.AnilistMetadataService
import eu.kanade.tachiyomi.ui.home.HomeMediaItem
import eu.kanade.tachiyomi.util.system.DeviceUtil
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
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
data class NegativeCacheEntry(
    val expireAtTimestampMs: Long,
    val isPermanent: Boolean,
)

class PrefetchManager(
    private val context: Context,
    private val imageLoader: ImageLoader = Injekt.get(),
    private val anilistMetadataService: AnilistMetadataService = Injekt.get(),
    private val sourcePreferences: SourcePreferences = Injekt.get(),
    dispatcher: CoroutineDispatcher = Dispatchers.IO.limitedParallelism(2),
    private val timeProvider: () -> Long = { System.currentTimeMillis() },
) {

    private val prefetchScope = CoroutineScope(SupervisorJob() + dispatcher)
    private val inFlightPrefetches = ConcurrentHashMap<String, Job>()
    private val failedImageUrls = ConcurrentHashMap<String, NegativeCacheEntry>()
    private val failedAnilistIds = ConcurrentHashMap<Int, NegativeCacheEntry>()

    companion object {
        const val TEMPORARY_ERROR_TTL_MS = 15_000L // 15s backoff for transient network issues
        const val PERMANENT_ERROR_TTL_MS = 600_000L // 10m TTL for 404/410/broken assets
        const val MAX_NEGATIVE_CACHE_ENTRIES = 500
        const val PREFETCH_IMAGE_WIDTH_PX = 360
        const val PREFETCH_IMAGE_HEIGHT_PX = 540
        const val ANILIST_PREFETCH_TIMEOUT_MS = 5_000L
    }

    private fun isImageNegativelyCached(url: String): Boolean {
        val entry = failedImageUrls[url] ?: return false
        val now = timeProvider()
        if (now > entry.expireAtTimestampMs) {
            failedImageUrls.remove(url)
            return false
        }
        return true
    }

    private fun isAnilistIdNegativelyCached(id: Int): Boolean {
        val entry = failedAnilistIds[id] ?: return false
        val now = timeProvider()
        if (now > entry.expireAtTimestampMs) {
            failedAnilistIds.remove(id)
            return false
        }
        return true
    }

    private fun recordImageFailure(url: String, throwable: Throwable?) {
        val now = timeProvider()
        if (failedImageUrls.size >= MAX_NEGATIVE_CACHE_ENTRIES) {
            failedImageUrls.entries.removeIf { now > it.value.expireAtTimestampMs }
            if (failedImageUrls.size >= MAX_NEGATIVE_CACHE_ENTRIES) return
        }
        val isPermanent = isPermanentError(throwable)
        val ttl = if (isPermanent) PERMANENT_ERROR_TTL_MS else TEMPORARY_ERROR_TTL_MS
        failedImageUrls[url] = NegativeCacheEntry(expireAtTimestampMs = now + ttl, isPermanent = isPermanent)
    }

    private fun recordAnilistFailure(id: Int, throwable: Throwable?) {
        val now = timeProvider()
        if (failedAnilistIds.size >= MAX_NEGATIVE_CACHE_ENTRIES) {
            failedAnilistIds.entries.removeIf { now > it.value.expireAtTimestampMs }
            if (failedAnilistIds.size >= MAX_NEGATIVE_CACHE_ENTRIES) return
        }
        val isPermanent = isPermanentError(throwable)
        val ttl = if (isPermanent) PERMANENT_ERROR_TTL_MS else TEMPORARY_ERROR_TTL_MS
        failedAnilistIds[id] = NegativeCacheEntry(expireAtTimestampMs = now + ttl, isPermanent = isPermanent)
    }

    internal fun isPermanentError(throwable: Throwable?): Boolean {
        if (throwable == null) return false
        if (throwable is java.net.SocketTimeoutException ||
            throwable is java.net.ConnectException ||
            throwable is java.net.UnknownHostException ||
            throwable is java.io.InterruptedIOException
        ) {
            return false
        }
        val msg = throwable.message.orEmpty()
        if (msg.contains("404") || msg.contains("410") || msg.contains("Not Found", ignoreCase = true)) {
            return true
        }
        if (throwable::class.simpleName?.contains("HttpException") == true) {
            if (msg.contains("500") || msg.contains("502") || msg.contains("503") || msg.contains("504")) {
                return false
            }
            return true
        }
        return false
    }

    private fun isSystemDataSaverRestrictingBackground(): Boolean = runCatching {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        cm?.restrictBackgroundStatus == ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED
    }.getOrDefault(false)

    private fun isLowRamDevice(): Boolean = runCatching {
        DeviceUtil.isLowRamDevice(context)
    }.getOrDefault(false)

    /**
     * Prefetch metadata and poster artwork for top Home spotlight and search candidates.
     */
    fun prefetchMediaItems(items: List<HomeMediaItem>, limit: Int = 4) {
        if (items.isEmpty()) return

        val skipImages = sourcePreferences.dataSaver().get() != SourcePreferences.DataSaver.NONE ||
            isLowRamDevice() ||
            isSystemDataSaverRestrictingBackground()
        val targetItems = items.take(limit)

        for (item in targetItems) {
            val key = "item_${item.id}"
            if (inFlightPrefetches.containsKey(key)) continue

            val job = prefetchScope.launch {
                try {
                    // 1. Speculatively prefetch poster into Coil disk/memory cache if data saver is off
                    val coverUrl = item.coverUrl
                    if (!skipImages && !coverUrl.isNullOrBlank() && !isImageNegativelyCached(coverUrl)) {
                        val request = ImageRequest.Builder(context)
                            .data(coverUrl)
                            .size(PREFETCH_IMAGE_WIDTH_PX, PREFETCH_IMAGE_HEIGHT_PX)
                            .precision(Precision.INEXACT)
                            .listener(
                                onError = { _: ImageRequest, result: ErrorResult ->
                                    recordImageFailure(coverUrl, result.throwable)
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
                    if (anilistId != null && anilistId > 0 && !isAnilistIdNegativelyCached(anilistId)) {
                        try {
                            val timedOut = withTimeoutOrNull(ANILIST_PREFETCH_TIMEOUT_MS) {
                                anilistMetadataService.getAnimeById(anilistId)
                                false
                            } ?: true
                            if (timedOut) {
                                recordAnilistFailure(
                                    anilistId,
                                    java.net.SocketTimeoutException("Speculative AniList prefetch timed out"),
                                )
                                logcat(LogPriority.DEBUG) {
                                    "Speculative AniList metadata prefetch timed out for id $anilistId"
                                }
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            recordAnilistFailure(anilistId, e)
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

    /**
     * Cancel in-flight prefetches and clear negative caches under memory pressure.
     */
    fun clearMemoryCaches() {
        cancelAll()
        failedImageUrls.clear()
        failedAnilistIds.clear()
    }

    internal fun inFlightCount(): Int = inFlightPrefetches.size
    internal fun failedImagesCount(): Int = failedImageUrls.size
    internal fun failedAnilistIdsCount(): Int = failedAnilistIds.size
    internal fun getImageNegativeCacheEntry(url: String): NegativeCacheEntry? = failedImageUrls[url]
    internal fun getAnilistNegativeCacheEntry(id: Int): NegativeCacheEntry? = failedAnilistIds[id]
}
