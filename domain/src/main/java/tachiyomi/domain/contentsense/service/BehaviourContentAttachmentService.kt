package tachiyomi.domain.contentsense.service

import tachiyomi.domain.contentsense.model.AlignmentStrategy
import tachiyomi.domain.contentsense.model.AttachmentAnalysisResult
import tachiyomi.domain.contentsense.model.BehaviourContentEvidenceAttachment
import tachiyomi.domain.contentsense.model.ContentLevel
import tachiyomi.domain.contentsense.model.ContentTaxonomyRegistry
import tachiyomi.domain.contentsense.model.EditionTimelineAlignment
import tachiyomi.domain.contentsense.model.FeatureAttachmentSummary
import tachiyomi.domain.contentsense.model.FeaturePresenceState
import tachiyomi.domain.contentsense.model.HierarchicalAnimeContent
import tachiyomi.domain.contentsense.model.ObservedInteractionKind
import tachiyomi.domain.contentsense.model.SceneContentAnnotation
import tachiyomi.domain.contentsense.model.TimelineAlignmentEngine
import tachiyomi.domain.contentsense.model.UnanalyzableIntervalReport
import tachiyomi.domain.contentsense.model.UnanalyzableReason
import tachiyomi.domain.ytie.model.AnimeBehaviouralFeatures
import tachiyomi.domain.ytie.model.EpisodeTimeline
import tachiyomi.domain.ytie.model.EvidenceQuality
import tachiyomi.domain.ytie.model.PauseObservation
import tachiyomi.domain.ytie.model.SeekDirection
import tachiyomi.domain.ytie.model.SeekObservation
import tachiyomi.domain.ytie.model.YtieContentRef
import tachiyomi.domain.ytie.service.YtieFeatureExtractor

/**
 * Integrates Phase 1A behavioural observations with ContentSense hierarchical content
 * representations and playback timeline alignments.
 *
 * Strictly neutral: records observed behavioural-to-content attachments without
 * interpreting preference (rewind != enjoyment, skip != dislike).
 */
class BehaviourContentAttachmentService(
    private val featureExtractor: YtieFeatureExtractor = YtieFeatureExtractor(),
    private val nowUtcMs: () -> Long = System::currentTimeMillis,
) {

    fun attachForAnime(
        content: HierarchicalAnimeContent,
        animeFeatures: AnimeBehaviouralFeatures?,
        timelines: List<EpisodeTimeline>,
        alignmentsByKey: Map<String, EditionTimelineAlignment> = emptyMap(),
        includeSpoilers: Boolean = false,
        createdAtUtcMs: Long = nowUtcMs(),
    ): AttachmentAnalysisResult {
        val attachments = mutableListOf<BehaviourContentEvidenceAttachment>()
        val unanalyzable = mutableListOf<UnanalyzableIntervalReport>()
        val animeKey = content.anime.canonicalAnimeKey

        // 1. Anime-level attachments (details visits, completed/rewatch/explicit reactions)
        val visibleAnimeFeatures = content.anime.visibleFeatures(includeSpoilers = includeSpoilers)
        if (animeFeatures != null && visibleAnimeFeatures.isNotEmpty()) {
            val interactionKind = when {
                animeFeatures.rewatchCount > 0 -> ObservedInteractionKind.REWATCHED_EPISODE
                animeFeatures.explicitReaction != null -> ObservedInteractionKind.EXPLICIT_REACTION
                animeFeatures.episodesCompleted > 0 -> ObservedInteractionKind.COMPLETED_EPISODE
                animeFeatures.activeDetailsDwellMs > 0L -> ObservedInteractionKind.DETAILS_DWELL
                else -> ObservedInteractionKind.ACTIVE_WATCH
            }
            val behaviouralRef = "anime_agg:$animeKey"
            for (feat in visibleAnimeFeatures) {
                attachments.add(
                    buildAttachment(
                        canonicalAnimeKey = animeKey,
                        episodeKey = null,
                        sceneId = null,
                        behaviouralEvidenceId = behaviouralRef,
                        contentLevel = ContentLevel.ANIME,
                        featureId = feat.featureId,
                        interaction = interactionKind,
                        startMs = null,
                        endMs = null,
                        alignmentStrategy = AlignmentStrategy.EXACT_EDITION_MATCH,
                        contentConfidence = feat.confidence,
                        alignmentConfidence = 1.0f,
                        evidenceQuality = animeFeatures.evidenceQuality,
                        createdAtUtcMs = createdAtUtcMs,
                    ),
                )
            }
        }

        // 2. Episode-level and Scene-level timeline interval attachments
        for (timeline in timelines) {
            val epKey = timeline.episodeKey
            val epQuality = when {
                timeline.isImported -> EvidenceQuality.LEGACY_IMPORTED
                timeline.isIncomplete -> EvidenceQuality.PARTIAL_RECORDED
                else -> EvidenceQuality.CONFIRMED_RECORDED
            }
            val epProfile = content.episodeByKey(epKey)
            val epFeatures = epProfile?.features?.filter {
                it.presenceState == FeaturePresenceState.PRESENT && (includeSpoilers || !it.isSpoilerSensitive)
            }.orEmpty()

            // Attach episode-level features if episode metadata exists
            if (epFeatures.isNotEmpty()) {
                val epInteraction = when {
                    timeline.rewatchCount > 0 -> ObservedInteractionKind.REWATCHED_EPISODE
                    timeline.completed -> ObservedInteractionKind.COMPLETED_EPISODE
                    else -> ObservedInteractionKind.ACTIVE_WATCH
                }
                for (feat in epFeatures) {
                    attachments.add(
                        buildAttachment(
                            canonicalAnimeKey = animeKey,
                            episodeKey = epKey,
                            sceneId = null,
                            behaviouralEvidenceId = "timeline:$epKey:${timeline.editionKey}",
                            contentLevel = ContentLevel.EPISODE,
                            featureId = feat.featureId,
                            interaction = epInteraction,
                            startMs = 0L,
                            endMs = timeline.episodeDurationMs,
                            alignmentStrategy = AlignmentStrategy.EXACT_EDITION_MATCH,
                            contentConfidence = feat.confidence,
                            alignmentConfidence = 1.0f,
                            evidenceQuality = epQuality,
                            createdAtUtcMs = createdAtUtcMs,
                        ),
                    )
                }
            }

            // Attach scene-level intervals ONLY when scene annotations AND verified alignment exist
            val scenes = content.scenesForEpisode(epKey).filter { includeSpoilers || !it.isSpoilerSensitive }
            val intervalsToAnalyze = timeline.intervals.map { interval ->
                val interaction = if (interval.visitCount > 1) {
                    ObservedInteractionKind.REPLAYED_INTERVAL
                } else {
                    ObservedInteractionKind.ACTIVE_WATCH
                }
                Triple(interval.startMs, interval.endMs, interaction)
            } +
                timeline.skippedIntervals().map { skip ->
                    Triple(skip.startMs, skip.endMs, ObservedInteractionKind.SKIPPED_INTERVAL)
                }

            if (scenes.isEmpty()) {
                for ((startMs, endMs, interaction) in intervalsToAnalyze) {
                    unanalyzable.add(
                        UnanalyzableIntervalReport(
                            canonicalAnimeKey = animeKey,
                            episodeKey = epKey,
                            editionKey = timeline.editionKey,
                            intervalStartMs = startMs,
                            intervalEndMs = endMs,
                            observedInteraction = interaction,
                            reason = UnanalyzableReason.MISSING_SCENE_METADATA,
                        ),
                    )
                }
                continue
            }

            for ((startMs, endMs, interaction) in intervalsToAnalyze) {
                var matchedAnyScene = false
                var sawIncompatible = false
                var sawUnknownAlign = false

                for (scene in scenes) {
                    val refEd = scene.referenceEditionKey
                    val alignmentRecord = if (refEd != null) {
                        alignmentsByKey["$epKey|${timeline.editionKey}|$refEd"]
                    } else {
                        null
                    }
                    val aligned = TimelineAlignmentEngine.alignInterval(
                        observedStartMs = startMs,
                        observedEndMs = endMs,
                        observedEditionKey = timeline.editionKey,
                        referenceEditionKey = refEd,
                        alignment = alignmentRecord,
                        observedDurationMs = timeline.episodeDurationMs,
                    )
                    if (!aligned.canAttachToScene ||
                        aligned.referenceStartMs == null ||
                        aligned.referenceEndMs == null
                    ) {
                        if (aligned.strategy == AlignmentStrategy.INCOMPATIBLE_EDITION) {
                            sawIncompatible = true
                        } else {
                            sawUnknownAlign = true
                        }
                        continue
                    }

                    if (!scene.overlaps(aligned.referenceStartMs, aligned.referenceEndMs)) continue
                    matchedAnyScene = true

                    val sceneFeatures = (scene.features + scene.dialogueDerivedFeatures)
                        .filter {
                            it.presenceState == FeaturePresenceState.PRESENT &&
                                (includeSpoilers || !it.isSpoilerSensitive)
                        }
                        .distinctBy { it.featureId }

                    if (sceneFeatures.isEmpty()) {
                        // Still record scene-type feature if mapped cleanly in taxonomy
                        val typeFeatureId = sceneTypeToFeatureId(scene.sceneType)
                        if (typeFeatureId != null) {
                            attachments.add(
                                buildAttachment(
                                    canonicalAnimeKey = animeKey,
                                    episodeKey = epKey,
                                    sceneId = scene.sceneId,
                                    behaviouralEvidenceId = "timeline:$epKey:${timeline.editionKey}:$startMs-$endMs",
                                    contentLevel = ContentLevel.SCENE,
                                    featureId = typeFeatureId,
                                    interaction = interaction,
                                    startMs = startMs,
                                    endMs = endMs,
                                    alignmentStrategy = aligned.strategy,
                                    contentConfidence = scene.annotationConfidence,
                                    alignmentConfidence = aligned.confidence,
                                    evidenceQuality = epQuality,
                                    createdAtUtcMs = createdAtUtcMs,
                                ),
                            )
                        }
                    } else {
                        for (sf in sceneFeatures) {
                            attachments.add(
                                buildAttachment(
                                    canonicalAnimeKey = animeKey,
                                    episodeKey = epKey,
                                    sceneId = scene.sceneId,
                                    behaviouralEvidenceId = "timeline:$epKey:${timeline.editionKey}:$startMs-$endMs",
                                    contentLevel = ContentLevel.SCENE,
                                    featureId = sf.featureId,
                                    interaction = interaction,
                                    startMs = startMs,
                                    endMs = endMs,
                                    alignmentStrategy = aligned.strategy,
                                    contentConfidence = sf.confidence,
                                    alignmentConfidence = aligned.confidence,
                                    evidenceQuality = epQuality,
                                    createdAtUtcMs = createdAtUtcMs,
                                ),
                            )
                        }
                    }
                }

                if (!matchedAnyScene && (sawIncompatible || sawUnknownAlign)) {
                    unanalyzable.add(
                        UnanalyzableIntervalReport(
                            canonicalAnimeKey = animeKey,
                            episodeKey = epKey,
                            editionKey = timeline.editionKey,
                            intervalStartMs = startMs,
                            intervalEndMs = endMs,
                            observedInteraction = interaction,
                            reason = if (sawIncompatible) {
                                UnanalyzableReason.INCOMPATIBLE_EDITION
                            } else {
                                UnanalyzableReason.UNKNOWN_ALIGNMENT
                            },
                        ),
                    )
                }
            }
        }

        // Also keep Phase 1A ContentSenseAttachment contract helper usable
        if (timelines.isNotEmpty() && visibleAnimeFeatures.isNotEmpty()) {
            featureExtractor.buildContentSenseAttachment(
                canonicalAnimeKey = animeKey,
                timeline = timelines.first(),
                anilistId = content.anime.identity.anilistId,
                genres = content.anime.genres,
            )
        }

        return AttachmentAnalysisResult(
            attachments = attachments.distinctBy { it.attachmentId },
            unanalyzableIntervals = unanalyzable,
        )
    }

    /**
     * Query 1: Which anime characteristics are associated with the user's most revisited anime?
     */
    fun queryMostRevisitedAnimeFeatures(
        animeFeatures: List<AnimeBehaviouralFeatures>,
        attachments: List<BehaviourContentEvidenceAttachment>,
        includeSpoilers: Boolean = false,
        limit: Int = 20,
    ): List<FeatureAttachmentSummary> {
        val revisitedKeys = animeFeatures
            .filter { it.detailsVisitCount >= 2 || it.rewatchCount > 0 || it.playbackSessionCount >= 2 }
            .sortedByDescending { it.detailsVisitCount + it.rewatchCount * 3 + it.playbackSessionCount }
            .map { it.canonicalAnimeKey }
            .toSet()
        return summarizeFeatures(
            attachments = attachments.filter { it.canonicalAnimeKey in revisitedKeys },
            includeSpoilers = includeSpoilers,
            limit = limit,
        )
    }

    /**
     * Query 2: Which episode characteristics are associated with repeated viewing?
     */
    fun queryRepeatedViewingEpisodeFeatures(
        attachments: List<BehaviourContentEvidenceAttachment>,
        includeSpoilers: Boolean = false,
        limit: Int = 20,
    ): List<FeatureAttachmentSummary> {
        val repeated = attachments.filter {
            it.contentLevel == ContentLevel.EPISODE &&
                (
                    it.observedInteraction == ObservedInteractionKind.REWATCHED_EPISODE ||
                        it.observedInteraction == ObservedInteractionKind.REPLAYED_INTERVAL
                    )
        }
        return summarizeFeatures(repeated, includeSpoilers, limit)
    }

    /**
     * Query 3: What known content features overlap with frequently replayed intervals?
     */
    fun queryFrequentlyReplayedIntervalFeatures(
        attachments: List<BehaviourContentEvidenceAttachment>,
        includeSpoilers: Boolean = false,
        limit: Int = 20,
    ): List<FeatureAttachmentSummary> {
        val replayed = attachments.filter {
            it.observedInteraction == ObservedInteractionKind.REPLAYED_INTERVAL
        }
        return summarizeFeatures(replayed, includeSpoilers, limit)
    }

    /**
     * Query 4: Which scene annotations overlap with a specific pause or seek?
     */
    fun queryScenesForPauseOrSeek(
        scenes: List<SceneContentAnnotation>,
        observedEditionKey: String,
        pause: PauseObservation? = null,
        seek: SeekObservation? = null,
        alignment: EditionTimelineAlignment? = null,
        includeSpoilers: Boolean = false,
    ): List<SceneContentAnnotation> {
        val targetPos = pause?.positionMs ?: seek?.toMs ?: return emptyList()
        val windowStart = (targetPos - 1_000L).coerceAtLeast(0L)
        val windowEnd = targetPos + 1_000L
        return scenes.filter { scene ->
            if (!includeSpoilers && scene.isSpoilerSensitive) return@filter false
            val aligned = TimelineAlignmentEngine.alignInterval(
                observedStartMs = windowStart,
                observedEndMs = windowEnd,
                observedEditionKey = observedEditionKey,
                referenceEditionKey = scene.referenceEditionKey,
                alignment = alignment,
            )
            aligned.canAttachToScene &&
                aligned.referenceStartMs != null &&
                aligned.referenceEndMs != null &&
                scene.overlaps(aligned.referenceStartMs, aligned.referenceEndMs)
        }
    }

    /**
     * Query 5: Which characteristics recur across multiple independently observed viewing experiences?
     */
    fun queryRecurringCrossExperienceFeatures(
        attachments: List<BehaviourContentEvidenceAttachment>,
        minDistinctAnime: Int = 2,
        includeSpoilers: Boolean = false,
        limit: Int = 20,
    ): List<FeatureAttachmentSummary> {
        return summarizeFeatures(attachments, includeSpoilers, limit = Int.MAX_VALUE)
            .filter { it.distinctAnimeCount >= minDistinctAnime }
            .take(limit)
    }

    /**
     * Query 6: Which scenes/intervals cannot be analyzed because metadata or alignment is unavailable?
     */
    fun queryUnanalyzableIntervals(
        analysis: AttachmentAnalysisResult,
    ): List<UnanalyzableIntervalReport> {
        return analysis.unanalyzableIntervals
    }

    fun summarizeFeatures(
        attachments: List<BehaviourContentEvidenceAttachment>,
        includeSpoilers: Boolean = false,
        limit: Int = 20,
    ): List<FeatureAttachmentSummary> {
        if (attachments.isEmpty()) return emptyList()
        return attachments
            .groupBy { it.contentFeatureId }
            .mapNotNull { (featureId, group) ->
                val tax = ContentTaxonomyRegistry.getById(featureId) ?: return@mapNotNull null
                if (!includeSpoilers && tax.isSpoilerSensitive) return@mapNotNull null
                FeatureAttachmentSummary(
                    featureId = featureId,
                    displayName = tax.displayName,
                    dimension = tax.dimension,
                    attachmentCount = group.size,
                    distinctAnimeCount = group.map { it.canonicalAnimeKey }.distinct().size,
                    distinctEpisodeCount = group.mapNotNull { it.episodeKey }.distinct().size,
                    avgContentConfidence = group.map { it.contentConfidence }.average().toFloat(),
                    avgAlignmentConfidence = group.map { it.alignmentConfidence }.average().toFloat(),
                    isSpoilerSensitive = tax.isSpoilerSensitive,
                )
            }
            .sortedWith(
                compareByDescending<FeatureAttachmentSummary> { it.distinctAnimeCount }
                    .thenByDescending { it.attachmentCount }
                    .thenByDescending { it.avgContentConfidence },
            )
            .take(limit)
    }

    private fun sceneTypeToFeatureId(sceneType: tachiyomi.domain.contentsense.model.SceneType): String? {
        return when (sceneType) {
            tachiyomi.domain.contentsense.model.SceneType.STRATEGIC_REVELATION -> "scene.strategic_revelation"
            tachiyomi.domain.contentsense.model.SceneType.NEGOTIATION -> "scene.negotiation"
            tachiyomi.domain.contentsense.model.SceneType.PSYCHOLOGICAL_CONFRONTATION ->
                "scene.psychological_confrontation"
            tachiyomi.domain.contentsense.model.SceneType.INTELLECTUAL_COMPETITION -> "scene.intellectual_competition"
            tachiyomi.domain.contentsense.model.SceneType.CHARACTER_DEVELOPMENT -> "scene.character_development"
            tachiyomi.domain.contentsense.model.SceneType.EMOTIONAL_RECONCILIATION -> "scene.emotional_reconciliation"
            tachiyomi.domain.contentsense.model.SceneType.ROMANTIC_INTERACTION -> "scene.romantic_interaction"
            tachiyomi.domain.contentsense.model.SceneType.COMEDIC_SEQUENCE -> "scene.comedic_sequence"
            tachiyomi.domain.contentsense.model.SceneType.EXPOSITION -> "scene.exposition"
            tachiyomi.domain.contentsense.model.SceneType.ACTION_SEQUENCE -> "scene.action_sequence"
            tachiyomi.domain.contentsense.model.SceneType.TRAINING_SEQUENCE -> "scene.training_sequence"
            tachiyomi.domain.contentsense.model.SceneType.MYSTERY_REVELATION -> "scene.mystery_revelation"
            tachiyomi.domain.contentsense.model.SceneType.WORLD_BUILDING -> "scene.world_building"
            tachiyomi.domain.contentsense.model.SceneType.OPENING_ENDING_RECAP -> "scene.opening_ending_recap"
            tachiyomi.domain.contentsense.model.SceneType.UNKNOWN -> null
        }
    }

    private fun buildAttachment(
        canonicalAnimeKey: String,
        episodeKey: String?,
        sceneId: String?,
        behaviouralEvidenceId: String,
        contentLevel: ContentLevel,
        featureId: String,
        interaction: ObservedInteractionKind,
        startMs: Long?,
        endMs: Long?,
        alignmentStrategy: AlignmentStrategy,
        contentConfidence: Float,
        alignmentConfidence: Float,
        evidenceQuality: EvidenceQuality,
        createdAtUtcMs: Long,
    ): BehaviourContentEvidenceAttachment {
        val rawId =
            "$canonicalAnimeKey|${episodeKey.orEmpty()}|${sceneId.orEmpty()}|$behaviouralEvidenceId|$featureId|" +
                "${interaction.name}"
        return BehaviourContentEvidenceAttachment(
            attachmentId = "att:${YtieContentRef.sha256(rawId).take(24)}",
            canonicalAnimeKey = canonicalAnimeKey,
            episodeKey = episodeKey,
            sceneId = sceneId,
            behaviouralEvidenceId = behaviouralEvidenceId,
            contentLevel = contentLevel,
            contentFeatureId = featureId,
            observedInteraction = interaction,
            mediaIntervalStartMs = startMs,
            mediaIntervalEndMs = endMs,
            alignmentStrategy = alignmentStrategy,
            contentConfidence = contentConfidence.coerceIn(0f, 1f),
            alignmentConfidence = alignmentConfidence.coerceIn(0f, 1f),
            behaviouralEvidenceQuality = evidenceQuality,
            createdAtUtcMs = createdAtUtcMs,
        )
    }
}
