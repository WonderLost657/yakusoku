package tachiyomi.domain.tastefusion.repository

import kotlinx.coroutines.flow.Flow
import tachiyomi.domain.tastefusion.model.ExplicitTastePreferences
import tachiyomi.domain.tastefusion.model.TasteFusionProcessingState
import tachiyomi.domain.tastefusion.model.TasteFusionProfile
import tachiyomi.domain.tastefusion.model.TemporalProfileSnapshot

interface TasteFusionRepository {

    val inputGeneration: Long

    suspend fun saveProfile(
        profile: TasteFusionProfile,
        processingState: TasteFusionProcessingState,
        persistedExplicitPreferences: ExplicitTastePreferences = profile.explicitPreferences,
        stillCurrent: () -> Boolean,
    ): Boolean

    suspend fun getProfile(profileId: String = "default"): TasteFusionProfile?

    fun subscribeProfile(profileId: String = "default"): Flow<TasteFusionProfile?>

    suspend fun getProcessingState(profileId: String = "default"): TasteFusionProcessingState?

    suspend fun saveExplicitPreferences(
        preferences: ExplicitTastePreferences,
        profileId: String = "default",
    )

    suspend fun getExplicitPreferences(profileId: String = "default"): ExplicitTastePreferences

    suspend fun getHistoricalSnapshots(
        profileId: String = "default",
        limit: Int = 24,
    ): List<TemporalProfileSnapshot>

    /**
     * Deletes inferred profile state, feature summaries, conditional summaries,
     * character preferences, anime summaries, and snapshots while preserving
     * explicit user preferences unless [includeExplicit] is true.
     */
    suspend fun resetInferredProfile(
        profileId: String = "default",
        includeExplicit: Boolean = false,
    )

    /**
     * Removes inferred anime/character summaries for a deleted anime without
     * erasing unrelated explicit preferences.
     */
    suspend fun deleteInferredForAnime(canonicalAnimeKey: String)
}
