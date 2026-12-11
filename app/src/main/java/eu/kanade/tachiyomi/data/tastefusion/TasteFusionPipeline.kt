package eu.kanade.tachiyomi.data.tastefusion

import eu.kanade.domain.feedback.FeedbackRepository
import eu.kanade.domain.feedback.Reaction
import eu.kanade.domain.recommendation.service.RecommendationPreferences
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.data.ytie.YtieBehaviouralEngine
import eu.kanade.tachiyomi.data.ytie.YtiePreferences
import eu.kanade.tachiyomi.ui.player.StreamLanguage
import eu.kanade.tachiyomi.ui.player.settings.AudioPreferences
import eu.kanade.tachiyomi.ui.player.settings.PlayerPreferences
import eu.kanade.tachiyomi.ui.player.settings.SubtitlePreferences
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import tachiyomi.domain.behavioursense.model.PreferenceCorrectionKind
import tachiyomi.domain.behavioursense.model.PreferenceCorrectionRecord
import tachiyomi.domain.behavioursense.repository.BehaviourSenseRepository
import tachiyomi.domain.contentsense.model.HierarchicalAnimeContent
import tachiyomi.domain.contentsense.repository.ContentSenseRepository
import tachiyomi.domain.entries.anime.model.getAnilistId
import tachiyomi.domain.entries.anime.repository.AnimeRepository
import tachiyomi.domain.tastefusion.model.ColdStartAnimeRecord
import tachiyomi.domain.tastefusion.model.ExplicitPreferencePolarity
import tachiyomi.domain.tastefusion.model.ExplicitTastePreferences
import tachiyomi.domain.tastefusion.model.LegacyTasteCompatibilityInput
import tachiyomi.domain.tastefusion.model.PlaybackLanguagePreference
import tachiyomi.domain.tastefusion.model.RejectedInferenceWatermark
import tachiyomi.domain.tastefusion.model.TasteFusionProcessingState
import tachiyomi.domain.tastefusion.model.TasteFusionProfile
import tachiyomi.domain.tastefusion.model.TasteFusionSchema
import tachiyomi.domain.tastefusion.repository.TasteFusionRepository
import tachiyomi.domain.tastefusion.service.TasteFusionEngine
import tachiyomi.domain.tastefusion.service.TasteFusionInput
import tachiyomi.domain.tastefusion.service.TasteFusionRankAdapter
import tachiyomi.domain.tastefusion.service.TasteRankConsumer
import tachiyomi.domain.ytie.model.YtieContentRef
import tachiyomi.domain.ytie.repository.YtieEventRepository
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong
import kotlin.system.measureNanoTime

data class TasteFusionUpdateReport(
    val updated: Boolean,
    val skippedUnchanged: Boolean,
    val profileRevision: Long,
    val featureCount: Int,
    val conditionalCount: Int,
    val characterCount: Int,
    val elapsedMs: Long,
)

/**
 * Local-first incremental coordinator for TasteFusion (Phase 1D).
 *
 * Guarantees:
 * - Respects YTIE recording controls and defers during active MPV playback.
 * - Preserves explicit user preferences separately from inferred preferences.
 * - Uses resetEpoch + Mutex guards so delayed workers never restore reset/deleted state.
 * - Keeps all private behavioural/TasteFusion data local (never auto-uploads to Firebase/Supabase).
 */
class TasteFusionPipeline(
    private val ytieRepository: YtieEventRepository,
    private val contentSenseRepository: ContentSenseRepository,
    private val behaviourSenseRepository: BehaviourSenseRepository,
    private val tasteFusionRepository: TasteFusionRepository,
    private val animeRepository: AnimeRepository,
    private val ytiePreferences: YtiePreferences,
    private val playerPreferences: PlayerPreferences? = null,
    private val audioPreferences: AudioPreferences? = null,
    private val subtitlePreferences: SubtitlePreferences? = null,
    private val feedbackRepository: FeedbackRepository? = null,
    private val recommendationPreferences: RecommendationPreferences? = null,
    private val ytieEngine: YtieBehaviouralEngine? = null,
    private val engine: TasteFusionEngine = TasteFusionEngine(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val nowUtcMs: () -> Long = System::currentTimeMillis,
    private val onProfileUpdated: (() -> Unit)? = null,
) {
    private val runMutex = Mutex()
    private val resetEpoch = AtomicLong(0L)

    suspend fun runIncrementalUpdate(
        forceRebuild: Boolean = false,
        includeSpoilers: Boolean = false,
    ): TasteFusionUpdateReport = withContext(ioDispatcher) {
        val epochAtStart = resetEpoch.get()
        runMutex.withLock {
            if (resetEpoch.get() != epochAtStart) {
                return@withLock TasteFusionUpdateReport(
                    updated = false,
                    skippedUnchanged = true,
                    profileRevision = 0L,
                    featureCount = 0,
                    conditionalCount = 0,
                    characterCount = 0,
                    elapsedMs = 0L,
                )
            }

            val now = nowUtcMs()
            var didUpdate = false
            var skipped = false
            var resultProfile: TasteFusionProfile? = null

            val elapsedNs = measureNanoTime {
                val recordingEnabled = ytiePreferences.enabled().get()
                val activeEvidences = if (recordingEnabled) {
                    runCatching { behaviourSenseRepository.getAllActiveEvidences() }.getOrDefault(emptyList())
                } else {
                    emptyList()
                }
                val corrections = runCatching { behaviourSenseRepository.getAllActiveCorrections() }
                    .getOrDefault(emptyList())
                    // User rejections still apply when collection is paused.
                    .filter { recordingEnabled || it.kind == PreferenceCorrectionKind.INFERRED_PREFERENCE_INCORRECT }
                val storedExplicit = tasteFusionRepository.getExplicitPreferences()
                val contentTimestamps = runCatching { contentSenseRepository.getContentRefreshTimestamps() }
                    .getOrDefault(emptyMap())
                val fbState = feedbackRepository?.state?.value
                val dismissedCount = recommendationPreferences?.dismissedAnimeIds()?.get()?.size ?: 0
                val libraryAnime = runCatching { animeRepository.getLibraryAnime() }.getOrDefault(emptyList())

                val maxEvTs = activeEvidences.maxOfOrNull { it.latestObservedUtcMs } ?: 0L
                val maxCorrTs = corrections.maxOfOrNull { it.createdAtUtcMs } ?: 0L
                val maxContentTs = contentTimestamps.values.maxOrNull() ?: 0L
                val fbClock = fbState?.document?.clock ?: 0L

                val fingerprintRaw = buildString {
                    append(recordingEnabled).append('|')
                    append(activeEvidences.size).append(':').append(maxEvTs).append('|')
                    append(corrections.size).append(':').append(maxCorrTs).append('|')
                    append(storedExplicit.updatedAtUtcMs).append(':').append(storedExplicit.hashCode()).append('|')
                    append(contentTimestamps.size).append(':').append(maxContentTs).append('|')
                    append(fbClock).append(':').append(dismissedCount).append('|')
                    append(libraryAnime.size).append('|')
                    append(includeSpoilers).append('|')
                    append(TasteFusionSchema.ALGORITHM_VERSION).append(':').append(TasteFusionSchema.TAXONOMY_VERSION)
                }
                val fingerprint = YtieContentRef.sha256(fingerprintRaw).take(32)

                val prevState = if (forceRebuild) null else tasteFusionRepository.getProcessingState()
                val prevProfile = tasteFusionRepository.getProfile()

                if (!forceRebuild &&
                    prevState != null &&
                    prevProfile != null &&
                    prevState.inputFingerprint == fingerprint &&
                    prevState.algorithmVersion == TasteFusionSchema.ALGORITHM_VERSION &&
                    prevState.taxonomyVersion == TasteFusionSchema.TAXONOMY_VERSION
                ) {
                    skipped = true
                    resultProfile = prevProfile
                    return@measureNanoTime
                }

                val ledger = if (recordingEnabled) {
                    runCatching { behaviourSenseRepository.getEvidenceLedgerSnapshot(now) }
                        .getOrNull()
                        ?: emptyLedger(now)
                } else {
                    emptyLedger(now)
                }

                val animeKeys = (activeEvidences.map { it.canonicalAnimeKey } +
                    corrections.map { it.canonicalAnimeKey }).distinct()
                val charAnimeKeys = activeEvidences
                    .filter { it.characterId != null || it.granularity == tachiyomi.domain.behavioursense.model.EvidenceGranularity.CHARACTER }
                    .mapTo(HashSet()) { it.canonicalAnimeKey }
                val allProfiles = runCatching { contentSenseRepository.getAllAnimeProfilesWithFeatures() }
                    .getOrDefault(emptyList())
                val contentMap = mutableMapOf<String, HierarchicalAnimeContent>()
                for (profile in allProfiles) {
                    contentMap[profile.canonicalAnimeKey] = HierarchicalAnimeContent(anime = profile)
                }
                for (key in charAnimeKeys) {
                    runCatching { contentSenseRepository.getHierarchicalContent(key) }.getOrNull()?.let {
                        contentMap[key] = it
                    }
                }

                val playbackSessions = if (recordingEnabled && animeKeys.isNotEmpty()) {
                    runCatching { ytieRepository.getAllPlaybackSessions() }.getOrDefault(emptyList())
                } else {
                    emptyList()
                }

                val mergedExplicit = enrichExplicitFromExistingRepos(storedExplicit, libraryAnime, fbState?.document)
                val coldStartRecords = buildColdStartRecords(libraryAnime)
                val legacyCompat = fbState?.document?.let { doc ->
                    val snap = doc.snapshot
                    if (snap != null) {
                        LegacyTasteCompatibilityInput(
                            positiveGenreWeights = snap.positiveGenres,
                            negativeGenreWeights = snap.negativeGenres,
                            preferredFormats = snap.formats,
                            snapshotVersion = snap.version,
                        )
                    } else {
                        null
                    }
                }

                val explicitLangMode = when (playerPreferences?.preferredStreamLanguage()?.get()) {
                    StreamLanguage.JapaneseSub -> PlaybackLanguagePreference.SUB
                    StreamLanguage.EnglishDub -> PlaybackLanguagePreference.DUB
                    else -> null
                }
                val audioLangs = audioPreferences?.preferredAudioLanguages()?.get()
                    ?.split(",")?.map { it.trim() }?.filter { it.isNotBlank() }.orEmpty()
                val subLangs = subtitlePreferences?.preferredSubLanguages()?.get()
                    ?.split(",")?.map { it.trim() }?.filter { it.isNotBlank() }.orEmpty()
                val prefQuality = playerPreferences?.preferredStreamQuality()?.get()?.name

                val profile = engine.buildProfile(
                    TasteFusionInput(
                        ledger = ledger,
                        explicitPreferences = mergedExplicit,
                        corrections = corrections,
                        contentByAnime = contentMap,
                        coldStartAnime = coldStartRecords,
                        legacyCompatibility = legacyCompat,
                        playbackSessions = playbackSessions,
                        explicitAudioLanguages = audioLangs,
                        explicitSubtitleLanguages = subLangs,
                        explicitLanguageMode = explicitLangMode,
                        preferredQuality = prefQuality,
                        previousProfile = prevProfile,
                        includeSpoilers = includeSpoilers,
                        nowUtcMs = now,
                    ),
                )

                // Guard against concurrent reset/deletion while computation was running
                if (resetEpoch.get() != epochAtStart) {
                    skipped = true
                    return@measureNanoTime
                }

                val state = TasteFusionProcessingState(
                    profileId = profile.profileId,
                    profileRevision = profile.profileRevision,
                    lastProcessedLedgerUtcMs = maxEvTs,
                    lastExplicitUpdateUtcMs = mergedExplicit.updatedAtUtcMs,
                    lastCorrectionUtcMs = maxCorrTs,
                    lastContentRefreshUtcMs = maxContentTs,
                    algorithmVersion = profile.algorithmVersion,
                    taxonomyVersion = profile.taxonomyVersion,
                    inputFingerprint = fingerprint,
                )
                tasteFusionRepository.saveProfile(profile, state)
                resultProfile = profile
                didUpdate = true
                onProfileUpdated?.invoke()
            }

            TasteFusionUpdateReport(
                updated = didUpdate,
                skippedUnchanged = skipped,
                profileRevision = resultProfile?.profileRevision ?: 0L,
                featureCount = resultProfile?.featurePreferences?.size ?: 0,
                conditionalCount = resultProfile?.conditionalPreferences?.size ?: 0,
                characterCount = resultProfile?.characterPreferences?.size ?: 0,
                elapsedMs = elapsedNs / 1_000_000L,
            )
        }
    }

    suspend fun getProfile(): TasteFusionProfile? = withContext(ioDispatcher) {
        tasteFusionRepository.getProfile()
    }

    fun subscribeProfile(): Flow<TasteFusionProfile?> = tasteFusionRepository.subscribeProfile()

    suspend fun getTasteRankConsumer(): TasteRankConsumer = withContext(ioDispatcher) {
        tasteFusionRepository.getProfile()?.let(::TasteFusionRankAdapter) ?: TasteFusionRankAdapter.empty()
    }

    fun subscribeTasteRankConsumer(): Flow<TasteRankConsumer> {
        return tasteFusionRepository.subscribeProfile().map { profile ->
            profile?.let(::TasteFusionRankAdapter) ?: TasteFusionRankAdapter.empty()
        }
    }

    // ==================== Explicit Preferences & User Agency API (Phase 1F UI Ready) ====================

    suspend fun setExplicitFeaturePolarity(
        featureId: String,
        polarity: ExplicitPreferencePolarity?,
    ): TasteFusionProfile = updateExplicitAndRebuild { cur, now ->
        val pref = cur.preferredFeatureIds - featureId
        val dis = cur.dislikedFeatureIds - featureId
        val excl = cur.hardExcludedFeatureIds - featureId
        when (polarity) {
            ExplicitPreferencePolarity.PREFERRED -> cur.copy(
                preferredFeatureIds = pref + featureId,
                dislikedFeatureIds = dis,
                hardExcludedFeatureIds = excl,
                updatedAtUtcMs = now,
            )
            ExplicitPreferencePolarity.DISLIKED -> cur.copy(
                preferredFeatureIds = pref,
                dislikedFeatureIds = dis + featureId,
                hardExcludedFeatureIds = excl,
                updatedAtUtcMs = now,
            )
            ExplicitPreferencePolarity.HARD_EXCLUDED -> cur.copy(
                preferredFeatureIds = pref,
                dislikedFeatureIds = dis,
                hardExcludedFeatureIds = excl + featureId,
                updatedAtUtcMs = now,
            )
            null -> cur.copy(
                preferredFeatureIds = pref,
                dislikedFeatureIds = dis,
                hardExcludedFeatureIds = excl,
                updatedAtUtcMs = now,
            )
        }
    }

    suspend fun confirmInferredFeature(featureId: String): TasteFusionProfile = updateExplicitAndRebuild { cur, now ->
        deactivateFeatureRejections(featureId)
        cur.copy(
            confirmedInferredFeatureIds = cur.confirmedInferredFeatureIds + featureId,
            rejectedInferredFeatures = cur.rejectedInferredFeatures - featureId,
            updatedAtUtcMs = now,
        )
    }

    suspend fun clearInferredFeatureCorrection(featureId: String): TasteFusionProfile =
        clearFeatureChoices(featureId, clearExplicit = false)

    suspend fun resetFeatureChoices(featureId: String): TasteFusionProfile =
        clearFeatureChoices(featureId, clearExplicit = true)

    private suspend fun clearFeatureChoices(featureId: String, clearExplicit: Boolean): TasteFusionProfile =
        updateExplicitAndRebuild { cur, now ->
            deactivateFeatureRejections(featureId)
            cur.copy(
                preferredFeatureIds = if (clearExplicit) cur.preferredFeatureIds - featureId else cur.preferredFeatureIds,
                dislikedFeatureIds = if (clearExplicit) cur.dislikedFeatureIds - featureId else cur.dislikedFeatureIds,
                hardExcludedFeatureIds = if (clearExplicit) cur.hardExcludedFeatureIds - featureId else cur.hardExcludedFeatureIds,
                confirmedInferredFeatureIds = cur.confirmedInferredFeatureIds - featureId,
                rejectedInferredFeatures = cur.rejectedInferredFeatures - featureId,
                updatedAtUtcMs = now,
            )
        }

    suspend fun globalRejectedFeatureIds(): Set<String> = withContext(ioDispatcher) {
        activeGlobalFeatureRejections().mapNotNullTo(mutableSetOf()) { it.contentFeatureId }
    }

    private suspend fun activeGlobalFeatureRejections() = behaviourSenseRepository.getCorrectionsForAnime("*")
        .filter { it.isActive && it.kind == PreferenceCorrectionKind.INFERRED_PREFERENCE_INCORRECT }

    private suspend fun deactivateFeatureRejections(featureId: String) {
        activeGlobalFeatureRejections().filter { it.contentFeatureId == featureId }
            .forEach { behaviourSenseRepository.deactivateCorrection(it.correctionId) }
    }

    suspend fun rejectInferredFeature(
        featureId: String,
        canonicalAnimeKey: String = "*",
        noteCode: String? = null,
    ): TasteFusionProfile = updateExplicitAndRebuild { cur, now ->
        val evIds = runCatching { behaviourSenseRepository.getEvidencesForFeature(featureId) }
            .getOrDefault(emptyList())
            .map { it.evidenceId }
            .toSet()

        behaviourSenseRepository.saveCorrection(
            PreferenceCorrectionRecord(
                correctionId = "corr:${UUID.randomUUID()}",
                kind = PreferenceCorrectionKind.INFERRED_PREFERENCE_INCORRECT,
                canonicalAnimeKey = canonicalAnimeKey,
                contentFeatureId = featureId,
                noteCode = noteCode,
                createdAtUtcMs = now,
                isActive = true,
            ),
        )

        val prevWm = cur.rejectedInferredFeatures[featureId]
        val wm = RejectedInferenceWatermark(
            targetId = featureId,
            rejectedAtUtcMs = now,
            rejectedEvidenceIds = (prevWm?.rejectedEvidenceIds.orEmpty() + evIds),
        )
        cur.copy(
            confirmedInferredFeatureIds = cur.confirmedInferredFeatureIds - featureId,
            rejectedInferredFeatures = cur.rejectedInferredFeatures + (featureId to wm),
            updatedAtUtcMs = now,
        )
    }

    suspend fun setPlaybackLanguagePreference(
        mode: PlaybackLanguagePreference?,
        strictExcludedLanguages: Set<String>? = null,
    ): TasteFusionProfile = updateExplicitAndRebuild { cur, now ->
        cur.copy(
            playbackLanguageOverride = mode,
            strictExcludedLanguages = strictExcludedLanguages ?: cur.strictExcludedLanguages,
            updatedAtUtcMs = now,
        )
    }

    suspend fun clearExplicitPreferences(): TasteFusionProfile = updateExplicitAndRebuild { current, now ->
        ExplicitTastePreferences(
            confirmedInferredFeatureIds = current.confirmedInferredFeatureIds,
            rejectedInferredFeatures = current.rejectedInferredFeatures,
            updatedAtUtcMs = now,
        )
    }

    suspend fun resetInferredProfile(includeExplicit: Boolean = false) = withContext(ioDispatcher) {
        resetEpoch.incrementAndGet()
        runMutex.withLock {
            resetEpoch.incrementAndGet()
            tasteFusionRepository.resetInferredProfile(includeExplicit = includeExplicit)
            onProfileUpdated?.invoke()
        }
    }

    suspend fun deleteDataForAnime(canonicalAnimeKey: String) = withContext(ioDispatcher) {
        resetEpoch.incrementAndGet()
        runMutex.withLock {
            tasteFusionRepository.deleteInferredForAnime(canonicalAnimeKey)
            onProfileUpdated?.invoke()
        }
    }

    private suspend fun updateExplicitAndRebuild(
        transform: suspend (ExplicitTastePreferences, Long) -> ExplicitTastePreferences,
    ): TasteFusionProfile = withContext(ioDispatcher) {
        val now = nowUtcMs()
        runMutex.withLock {
            val current = tasteFusionRepository.getExplicitPreferences()
            val updated = transform(current, now)
            tasteFusionRepository.saveExplicitPreferences(updated)
        }
        runIncrementalUpdate(forceRebuild = true)
        tasteFusionRepository.getProfile() ?: TasteFusionProfile(explicitPreferences = tasteFusionRepository.getExplicitPreferences())
    }

    private fun enrichExplicitFromExistingRepos(
        stored: ExplicitTastePreferences,
        libraryAnime: List<tachiyomi.domain.library.anime.LibraryAnime>,
        feedbackDoc: eu.kanade.domain.feedback.FeedbackDocument?,
    ): ExplicitTastePreferences {
        val favKeys = stored.favoriteAnimeKeys.toMutableSet()
        val reactions = stored.explicitAnimeReactions.toMutableMap()
        val notInterested = stored.notInterestedAnimeKeys.toMutableSet()

        for (lib in libraryAnime) {
            if (lib.anime.favorite) {
                YtieContentRef.animeKey(
                    lib.anime.getAnilistId(),
                    lib.anime.source,
                    lib.anime.url,
                    lib.anime.id,
                )?.let(favKeys::add)
            }
        }
        feedbackDoc?.records?.values?.forEach { rec ->
            if (rec.target.episodeKey == null) {
                when (rec.reaction) {
                    Reaction.LIKE -> reactions[rec.target.animeKey] = "LIKE"
                    Reaction.DISLIKE -> reactions[rec.target.animeKey] = "DISLIKE"
                    Reaction.NEUTRAL -> Unit
                }
            }
        }
        recommendationPreferences?.dismissedAnimeIds()?.get()?.forEach { token ->
            if (!token.startsWith("title:")) {
                notInterested.add(token)
            }
        }

        return stored.copy(
            favoriteAnimeKeys = favKeys,
            explicitAnimeReactions = reactions,
            notInterestedAnimeKeys = notInterested,
        )
    }

    private fun buildColdStartRecords(
        libraryAnime: List<tachiyomi.domain.library.anime.LibraryAnime>,
    ): List<ColdStartAnimeRecord> {
        return libraryAnime.mapNotNull { lib ->
            val anime = lib.anime
            val key = YtieContentRef.animeKey(
                anime.getAnilistId(),
                anime.source,
                anime.url,
                anime.id,
            ) ?: return@mapNotNull null
            val isCompleted = lib.totalCount > 0 && lib.seenCount >= lib.totalCount
            val isDropped = anime.status == SAnime.CANCELLED.toLong()
            ColdStartAnimeRecord(
                canonicalAnimeKey = key,
                genres = anime.genre.orEmpty(),
                isFavorite = anime.favorite,
                isCompleted = isCompleted,
                isDropped = isDropped,
                seenEpisodesCount = lib.seenCount.toInt(),
                observedAtUtcMs = null, // Never fabricate historical timestamps
            )
        }
    }

    private fun emptyLedger(now: Long): tachiyomi.domain.behavioursense.model.PreferenceEvidenceLedger {
        return tachiyomi.domain.behavioursense.model.PreferenceEvidenceLedger(
            generatedAtUtcMs = now,
            evidences = emptyList(),
            unresolvedContentObservations = emptyList(),
            featureSummaries = emptyMap(),
            animeSummaries = emptyMap(),
            personalBaseline = tachiyomi.domain.behavioursense.service.PersonalBaselineEstimator().estimateBaseline(
                animeFeatures = emptyList(),
                allEvents = emptyList(),
                allSessions = emptyList(),
                allTimelines = emptyList(),
                updatedAtUtcMs = now,
            ),
        )
    }
}
