package tachiyomi.domain.contentsense.model

import kotlinx.serialization.Serializable
import kotlin.math.abs

@Serializable
enum class AlignmentStrategy {
    EXACT_EDITION_MATCH,
    VERIFIED_REFERENCE_MAPPING,
    KNOWN_CONSTANT_OFFSET,
    PIECEWISE_LINEAR_MAPPING,
    UNCERTAIN_ALIGNMENT,
    UNKNOWN_ALIGNMENT,
    INCOMPATIBLE_EDITION,
}

@Serializable
data class AlignmentAnchor(
    val observedMs: Long,
    val referenceMs: Long,
    val label: String? = null,
)

@Serializable
data class EditionTimelineAlignment(
    val alignmentId: String,
    val canonicalAnimeKey: String,
    val episodeKey: String,
    val observedEditionKey: String,
    val referenceEditionKey: String,
    val strategy: AlignmentStrategy,
    val offsetMs: Long = 0L,
    val scaleFactor: Float = 1.0f,
    val piecewiseAnchors: List<AlignmentAnchor> = emptyList(),
    val confidence: Float = 0.0f,
    val reason: String? = null,
    val updatedAtUtcMs: Long = 0L,
) {
    val isSceneAlignable: Boolean
        get() = when (strategy) {
            AlignmentStrategy.EXACT_EDITION_MATCH,
            AlignmentStrategy.VERIFIED_REFERENCE_MAPPING,
            AlignmentStrategy.KNOWN_CONSTANT_OFFSET,
            AlignmentStrategy.PIECEWISE_LINEAR_MAPPING,
            -> confidence >= MIN_SCENE_ALIGNMENT_CONFIDENCE

            AlignmentStrategy.UNCERTAIN_ALIGNMENT,
            AlignmentStrategy.UNKNOWN_ALIGNMENT,
            AlignmentStrategy.INCOMPATIBLE_EDITION,
            -> false
        }

    companion object {
        const val MIN_SCENE_ALIGNMENT_CONFIDENCE = 0.70f
    }
}

@Serializable
data class AlignedIntervalResult(
    val referenceStartMs: Long?,
    val referenceEndMs: Long?,
    val strategy: AlignmentStrategy,
    val confidence: Float,
    val canAttachToScene: Boolean,
    val reason: String? = null,
)

/**
 * Aligns observed playback timeline intervals (tied to a specific [observedEditionKey])
 * onto a reference scene-annotation timeline ([referenceEditionKey]).
 *
 * Principle: Never assume two editions share scene positions merely because durations
 * are similar. Without verified mapping evidence, restrict attachment to Episode/Anime level.
 */
object TimelineAlignmentEngine {

    fun alignInterval(
        observedStartMs: Long,
        observedEndMs: Long,
        observedEditionKey: String,
        referenceEditionKey: String?,
        alignment: EditionTimelineAlignment? = null,
        observedDurationMs: Long? = null,
        referenceDurationMs: Long? = null,
    ): AlignedIntervalResult {
        if (observedEndMs <= observedStartMs || observedStartMs < 0L) {
            return AlignedIntervalResult(
                referenceStartMs = null,
                referenceEndMs = null,
                strategy = AlignmentStrategy.UNKNOWN_ALIGNMENT,
                confidence = 0f,
                canAttachToScene = false,
                reason = "invalid_observed_interval",
            )
        }

        if (referenceEditionKey.isNullOrBlank()) {
            return AlignedIntervalResult(
                referenceStartMs = null,
                referenceEndMs = null,
                strategy = AlignmentStrategy.UNKNOWN_ALIGNMENT,
                confidence = 0f,
                canAttachToScene = false,
                reason = "missing_reference_edition",
            )
        }

        // 1. Exact edition key match
        if (observedEditionKey == referenceEditionKey) {
            return AlignedIntervalResult(
                referenceStartMs = observedStartMs,
                referenceEndMs = observedEndMs,
                strategy = AlignmentStrategy.EXACT_EDITION_MATCH,
                confidence = 1.0f,
                canAttachToScene = true,
                reason = "exact_edition_key",
            )
        }

        // 2. No explicit alignment record: even if durations are similar, NEVER assume identical positions!
        if (alignment == null) {
            val durNote = if (observedDurationMs != null &&
                referenceDurationMs != null &&
                observedDurationMs > 0L &&
                referenceDurationMs > 0L &&
                abs(observedDurationMs - referenceDurationMs) > MAX_COMPATIBLE_DURATION_DIFF_MS
            ) {
                "incompatible_edition_duration_mismatch"
            } else {
                "unverified_different_edition"
            }
            return AlignedIntervalResult(
                referenceStartMs = null,
                referenceEndMs = null,
                strategy = if (durNote == "incompatible_edition_duration_mismatch") {
                    AlignmentStrategy.INCOMPATIBLE_EDITION
                } else {
                    AlignmentStrategy.UNKNOWN_ALIGNMENT
                },
                confidence = 0f,
                canAttachToScene = false,
                reason = durNote,
            )
        }

        if (alignment.observedEditionKey != observedEditionKey ||
            alignment.referenceEditionKey != referenceEditionKey
        ) {
            return AlignedIntervalResult(
                referenceStartMs = null,
                referenceEndMs = null,
                strategy = AlignmentStrategy.UNKNOWN_ALIGNMENT,
                confidence = 0f,
                canAttachToScene = false,
                reason = "alignment_edition_mismatch",
            )
        }

        return when (alignment.strategy) {
            AlignmentStrategy.EXACT_EDITION_MATCH -> AlignedIntervalResult(
                referenceStartMs = observedStartMs,
                referenceEndMs = observedEndMs,
                strategy = AlignmentStrategy.EXACT_EDITION_MATCH,
                confidence = alignment.confidence.coerceIn(0f, 1f),
                canAttachToScene = alignment.isSceneAlignable,
                reason = alignment.reason,
            )

            AlignmentStrategy.VERIFIED_REFERENCE_MAPPING,
            AlignmentStrategy.KNOWN_CONSTANT_OFFSET,
            -> {
                val mappedStart = ((observedStartMs * alignment.scaleFactor.toDouble()) + alignment.offsetMs)
                    .toLong().coerceAtLeast(0L)
                val mappedEnd = ((observedEndMs * alignment.scaleFactor.toDouble()) + alignment.offsetMs)
                    .toLong().coerceAtLeast(mappedStart)
                if (mappedEnd <= mappedStart || !alignment.isSceneAlignable) {
                    AlignedIntervalResult(
                        referenceStartMs = null,
                        referenceEndMs = null,
                        strategy = AlignmentStrategy.UNCERTAIN_ALIGNMENT,
                        confidence = alignment.confidence,
                        canAttachToScene = false,
                        reason = alignment.reason ?: "insufficient_confidence_or_empty_mapped_span",
                    )
                } else {
                    AlignedIntervalResult(
                        referenceStartMs = mappedStart,
                        referenceEndMs = mappedEnd,
                        strategy = alignment.strategy,
                        confidence = alignment.confidence,
                        canAttachToScene = true,
                        reason = alignment.reason,
                    )
                }
            }

            AlignmentStrategy.PIECEWISE_LINEAR_MAPPING -> {
                val anchors = alignment.piecewiseAnchors.sortedBy { it.observedMs }
                if (anchors.size < 2 || !alignment.isSceneAlignable) {
                    AlignedIntervalResult(
                        referenceStartMs = null,
                        referenceEndMs = null,
                        strategy = AlignmentStrategy.UNCERTAIN_ALIGNMENT,
                        confidence = alignment.confidence,
                        canAttachToScene = false,
                        reason = "insufficient_piecewise_anchors",
                    )
                } else {
                    val mappedStart = mapPiecewise(observedStartMs, anchors).coerceAtLeast(0L)
                    val mappedEnd = mapPiecewise(observedEndMs, anchors).coerceAtLeast(mappedStart)
                    if (mappedEnd <= mappedStart) {
                        AlignedIntervalResult(
                            referenceStartMs = null,
                            referenceEndMs = null,
                            strategy = AlignmentStrategy.UNCERTAIN_ALIGNMENT,
                            confidence = alignment.confidence,
                            canAttachToScene = false,
                            reason = "degenerate_piecewise_interval",
                        )
                    } else {
                        AlignedIntervalResult(
                            referenceStartMs = mappedStart,
                            referenceEndMs = mappedEnd,
                            strategy = AlignmentStrategy.PIECEWISE_LINEAR_MAPPING,
                            confidence = alignment.confidence,
                            canAttachToScene = true,
                            reason = alignment.reason,
                        )
                    }
                }
            }

            AlignmentStrategy.UNCERTAIN_ALIGNMENT,
            AlignmentStrategy.UNKNOWN_ALIGNMENT,
            AlignmentStrategy.INCOMPATIBLE_EDITION,
            -> AlignedIntervalResult(
                referenceStartMs = null,
                referenceEndMs = null,
                strategy = alignment.strategy,
                confidence = alignment.confidence,
                canAttachToScene = false,
                reason = alignment.reason ?: alignment.strategy.name.lowercase(),
            )
        }
    }

    private fun mapPiecewise(obsMs: Long, sortedAnchors: List<AlignmentAnchor>): Long {
        if (obsMs <= sortedAnchors.first().observedMs) {
            val first = sortedAnchors.first()
            return (first.referenceMs + (obsMs - first.observedMs)).coerceAtLeast(0L)
        }
        if (obsMs >= sortedAnchors.last().observedMs) {
            val last = sortedAnchors.last()
            return (last.referenceMs + (obsMs - last.observedMs)).coerceAtLeast(0L)
        }
        for (i in 0 until sortedAnchors.size - 1) {
            val a = sortedAnchors[i]
            val b = sortedAnchors[i + 1]
            if (obsMs in a.observedMs..b.observedMs) {
                val spanObs = (b.observedMs - a.observedMs).coerceAtLeast(1L)
                val t = (obsMs - a.observedMs).toDouble() / spanObs.toDouble()
                return (a.referenceMs + t * (b.referenceMs - a.referenceMs)).toLong()
            }
        }
        return obsMs
    }

    const val MAX_COMPATIBLE_DURATION_DIFF_MS = 10_000L
}
