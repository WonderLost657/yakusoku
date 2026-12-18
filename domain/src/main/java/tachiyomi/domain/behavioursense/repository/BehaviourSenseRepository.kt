package tachiyomi.domain.behavioursense.repository

import kotlinx.coroutines.flow.Flow
import tachiyomi.domain.behavioursense.model.BehaviourSenseProcessingState
import tachiyomi.domain.behavioursense.model.InteractionIntentInterpretation
import tachiyomi.domain.behavioursense.model.PersonalBehaviouralBaseline
import tachiyomi.domain.behavioursense.model.PreferenceCorrectionRecord
import tachiyomi.domain.behavioursense.model.PreferenceEvidence
import tachiyomi.domain.behavioursense.model.PreferenceEvidenceLedger
import tachiyomi.domain.behavioursense.model.ReconstructedBehaviouralSequence
import tachiyomi.domain.behavioursense.model.TechnicalConfounderReport
import tachiyomi.domain.behavioursense.model.UnresolvedContentObservation
import tachiyomi.domain.behavioursense.model.ViewingContinuityAnalysis
import tachiyomi.domain.behavioursense.service.AnimeBehaviourSenseOutput

interface BehaviourSenseRepository {

    val inputGeneration: Long

    suspend fun commitAnalysis(block: suspend () -> Unit)

    suspend fun activeEvidenceCount(): Long

    suspend fun saveAnimeAnalysis(output: AnimeBehaviourSenseOutput)

    suspend fun saveAnimeAnalyses(outputs: List<AnimeBehaviourSenseOutput>) {
        for (o in outputs) saveAnimeAnalysis(o)
    }

    suspend fun saveCrossAnimeEvidence(evidences: List<PreferenceEvidence>)

    suspend fun savePersonalBaseline(baseline: PersonalBehaviouralBaseline)

    suspend fun getPersonalBaseline(): PersonalBehaviouralBaseline?

    suspend fun getEvidencesForAnime(canonicalAnimeKey: String): List<PreferenceEvidence>

    suspend fun getAllActiveEvidences(): List<PreferenceEvidence>

    suspend fun getEvidencesForFeature(featureId: String): List<PreferenceEvidence>

    suspend fun getSequencesForAnime(canonicalAnimeKey: String): List<ReconstructedBehaviouralSequence>

    suspend fun getIntentForAnime(canonicalAnimeKey: String): InteractionIntentInterpretation?

    suspend fun getContinuityForAnime(canonicalAnimeKey: String): ViewingContinuityAnalysis?

    suspend fun getConfounderReportForAnime(canonicalAnimeKey: String): TechnicalConfounderReport?

    suspend fun getUnresolvedObservationsForEpisode(episodeKey: String): List<UnresolvedContentObservation>

    suspend fun getPendingUnresolvedObservations(): List<UnresolvedContentObservation>

    suspend fun markObservationsBackfilled(observationIds: List<String>, backfilledAtUtcMs: Long)

    suspend fun getProcessingState(canonicalAnimeKey: String): BehaviourSenseProcessingState?

    suspend fun getAllProcessingStates(): Map<String, BehaviourSenseProcessingState> = emptyMap()

    suspend fun saveCorrection(correction: PreferenceCorrectionRecord)

    suspend fun getCorrectionsForAnime(canonicalAnimeKey: String): List<PreferenceCorrectionRecord>

    suspend fun getAllActiveCorrections(): List<PreferenceCorrectionRecord>

    suspend fun deactivateCorrection(correctionId: String)

    suspend fun deleteBehaviourSenseForAnime(canonicalAnimeKey: String)

    suspend fun clearAllBehaviourSense()

    fun subscribeActiveEvidenceCount(): Flow<Long>

    suspend fun getEvidenceLedgerSnapshot(nowUtcMs: Long = System.currentTimeMillis()): PreferenceEvidenceLedger
}
