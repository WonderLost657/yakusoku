package tachiyomi.domain.behavioursense.service

import tachiyomi.domain.behavioursense.model.FormatSpecificBaseline
import tachiyomi.domain.behavioursense.model.PersonalBehaviouralBaseline
import tachiyomi.domain.behavioursense.model.RobustDistributionSummary
import tachiyomi.domain.contentsense.model.AnimeContentProfile
import tachiyomi.domain.ytie.model.AnimeBehaviouralFeatures
import tachiyomi.domain.ytie.model.EpisodeTimeline
import tachiyomi.domain.ytie.model.PlaybackSessionRecord
import tachiyomi.domain.ytie.model.SeekDirection
import tachiyomi.domain.ytie.model.TechnicalErrorCategory
import tachiyomi.domain.ytie.model.YtieEventEnvelope
import tachiyomi.domain.ytie.model.YtieEventPayload
import tachiyomi.domain.ytie.model.YtieEventType
import kotlin.math.ceil
import kotlin.math.floor

/**
 * Estimates personal behavioural baselines using robust statistics (medians & quantiles)
 * regularized toward conservative cold-start defaults.
 *
 * Never treats available free time or universal watching cadence as a preference signal,
 * and excludes confounded or suspected-inactivity observations from distorting baselines.
 */
class PersonalBaselineEstimator(
    private val nowUtcMs: () -> Long = System::currentTimeMillis,
) {

    fun estimateBaseline(
        animeFeatures: List<AnimeBehaviouralFeatures>,
        allEvents: List<YtieEventEnvelope>,
        allSessions: List<PlaybackSessionRecord>,
        allTimelines: List<EpisodeTimeline>,
        contentProfiles: Map<String, AnimeContentProfile> = emptyMap(),
        updatedAtUtcMs: Long = nowUtcMs(),
    ): PersonalBehaviouralBaseline {
        val validDetailsDwells = allEvents.asSequence()
            .filter { !it.isImported && it.eventType == YtieEventType.DETAILS_VISIT_END }
            .mapNotNull { ev ->
                val p = ev.payload as? YtieEventPayload.DetailsVisit ?: return@mapNotNull null
                // Exclude likely AFK/inactivity dwells (>10 min with zero secondary interaction and no playback)
                val interacted = p.synopsisExpanded ||
                    p.episodeListInteracted ||
                    p.relatedSelected ||
                    p.sourceChanged ||
                    p.libraryChanged ||
                    p.convertedToPlayback
                if (p.dwellActiveMs <= 0L || (p.dwellActiveMs > INACTIVITY_DWELL_CUTOFF_MS && !interacted)) {
                    null
                } else {
                    p.dwellActiveMs.toDouble()
                }
            }
            .toList()

        val searchRecurrenceSamples = animeFeatures
            .filter { it.searchRecurrenceSessions > 0 }
            .map { it.searchRecurrenceSessions.toDouble() }

        val conversionSamples = animeFeatures
            .filter { it.searchRelatedVisitCount > 0 || it.detailsVisitCount > 0 }
            .map { feat ->
                if (feat.searchRelatedVisitCount > 0) {
                    (feat.searchToPlaybackCount.toDouble() / feat.searchRelatedVisitCount).coerceIn(0.0, 1.0)
                } else {
                    feat.detailsToPlaybackConversionRate.toDouble().coerceIn(0.0, 1.0)
                }
            }

        val cleanSessions = allSessions.filter {
            !it.isImported &&
                !it.isIncomplete &&
                it.errorCategory == TechnicalErrorCategory.NONE &&
                it.activeWatchMs >= MIN_GENUINE_SESSION_MS
        }

        val completionRatios = allTimelines
            .filter { !it.isImported && !it.isIncomplete }
            .mapNotNull { it.coverageRatio()?.toDouble() }

        val watchSessionDurations = cleanSessions.map { it.activeWatchMs.toDouble() }

        val interEpisodeIntervals = allSessions
            .filter { !it.isImported && it.startedAtUtcMs > 0L && it.canonicalAnimeKey != null }
            .groupBy { it.canonicalAnimeKey!! }
            .values
            .flatMap { animeSessions ->
                val firstPerEp = animeSessions
                    .groupBy { it.episodeKey }
                    .values
                    .mapNotNull { eps -> eps.minOfOrNull { it.startedAtUtcMs } }
                    .sorted()
                (1 until firstPerEp.size).mapNotNull { idx ->
                    val diff = firstPerEp[idx] - firstPerEp[idx - 1]
                    diff.takeIf { it in 60_000L..(90L * 86_400_000L) }?.toDouble()
                }
            }

        val revisitIntervals = allEvents
            .filter {
                !it.isImported &&
                    it.eventType == YtieEventType.DETAILS_VISIT_START &&
                    it.canonicalAnimeKey != null
            }
            .groupBy { it.canonicalAnimeKey!! }
            .values
            .flatMap { visits ->
                val times = visits.map { it.occurredAtUtcMs }.filter { it > 0L }.sorted()
                (1 until times.size).mapNotNull { idx ->
                    val diff = times[idx] - times[idx - 1]
                    diff.takeIf { it > 60_000L }?.toDouble()
                }
            }

        val forwardSeekCounts = cleanSessions.map { s ->
            s.seeks.count { it.direction == SeekDirection.FORWARD }.toDouble()
        }
        val backwardSeekCounts = cleanSessions.map { s ->
            s.seeks.count { it.direction == SeekDirection.BACKWARD }.toDouble()
        }
        val pauseDurations = cleanSessions
            .flatMap { it.pauses }
            .filter { it.durationMs in 500L..INACTIVITY_PAUSE_CUTOFF_MS }
            .map { it.durationMs.toDouble() }

        val rewatchRates = animeFeatures
            .filter { it.episodesCompleted > 0 }
            .map { (it.rewatchCount.toDouble() / it.episodesCompleted.coerceAtLeast(1)).coerceIn(0.0, 2.0) }

        val resumptionRates = allTimelines
            .filter { !it.isImported && it.sessionCount > 0 }
            .map { tl ->
                if (tl.sessionCount > 1 && !tl.completed) {
                    1.0
                } else if (tl.sessionCount > 1) {
                    0.5
                } else {
                    0.0
                }
            }

        val formatBaselines = buildFormatBaselines(cleanSessions, allTimelines, contentProfiles)
        val sampleAnimeCount = animeFeatures.size
        val sampleSessionCount = cleanSessions.size
        val overallConf = (
            (sampleAnimeCount.toDouble() / (sampleAnimeCount + COLD_START_PRIOR_WEIGHT)) *
                0.5 +
                (sampleSessionCount.toDouble() / (sampleSessionCount + COLD_START_SESSION_WEIGHT)) *
                0.5
            ).toFloat().coerceIn(0.05f, 0.95f)

        return PersonalBehaviouralBaseline(
            updatedAtUtcMs = updatedAtUtcMs,
            sampleAnimeCount = sampleAnimeCount,
            sampleSessionCount = sampleSessionCount,
            baselineConfidence = overallConf,
            detailsDwellMs = summarize(validDetailsDwells, DEFAULT_DETAILS_DWELL_MS, 6_000.0, 35_000.0, 60_000.0),
            searchRecurrenceSessions = summarize(searchRecurrenceSamples, 1.0, 1.0, 2.0, 3.0),
            searchToPlaybackConversionRate = summarize(conversionSamples, 0.35, 0.15, 0.60, 0.85),
            episodeCompletionRatio = summarize(completionRatios, 0.85, 0.60, 0.95, 1.0),
            watchSessionDurationMs = summarize(
                watchSessionDurations,
                DEFAULT_WATCH_SESSION_MS,
                600_000.0,
                1_500_000.0,
                2_700_000.0,
            ),
            interEpisodeIntervalMs = summarize(
                interEpisodeIntervals,
                DEFAULT_INTER_EPISODE_MS,
                1_800_000.0,
                3 * 86_400_000.0,
                7 * 86_400_000.0,
            ),
            revisitIntervalMs = summarize(
                revisitIntervals,
                86_400_000.0,
                3_600_000.0,
                7 * 86_400_000.0,
                21 * 86_400_000.0,
            ),
            forwardSeekCountPerSession = summarize(forwardSeekCounts, 1.0, 0.0, 2.0, 4.0),
            backwardSeekCountPerSession = summarize(backwardSeekCounts, 0.5, 0.0, 1.0, 3.0),
            pauseDurationMs = summarize(pauseDurations, 15_000.0, 4_000.0, 45_000.0, 120_000.0),
            rewatchRate = summarize(rewatchRates, 0.05, 0.0, 0.15, 0.40),
            resumptionRate = summarize(resumptionRates, 0.20, 0.0, 0.40, 0.70),
            formatBaselines = formatBaselines,
        )
    }

    private fun buildFormatBaselines(
        cleanSessions: List<PlaybackSessionRecord>,
        allTimelines: List<EpisodeTimeline>,
        contentProfiles: Map<String, AnimeContentProfile>,
    ): Map<String, FormatSpecificBaseline> {
        if (contentProfiles.isEmpty()) return emptyMap()
        val sessionsByFormat = cleanSessions.groupBy { s ->
            s.canonicalAnimeKey?.let { contentProfiles[it]?.format?.uppercase() }
        }.filterKeys { !it.isNullOrBlank() }

        val timelinesByFormat = allTimelines.filter { !it.isImported }.groupBy { tl ->
            tl.canonicalAnimeKey?.let { contentProfiles[it]?.format?.uppercase() }
        }.filterKeys { !it.isNullOrBlank() }

        val formats = (sessionsByFormat.keys + timelinesByFormat.keys).filterNotNull().distinct()
        return buildMap {
            for (fmt in formats) {
                val fmtSessions = sessionsByFormat[fmt].orEmpty()
                val fmtTimelines = timelinesByFormat[fmt].orEmpty()
                val distinctAnime = (
                    fmtSessions.mapNotNull { it.canonicalAnimeKey } +
                        fmtTimelines.mapNotNull { it.canonicalAnimeKey }
                    ).distinct().size
                if (distinctAnime < 2) continue

                val defaultDur = when (fmt) {
                    "MOVIE" -> 5_400_000.0
                    "TV_SHORT" -> 300_000.0
                    else -> DEFAULT_WATCH_SESSION_MS
                }
                val comp = fmtTimelines.mapNotNull { it.coverageRatio()?.toDouble() }
                val dur = fmtSessions.map { it.activeWatchMs.toDouble() }
                val inter = fmtSessions.groupBy { it.canonicalAnimeKey }.values.flatMap { group ->
                    val times = group.groupBy { it.episodeKey }.values
                        .mapNotNull { eps -> eps.minOfOrNull { it.startedAtUtcMs } }
                        .sorted()
                    (1 until times.size).mapNotNull { i ->
                        (times[i] - times[i - 1]).takeIf { it in 60_000L..(90L * 86_400_000L) }?.toDouble()
                    }
                }
                put(
                    fmt,
                    FormatSpecificBaseline(
                        format = fmt,
                        sampleAnimeCount = distinctAnime,
                        episodeCompletionRatio = summarize(comp, 0.85, 0.60, 0.95, 1.0),
                        watchSessionDurationMs = summarize(
                            dur,
                            defaultDur,
                            defaultDur * 0.5,
                            defaultDur * 1.25,
                            defaultDur * 2.0,
                        ),
                        interEpisodeIntervalMs = summarize(
                            inter,
                            DEFAULT_INTER_EPISODE_MS,
                            1_800_000.0,
                            3 * 86_400_000.0,
                            7 * 86_400_000.0,
                        ),
                    ),
                )
            }
        }
    }

    /**
     * Computes regularized quantiles blending empirical quantiles with conservative priors
     * so sparse histories remain stable and never jump on a single anomalous observation.
     */
    fun summarize(
        samples: List<Double>,
        priorMedian: Double,
        priorQ25: Double,
        priorQ75: Double,
        priorP90: Double,
        priorWeight: Double = COLD_START_PRIOR_WEIGHT,
    ): RobustDistributionSummary {
        if (samples.isEmpty()) {
            return RobustDistributionSummary(
                sampleCount = 0,
                median = priorMedian,
                q25 = priorQ25,
                q75 = priorQ75,
                p90 = priorP90,
                confidence = 0.10f,
            )
        }
        val sorted = samples.sorted()
        val n = sorted.size
        val w = n.toDouble() / (n.toDouble() + priorWeight)
        val empMed = quantile(sorted, 0.50)
        val empQ25 = quantile(sorted, 0.25)
        val empQ75 = quantile(sorted, 0.75)
        val empP90 = quantile(sorted, 0.90)

        val med = w * empMed + (1.0 - w) * priorMedian
        val q25 = minOf(med, w * empQ25 + (1.0 - w) * priorQ25)
        val q75 = maxOf(med, w * empQ75 + (1.0 - w) * priorQ75)
        val p90 = maxOf(q75, w * empP90 + (1.0 - w) * priorP90)
        val conf = (0.10 + 0.85 * w).toFloat().coerceIn(0.10f, 0.95f)

        return RobustDistributionSummary(
            sampleCount = n,
            median = med,
            q25 = q25,
            q75 = q75,
            p90 = p90,
            confidence = conf,
        )
    }

    private fun quantile(sorted: List<Double>, q: Double): Double {
        if (sorted.size == 1) return sorted.first()
        val pos = q.coerceIn(0.0, 1.0) * (sorted.size - 1)
        val lo = floor(pos).toInt()
        val hi = ceil(pos).toInt()
        val frac = pos - lo
        return sorted[lo] * (1.0 - frac) + sorted[hi] * frac
    }

    companion object {
        const val COLD_START_PRIOR_WEIGHT = 5.0
        const val COLD_START_SESSION_WEIGHT = 10.0
        const val MIN_GENUINE_SESSION_MS = 15_000L
        const val INACTIVITY_DWELL_CUTOFF_MS = 10L * 60_000L
        const val INACTIVITY_PAUSE_CUTOFF_MS = 30L * 60_000L
        const val DEFAULT_DETAILS_DWELL_MS = 18_000.0
        const val DEFAULT_WATCH_SESSION_MS = 1_200_000.0
        const val DEFAULT_INTER_EPISODE_MS = 86_400_000.0
    }
}
