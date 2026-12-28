package tachiyomi.data.tastefusion

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import tachiyomi.data.handlers.anime.AnimeDatabaseHandler
import tachiyomi.domain.tastefusion.model.ExplicitTastePreferences
import tachiyomi.domain.tastefusion.model.TasteFusionProcessingState
import tachiyomi.domain.tastefusion.model.TasteFusionProfile
import tachiyomi.domain.tastefusion.model.TemporalProfileSnapshot
import tachiyomi.domain.tastefusion.repository.TasteFusionRepository

class TasteFusionRepositoryImpl(
    private val handler: AnimeDatabaseHandler,
) : TasteFusionRepository {

    // Registered once per profile driver, only when fusion runs. SQLDelight coalesces
    // notifications for all touched tables at transaction commit.
    private val generation by lazy {
        val counter = java.util.concurrent.atomic.AtomicLong()
        handler.observeTables(
            "bs_preference_evidence", "bs_user_corrections", "ytie_playback_sessions",
            "cs_anime_profiles", "cs_content_features", "cs_anime_identities", "cs_characters",
            "cs_story_arcs", "cs_episodes", "cs_scenes", "animes", "episodes", "animehistory",
            "animes_categories", "tf_explicit_preferences", "tf_profiles", "tf_processing_state",
        ) { counter.incrementAndGet() }
        counter
    }

    override val inputGeneration: Long get() = generation.get()

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    override suspend fun saveProfile(
        profile: TasteFusionProfile,
        processingState: TasteFusionProcessingState,
        persistedExplicitPreferences: ExplicitTastePreferences,
        stillCurrent: () -> Boolean,
    ): Boolean {
        return handler.await(inTransaction = true) {
            if (!stillCurrent()) return@await false
            val q = ytie_tastefusionQueries
            q.upsertProfile(
                profileId = profile.profileId,
                schemaVersion = profile.schemaVersion.toLong(),
                algorithmVersion = profile.algorithmVersion,
                taxonomyVersion = profile.taxonomyVersion.toLong(),
                profileRevision = profile.profileRevision,
                generatedAtUtc = profile.generatedAtUtcMs,
                lastMeaningfulUpdateUtc = profile.lastMeaningfulUpdateUtcMs,
                isColdStart = if (profile.isColdStart) 1L else 0L,
                profileJson = json.encodeToString(profile),
            )

            q.clearFeaturePreferences()
            for (fp in profile.featurePreferences.values) {
                q.upsertFeaturePreference(
                    featureId = fp.featureId,
                    dimension = fp.dimension.name,
                    status = fp.status.name,
                    affinity = fp.affinity.toDouble(),
                    confidence = fp.confidence.toDouble(),
                    confidenceCategory = fp.confidenceCategory.name,
                    posMass = fp.positiveEvidenceMass.toDouble(),
                    negMass = fp.negativeEvidenceMass.toDouble(),
                    effectiveIndependentCount = fp.effectiveIndependentEvidenceCount.toDouble(),
                    distinctAnimeCount = fp.distinctAnimeCount.toLong(),
                    longTermAffinity = fp.longTermAffinity.toDouble(),
                    recentAffinity = fp.recentAffinity.toDouble(),
                    contradictionLevel = fp.contradictionLevel.toDouble(),
                    correctionStatus = fp.correctionStatus.name,
                    isExplicit = if (fp.explicitPolarity != null) 1L else 0L,
                    isSpoilerSensitive = if (fp.isSpoilerSensitive) 1L else 0L,
                    latestObservedUtc = fp.latestObservedUtcMs,
                    summaryJson = json.encodeToString(fp),
                )
            }

            q.clearConditionalPreferences()
            for (cp in profile.conditionalPreferences.values) {
                q.upsertConditionalPreference(
                    conditionId = cp.conditionId,
                    featureIdsJson = json.encodeToString(cp.featureIds),
                    affinity = cp.affinity.toDouble(),
                    interactionLift = cp.interactionLift.toDouble(),
                    confidence = cp.confidence.toDouble(),
                    distinctAnimeCount = cp.distinctAnimeCount.toLong(),
                    latestObservedUtc = cp.latestObservedUtcMs,
                    summaryJson = json.encodeToString(cp),
                )
            }

            q.clearCharacterPreferences()
            for (ch in profile.characterPreferences.values) {
                q.upsertCharacterPreference(
                    characterId = ch.characterId,
                    canonicalAnimeKey = ch.canonicalAnimeKey,
                    characterName = ch.characterName,
                    affinity = ch.affinity.toDouble(),
                    confidence = ch.confidence.toDouble(),
                    contradictionLevel = ch.contradictionLevel.toDouble(),
                    isExplicit = if (ch.isExplicit) 1L else 0L,
                    latestObservedUtc = ch.latestObservedUtcMs,
                    summaryJson = json.encodeToString(ch),
                )
            }

            q.clearAnimePreferences()
            for (ap in profile.animePreferences.values) {
                q.upsertAnimePreference(
                    canonicalAnimeKey = ap.canonicalAnimeKey,
                    affinity = ap.affinity.toDouble(),
                    confidence = ap.confidence.toDouble(),
                    status = ap.status.name,
                    contradictionLevel = ap.contradictionLevel.toDouble(),
                    latestObservedUtc = ap.latestObservedUtcMs,
                    summaryJson = json.encodeToString(ap),
                )
            }

            q.upsertExplicitPreferences(
                profileId = profile.profileId,
                updatedAtUtc = persistedExplicitPreferences.updatedAtUtcMs,
                explicitJson = json.encodeToString(persistedExplicitPreferences),
            )

            q.upsertProcessingState(
                profileId = processingState.profileId,
                profileRevision = processingState.profileRevision,
                lastProcessedLedgerUtc = processingState.lastProcessedLedgerUtcMs,
                lastExplicitUpdateUtc = processingState.lastExplicitUpdateUtcMs,
                lastCorrectionUtc = processingState.lastCorrectionUtcMs,
                lastContentRefreshUtc = processingState.lastContentRefreshUtcMs,
                algorithmVersion = processingState.algorithmVersion,
                taxonomyVersion = processingState.taxonomyVersion.toLong(),
                inputFingerprint = processingState.inputFingerprint,
            )

            for (snap in profile.historicalSnapshots) {
                q.upsertSnapshot(
                    snapshotId = snap.snapshotId,
                    profileId = profile.profileId,
                    profileRevision = snap.profileRevision,
                    capturedAtUtc = snap.capturedAtUtcMs,
                    snapshotJson = json.encodeToString(snap),
                )
            }
            check(stillCurrent()) { "TasteFusion inputs changed during persistence" }
            true
        }
    }

    override suspend fun getProfile(profileId: String): TasteFusionProfile? {
        val row = handler.awaitOneOrNull {
            ytie_tastefusionQueries.getProfile(profileId)
        } ?: return null
        return runCatching { json.decodeFromString<TasteFusionProfile>(row.profile_json) }.getOrNull()
    }

    override fun subscribeProfile(profileId: String): Flow<TasteFusionProfile?> {
        return handler.subscribeToOneOrNull {
            ytie_tastefusionQueries.getProfile(profileId)
        }.map { row ->
            row?.let { runCatching { json.decodeFromString<TasteFusionProfile>(it.profile_json) }.getOrNull() }
        }
    }

    override suspend fun getProcessingState(profileId: String): TasteFusionProcessingState? {
        val row = handler.awaitOneOrNull {
            ytie_tastefusionQueries.getProcessingState(profileId)
        } ?: return null
        return TasteFusionProcessingState(
            profileId = row.profile_id,
            profileRevision = row.profile_revision,
            lastProcessedLedgerUtcMs = row.last_processed_ledger_utc,
            lastExplicitUpdateUtcMs = row.last_explicit_update_utc,
            lastCorrectionUtcMs = row.last_correction_utc,
            lastContentRefreshUtcMs = row.last_content_refresh_utc,
            algorithmVersion = row.algorithm_version,
            taxonomyVersion = row.taxonomy_version.toInt(),
            inputFingerprint = row.input_fingerprint,
        )
    }

    override suspend fun saveExplicitPreferences(
        preferences: ExplicitTastePreferences,
        profileId: String,
    ) {
        handler.await {
            ytie_tastefusionQueries.upsertExplicitPreferences(
                profileId = profileId,
                updatedAtUtc = preferences.updatedAtUtcMs,
                explicitJson = json.encodeToString(preferences),
            )
        }
    }

    override suspend fun getExplicitPreferences(profileId: String): ExplicitTastePreferences {
        val row = handler.awaitOneOrNull {
            ytie_tastefusionQueries.getExplicitPreferences(profileId)
        } ?: return ExplicitTastePreferences()
        return runCatching { json.decodeFromString<ExplicitTastePreferences>(row.explicit_json) }
            .getOrDefault(ExplicitTastePreferences())
    }

    override suspend fun getHistoricalSnapshots(
        profileId: String,
        limit: Int,
    ): List<TemporalProfileSnapshot> {
        return handler.awaitList {
            ytie_tastefusionQueries.getSnapshots(profileId, limit.toLong())
        }.mapNotNull { row ->
            runCatching { json.decodeFromString<TemporalProfileSnapshot>(row.snapshot_json) }.getOrNull()
        }
    }

    override suspend fun resetInferredProfile(
        profileId: String,
        includeExplicit: Boolean,
    ) {
        handler.await(inTransaction = true) {
            val q = ytie_tastefusionQueries
            q.deleteProfile(profileId)
            q.clearFeaturePreferences()
            q.clearConditionalPreferences()
            q.clearCharacterPreferences()
            q.clearAnimePreferences()
            q.deleteProcessingState(profileId)
            q.clearSnapshotsForProfile(profileId)
            if (includeExplicit) {
                q.deleteExplicitPreferences(profileId)
            }
        }
    }

    override suspend fun deleteInferredForAnime(canonicalAnimeKey: String) {
        handler.await(inTransaction = true) {
            val q = ytie_tastefusionQueries
            q.deleteAnimePreference(canonicalAnimeKey)
            q.deleteCharacterPreferencesForAnime(canonicalAnimeKey)
            // Invalidate processing state fingerprint so next TasteFusion run recomputes cleanly
            q.deleteProcessingState("default")
        }
    }
}
