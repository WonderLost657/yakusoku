package eu.kanade.tachiyomi.data.tasterank

import eu.kanade.domain.feedback.FeedbackDocument
import eu.kanade.domain.feedback.FeedbackRecord
import eu.kanade.domain.feedback.FeedbackRepository
import eu.kanade.domain.feedback.FeedbackTarget
import eu.kanade.domain.feedback.Reaction
import eu.kanade.domain.feedback.TasteSnapshot
import eu.kanade.domain.recommendation.service.RecommendationPreferences
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.data.ytie.YtiePreferences
import eu.kanade.tachiyomi.data.ytie.tracker.TrackerExclusionSet
import eu.kanade.tachiyomi.data.ytie.tracker.TrackerTasteEntry
import eu.kanade.tachiyomi.data.ytie.tracker.TrackerTasteMapper
import eu.kanade.tachiyomi.data.ytie.tracker.TrackerTasteSnapshotStore
import eu.kanade.tachiyomi.data.ytie.tracker.TrackerTasteStatus
import eu.kanade.tachiyomi.ui.home.HomeMediaItem
import eu.kanade.tachiyomi.ui.home.LocalAnimeRecommendationEngine
import eu.kanade.tachiyomi.ui.home.RecommendationResult
import eu.kanade.tachiyomi.ui.player.StreamLanguage
import eu.kanade.tachiyomi.ui.player.settings.PlayerPreferences
import eu.kanade.tachiyomi.ui.search.AnimeSeriesGrouper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.behavioursense.model.BehaviouralDataCompleteness
import tachiyomi.domain.behavioursense.model.PreferenceEvidenceLedger
import tachiyomi.domain.behavioursense.service.PersonalBaselineEstimator
import tachiyomi.domain.contentsense.model.ContentTaxonomyRegistry
import tachiyomi.domain.contentsense.model.HierarchicalAnimeContent
import tachiyomi.domain.contentsense.repository.ContentSenseRepository
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.anime.model.getAnilistId
import tachiyomi.domain.history.anime.model.AnimeHistoryWithRelations
import tachiyomi.domain.library.anime.LibraryAnime
import tachiyomi.domain.tastefusion.model.ColdStartAnimeRecord
import tachiyomi.domain.tastefusion.model.ExplicitTastePreferences
import tachiyomi.domain.tastefusion.model.LegacyTasteCompatibilityInput
import tachiyomi.domain.tastefusion.model.PlaybackLanguagePreference
import tachiyomi.domain.tastefusion.model.TasteFusionProfile
import tachiyomi.domain.tastefusion.repository.TasteFusionRepository
import tachiyomi.domain.tastefusion.service.TasteFusionEngine
import tachiyomi.domain.tastefusion.service.TasteFusionInput
import tachiyomi.domain.tasterank.ml.ArtifactValidationResult
import tachiyomi.domain.tasterank.ml.ModelArtifactValidator
import tachiyomi.domain.tasterank.ml.SerializedModelArtifact
import tachiyomi.domain.tasterank.model.CandidateLanguageMetadata
import tachiyomi.domain.tasterank.model.CandidateWatchStatus
import tachiyomi.domain.tasterank.model.LanguageCompatibilityMode
import tachiyomi.domain.tasterank.model.RecommendationContext
import tachiyomi.domain.tasterank.model.TasteRankCandidateInput
import tachiyomi.domain.tasterank.model.TasteRankEngineMode
import tachiyomi.domain.tasterank.model.TasteRankRequest
import tachiyomi.domain.tasterank.model.TasteRankScoreBreakdown
import tachiyomi.domain.tasterank.model.UnknownLanguagePolicy
import tachiyomi.domain.tasterank.service.CandidateContentNormalizer
import tachiyomi.domain.tasterank.service.RawCandidateMetadata
import tachiyomi.domain.tasterank.service.TasteRankEngine
import tachiyomi.domain.ytie.model.YtieContentRef
import java.util.Calendar

data class CoordinatedRecommendationOutput(
    val result: RecommendationResult,
    val engineMode: TasteRankEngineMode,
    val algorithmVersion: String,
    val profileRevision: Long,
    val context: RecommendationContext,
    val breakdownsByItemId: Map<String, TasteRankScoreBreakdown> = emptyMap(),
    val shadowTopKOverlap: Float? = null,
    val usedFallback: Boolean = false,
)

/**
 * Production coordinator connecting YTIE (ContentSense + BehaviourSense + TasteFusion)
 * to TasteRank while preserving [LocalAnimeRecommendationEngine] as instant rollback & fallback.
 */
class TasteRankCoordinator(
    private val tasteRankEngine: TasteRankEngine = TasteRankEngine(),
    private val legacyEngine: LocalAnimeRecommendationEngine = LocalAnimeRecommendationEngine(),
    private val candidateNormalizer: CandidateContentNormalizer = CandidateContentNormalizer(),
    private val tasteFusionEngine: TasteFusionEngine = TasteFusionEngine(),
    private val tasteFusionRepository: TasteFusionRepository? = null,
    private val contentSenseRepository: ContentSenseRepository? = null,
    private val recommendationPreferences: RecommendationPreferences? = null,
    private val ytiePreferences: YtiePreferences? = null,
    private val playerPreferences: PlayerPreferences? = null,
    private val sourcePreferences: SourcePreferences? = null,
    private val feedbackRepository: FeedbackRepository? = null,
    private val cache: TasteRankRecommendationCache = TasteRankRecommendationCache(),
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val nowUtcMs: () -> Long = System::currentTimeMillis,
    private val readingStore: (() -> eu.kanade.tachiyomi.data.reading.ReadingStore)? = null,
    private val trackerTasteSnapshotStore: TrackerTasteSnapshotStore? = null,
) {

    @Volatile
    private var optionalModelArtifact: SerializedModelArtifact? = null

    fun setOptionalModelArtifact(artifact: SerializedModelArtifact?) {
        optionalModelArtifact = artifact
        cache.invalidateAll()
    }

    internal fun activeModelArtifact(): SerializedModelArtifact? = optionalModelArtifact

    internal fun learnedRankingStatus(): Pair<String, Int?> {
        val artifact = optionalModelArtifact ?: return "No model artifact loaded" to null
        val validity = ModelArtifactValidator.validate(artifact, requireProductionGate = true)
        return when (validity) {
            is ArtifactValidationResult.Valid -> {
                val paramCount = artifact.weights.size + artifact.biases.size
                val label = when (artifact.modelKind) {
                    "DEEP_MLP" -> "TasteRank Deep AI active ($paramCount params)"
                    "MLP" -> "TasteRank MLP active ($paramCount params)"
                    else -> "TasteRank Linear active ($paramCount params)"
                }
                label to artifact.genuineLabelCount
            }
            is ArtifactValidationResult.Invalid -> "Artifact did not pass production validation" to null
        }
    }

    val transferChanges: kotlinx.coroutines.flow.Flow<Unit> get() = cache.transferChanges

    fun invalidateCache() = cache.invalidateAll()

    fun invalidateCacheForAnime(canonicalAnimeKey: String) = cache.invalidateForAnime(canonicalAnimeKey)

    suspend fun computeRecommendations(
        candidates: List<HomeMediaItem>,
        library: List<LibraryAnime>,
        history: List<AnimeHistoryWithRelations>,
        localAnimeById: Map<Long, Anime>,
        fallbackPool: List<HomeMediaItem> = emptyList(),
        userRatings: Map<Long, Double> = emptyMap(),
        dismissedAnimeIds: Set<String> = emptySet(),
        excludeCompleted: Boolean = true,
        excludeLibrary: Boolean = true,
        maxPerFranchise: Int = 1,
        limit: Int = 15,
        context: RecommendationContext = RecommendationContext.PERSONALIZED_DISCOVERY,
        seedAnimeKey: String? = null,
        feedback: Collection<FeedbackRecord> = emptyList(),
        remoteModels: Collection<TasteSnapshot> = emptyList(),
        forceRefresh: Boolean = false,
        recentShownCounts: Map<String, Int> = emptyMap(),
    ): CoordinatedRecommendationOutput = withContext(computeDispatcher) {
        if (candidates.isEmpty() && fallbackPool.isEmpty()) {
            return@withContext CoordinatedRecommendationOutput(
                result = RecommendationResult(emptyList(), isPersonalized = false, emptyMap()),
                engineMode = currentEngineMode(),
                algorithmVersion = "empty",
                profileRevision = 0L,
                context = context,
            )
        }

        val engineMode = currentEngineMode()
        val useTrackerTaste = runCatching { ytiePreferences?.useTrackerTaste()?.get() }.getOrNull() ?: false
        val trackerSnapshot = if (useTrackerTaste) {
            runCatching { trackerTasteSnapshotStore?.load() }.getOrNull()
        } else {
            null
        }
        val trackerAnimeEntries = trackerSnapshot?.animeEntries.orEmpty()
        val trackerSyncedAt = if (useTrackerTaste) trackerSnapshot?.syncedAtUtcMs ?: 0L else -1L
        val trackerExclusion = TrackerTasteMapper.buildExclusionSet(trackerAnimeEntries)
        val trackerDroppedAnilistIds = trackerAnimeEntries
            .filter { it.status == TrackerTasteStatus.DROPPED }
            .mapNotNull { it.anilistId?.takeIf { id -> id > 0L } }
            .toSet()
        val trackerDroppedTitles = trackerAnimeEntries
            .filter { it.status == TrackerTasteStatus.DROPPED }
            .map { TrackerTasteMapper.normalizeTitle(it.title) }
            .filter { it.isNotEmpty() }
            .toSet()

        if (engineMode == TasteRankEngineMode.ORIGINAL_LEGACY) {
            val legacy = legacyEngine.computeRecommendations(
                candidates = candidates,
                library = library,
                history = history,
                localAnimeById = localAnimeById,
                fallbackPool = fallbackPool,
                userRatings = userRatings,
                dismissedAnimeIds = dismissedAnimeIds,
                excludeCompleted = excludeCompleted,
                excludeLibrary = excludeLibrary,
                maxPerFranchise = maxPerFranchise,
                limit = limit,
                feedback = feedback,
                remoteModels = remoteModels,
                trackerAnimeEntries = trackerAnimeEntries,
            )
            return@withContext CoordinatedRecommendationOutput(
                result = legacy,
                engineMode = engineMode,
                algorithmVersion = "legacy-local-v1",
                profileRevision = 0L,
                context = context,
            )
        }

        try {
            val recordingEnabled = runCatching { ytiePreferences?.enabled()?.get() }.getOrNull() ?: true
            val storedProfile = if (recordingEnabled) {
                val hasValidState = runCatching {
                    tasteFusionRepository?.getProcessingState() != null
                }.getOrDefault(false)
                if (hasValidState) runCatching { tasteFusionRepository?.getProfile() }.getOrNull() else null
            } else {
                null
            }
            val storedExplicit = runCatching { tasteFusionRepository?.getExplicitPreferences() }.getOrNull()
                ?: ExplicitTastePreferences()
            val directProfile = buildEffectiveProfile(
                storedProfile = storedProfile,
                storedExplicit = storedExplicit,
                library = library,
                history = history,
                localAnimeById = localAnimeById,
                userRatings = userRatings,
                dismissedAnimeIds = dismissedAnimeIds,
                feedback = feedback,
                remoteModels = remoteModels,
                trackerAnimeEntries = trackerAnimeEntries,
            )

            val effectiveProfile = if (ytiePreferences?.transfer()?.get() == true) {
                readingStore?.invoke()?.project(directProfile)?.profile ?: directProfile
            } else {
                directProfile
            }

            val langMode = resolveLanguageMode(effectiveProfile)
            val unknownLangPolicy = runCatching {
                recommendationPreferences?.unknownLanguagePolicy()?.get()
            }.getOrNull() ?: UnknownLanguagePolicy.ALLOW_UNKNOWN_EXCLUDE_CONFIRMED_MISMATCH
            val allowAdult = runCatching { sourcePreferences?.showNsfwSource()?.get() }.getOrNull() ?: false
            val diversityLambda = runCatching {
                recommendationPreferences?.diversityLambda()?.get()
            }.getOrNull()?.coerceIn(
                RecommendationPreferences.MIN_DIVERSITY_LAMBDA,
                RecommendationPreferences.MAX_DIVERSITY_LAMBDA,
            ) ?: RecommendationPreferences.DEFAULT_DIVERSITY_LAMBDA

            val rawPool = (candidates + fallbackPool).distinctBy { it.id }
            val catalogFp = buildCatalogFingerprint(rawPool)
            val fbClock = feedbackRepository?.state?.value?.document?.clock ?: 0L

            val libraryProgressHash = library.fold(0) { acc, lib ->
                ((acc * 31 + lib.anime.id.hashCode()) * 31 + lib.seenCount.toInt()) *
                    31 +
                    (lib.totalCount.toInt() shl 1) +
                    if (lib.anime.favorite) 1 else 0
            }
            val historyLatestTs = history.maxOfOrNull { it.seenAt?.time ?: 0L } ?: 0L
            val effectiveProfileHash = (
                effectiveProfile.featurePreferences.hashCode() *
                    31 +
                    effectiveProfile.isColdStart.hashCode() *
                    17 +
                    libraryProgressHash *
                    7 +
                    history.size *
                    13 +
                    historyLatestTs.hashCode() *
                    5 +
                    userRatings.hashCode()
                )
            val cacheKey = TasteRankCacheKey(
                context = context,
                profileRevision = effectiveProfile.profileRevision,
                catalogFingerprint = catalogFp,
                explicitPrefHash = effectiveProfile.explicitPreferences.hashCode(),
                effectiveProfileHash = effectiveProfileHash,
                dismissedHash = dismissedAnimeIds.hashCode(),
                feedbackClock = fbClock,
                engineMode = engineMode,
                languageMode = langMode,
                unknownLanguagePolicy = unknownLangPolicy,
                excludeCompleted = excludeCompleted,
                excludeLibrary = excludeLibrary,
                allowAdult = allowAdult,
                limit = limit,
                seedAnimeKey = seedAnimeKey,
                diversityLambda = diversityLambda,
                ytieRecordingEnabled = recordingEnabled,
                invalidationEpoch = cache.currentEpoch(),
                recentShownCountsHash = recentShownCounts.hashCode(),
                trackerSyncedAtUtcMs = trackerSyncedAt,
            )

            if (!forceRefresh) {
                cache.get(cacheKey)?.let { hit ->
                    return@withContext CoordinatedRecommendationOutput(
                        result = hit.recommendationResult,
                        engineMode = engineMode,
                        algorithmVersion = hit.algorithmVersion,
                        profileRevision = hit.profileRevision,
                        context = hit.context,
                        breakdownsByItemId = hit.breakdowns,
                    )
                }
            }

            // Batch-load cached ContentSense profiles once (no N+1 queries)
            val contentProfiles = runCatching {
                contentSenseRepository?.getAllAnimeProfilesWithFeatures().orEmpty()
            }.getOrDefault(emptyList()).associateBy { it.canonicalAnimeKey }

            val libById = library.associateBy { it.anime.id }
            val libByNormTitle = library.associateBy { legacyEngine.normalizeTitle(it.anime.title) }
            val historyCountByAnime = history.groupingBy { it.animeId }.eachCount()
            val likedFeedbackKeys = feedback
                .filter { it.target.episodeKey == null && it.reaction == Reaction.LIKE }
                .mapTo(HashSet()) { it.target.animeKey }
            val dislikedFeedbackKeys = feedback
                .filter { it.target.episodeKey == null && it.reaction == Reaction.DISLIKE }
                .mapTo(HashSet()) { it.target.animeKey }

            val now = nowUtcMs()
            val domainCandidates = rawPool.map { item ->
                toDomainCandidate(
                    item = item,
                    contentProfiles = contentProfiles,
                    libById = libById,
                    libByNormTitle = libByNormTitle,
                    historyCountByAnime = historyCountByAnime,
                    userRatings = userRatings,
                    dismissedAnimeIds = dismissedAnimeIds,
                    likedFeedbackKeys = likedFeedbackKeys,
                    dislikedFeedbackKeys = dislikedFeedbackKeys,
                    trackerExclusion = trackerExclusion,
                    trackerDroppedAnilistIds = trackerDroppedAnilistIds,
                    trackerDroppedTitles = trackerDroppedTitles,
                    nowMs = now,
                )
            }

            val refYear = Calendar.getInstance().get(Calendar.YEAR).coerceAtLeast(2026)
            val request = TasteRankRequest(
                context = context,
                limit = limit,
                maxPerFranchise = maxPerFranchise,
                excludeCompleted = excludeCompleted,
                excludeLibrary = excludeLibrary,
                allowAdultContent = allowAdult,
                includeSpoilersInExplanations = false,
                languageMode = langMode,
                unknownLanguagePolicy = unknownLangPolicy,
                referenceYear = refYear,
                seedAnimeKey = seedAnimeKey,
                diversityLambda = diversityLambda,
            )

            val trResult = tasteRankEngine.rank(
                candidates = domainCandidates,
                profile = effectiveProfile,
                request = request,
                engineMode = engineMode,
                modelArtifact = optionalModelArtifact,
                recentShownCounts = recentShownCounts,
            )

            val itemById = rawPool.associateBy { it.id }
            val rankedItems = trResult.ranked.mapNotNull { rc ->
                itemById[rc.candidate.content.candidateId]?.copy(explanation = rc.explanation.summary)
            }
            val explanations = trResult.ranked.associate {
                it.candidate.content.candidateId to it.explanation.summary
            }
            val breakdowns = trResult.ranked.associate {
                it.candidate.content.candidateId to it.breakdown
            }

            val recResult = RecommendationResult(
                items = rankedItems,
                isPersonalized = trResult.isPersonalized,
                explanations = explanations,
            )

            val shadowOverlap = if (engineMode == TasteRankEngineMode.SHADOW_EVALUATION) {
                val legacyShadow = legacyEngine.computeRecommendations(
                    candidates = candidates,
                    library = library,
                    history = history,
                    localAnimeById = localAnimeById,
                    fallbackPool = fallbackPool,
                    userRatings = userRatings,
                    dismissedAnimeIds = dismissedAnimeIds,
                    excludeCompleted = excludeCompleted,
                    excludeLibrary = excludeLibrary,
                    maxPerFranchise = maxPerFranchise,
                    limit = limit,
                    feedback = feedback,
                    remoteModels = remoteModels,
                    trackerAnimeEntries = trackerAnimeEntries,
                )
                val k = minOf(5, rankedItems.size, legacyShadow.items.size).coerceAtLeast(1)
                val aSet = rankedItems.take(k).map { it.id }.toSet()
                val bSet = legacyShadow.items.take(k).map { it.id }.toSet()
                aSet.intersect(bSet).size.toFloat() / k.toFloat()
            } else {
                null
            }

            cache.put(
                cacheKey,
                CachedTasteRankOutput(
                    recommendationResult = recResult,
                    algorithmVersion = trResult.algorithmVersion,
                    profileRevision = trResult.profileRevision,
                    context = context,
                    breakdowns = breakdowns,
                    cachedAtUtcMs = now,
                ),
            )

            CoordinatedRecommendationOutput(
                result = recResult,
                engineMode = engineMode,
                algorithmVersion = trResult.algorithmVersion,
                profileRevision = trResult.profileRevision,
                context = context,
                breakdownsByItemId = breakdowns,
                shadowTopKOverlap = shadowOverlap,
                usedFallback = false,
            )
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            logcat(LogPriority.WARN, e) { "TasteRank failed; falling back to LocalAnimeRecommendationEngine" }
            val fallback = legacyEngine.computeRecommendations(
                candidates = candidates,
                library = library,
                history = history,
                localAnimeById = localAnimeById,
                fallbackPool = fallbackPool,
                userRatings = userRatings,
                dismissedAnimeIds = dismissedAnimeIds,
                excludeCompleted = excludeCompleted,
                excludeLibrary = excludeLibrary,
                maxPerFranchise = maxPerFranchise,
                limit = limit,
                feedback = feedback,
                remoteModels = remoteModels,
                trackerAnimeEntries = trackerAnimeEntries,
            )
            CoordinatedRecommendationOutput(
                result = fallback,
                engineMode = TasteRankEngineMode.ORIGINAL_LEGACY,
                algorithmVersion = "legacy-fallback-v1",
                profileRevision = 0L,
                context = context,
                usedFallback = true,
            )
        }
    }

    private fun currentEngineMode(): TasteRankEngineMode {
        return runCatching { recommendationPreferences?.tasteRankEngineMode()?.get() }
            .getOrNull() ?: TasteRankEngineMode.TASTERANK_STATISTICAL
    }

    private fun resolveLanguageMode(profile: TasteFusionProfile): LanguageCompatibilityMode {
        val pref = runCatching { playerPreferences?.preferredStreamLanguage()?.get() }.getOrNull()
        val explicit = profile.playbackPreferences.explicitLanguageMode
        return when {
            explicit == PlaybackLanguagePreference.DUB || pref == StreamLanguage.EnglishDub ->
                LanguageCompatibilityMode.PREFER_DUB
            explicit == PlaybackLanguagePreference.SUB || pref == StreamLanguage.JapaneseSub ->
                LanguageCompatibilityMode.PREFER_SUB
            pref == StreamLanguage.OtherLanguage ->
                LanguageCompatibilityMode.OTHER_LANGUAGE
            profile.playbackPreferences.inferredLanguageMode == PlaybackLanguagePreference.DUB &&
                profile.playbackPreferences.languageConfidence >= 0.45f ->
                LanguageCompatibilityMode.PREFER_DUB
            profile.playbackPreferences.inferredLanguageMode == PlaybackLanguagePreference.SUB &&
                profile.playbackPreferences.languageConfidence >= 0.45f ->
                LanguageCompatibilityMode.PREFER_SUB
            else -> LanguageCompatibilityMode.NO_PREFERENCE
        }
    }

    private fun buildEffectiveProfile(
        storedProfile: TasteFusionProfile?,
        storedExplicit: ExplicitTastePreferences,
        library: List<LibraryAnime>,
        history: List<AnimeHistoryWithRelations>,
        localAnimeById: Map<Long, Anime>,
        userRatings: Map<Long, Double>,
        dismissedAnimeIds: Set<String>,
        feedback: Collection<FeedbackRecord>,
        remoteModels: Collection<TasteSnapshot>,
        trackerAnimeEntries: List<TrackerTasteEntry> = emptyList(),
    ): TasteFusionProfile {
        val mergedExplicit = mergeExplicit(storedExplicit, library, userRatings, dismissedAnimeIds, feedback)
        if (storedProfile != null && !storedProfile.isColdStart && storedProfile.featurePreferences.isNotEmpty()) {
            return storedProfile.copy(explicitPreferences = mergedExplicit)
        }

        // Synthesize lightweight TasteFusionProfile from cold-start library/feedback/legacy signals
        // when TasteFusion worker has not yet run or YTIE recording is off
        val localColdRecords = library.mapNotNull { lib ->
            val anime = lib.anime
            val key = YtieContentRef.animeKey(anime.getAnilistId(), anime.source, anime.url, anime.id)
                ?: return@mapNotNull null
            val isCompleted = lib.totalCount > 0 && lib.seenCount >= lib.totalCount
            val isDropped = anime.status == SAnime.CANCELLED.toLong()
            ColdStartAnimeRecord(
                canonicalAnimeKey = key,
                genres = anime.genre.orEmpty(),
                isFavorite = anime.favorite,
                isCompleted = isCompleted,
                isDropped = isDropped,
                explicitRatingNormalized = userRatings[anime.id]?.let { (it / 10.0).coerceIn(0.0, 1.0) },
                seenEpisodesCount = lib.seenCount.toInt(),
                observedAtUtcMs = null,
            )
        }
        val localKeys = localColdRecords.mapTo(HashSet()) { it.canonicalAnimeKey }
        val coldRecords = localColdRecords +
            TrackerTasteMapper.toAnimeColdStartRecords(trackerAnimeEntries)
                .filterNot { it.canonicalAnimeKey in localKeys }

        // Convert legacy positive/negative genres from history + remote models if no YTIE evidence exists
        val legacyPos = mutableMapOf<String, Double>()
        val legacyNeg = mutableMapOf<String, Double>()
        val historyCounts = history.groupingBy { it.animeId }.eachCount()
        for ((aid, count) in historyCounts) {
            val anime = localAnimeById[aid] ?: continue
            val rating = userRatings[aid]
            val targetMap = if (rating != null && rating <= 4.0) legacyNeg else legacyPos
            val w = if (rating != null && rating <= 4.0) 3.0 else (1.5 + (count - 1).coerceAtLeast(0))
            anime.genre.orEmpty().forEach { g ->
                val fid = ContentTaxonomyRegistry.resolveTag(g)?.id ?: return@forEach
                targetMap[fid] = (targetMap[fid] ?: 0.0) + w
            }
        }
        remoteModels.forEach { rm ->
            rm.positiveGenres.forEach { (g, w) ->
                val fid = ContentTaxonomyRegistry.resolveTag(g)?.id ?: return@forEach
                legacyPos[fid] = maxOf(legacyPos[fid] ?: 0.0, w)
            }
            rm.negativeGenres.forEach { (g, w) ->
                val fid = ContentTaxonomyRegistry.resolveTag(g)?.id ?: return@forEach
                legacyNeg[fid] = maxOf(legacyNeg[fid] ?: 0.0, w)
            }
        }
        feedback.filter {
            !it.target.isManga && it.target.episodeKey == null && it.reaction != Reaction.NEUTRAL
        }.forEach { fb ->
            val genres = fb.target.features["genres"].orEmpty()
            val targetMap = if (fb.reaction == Reaction.LIKE) legacyPos else legacyNeg
            genres.forEach { g ->
                val fid = ContentTaxonomyRegistry.resolveTag(g)?.id ?: return@forEach
                targetMap[fid] = (targetMap[fid] ?: 0.0) + 3.0
            }
        }

        val now = nowUtcMs()
        val emptyLedger = PreferenceEvidenceLedger(
            generatedAtUtcMs = now,
            evidences = emptyList(),
            unresolvedContentObservations = emptyList(),
            featureSummaries = emptyMap(),
            animeSummaries = emptyMap(),
            personalBaseline = PersonalBaselineEstimator().estimateBaseline(
                animeFeatures = emptyList(),
                allEvents = emptyList(),
                allSessions = emptyList(),
                allTimelines = emptyList(),
                updatedAtUtcMs = now,
            ),
        )

        return tasteFusionEngine.buildProfile(
            TasteFusionInput(
                ledger = emptyLedger,
                explicitPreferences = mergedExplicit,
                coldStartAnime = coldRecords,
                legacyCompatibility = if (legacyPos.isNotEmpty() || legacyNeg.isNotEmpty()) {
                    LegacyTasteCompatibilityInput(
                        positiveGenreWeights = legacyPos,
                        negativeGenreWeights = legacyNeg,
                    )
                } else {
                    null
                },
                nowUtcMs = now,
            ),
        )
    }

    private fun mergeExplicit(
        stored: ExplicitTastePreferences,
        library: List<LibraryAnime>,
        userRatings: Map<Long, Double>,
        dismissedAnimeIds: Set<String>,
        feedback: Collection<FeedbackRecord>,
    ): ExplicitTastePreferences {
        val favs = stored.favoriteAnimeKeys.toMutableSet()
        val notInt = stored.notInterestedAnimeKeys.toMutableSet()
        val reactions = stored.explicitAnimeReactions.toMutableMap()
        val ratings = stored.explicitAnimeRatings.toMutableMap()

        for (lib in library) {
            val key = YtieContentRef.animeKey(lib.anime.getAnilistId(), lib.anime.source, lib.anime.url, lib.anime.id)
                ?: continue
            if (lib.anime.favorite) favs.add(key)
            val r = userRatings[lib.anime.id]
            if (r != null) {
                ratings[key] = (r / 10.0).coerceIn(0.0, 1.0)
                if (r <= 4.0) notInt.add(key)
            }
        }
        for (fb in feedback) {
            if (!fb.target.isManga && fb.target.episodeKey == null) {
                when (fb.reaction) {
                    Reaction.LIKE -> reactions[fb.target.animeKey] = "LIKE"
                    Reaction.DISLIKE -> {
                        reactions[fb.target.animeKey] = "DISLIKE"
                        notInt.add(fb.target.animeKey)
                    }
                    Reaction.NEUTRAL -> Unit
                }
            }
        }
        dismissedAnimeIds.filterNot { it.startsWith("title:") }.forEach { notInt.add(it) }

        return stored.copy(
            favoriteAnimeKeys = favs,
            notInterestedAnimeKeys = notInt,
            explicitAnimeReactions = reactions,
            explicitAnimeRatings = ratings,
        )
    }

    private fun toDomainCandidate(
        item: HomeMediaItem,
        contentProfiles: Map<String, tachiyomi.domain.contentsense.model.AnimeContentProfile>,
        libById: Map<Long, LibraryAnime>,
        libByNormTitle: Map<String, LibraryAnime>,
        historyCountByAnime: Map<Long, Int>,
        userRatings: Map<Long, Double>,
        dismissedAnimeIds: Set<String>,
        likedFeedbackKeys: Set<String>,
        dislikedFeedbackKeys: Set<String>,
        trackerExclusion: TrackerExclusionSet = TrackerExclusionSet(),
        trackerDroppedAnilistIds: Set<Long> = emptySet(),
        trackerDroppedTitles: Set<String> = emptySet(),
        nowMs: Long,
    ): TasteRankCandidateInput {
        val anilistId = item.anilistId
            ?: item.seriesGroup?.defaultInstallment?.canonicalAnilistId
            ?: item.id.removePrefix("anilist_").toIntOrNull()
        val canonicalKey = anilistId?.takeIf { it > 0 }?.let { "anilist:$it" }
            ?: item.localAnimeId?.let { "local_anime:$it" }
            ?: "candidate:${item.id}"

        val csProfile = contentProfiles[canonicalKey]
        val hc = csProfile?.let { HierarchicalAnimeContent(anime = it) }

        val normTitle = legacyEngine.normalizeTitle(item.title)
        val trackerNormTitle = TrackerTasteMapper.normalizeTitle(item.title)
        val trackerExcluded = (
            anilistId != null &&
                anilistId > 0 &&
                anilistId.toLong() in trackerExclusion.anilistIds
            ) ||
            (trackerNormTitle.isNotEmpty() && trackerNormTitle in trackerExclusion.normalizedTitles)
        val trackerDropped = (
            anilistId != null &&
                anilistId > 0 &&
                anilistId.toLong() in trackerDroppedAnilistIds
            ) ||
            (trackerNormTitle.isNotEmpty() && trackerNormTitle in trackerDroppedTitles)
        val libMatch = item.localAnimeId?.let { libById[it] } ?: libByNormTitle[normTitle]
        val localId = item.localAnimeId ?: libMatch?.anime?.id
        val isCompleted = trackerExcluded ||
            (
                libMatch != null &&
                    (
                        (libMatch.totalCount > 0 && libMatch.seenCount >= libMatch.totalCount) ||
                            (
                                libMatch.anime.status == SAnime.COMPLETED.toLong() &&
                                    libMatch.seenCount > 0 &&
                                    libMatch.seenCount >= libMatch.totalCount
                                )
                        )
                )
        val isPlanned = libMatch != null && libMatch.seenCount == 0L
        val watchStatus = when {
            trackerDropped -> CandidateWatchStatus.DROPPED
            isCompleted -> CandidateWatchStatus.COMPLETED
            isPlanned -> CandidateWatchStatus.IN_LIBRARY_PLANNED
            libMatch != null && libMatch.seenCount > 0 -> CandidateWatchStatus.WATCHING
            else -> CandidateWatchStatus.UNWATCHED
        }

        val fbKey = FeedbackTarget.anime(item)?.animeKey
        val dismissed = trackerDropped ||
            (fbKey !in likedFeedbackKeys && legacyEngine.isItemDismissed(item, dismissedAnimeIds)) ||
            (fbKey != null && fbKey in dislikedFeedbackKeys) ||
            (localId != null && (userRatings[localId]?.let { it <= 4.0 } == true))

        val parsedScore = legacyEngine.parseScore(item.score)
        val scoreNorm = if (parsedScore > 0f) (parsedScore / 100f).coerceIn(0f, 1f) else null
        val parsedYear = legacyEngine.parseYear(item.year)
        val isAiring = item.status?.lowercase()?.let { it.contains("ongoing") || it.contains("airing") } ?: false
        val parsedSeason = AnimeSeriesGrouper.parseTitleSeason(item.title)?.seasonNumber?.toInt()

        val rawMeta = RawCandidateMetadata(
            candidateId = item.id,
            canonicalAnimeKey = canonicalKey,
            title = item.title,
            anilistId = anilistId,
            localAnimeId = localId,
            sourceId = item.sourceId,
            format = item.format,
            year = parsedYear,
            isAiring = isAiring,
            genres = item.genres,
            studios = listOfNotNull(item.studio),
            synopsis = item.description,
            communityScoreNormalized = scoreNorm,
            seasonOrdinal = parsedSeason,
            languageMetadata = inferConservativeLanguageMetadata(item.title),
            hierarchicalContent = hc,
        )
        val repr = candidateNormalizer.normalize(rawMeta, includeSpoilers = false, nowUtcMs = nowMs)
        val watchCount = localId?.let { historyCountByAnime[it] } ?: 0

        return TasteRankCandidateInput(
            content = repr,
            watchStatus = watchStatus,
            isInLibrary = libMatch != null,
            isCompleted = isCompleted,
            isFavorite = libMatch?.anime?.favorite == true,
            isRewatched = watchCount > 1,
            isDismissed = dismissed,
            userRatingNormalized = localId?.let { userRatings[it]?.let { r -> (r / 10.0).toFloat().coerceIn(0f, 1f) } },
        )
    }

    /**
     * Never invents Dub availability; only reads explicit `(Dub)` / `(Sub)` edition tags if present in title.
     */
    private fun inferConservativeLanguageMetadata(title: String): CandidateLanguageMetadata {
        val hasExplicitDubTag = Regex("""(?i)\b(english\s+dub|dubbed|\(dub\)|\[dub\])\b""").containsMatchIn(title)
        val hasExplicitSubTag = Regex("""(?i)\b(subbed|\(sub\)|\[sub\])\b""").containsMatchIn(title)
        return CandidateLanguageMetadata(
            confirmedSubAvailable = if (hasExplicitSubTag) true else null,
            confirmedDubAvailable = if (hasExplicitDubTag) true else null,
        )
    }

    private fun buildCatalogFingerprint(items: List<HomeMediaItem>): String {
        var h = items.size
        for (item in items) {
            h = 31 * h + item.id.hashCode()
            h = 31 * h + item.genres.size
            h = 31 * h + (item.score?.hashCode() ?: 0)
        }
        return "${items.size}:$h"
    }
}
