package eu.kanade.domain.feedback

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Sync bookkeeping is not visible state for every feedback control. */
data class TargetFeedbackState(val account: String, val reaction: Reaction)
fun FeedbackState.forTarget(key: String) = TargetFeedbackState(
    account,
    document.records[key]?.reaction ?: Reaction.NEUTRAL,
)
fun Flow<FeedbackState>.observeTarget(
    key: String,
): Flow<TargetFeedbackState> = map { it.forTarget(key) }.distinctUntilChanged()

private data class RecommendationFeedbackSignal(
    val account: String,
    val reactions: Map<String, Pair<FeedbackTarget, Reaction>>,
    val models: Map<String, TasteSnapshot>,
)

/** Recommendations consume reactions/features/models, not outbox flags or acknowledgements. */
fun Flow<FeedbackState>.recommendationChanges(localDeviceId: String): Flow<Unit> = map { state ->
    RecommendationFeedbackSignal(
        state.account,
        state.document.records.filterValues { it.reaction != Reaction.NEUTRAL }
            .mapValues { (_, record) -> record.target to record.reaction },
        state.document.remoteModels.filterKeys {
            it != localDeviceId
        }.mapValues { (_, model) -> model.copy(version = 0) },
    )
}.distinctUntilChanged().map { Unit }
