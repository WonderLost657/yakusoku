package eu.kanade.tachiyomi.data.tasterank

import eu.kanade.tachiyomi.ui.home.RecommendationResult
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import tachiyomi.domain.tasterank.model.LanguageCompatibilityMode
import tachiyomi.domain.tasterank.model.RecommendationContext
import tachiyomi.domain.tasterank.model.TasteRankEngineMode
import tachiyomi.domain.tasterank.model.TasteRankScoreBreakdown
import tachiyomi.domain.tasterank.model.UnknownLanguagePolicy
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

data class TasteRankCacheKey(
    val context: RecommendationContext,
    val profileRevision: Long,
    val catalogFingerprint: String,
    val explicitPrefHash: Int,
    val effectiveProfileHash: Int,
    val dismissedHash: Int,
    val feedbackClock: Long,
    val engineMode: TasteRankEngineMode,
    val languageMode: LanguageCompatibilityMode,
    val unknownLanguagePolicy: UnknownLanguagePolicy,
    val excludeCompleted: Boolean,
    val excludeLibrary: Boolean,
    val allowAdult: Boolean,
    val limit: Int,
    val seedAnimeKey: String?,
    val diversityLambda: Float,
    val ytieRecordingEnabled: Boolean,
    val invalidationEpoch: Long,
    val recentShownCountsHash: Int = 0,
    val trackerSyncedAtUtcMs: Long = 0L,
)

data class CachedTasteRankOutput(
    val recommendationResult: RecommendationResult,
    val algorithmVersion: String,
    val profileRevision: Long,
    val context: RecommendationContext,
    val breakdowns: Map<String, TasteRankScoreBreakdown>,
    val cachedAtUtcMs: Long,
)

/**
 * Bounded, revision- and epoch-keyed recommendation cache for TasteRank.
 * Automatically invalidates on profile revision, catalog fingerprint, preference,
 * feedback, deletion, or reset changes.
 */
class TasteRankRecommendationCache(
    private val maxEntries: Int = 24,
    private val ttlMs: Long = 10 * 60 * 1000L,
    private val nowUtcMs: () -> Long = System::currentTimeMillis,
) {
    private val cache = ConcurrentHashMap<TasteRankCacheKey, CachedTasteRankOutput>()
    private val epoch = AtomicLong(0L)

    internal val transferChanges = MutableSharedFlow<Unit>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    fun currentEpoch(): Long = epoch.get()

    fun get(key: TasteRankCacheKey): CachedTasteRankOutput? {
        if (key.invalidationEpoch != epoch.get()) return null
        val entry = cache[key] ?: return null
        if ((nowUtcMs() - entry.cachedAtUtcMs) > ttlMs) {
            cache.remove(key)
            return null
        }
        return entry
    }

    fun put(key: TasteRankCacheKey, value: CachedTasteRankOutput) {
        if (key.invalidationEpoch != epoch.get()) return
        if (cache.size >= maxEntries) {
            val oldest = cache.entries.minByOrNull { it.value.cachedAtUtcMs }?.key
            if (oldest != null) cache.remove(oldest)
        }
        cache[key] = value
    }

    fun invalidateAll() {
        epoch.incrementAndGet()
        cache.clear()
    }

    fun invalidateForAnime(canonicalAnimeKey: String) {
        epoch.incrementAndGet()
        cache.entries.removeIf { (_, v) ->
            v.breakdowns.values.any { it.canonicalAnimeKey == canonicalAnimeKey } ||
                v.recommendationResult.items.any { it.id == canonicalAnimeKey }
        }
    }
}
