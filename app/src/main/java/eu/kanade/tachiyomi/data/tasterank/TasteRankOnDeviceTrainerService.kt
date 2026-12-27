package eu.kanade.tachiyomi.data.tasterank

import eu.kanade.domain.feedback.FeedbackRepository
import eu.kanade.domain.feedback.Reaction
import eu.kanade.tachiyomi.data.reading.ReadingStore
import eu.kanade.tachiyomi.data.ytie.YtiePreferences
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import tachiyomi.domain.behavioursense.model.EvidenceDirection
import tachiyomi.domain.behavioursense.model.EvidenceGranularity
import tachiyomi.domain.behavioursense.model.PreferenceEvidenceType
import tachiyomi.domain.behavioursense.model.ReadingKind
import tachiyomi.domain.behavioursense.repository.BehaviourSenseRepository
import tachiyomi.domain.contentsense.model.HierarchicalAnimeContent
import tachiyomi.domain.contentsense.repository.ContentSenseRepository
import tachiyomi.domain.tastefusion.model.TasteFusionProfile
import tachiyomi.domain.tastefusion.repository.TasteFusionRepository
import tachiyomi.domain.tasterank.ml.LabelProvenanceKind
import tachiyomi.domain.tasterank.ml.LabeledRankingExample
import tachiyomi.domain.tasterank.ml.TasteRankFeatureSchemaV1
import tachiyomi.domain.tasterank.ml.TasteRankOfflineTrainer
import tachiyomi.domain.tasterank.model.CandidateLanguageMetadata
import tachiyomi.domain.tasterank.model.TasteRankCandidateInput
import tachiyomi.domain.tasterank.model.TasteRankRequest
import tachiyomi.domain.tasterank.service.CandidateContentNormalizer
import tachiyomi.domain.tasterank.service.RawCandidateMetadata
import tachiyomi.domain.tasterank.service.TasteRankStatisticalScorer

data class OnDeviceTrainingSummary(
    val modelKind: String,
    val parameterCount: Int,
    val genuineSampleCount: Int,
    val ndcgGain: Float,
    val pairwiseGain: Float,
    val activated: Boolean,
    val reason: String,
)

/**
 * 100% local, zero-telemetry on-device trainer for TasteRank's residual neural network.
 *
 * Collects grounded [LabeledRankingExample] rows strictly from local Anime + Manga YTIE
 * signals (explicit feedback, ratings, favorites, high-confidence BehaviourSense outcomes,
 * and multi-chapter engaged manga reading), trains chronologically with early stopping,
 * and activates a model only when it passes all validation gates.
 */
class TasteRankOnDeviceTrainerService(
    private val tasteFusionRepository: TasteFusionRepository? = null,
    private val contentSenseRepository: ContentSenseRepository? = null,
    private val behaviourSenseRepository: BehaviourSenseRepository? = null,
    private val feedbackRepository: FeedbackRepository? = null,
    private val readingStore: (() -> ReadingStore)? = null,
    private val modelStore: TasteRankModelStore,
    private val tasteRankCoordinator: TasteRankCoordinator,
    private val ytiePreferences: YtiePreferences? = null,
    private val trainer: TasteRankOfflineTrainer = TasteRankOfflineTrainer(),
    private val normalizer: CandidateContentNormalizer = CandidateContentNormalizer(),
    private val scorer: TasteRankStatisticalScorer = TasteRankStatisticalScorer(),
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val nowUtcMs: () -> Long = System::currentTimeMillis,
) {
    private val trainMutex = Mutex()

    suspend fun countGenuineSignals(): Int = withContext(computeDispatcher) {
        val examples = buildGroundedExamples(nowUtcMs())
        trainer.auditLabels(examples).genuineUsableCount
    }

    suspend fun trainNow(): OnDeviceTrainingSummary = withContext(computeDispatcher) {
        if (!trainMutex.tryLock()) {
            return@withContext OnDeviceTrainingSummary(
                modelKind = "NONE",
                parameterCount = 0,
                genuineSampleCount = 0,
                ndcgGain = 0f,
                pairwiseGain = 0f,
                activated = false,
                reason = "Training already in progress.",
            )
        }
        try {
            val now = nowUtcMs()
            val examples = buildGroundedExamples(now)
            val result = trainer.trainChronological(
                examples = examples,
                allowTestOnlyTraining = false,
                preferDeepMlpIfEligible = true,
                nowUtcMs = now,
            )
            val artifact = result.artifact
            val paramCount = if (artifact != null) artifact.weights.size + artifact.biases.size else 0
            var activated = false
            var reason = result.reason
            if (result.activatedForProduction && artifact != null) {
                val saved = modelStore.save(artifact)
                if (saved) {
                    tasteRankCoordinator.setOptionalModelArtifact(artifact)
                    activated = true
                } else {
                    reason = "Model passed gates but could not be saved locally."
                }
            }
            OnDeviceTrainingSummary(
                modelKind = result.modelKind,
                parameterCount = paramCount,
                genuineSampleCount = result.genuineSampleCount,
                ndcgGain = artifact?.holdoutNdcgGain ?: 0f,
                pairwiseGain = artifact?.holdoutPairwiseGain ?: 0f,
                activated = activated,
                reason = reason,
            )
        } finally {
            trainMutex.unlock()
        }
    }

    fun resetLearnedModel() {
        modelStore.clear()
        tasteRankCoordinator.setOptionalModelArtifact(null)
    }

    private suspend fun buildGroundedExamples(nowMs: Long): List<LabeledRankingExample> {
        val recordingEnabled = runCatching { ytiePreferences?.enabled()?.get() }.getOrNull() ?: true
        val profile = runCatching { tasteFusionRepository?.getProfile() }.getOrNull()
            ?: TasteFusionProfile(isColdStart = true)
        val contentProfiles = runCatching {
            contentSenseRepository?.getAllAnimeProfilesWithFeatures().orEmpty()
        }.getOrDefault(emptyList()).associateBy { it.canonicalAnimeKey }
        val explicit = runCatching { tasteFusionRepository?.getExplicitPreferences() }.getOrNull()
            ?: profile.explicitPreferences
        val feedbackRecords = feedbackRepository?.state?.value?.document?.records?.values.orEmpty()
        val request = TasteRankRequest(allowAdultContent = true)

        val rawItems = ArrayList<RawExample>()
        val seenExplicitKeys = HashSet<String>()

        fun makeFeatures(
            key: String,
            title: String,
            genres: List<String>,
            studios: List<String>,
            format: String?,
            isFavorite: Boolean,
            isRewatched: Boolean,
            userRatingNorm: Float?,
        ): Pair<FloatArray, Float> {
            val cs = contentProfiles[key]
            val hc = cs?.let { HierarchicalAnimeContent(anime = it) }
            val repr = normalizer.normalize(
                RawCandidateMetadata(
                    candidateId = key,
                    canonicalAnimeKey = key,
                    title = title,
                    anilistId = key.removePrefix("manga:").removePrefix("anilist:").toIntOrNull(),
                    format = format ?: cs?.format,
                    year = cs?.seasonYear,
                    genres = genres.ifEmpty { cs?.genres.orEmpty() },
                    studios = studios,
                    languageMetadata = CandidateLanguageMetadata(),
                    hierarchicalContent = hc,
                ),
                includeSpoilers = false,
                nowUtcMs = nowMs,
            )
            val cand = TasteRankCandidateInput(
                content = repr,
                isFavorite = isFavorite,
                isRewatched = isRewatched,
                userRatingNormalized = userRatingNorm,
            )
            val bd = scorer.score(
                candidate = cand,
                profile = profile,
                request = request,
                positiveProfileL2 = emptyMap(),
                libraryFranchiseRoots = emptySet(),
            )
            return TasteRankFeatureSchemaV1.extract(cand, bd, profile, request) to bd.statisticalScore
        }

        // 1. Explicit Anime + Manga feedback records
        for (fb in feedbackRecords) {
            if (fb.target.episodeKey != null || fb.reaction == Reaction.NEUTRAL || !fb.target.isValid()) continue
            val key = fb.target.animeKey
            val label = if (fb.reaction == Reaction.LIKE) 1f else 0f
            val (feats, statScore) = makeFeatures(
                key = key,
                title = key,
                genres = fb.target.features["genres"].orEmpty(),
                studios = fb.target.features["studios"].orEmpty(),
                format = fb.target.features["formats"]?.firstOrNull(),
                isFavorite = false,
                isRewatched = false,
                userRatingNorm = null,
            )
            seenExplicitKeys.add(key)
            rawItems.add(
                RawExample(
                    key = key,
                    features = feats,
                    statScore = statScore,
                    label = label,
                    timestampUtcMs = fb.version,
                    provenance = LabelProvenanceKind.EXPLICIT_CONFIRMED_FEEDBACK,
                ),
            )
        }

        // 2. Explicit anime ratings, favorites, and not-interested marks
        val baseTs = explicit.updatedAtUtcMs.takeIf { it > 0L } ?: nowMs
        for ((key, rating) in explicit.explicitAnimeRatings) {
            if (key in seenExplicitKeys) continue
            val normRating = rating.toFloat().coerceIn(0f, 1f)
            val (feats, statScore) = makeFeatures(
                key = key,
                title = contentProfiles[key]?.preferredTitle ?: key,
                genres = contentProfiles[key]?.genres.orEmpty(),
                studios = emptyList(),
                format = contentProfiles[key]?.format,
                isFavorite = key in explicit.favoriteAnimeKeys,
                isRewatched = false,
                userRatingNorm = normRating,
            )
            seenExplicitKeys.add(key)
            rawItems.add(
                RawExample(
                    key = key,
                    features = feats,
                    statScore = statScore,
                    label = normRating,
                    timestampUtcMs = baseTs,
                    provenance = LabelProvenanceKind.EXPLICIT_USER_RATING,
                ),
            )
        }
        for (key in explicit.favoriteAnimeKeys) {
            if (key in seenExplicitKeys) continue
            val (feats, statScore) = makeFeatures(
                key = key,
                title = contentProfiles[key]?.preferredTitle ?: key,
                genres = contentProfiles[key]?.genres.orEmpty(),
                studios = emptyList(),
                format = contentProfiles[key]?.format,
                isFavorite = true,
                isRewatched = false,
                userRatingNorm = null,
            )
            seenExplicitKeys.add(key)
            rawItems.add(
                RawExample(
                    key = key,
                    features = feats,
                    statScore = statScore,
                    label = 0.95f,
                    timestampUtcMs = baseTs,
                    provenance = LabelProvenanceKind.EXPLICIT_FAVORITE,
                ),
            )
        }
        for (key in explicit.notInterestedAnimeKeys) {
            if (key in seenExplicitKeys) continue
            val (feats, statScore) = makeFeatures(
                key = key,
                title = contentProfiles[key]?.preferredTitle ?: key,
                genres = contentProfiles[key]?.genres.orEmpty(),
                studios = emptyList(),
                format = contentProfiles[key]?.format,
                isFavorite = false,
                isRewatched = false,
                userRatingNorm = null,
            )
            seenExplicitKeys.add(key)
            rawItems.add(
                RawExample(
                    key = key,
                    features = feats,
                    statScore = statScore,
                    label = 0.05f,
                    timestampUtcMs = baseTs,
                    provenance = LabelProvenanceKind.EXPLICIT_CONFIRMED_FEEDBACK,
                ),
            )
        }

        // 3. High-confidence BehaviourSense anime outcomes (unconfounded, confidence >= 0.72)
        if (recordingEnabled) {
            val qualifyingTypes = setOf(
                PreferenceEvidenceType.REWATCH_AFFINITY,
                PreferenceEvidenceType.POSITIVE_BEHAVIOURAL,
                PreferenceEvidenceType.NEGATIVE_BEHAVIOURAL,
                PreferenceEvidenceType.POSITIVE_EXPLICIT_FEEDBACK,
                PreferenceEvidenceType.NEGATIVE_EXPLICIT_FEEDBACK,
                PreferenceEvidenceType.CONTINUITY_ENGAGEMENT,
            )
            val evidences = runCatching {
                behaviourSenseRepository?.getAllActiveEvidences().orEmpty()
            }.getOrDefault(emptyList())
            val bestByAnime = evidences
                .filter { ev ->
                    ev.granularity == EvidenceGranularity.ANIME &&
                        ev.evidenceType in qualifyingTypes &&
                        ev.confidence >= HIGH_CONFIDENCE_THRESHOLD &&
                        ev.confoundingFactors.isEmpty() &&
                        (ev.direction == EvidenceDirection.POSITIVE || ev.direction == EvidenceDirection.NEGATIVE)
                }
                .groupBy { it.canonicalAnimeKey }
                .mapValues { (_, list) -> list.maxBy { it.confidence * (0.5f + 0.5f * it.magnitude) } }

            for ((key, ev) in bestByAnime) {
                if (key in seenExplicitKeys) continue
                val label = when (ev.direction) {
                    EvidenceDirection.POSITIVE -> (0.72f + 0.25f * ev.magnitude).coerceIn(0f, 1f)
                    EvidenceDirection.NEGATIVE -> (0.28f - 0.25f * ev.magnitude).coerceIn(0f, 1f)
                    else -> continue
                }
                val isRewatch = ev.evidenceType == PreferenceEvidenceType.REWATCH_AFFINITY
                val (feats, statScore) = makeFeatures(
                    key = key,
                    title = contentProfiles[key]?.preferredTitle ?: key,
                    genres = contentProfiles[key]?.genres.orEmpty(),
                    studios = emptyList(),
                    format = contentProfiles[key]?.format,
                    isFavorite = false,
                    isRewatched = isRewatch,
                    userRatingNorm = null,
                )
                rawItems.add(
                    RawExample(
                        key = key,
                        features = feats,
                        statScore = statScore,
                        label = label,
                        timestampUtcMs = ev.latestObservedUtcMs,
                        provenance = if (ev.isExplicit) {
                            LabelProvenanceKind.EXPLICIT_CONFIRMED_FEEDBACK
                        } else {
                            LabelProvenanceKind.HIGH_CONFIDENCE_BEHAVIOURAL_OUTCOME
                        },
                    ),
                )
            }

            // 4. Unified Manga YTIE high-confidence reading outcomes (>= 2 engaged chapters, non-imported)
            val readingEvents = runCatching { readingStore?.invoke()?.events().orEmpty() }.getOrDefault(emptyList())
            val engagedByWork = readingEvents
                .filter {
                    it.kind == ReadingKind.ENGAGED &&
                        it.context != "imported" &&
                        it.algorithm != "imported" &&
                        it.features.isNotEmpty()
                }
                .groupBy { it.work }

            for ((work, events) in engagedByWork) {
                val distinctChapters = events.mapNotNull { it.chapter }.distinct().size
                if (distinctChapters < MIN_ENGAGED_MANGA_CHAPTERS || work in seenExplicitKeys) continue
                val latest = events.maxBy { it.time }
                val genres = events.flatMap { it.features }.distinct().take(16)
                val (feats, statScore) = makeFeatures(
                    key = work,
                    title = work,
                    genres = genres,
                    studios = emptyList(),
                    format = "MANGA",
                    isFavorite = false,
                    isRewatched = false,
                    userRatingNorm = null,
                )
                rawItems.add(
                    RawExample(
                        key = work,
                        features = feats,
                        statScore = statScore,
                        label = (0.75f + 0.04f * (distinctChapters - MIN_ENGAGED_MANGA_CHAPTERS).coerceAtMost(5))
                            .coerceIn(0f, 1f),
                        timestampUtcMs = latest.time,
                        provenance = LabelProvenanceKind.HIGH_CONFIDENCE_BEHAVIOURAL_OUTCOME,
                    ),
                )
            }
        }

        // Chronological query grouping: group into ~12-item chronological buckets so RankNet
        // has meaningful positive/negative comparisons within each query window.
        val sorted = rawItems.sortedBy { it.timestampUtcMs }
        return sorted.mapIndexed { idx, item ->
            LabeledRankingExample(
                queryId = "q:${idx / QUERY_BUCKET_SIZE}",
                canonicalAnimeKey = item.key,
                features = item.features,
                statisticalScore = item.statScore,
                relevanceLabel = item.label,
                timestampUtcMs = item.timestampUtcMs,
                provenance = item.provenance,
            )
        }
    }

    private data class RawExample(
        val key: String,
        val features: FloatArray,
        val statScore: Float,
        val label: Float,
        val timestampUtcMs: Long,
        val provenance: LabelProvenanceKind,
    )

    companion object {
        const val HIGH_CONFIDENCE_THRESHOLD: Float = 0.72f
        const val MIN_ENGAGED_MANGA_CHAPTERS: Int = 2
        const val QUERY_BUCKET_SIZE: Int = 12
    }
}
