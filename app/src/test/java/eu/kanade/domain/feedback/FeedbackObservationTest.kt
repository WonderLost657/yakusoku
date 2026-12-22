package eu.kanade.domain.feedback

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.InMemoryPreferenceStore

class FeedbackObservationTest {
    private val account = "00000000-0000-0000-0000-000000000001"
    private val target = FeedbackTarget("anilist:42", anilistId = 42)

    @Test fun `control ignores unrelated reactions and sync bookkeeping but follows account changes`() = runTest {
        val repo = FeedbackRepository(InMemoryPreferenceStore(), now = { 1 })
        repo.selectAccount(account)
        val observed = mutableListOf<TargetFeedbackState>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            repo.state.observeTarget(target.key).collect {
                observed +=
                    it
            }
        }
        repo.toggle(FeedbackTarget("anilist:43", anilistId = 43), Reaction.LIKE)
        repo.saveSnapshot(account, TasteSnapshot(positiveGenres = mapOf("fantasy" to 1.0)))
        assertEquals(1, observed.size)
        repo.toggle(target, Reaction.LIKE)
        assertEquals(Reaction.LIKE, observed.last().reaction)
        repo.selectAccount(null)
        assertEquals(FeedbackRepository.DEFAULT_ACCOUNT, observed.last().account)
        assertEquals(Reaction.NEUTRAL, observed.last().reaction)
        assertEquals(3, observed.size)
    }

    @Test fun `recommendations ignore pending acknowledgements and model version-only updates`() = runTest {
        val record = FeedbackRecord(target.key, target, Reaction.LIKE, 1, "device", pending = true)
        val state = MutableStateFlow(FeedbackState(account, FeedbackDocument(records = mapOf(target.key to record))))
        var emissions = 0
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            state.recommendationChanges("local").collect { emissions++ }
        }
        state.value = state.value.copy(syncError = true)
        state.value =
            state.value.copy(
                document = state.value.document.copy(records = mapOf(target.key to record.copy(pending = false))),
            )
        assertEquals(1, emissions)
        state.value =
            state.value.copy(
                document = state.value.document.copy(
                    remoteModels = mapOf("remote" to TasteSnapshot(1, positiveGenres = mapOf("fantasy" to 1.0))),
                ),
            )
        assertEquals(2, emissions)
        state.value =
            state.value.copy(
                document = state.value.document.copy(
                    remoteModels = mapOf("remote" to TasteSnapshot(99, positiveGenres = mapOf("fantasy" to 1.0))),
                ),
            )
        assertEquals(2, emissions)
        state.value =
            state.value.copy(
                document = state.value.document.copy(
                    records = mapOf(target.key to record.copy(reaction = Reaction.DISLIKE)),
                ),
            )
        assertEquals(3, emissions)
        state.value = state.value.copy(account = "guest")
        assertEquals(4, emissions)
    }

    @Test fun `twenty controls receive only the changed target rather than twenty invalidations`() = runTest {
        val repo = FeedbackRepository(InMemoryPreferenceStore())
        val counts = IntArray(20)
        val wholeStateCounts = IntArray(20)
        repeat(20) { index ->
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                repo.state.observeTarget("anime|anilist:${index + 1}").collect { counts[index]++ }
            }
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                repo.state.collect { wholeStateCounts[index]++ }
            }
        }
        repo.toggle(FeedbackTarget("anilist:7", anilistId = 7), Reaction.LIKE)
        assertEquals(1, counts.count { it == 2 })
        assertEquals(19, counts.count { it == 1 })
        assertEquals(20, wholeStateCounts.count { it == 2 })
        println("PERF31B controls=20 target_updates=1 whole_state_updates=20")
    }
}
