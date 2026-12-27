package tachiyomi.domain.tastefusion.service

import tachiyomi.domain.behavioursense.model.ReadingObservation
import tachiyomi.domain.behavioursense.service.BehaviourSenseEngine
import tachiyomi.domain.behavioursense.service.readingLedger
import tachiyomi.domain.contentsense.model.ContentTaxonomyRegistry
import tachiyomi.domain.contentsense.model.TaxonomyDimension
import tachiyomi.domain.tastefusion.model.ConfidenceCategory
import tachiyomi.domain.tastefusion.model.ExplicitTastePreferences
import tachiyomi.domain.tastefusion.model.PreferenceStatus
import tachiyomi.domain.tastefusion.model.RejectedInferenceWatermark
import tachiyomi.domain.tastefusion.model.TasteFusionProfile
import kotlin.math.min

enum class TasteScope { ANIME, MANGA, SHARED, MANGA_REJECTION }

fun transferable(id: String) = ContentTaxonomyRegistry.getById(id)?.let {
    !it.isSpoilerSensitive &&
        it.dimension in setOf(
            TaxonomyDimension.GENRE,
            TaxonomyDimension.NARRATIVE_THEME,
            TaxonomyDimension.SETTING,
            TaxonomyDimension.TONE_MOOD,
            TaxonomyDimension.STORYTELLING,
            TaxonomyDimension.CHARACTER_TRAIT,
        )
} == true

data class MediaTaste(
    val profile: TasteFusionProfile,
    val transferred: Set<String> = emptySet(),
    val shared: Set<String> = emptySet(),
)

fun readingProfile(
    events: List<ReadingObservation>,
    choices: Map<String, String>,
    rejected: Map<String, String>,
    now: Long,
): TasteFusionProfile {
    val explicit = ExplicitTastePreferences(
        preferredFeatureIds = choices.filterValues { it == "PREFERRED" }.keys,
        dislikedFeatureIds = choices.filterValues { it == "DISLIKED" }.keys,
        hardExcludedFeatureIds = choices.filterValues { it == "HARD_EXCLUDED" }.keys,
        rejectedInferredFeatures = rejected.mapValues { (id, at) -> RejectedInferenceWatermark(id, at.toLong()) },
    )
    val ledger = BehaviourSenseEngine().readingLedger(events, now)
    return TasteFusionEngine().buildProfile(
        TasteFusionInput(ledger, explicit, nowUtcMs = now),
    ).copy(profileId = "manga")
}

// Project direct profiles only. Never write the result into either source profile.
fun TasteFusionProfile.withTransfer(
    source: TasteFusionProfile,
    shared: Map<String, String>,
    weight: Float = 0.35f,
): MediaTaste {
    val direct = explicitPreferences
    fun available(id: String) = transferable(id) && direct.polarityForFeature(id) == null
    val common = shared.filterKeys(::available)
    val explicit = direct.copy(
        preferredFeatureIds = direct.preferredFeatureIds + common.filterValues { it == "PREFERRED" }.keys,
        dislikedFeatureIds = direct.dislikedFeatureIds + common.filterValues { it == "DISLIKED" }.keys,
        hardExcludedFeatureIds = direct.hardExcludedFeatureIds + common.filterValues { it == "HARD_EXCLUDED" }.keys,
    )
    fun sourceUsable(id: String, pref: tachiyomi.domain.tastefusion.model.FeaturePreference) =
        available(id) &&
            id !in common &&
            id !in direct.rejectedInferredFeatures &&
            id !in source.explicitPreferences.hardExcludedFeatureIds &&
            pref.status !in setOf(PreferenceStatus.CONFLICTED, PreferenceStatus.UNKNOWN) &&
            (pref.status == PreferenceStatus.EXPLICIT || pref.confidence >= 0.2f)

    val prior = source.featurePreferences.filter { (id, pref) ->
        id !in featurePreferences && sourceUsable(id, pref)
    }.mapValues { (_, pref) ->
        pref.copy(
            confidence = pref.confidence * weight,
            confidenceCategory = ConfidenceCategory.LOW,
            longTermConfidence = pref.longTermConfidence * weight,
            recentConfidence = pref.recentConfidence * weight,
            status = if (pref.affinity > 0) PreferenceStatus.WEAK_POSITIVE else PreferenceStatus.WEAK_NEGATIVE,
            explicitPolarity = null,
        )
    }
    val reinforced = featurePreferences.mapValues { (id, targetPref) ->
        val srcPref = source.featurePreferences[id] ?: return@mapValues targetPref
        if (!sourceUsable(id, srcPref) ||
            targetPref.explicitPolarity != null ||
            targetPref.status in setOf(
                PreferenceStatus.CONFLICTED,
                PreferenceStatus.UNKNOWN,
                PreferenceStatus.EXPLICIT,
            )
        ) {
            return@mapValues targetPref
        }
        val sameSign = (targetPref.affinity > 0f && srcPref.affinity > 0f) ||
            (targetPref.affinity < 0f && srcPref.affinity < 0f)
        if (!sameSign) return@mapValues targetPref
        val boostedConf = min(0.98f, targetPref.confidence + 0.12f * srcPref.confidence)
        val boostedLongConf = min(0.98f, targetPref.longTermConfidence + 0.12f * srcPref.longTermConfidence)
        targetPref.copy(
            confidence = boostedConf,
            longTermConfidence = boostedLongConf,
        )
    }
    return MediaTaste(
        copy(
            featurePreferences = reinforced.minus(common.keys) + prior,
            explicitPreferences = explicit,
        ),
        prior.keys,
        common.keys,
    )
}
