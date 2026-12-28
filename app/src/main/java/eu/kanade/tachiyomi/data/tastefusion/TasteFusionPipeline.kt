package eu.kanade.tachiyomi.data.tastefusion

import eu.kanade.domain.feedback.FeedbackDocument
import eu.kanade.domain.feedback.FeedbackRepository
import eu.kanade.domain.feedback.Reaction
import eu.kanade.domain.recommendation.service.RecommendationPreferences
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.data.ytie.YtieBehaviouralEngine
import eu.kanade.tachiyomi.data.ytie.YtiePreferences
import eu.kanade.tachiyomi.data.ytie.tracker.TrackerExplicitSignals
import eu.kanade.tachiyomi.data.ytie.tracker.TrackerTasteMapper
import eu.kanade.tachiyomi.data.ytie.tracker.TrackerTasteSnapshotStore
import eu.kanade.tachiyomi.ui.player.StreamLanguage
import eu.kanade.tachiyomi.ui.player.settings.AudioPreferences
import eu.kanade.tachiyomi.ui.player.settings.PlayerPreferences
import eu.kanade.tachiyomi.ui.player.settings.SubtitlePreferences
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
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
import java.lang.ref.WeakReference
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong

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
    private val trackerTasteSnapshotStore: TrackerTasteSnapshotStore? = null,
) {
    private val runMutex = Mutex()
    private val resetEpoch = AtomicLong(0L)

    // Avoid serializing feedback or retaining private records after the owner releases them.
    private data class Checkpoint(
        val generation: Long,
        val key: String,
        val feedback: WeakReference<FeedbackDocument?>,
        val report: TasteFusionUpdateReport,
    )

    private var checkpoint: Checkpoint? = null

    private fun fingerprint(
        now: Long,
        spoilers: Boolean,
        useTrackerTaste: Boolean,
        trackerSyncedAtUtcMs: Long,
    ): String {
        val fields = listOf(
            now, spoilers, resetEpoch.get(), ytieEngine?.recordingGeneration,
            ytiePreferences.enabled().get(), ytieEngine?.isRecordingActive(),
            useTrackerTaste, trackerSyncedAtUtcMs,
            feedbackRepository?.state?.value?.account,
            playerPreferences?.preferredStreamLanguage()?.get(), playerPreferences?.preferredStreamQuality()?.get(),
            audioPreferences?.preferredAudioLanguages()?.get(), subtitlePreferences?.preferredSubLanguages()?.get(),
            TasteFusionSchema.ALGORITHM_VERSION, TasteFusionSchema.TAXONOMY_VERSION,
        ) +
            recommendationPreferences?.dismissedAnimeIds()?.get().orEmpty().sorted()
        return YtieContentRef.sha256(
            fields.joinToString("") { value ->
                value?.toString()?.let { "${it.length}:$it" } ?: "-1:"
            },
        )
    }

    suspend fun runIncrementalUpdate(
        forceRebuild: Boolean = false,
        includeSpoilers: Boolean = false,
    ): TasteFusionUpdateReport = withContext(ioDispatcher) {
        val epochAtStart = resetEpoch.get()
        runMutex.withLock {
            if (resetEpoch.get() != epochAtStart || ytieEngine?.ownerCurrent?.invoke() == false) {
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
            val started = System.nanoTime()
            val generation = tasteFusionRepository.inputGeneration
            val fbState = feedbackRepository?.state?.value
            val useTrackerTaste = ytiePreferences.useTrackerTaste().get()
            val trackerSnapshot = if (useTrackerTaste) trackerTasteSnapshotStore?.load() else null
            val trackerSyncedAt = trackerSnapshot?.syncedAtUtcMs ?: 0L
            val key = fingerprint(now, includeSpoilers, useTrackerTaste, trackerSyncedAt)
            fun settingsCurrent(): Boolean {
                val currentUseTracker = ytiePreferences.useTrackerTaste().get()
                val currentTrackerSyncedAt = if (currentUseTracker) {
                    trackerTasteSnapshotStore?.load()?.syncedAtUtcMs ?: 0L
                } else {
                    0L
                }
                return ytieEngine?.ownerCurrent?.invoke() != false &&
                    fbState?.document === feedbackRepository?.state?.value?.document &&
                    key == fingerprint(now, includeSpoilers, currentUseTracker, currentTrackerSyncedAt)
            }
            val previous = checkpoint
            if (!forceRebuild &&
                previous?.key == key &&
                previous.generation == generation &&
                previous.feedback.get() === fbState?.document &&
                generation == tasteFusionRepository.inputGeneration
            ) {
                return@withLock previous.report.copy(
                    updated = false,
                    skippedUnchanged = true,
                    elapsedMs = (System.nanoTime() - started) / 1_000_000L,
                )
            }
            checkpoint = null
            var resultProfile: TasteFusionProfile? = null
            run {
                val recordingEnabled = ytiePreferences.enabled().get()
                val activeEvidences = if (recordingEnabled) {
                    behaviourSenseRepository.getAllActiveEvidences()
                } else {
                    emptyList()
                }
                val corrections = behaviourSenseRepository.getAllActiveCorrections()
                    // User rejections still apply when collection is paused.
                    .filter { recordingEnabled || it.kind == PreferenceCorrectionKind.INFERRED_PREFERENCE_INCORRECT }
                val storedExplicit = tasteFusionRepository.getExplicitPreferences()
                val contentTimestamps = contentSenseRepository.getContentRefreshTimestamps()
                val libraryAnime = animeRepository.getLibraryAnime()

                val maxEvTs = activeEvidences.maxOfOrNull { it.latestObservedUtcMs } ?: 0L
                val maxCorrTs = corrections.maxOfOrNull { it.createdAtUtcMs } ?: 0L
                val maxContentTs = contentTimestamps.values.maxOrNull() ?: 0L
                val prevProfile = tasteFusionRepository.getProfile()
                // buildProfile consumes only ledger.evidences. Avoid a second SQL/JSON pass.
                val ledger = emptyLedger(now).copy(evidences = activeEvidences)
                val trackerAnimeEntries = trackerSnapshot?.animeEntries.orEmpty()
                val coldStartRecords = mergeColdStartRecords(
                    local = buildColdStartRecords(libraryAnime),
                    tracker = TrackerTasteMapper.toAnimeColdStartRecords(trackerAnimeEntries),
                )
                val observed = activeEvidences.mapTo(HashSet()) { it.canonicalAnimeKey }
                val charAnimeKeys = activeEvidences
                    .filter {
                        it.characterId != null ||
                            it.granularity == tachiyomi.domain.behavioursense.model.EvidenceGranularity.CHARACTER
                    }
                    .mapTo(HashSet()) { it.canonicalAnimeKey }
                val coldKeys = coldStartRecords.map { it.canonicalAnimeKey }.filterNot { it in observed }
                val allProfiles = contentSenseRepository.getAnimeProfiles(coldKeys)
                val contentMap = mutableMapOf<String, HierarchicalAnimeContent>()
                for (profile in allProfiles) {
                    contentMap[profile.canonicalAnimeKey] = HierarchicalAnimeContent(anime = profile)
                }
                for (key in charAnimeKeys) {
                    contentSenseRepository.getHierarchicalContent(key)?.let {
                        contentMap[key] = it
                    }
                }

                val playbackSessions = if (recordingEnabled && (observed.isNotEmpty() || corrections.isNotEmpty())) {
                    ytieRepository.getAllPlaybackSessions()
                } else {
                    emptyList()
                }

                val localExplicit = enrichExplicitFromExistingRepos(
                    storedExplicit,
                    libraryAnime,
                    fbState?.document,
                )
                val trackerSignals = TrackerTasteMapper.extractExplicitSignals(
                    trackerAnimeEntries,
                    TrackerTasteMapper::canonicalAnimeKey,
                )
                val mergedExplicit = mergeTrackerExplicit(localExplicit, trackerSignals)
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
                    return@run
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
                    inputFingerprint = YtieContentRef.sha256("$key:$generation").take(32),
                )
                val context = currentCoroutineContext()
                // Preserve engine-computed explicit state (e.g. rejection watermarks) while keeping
                // imported tracker favorite/reaction overlays ephemeral in tf_explicit_preferences.
                val hasTrackerOverlay = trackerSignals.favoriteKeys.isNotEmpty() ||
                    trackerSignals.likes.isNotEmpty() ||
                    trackerSignals.dislikes.isNotEmpty()
                val persistedExplicit = if (hasTrackerOverlay) {
                    profile.explicitPreferences.copy(
                        favoriteAnimeKeys = localExplicit.favoriteAnimeKeys,
                        explicitAnimeReactions = localExplicit.explicitAnimeReactions,
                    )
                } else {
                    profile.explicitPreferences
                }
                val saved = tasteFusionRepository.saveProfile(
                    profile = profile,
                    processingState = state,
                    persistedExplicitPreferences = persistedExplicit,
                ) {
                    context.ensureActive()
                    resetEpoch.get() == epochAtStart &&
                        generation == tasteFusionRepository.inputGeneration &&
                        settingsCurrent()
                }
                if (saved) {
                    resultProfile = profile
                    onProfileUpdated?.invoke()
                }
            }

            val report = TasteFusionUpdateReport(
                updated = resultProfile != null,
                skippedUnchanged = resultProfile == null,
                profileRevision = resultProfile?.profileRevision ?: 0L,
                featureCount = resultProfile?.featurePreferences?.size ?: 0,
                conditionalCount = resultProfile?.conditionalPreferences?.size ?: 0,
                characterCount = resultProfile?.characterPreferences?.size ?: 0,
                elapsedMs = (System.nanoTime() - started) / 1_000_000L,
            )
            // Exactly one notification is our own save. Any competing change forces a miss.
            if (report.updated && tasteFusionRepository.inputGeneration == generation + 1 && settingsCurrent()) {
                checkpoint = Checkpoint(generation + 1, key, WeakReference(fbState?.document), report)
            }
            report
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
                preferredFeatureIds =
                if (clearExplicit) cur.preferredFeatureIds - featureId else cur.preferredFeatureIds,
                dislikedFeatureIds = if (clearExplicit) cur.dislikedFeatureIds - featureId else cur.dislikedFeatureIds,
                hardExcludedFeatureIds =
                if (clearExplicit) cur.hardExcludedFeatureIds - featureId else cur.hardExcludedFeatureIds,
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
        tasteFusionRepository.getProfile()
            ?: TasteFusionProfile(explicitPreferences = tasteFusionRepository.getExplicitPreferences())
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

    private fun mergeTrackerExplicit(
        local: ExplicitTastePreferences,
        trackerSignals: TrackerExplicitSignals,
    ): ExplicitTastePreferences {
        if (trackerSignals.favoriteKeys.isEmpty() &&
            trackerSignals.likes.isEmpty() &&
            trackerSignals.dislikes.isEmpty()
        ) {
            return local
        }
        val favKeys = local.favoriteAnimeKeys.toMutableSet()
        val reactions = local.explicitAnimeReactions.toMutableMap()

        // Local Yakusoku reactions, favorites, and dismissals always win over tracker signals.
        val localFavoriteKeys = local.favoriteAnimeKeys
        val localReactionKeys = local.explicitAnimeReactions.keys
        val localNotInterestedKeys = local.notInterestedAnimeKeys

        for (key in trackerSignals.favoriteKeys) {
            if (key !in localReactionKeys && key !in localNotInterestedKeys) {
                favKeys.add(key)
            }
        }
        for (key in trackerSignals.likes) {
            if (key !in localReactionKeys && key !in localNotInterestedKeys) {
                reactions[key] = "LIKE"
            }
        }
        for (key in trackerSignals.dislikes) {
            if (key !in localReactionKeys &&
                key !in localNotInterestedKeys &&
                key !in localFavoriteKeys &&
                key !in reactions
            ) {
                reactions[key] = "DISLIKE"
            }
        }

        return local.copy(
            favoriteAnimeKeys = favKeys,
            explicitAnimeReactions = reactions,
        )
    }

    private fun mergeColdStartRecords(
        local: List<ColdStartAnimeRecord>,
        tracker: List<ColdStartAnimeRecord>,
    ): List<ColdStartAnimeRecord> {
        if (tracker.isEmpty()) return local
        if (local.isEmpty()) return tracker
        val byKey = LinkedHashMap<String, ColdStartAnimeRecord>(local.size + tracker.size)
        for (record in local) {
            byKey[record.canonicalAnimeKey] = record
        }
        for (record in tracker) {
            val existing = byKey[record.canonicalAnimeKey]
            if (existing == null) {
                byKey[record.canonicalAnimeKey] = record
            } else {
                val mergedFav = existing.isFavorite || record.isFavorite
                byKey[record.canonicalAnimeKey] = existing.copy(
                    genres = (existing.genres + record.genres)
                        .map { it.trim() }
                        .filter { it.isNotBlank() }
                        .distinctBy { it.lowercase() }
                        .take(TrackerTasteMapper.MAX_COMBINED_GENRES),
                    format = existing.format ?: record.format,
                    isFavorite = mergedFav,
                    isCompleted = existing.isCompleted || record.isCompleted,
                    isDropped = if (existing.isFavorite) false else (existing.isDropped || record.isDropped),
                    explicitRatingNormalized = existing.explicitRatingNormalized ?: record.explicitRatingNormalized,
                    seenEpisodesCount = maxOf(existing.seenEpisodesCount, record.seenEpisodesCount),
                    observedAtUtcMs = existing.observedAtUtcMs ?: record.observedAtUtcMs,
                )
            }
        }
        return byKey.values.toList()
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
