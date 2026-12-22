package eu.kanade.presentation.entries.anime

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import eu.kanade.domain.feedback.FeedbackRepository
import eu.kanade.domain.feedback.FeedbackTarget
import eu.kanade.domain.feedback.Reaction
import eu.kanade.presentation.entries.anime.components.AnimeActionRow
import eu.kanade.presentation.entries.components.EntryToolbar
import eu.kanade.presentation.feedback.AnimeFeedbackButtons
import eu.kanade.presentation.theme.TachiyomiPreviewTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.preference.InMemoryPreferenceStore
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.anime.model.withAnilistId
import tachiyomi.i18n.MR

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@Config(sdk = [28], application = Application::class, qualifiers = "w360dp-h800dp")
class AnimeActionDisclosureTest {
    @get:Rule val compose = createComposeRule()
    private val owner = "00000000-0000-0000-0000-000000000001"
    private val other = "00000000-0000-0000-0000-000000000002"
    private val store = InMemoryPreferenceStore()
    private var syncCalls = 0
    private val repository = FeedbackRepository(store, scheduleSync = { syncCalls++ }).also { it.selectAccount(owner) }
    private fun target(id: Int = 154274) = requireNotNull(
        FeedbackTarget.anime(
            Anime.create().copy(id = id.toLong(), source = 17L, url = "/anime/$id").withAnilistId(id),
        ),
    )
    private val animeTarget = target()
    private fun like() = compose.onNodeWithContentDescription("Like anime")
    private fun dislike() = compose.onNodeWithContentDescription("Dislike anime")
    private fun currentReaction() =
        repository.state.value.document.records[animeTarget.key]?.reaction ?: Reaction.NEUTRAL

    private fun show(width: Int = 320, fontScale: Float = 1f, tracking: (() -> Unit)? = {}, library: () -> Unit = {}) {
        compose.setContent {
            TachiyomiPreviewTheme(isDark = true) {
                val density = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                    Box(Modifier.requiredWidth(width.dp).testTag("details_actions")) {
                        AnimeActionRow(
                            favorite = false,
                            trackingCount = 0,
                            onAddToLibraryClicked = library,
                            onTrackingClicked = tracking,
                            onEditCategory = null,
                            feedback = { AnimeFeedbackButtons(animeTarget, repository = repository) },
                        )
                    }
                }
            }
        }
    }

    @Test fun directFeedbackAndRemovedMenusAreImmediatelyUnambiguous() {
        show()
        like().assertIsDisplayed().assertHasClickAction().assertIsNotSelected().assertIsOff()
        dislike().assertIsDisplayed().assertHasClickAction().assertIsNotSelected().assertIsOff()
        compose.onNodeWithContentDescription("anime feedback: neutral").assertDoesNotExist()
        compose.onNodeWithContentDescription("More anime actions").assertDoesNotExist()
        compose.onNodeWithText("Open in browser", ignoreCase = true).assertDoesNotExist()
        compose.onNodeWithText("WebView", substring = true, ignoreCase = true).assertDoesNotExist()
        compose.onNodeWithText("Like anime").assertDoesNotExist() // Accessible name, not visible label.
        compose.onNodeWithText("Dislike anime").assertDoesNotExist()
    }

    @Test fun likeRepeatedTapReturnsToNeutral() {
        show()
        like().performClick().assertIsSelected().assertIsOn()
        dislike().assertIsNotSelected().assertIsOff()
        assertEquals(Reaction.LIKE, currentReaction())
        like().performClick().assertIsNotSelected().assertIsOff()
        assertEquals(Reaction.NEUTRAL, currentReaction())
    }

    @Test fun dislikeRepeatedTapReturnsToNeutral() {
        show()
        dislike().performClick().assertIsSelected().assertIsOn()
        like().assertIsNotSelected().assertIsOff()
        dislike().performClick().assertIsNotSelected().assertIsOff()
        assertEquals(Reaction.NEUTRAL, currentReaction())
    }

    @Test fun reactionsAreMutuallyExclusiveInBothDirections() {
        show()
        like().performClick()
        dislike().performClick().assertIsSelected().assertIsOn()
        like().assertIsNotSelected().assertIsOff()
        assertEquals(Reaction.DISLIKE, currentReaction())
        like().performClick().assertIsSelected().assertIsOn()
        dislike().assertIsNotSelected().assertIsOff()
        assertEquals(Reaction.LIKE, currentReaction())
    }

    @Test fun selectedStateSurvivesUnrelatedRecomposition() {
        var revision by mutableStateOf(0)
        compose.setContent {
            TachiyomiPreviewTheme {
                Text("Revision $revision")
                AnimeFeedbackButtons(animeTarget, repository = repository)
            }
        }
        like().performClick()
        compose.runOnIdle { revision++ }
        compose.onNodeWithText("Revision 1").assertExists()
        like().assertIsSelected().assertIsOn()
        assertEquals(Reaction.LIKE, currentReaction())
    }

    @Test fun canonicalFeedbackUsesExistingDurableOutboxAndSyncScheduler() {
        show()
        val before = syncCalls
        like().performClick()
        compose.runOnIdle {
            val record = repository.state.value.document.records.getValue(animeTarget.key)
            assertEquals("anilist:154274", record.target.animeKey)
            assertEquals(animeTarget, record.target)
            assertTrue(record.pending)
            assertEquals(before + 1, syncCalls)
            val restored = FeedbackRepository(store).also { it.selectAccount(owner) }
            assertEquals(record, restored.state.value.document.records[animeTarget.key])
        }
    }

    @Test fun neutralPersistsAcrossRepositoryRecreationAndUiRebinding() {
        var activeRepository by mutableStateOf(repository)
        compose.setContent {
            TachiyomiPreviewTheme {
                AnimeFeedbackButtons(animeTarget, repository = activeRepository)
            }
        }
        like().performClick()
        like().performClick()
        compose.runOnIdle {
            activeRepository = FeedbackRepository(store).also { it.selectAccount(owner) }
            val record = activeRepository.state.value.document.records.getValue(animeTarget.key)
            assertEquals(Reaction.NEUTRAL, record.reaction)
            assertTrue(record.pending)
        }
        like().assertIsNotSelected().assertIsOff()
        dislike().assertIsNotSelected().assertIsOff()
    }

    private fun assertSelectedReactionRestores(selected: Reaction) {
        var activeRepository by mutableStateOf(repository)
        compose.setContent {
            TachiyomiPreviewTheme {
                AnimeFeedbackButtons(animeTarget, repository = activeRepository)
            }
        }
        if (selected == Reaction.LIKE) like().performClick() else dislike().performClick()
        compose.runOnIdle {
            activeRepository = FeedbackRepository(store).also { it.selectAccount(owner) }
        }
        if (selected == Reaction.LIKE) {
            like().assertIsSelected().assertIsOn()
            dislike().assertIsNotSelected().assertIsOff()
        } else {
            dislike().assertIsSelected().assertIsOn()
            like().assertIsNotSelected().assertIsOff()
        }
        compose.runOnIdle {
            val restored = activeRepository.state.value.document.records.getValue(animeTarget.key)
            assertEquals(selected, restored.reaction)
            assertTrue(restored.pending)
        }
    }

    @Test fun selectedLikeSurvivesRepositoryRecreationAndUiRebinding() {
        assertSelectedReactionRestores(Reaction.LIKE)
    }

    @Test fun selectedDislikeSurvivesRepositoryRecreationAndUiRebinding() {
        assertSelectedReactionRestores(Reaction.DISLIKE)
    }

    @Test fun accountChangesDoNotLeakSelections() {
        show()
        like().performClick()
        compose.runOnIdle { repository.selectAccount(other) }
        like().assertIsNotSelected()
        dislike().performClick().assertIsSelected()
        compose.runOnIdle { repository.selectAccount(owner) }
        like().assertIsSelected()
        dislike().assertIsNotSelected()
    }

    @Test fun changingCanonicalAnimeDoesNotReusePreviousReaction() {
        var selectedTarget by mutableStateOf(animeTarget)
        compose.setContent {
            TachiyomiPreviewTheme {
                AnimeFeedbackButtons(selectedTarget, repository = repository)
            }
        }
        like().performClick()
        compose.runOnIdle { selectedTarget = target(172192) }
        like().assertIsNotSelected()
        dislike().performClick()
        compose.runOnIdle {
            assertEquals(Reaction.LIKE, repository.state.value.document.records[animeTarget.key]?.reaction)
            assertEquals(Reaction.DISLIKE, repository.state.value.document.records[target(172192).key]?.reaction)
        }
    }

    @Test fun libraryAndTrackingCallbacksArePreserved() {
        var saved = 0
        var tracked = 0
        show(library = { saved++ }, tracking = { tracked++ })
        val context = RuntimeEnvironment.getApplication()
        compose.onNodeWithText(context.stringResource(MR.strings.add_to_library)).performClick()
        compose.onNodeWithText(context.stringResource(MR.strings.manga_tracking_tab)).performClick()
        assertEquals(1, saved)
        assertEquals(1, tracked)
        assertEquals(Reaction.NEUTRAL, currentReaction())
    }

    private fun assertTouchBoundsDoNotOverlap() {
        like().assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        dislike().assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        val nodes = compose.onAllNodes(hasClickAction()).fetchSemanticsNodes()
        val host = compose.onNodeWithTag("details_actions").fetchSemanticsNode().boundsInRoot
        nodes.forEach { assertTrue(it.boundsInRoot.left >= host.left - 1f && it.boundsInRoot.right <= host.right + 1f) }
        nodes.forEachIndexed { i, node ->
            nodes.drop(i + 1).forEach {
                assertFalse("Touch targets overlap", node.boundsInRoot.overlaps(it.boundsInRoot))
            }
        }
    }

    @Test fun smallPhoneActionsHaveSeparateAccessibleTouchTargets() {
        show()
        assertTouchBoundsDoNotOverlap()
    }

    @Test fun smallPhoneLargeTextActionsDoNotOverlap() {
        show(fontScale = 2f)
        assertTouchBoundsDoNotOverlap()
    }

    @Test fun feedbackRemainsAvailableWithoutTracking() {
        show(tracking = null)
        like().performClick().assertIsSelected()
        compose.onAllNodes(hasClickAction()).assertCountEquals(3)
    }

    @Test fun updateScheduleRemainsInExistingToolbarRatherThanActionRow() {
        var updates = 0
        compose.setContent {
            TachiyomiPreviewTheme {
                EntryToolbar(
                    title = "Anime", hasFilters = false, navigateUp = {}, onClickFilter = {},
                    onClickShare = null, onClickEditCategory = null,
                    onClickRefresh = {}, onClickMigrate = null, onClickSettings = null, changeAnimeSkipIntro = null,
                    actionModeCounter = 0, onCancelActionMode = {}, onSelectAll = {}, onInvertSelection = {},
                    titleAlphaProvider = { 1f }, backgroundAlphaProvider = { 1f }, isManga = false,
                    onClickEditInterval = { updates++ },
                )
            }
        }
        compose.onNodeWithContentDescription(
            RuntimeEnvironment.getApplication()
                .stringResource(MR.strings.action_menu_overflow_description),
        ).performClick()
        compose.onNodeWithText("Update schedule").performClick()
        assertEquals(1, updates)
        compose.onNodeWithText("Open in browser", ignoreCase = true).assertDoesNotExist()
    }
}
