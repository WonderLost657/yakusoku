package eu.kanade.presentation.entries.anime

import android.app.Application
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.WindowManager
import org.robolectric.RuntimeEnvironment
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowWindowManagerImpl
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.geometry.Offset
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import eu.kanade.presentation.entries.anime.components.AnimeSeasonSelector
import eu.kanade.tachiyomi.ui.entries.anime.model.*
import eu.kanade.tachiyomi.ui.search.AnimeSeriesGrouper
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import tachiyomi.domain.entries.anime.model.franchise.*

@OptIn(ExperimentalTestApi::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class SeasonDropdownInteractionTest {
    @get:Rule val compose = createComposeRule()
    private val graph = FranchiseGraphOrdering.orderAndValidate(listOf(
        FranchiseNode(1, "Example Season 1", sequels = listOf(2)),
        FranchiseNode(2, "Example Season 2 Part 1", prequels = listOf(1), sequels = listOf(3)),
        FranchiseNode(3, "Example Season 2 Part 2", prequels = listOf(2)),
    ), 1)
    private val group = AnimeSeriesGrouper.buildGroupFromGraph(graph, 1)
    private var calls = mutableListOf<Int>()
    private val selected = mutableStateOf(group.installments.first())
    private val displayed = mutableStateOf(group)
    private val switching = mutableStateOf(false)
    private fun show(failMapping: Boolean = false, pending: Boolean = false) {
        compose.setContent {
            MaterialTheme {
                LazyVerticalGrid(columns = GridCells.Fixed(1)) { item {
                AnimeSeasonSelector(displayed.value, selected.value, switching.value, { target ->
                    val node = requireSeasonSelection(graph, selected.value.canonicalId, displayed.value, target)
                    calls.add(node.anilistId)
                    // The production guard is exercised by the real menu callback. Mapping failure
                    // deliberately leaves externally-owned selection unchanged, as the VM does.
                    if (pending) switching.value = true
                    else if (!failMapping) selected.value = target
                })
                } }
            }
        }
    }
    private fun open() = compose.onNodeWithTag("season_trigger").performClick()
    private fun season(id: Int) = compose.onNodeWithTag("season_anilist_$id")

    // Robolectric does not route cross-window input from Compose's node injector.
    // Deliver actual Android window events to Material's PopupLayout instead.
    private fun popupWindow(): android.view.View {
        val manager = RuntimeEnvironment.getApplication().getSystemService(WindowManager::class.java)
        return Shadow.extract<ShadowWindowManagerImpl>(manager).views.single { it.javaClass.simpleName == "PopupLayout" }
    }

    @Test fun triggerOpensAndReclickDismisses() {
        show(); open(); compose.onNodeWithTag("season_menu").assertIsDisplayed()
        open(); compose.onNodeWithTag("season_menu").assertDoesNotExist()
    }
    @Test fun backDismissesPopup() {
        show(); open()
        compose.runOnIdle {
            val popup = popupWindow()
            popup.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK))
            popup.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK))
        }
        compose.onNodeWithTag("season_menu").assertDoesNotExist()
    }
    @Test fun outsideTapDismissesPopup() {
        show(); open()
        compose.runOnIdle {
            val event = MotionEvent.obtain(0, 0, MotionEvent.ACTION_OUTSIDE, -8f, -8f, 0)
            try { popupWindow().onTouchEvent(event) } finally { event.recycle() }
        }
        compose.onNodeWithTag("season_menu").assertDoesNotExist()
    }
    @Test fun selectionInvokesCanonicalGuardAndUpdatesThenReturnsToSeasonOne() {
        show(); open(); season(2).performClick()
        compose.runOnIdle { assertEquals(2, selected.value.canonicalId); assertEquals(listOf(2), calls) }
        compose.onNodeWithTag("season_menu").assertDoesNotExist()
        open(); season(1).performClick()
        compose.runOnIdle { assertEquals(1, selected.value.canonicalId); assertEquals(listOf(2, 1), calls) }
    }
    @Test fun currentSelectionHasSelectedSemantics() {
        show(); open(); season(1).assertIsSelected(); season(2).assertIsNotSelected()
    }
    @Test fun recompositionDoesNotCloseMenu() {
        show(); open()
        compose.runOnIdle { displayed.value = group.copy(displayTitle = "Metadata refreshed") }
        compose.onNodeWithTag("season_menu").assertIsDisplayed()
    }
    @Test fun exactLegacyAnilistIdentityIsSelectableWithoutProjectionField() {
        displayed.value = group.copy(installments = group.installments.map { it.copy(canonicalAnilistId = null) })
        show(); open(); season(2).assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(2, selected.value.canonicalId) }
    }
    @Test fun upcomingAndUnverifiedEntriesAreDisabledIndividually() {
        displayed.value = group.copy(installments = group.installments +
            AnimeSeriesInstallment("anilist_4", "Future", "Season 3", relationshipType = RelationshipType.UPCOMING) +
            AnimeSeriesInstallment("provider_5", "Unknown", "Unknown"))
        show(); open(); season(2).assertIsEnabled(); season(4).assertIsNotEnabled()
        compose.onNodeWithTag("season_provider_5").assertIsNotEnabled()
    }
    @Test fun splitCoursInvokeDistinctCanonicalIdentities() {
        show(); open(); season(2).performClick(); open(); season(3).performClick()
        compose.runOnIdle { assertEquals(listOf(2, 3), calls) }
    }
    @Test fun providerMappingFailureKeepsSelectionAndAllowsReopening() {
        show(failMapping = true); open(); season(2).performClick()
        compose.runOnIdle { assertEquals(1, selected.value.canonicalId); assertEquals(listOf(2), calls) }
        compose.onNodeWithTag("season_menu").assertDoesNotExist()
        open(); season(2).assertIsEnabled()
    }
    @Test fun longFranchiseListScrollsToLastInstallment() {
        displayed.value = group.copy(installments = (1..35).map { id ->
            group.installments.first().copy(id = "anilist_$id", canonicalAnilistId = id,
                displayLabel = "Season $id — A very long installment title")
        })
        show(); open(); season(35).performScrollTo().assertIsDisplayed()
    }
    @Test fun unrelatedIdentityCannotPassProductionGuard() {
        assertThrows(IllegalArgumentException::class.java) {
            requireSeasonSelection(graph, 1, group, group.installments[1].copy(canonicalAnilistId = 999))
        }
    }
    @Test fun pendingSeasonClosesDropdownAndImmediatelyShowsLoadingWhileKeepingSelection() {
        show(pending = true); open(); season(2).performClick()
        compose.onNodeWithTag("season_menu").assertDoesNotExist()
        compose.runOnIdle {
            assertTrue(switching.value)
            assertEquals(1, selected.value.canonicalId)
        }
        compose.onNodeWithTag("season_trigger").assertIsEnabled()
        open(); season(1).assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(listOf(2, 1), calls) }
    }

}
