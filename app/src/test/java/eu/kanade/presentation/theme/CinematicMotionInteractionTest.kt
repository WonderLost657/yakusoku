package eu.kanade.presentation.theme

import android.app.Application
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.Navigator
import cafe.adriel.voyager.navigator.currentOrThrow
import cafe.adriel.voyager.navigator.tab.LocalTabNavigator
import cafe.adriel.voyager.navigator.tab.Tab
import cafe.adriel.voyager.navigator.tab.TabNavigator
import cafe.adriel.voyager.navigator.tab.TabOptions
import eu.kanade.presentation.util.DefaultNavigatorScreenTransition
import eu.kanade.tachiyomi.ui.player.controls.components.dialogs.PlayerEpisodeDrawer
import eu.kanade.tachiyomi.ui.player.controls.components.dialogs.EpisodeListDialog
import eu.kanade.tachiyomi.ui.player.controls.TopRightPlayerControls
import eu.kanade.tachiyomi.ui.player.controls.BottomRightPlayerControls
import eu.kanade.tachiyomi.ui.player.controls.playerControlsEnterAnimationSpec
import eu.kanade.tachiyomi.ui.player.controls.playerControlsExitAnimationSpec
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

@ConscryptMode(ConscryptMode.Mode.OFF)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class CinematicMotionInteractionTest {
    @get:Rule val compose = createComposeRule()

    @Test fun playbackSettingsReportsOpenAndClosesWhenSelectingOption() {
        var expanded = false
        var audioDelayOpened = false
        compose.setContent { MaterialTheme {
            TopRightPlayerControls(
                autoPlayEnabled = false,
                onToggleAutoPlay = {},
                onSubtitlesClick = {}, onSubtitlesLongClick = {},
                onAudioClick = {}, onAudioLongClick = { audioDelayOpened = true },
                onQualityClick = {}, isEpisodeOnline = true,
                onMoreClick = {}, onMoreLongClick = {},
                onSettingsExpandedChange = { expanded = it },
            )
        } }
        compose.onNodeWithContentDescription("Playback settings").performClick()
        compose.runOnIdle { assertTrue(expanded) }
        compose.onNodeWithText("Audio delay").performClick()
        compose.runOnIdle { assertFalse(expanded); assertTrue(audioDelayOpened) }
    }

    @Test fun episodeDrawerDisplaysStoredWatchedAndPartialProgress() {
        val watched = eu.kanade.tachiyomi.data.database.models.anime.EpisodeImpl().apply {
            id = 1; name = "Watched episode"; seen = true
        }
        val partial = eu.kanade.tachiyomi.data.database.models.anime.EpisodeImpl().apply {
            id = 2; name = "Partial episode"; last_second_seen = 65
        }
        compose.setContent { MaterialTheme {
            EpisodeListDialog(
                displayMode = null, currentEpisodeIndex = 1, episodeList = listOf(watched, partial),
                dateRelativeTime = false, dateFormat = java.time.format.DateTimeFormatter.ISO_LOCAL_DATE,
                onBookmarkClicked = { _, _ -> }, onFillermarkClicked = { _, _ -> },
                onEpisodeClicked = {}, onDismissRequest = {},
            )
        } }
        compose.onNodeWithText("Watched").assertExists()
        compose.onNodeWithText("Watched ${`is`.xyz.mpv.Utils.prettyTime(65)}").assertExists()
    }

    @Test fun playerSkipAndEpisodesActionsHaveMinimumTouchHeight() {
        compose.setContent { MaterialTheme {
            BottomRightPlayerControls(
                skipIntroButton = "Skip intro", onPressSkipIntroButton = {},
                isPipAvailable = false, onAspectClick = {}, onPipClick = {}, onEpisodesClick = {},
            )
        } }
        compose.onNodeWithText("Skip intro").assertHeightIsAtLeast(48.dp)
        compose.onNodeWithText("Episodes").assertHeightIsAtLeast(48.dp)
    }

    private class TestTab(private val name: String) : Tab {
        override val key = name
        override val options: TabOptions @Composable get() = remember { TabOptions(if (name == "A") 0u else 1u, name, null) }
        @Composable override fun Content() {
            val tabs = LocalTabNavigator.current
            val root = LocalNavigator.currentOrThrow
            var count by rememberSaveable { mutableIntStateOf(0) }
            val scroll = rememberLazyListState()
            Column {
                Button(onClick = { count++ }) { Text("$name count $count") }
                Button(onClick = { tabs.current = TestTab(if (name == "A") "B" else "A") }) { Text("$name switch") }
                Button(onClick = { root.push(Detail()) }) { Text("$name open") }
                LazyColumn(Modifier.height(220.dp).testTag("$name list"), state = scroll) {
                    items(50, key = { it }) { Text("$name row $it", Modifier.height(48.dp)) }
                }
            }
        }
    }
    private class Main : Screen {
        @Composable override fun Content() {
            val root = LocalNavigator.currentOrThrow
            TabNavigator(TestTab("A")) { tabs ->
                CompositionLocalProvider(LocalNavigator provides root) { CinematicTabContent(tabs) }
            }
        }
    }
    private class Detail : Screen {
        @Composable override fun Content() {
            val root = LocalNavigator.currentOrThrow
            Button(onClick = { root.pop() }) { Text("Back from Details") }
        }
    }
    private fun navigation(reduced: Boolean = false) {
        compose.setContent { MaterialTheme {
            CompositionLocalProvider(LocalCinematicReducedMotion provides reduced) {
                Navigator(Main(), disposeBehavior = cafe.adriel.voyager.navigator.NavigatorDisposeBehavior(disposeNestedNavigators = false, disposeSteps = true)) { DefaultNavigatorScreenTransition(it) }
            }
        } }
    }

    @Test fun tabSwitchRetainsIndependentStateAndScrollPosition() {
        navigation()
        compose.onNodeWithText("A count 0").performClick()
        compose.onNodeWithTag("A list").performScrollToIndex(15)
        compose.onNodeWithText("A switch").performClick()
        compose.onNodeWithText("B count 0").performClick()
        compose.onNodeWithText("B switch").performClick()
        compose.onNodeWithText("A count 1").assertIsDisplayed()
        compose.onNodeWithText("A row 15").assertIsDisplayed()
        compose.onNodeWithText("A switch").performClick()
        compose.onNodeWithText("B count 1").assertIsDisplayed()
    }

    @Test fun backFromDetailsRestoresOriginatingScrollAndState() {
        navigation()
        compose.onNodeWithText("A count 0").performClick()
        compose.onNodeWithTag("A list").performScrollToIndex(20)
        compose.onNodeWithText("A open").performClick()
        compose.onNodeWithText("Back from Details").performClick()
        compose.mainClock.advanceTimeBy(400)
        compose.onNodeWithText("A count 1").assertIsDisplayed()
        compose.onNodeWithText("A row 20").assertIsDisplayed()
    }

    @Test fun rapidNavigationCancelsOutgoingTransitionAndKeepsFinalTab() {
        navigation()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("A switch").performClick()
        compose.mainClock.advanceTimeBy(32)
        compose.onNodeWithText("B switch").performClick()
        compose.mainClock.advanceTimeBy(32)
        compose.onNodeWithText("A switch").performClick()
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithText("B count 0").assertIsDisplayed()
        compose.onNodeWithText("A count 0").assertDoesNotExist()
        compose.mainClock.autoAdvance = true
    }

    @Test fun reducedMotionNavigationStillRunsCallbacksAndRestoresState() {
        navigation(true)
        compose.onNodeWithText("A switch").performClick()
        compose.onNodeWithText("B open").performClick()
        compose.onNodeWithText("Back from Details").performClick()
        compose.onNodeWithText("B count 0").assertIsDisplayed()
    }

    @Test fun pressReleaseAndCancellationReturnToRestWithoutDuplicateClicks() {
        val source = MutableInteractionSource()
        var scale: State<Float>? = null
        var clicks = 0
        compose.setContent { MaterialTheme {
            scale = rememberCinematicPressScale(source)
            Box(Modifier.size(80.dp).testTag("press").cinematicPressFeedback(source)
                .clickable(interactionSource = source, indication = null) { clicks++ })
        } }
        compose.mainClock.autoAdvance = false
        compose.onNodeWithTag("press").performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(140)
        compose.runOnIdle { assertEquals(0.98f, scale!!.value, 0.001f); assertEquals(0, clicks) }
        compose.onNodeWithTag("press").performTouchInput { up() }
        compose.mainClock.advanceTimeBy(240)
        compose.runOnIdle { assertEquals(1f, scale!!.value, 0.001f); assertEquals(1, clicks) }
        compose.onNodeWithTag("press").performTouchInput { down(center); cancel() }
        compose.mainClock.advanceTimeBy(240)
        compose.runOnIdle { assertEquals(1f, scale!!.value, 0.001f); assertEquals(1, clicks) }
        compose.mainClock.autoAdvance = true
    }

    @Test fun disabledPrimaryAndIconNeverInvokeActions() {
        var clicks = 0
        compose.setContent { MaterialTheme { Column {
            CinematicPrimaryButton("Disabled watch", { clicks++ }, enabled = false)
            CinematicIconButton(Icons.Default.MoreVert, "Disabled actions", { clicks++ }, enabled = false)
        } } }
        compose.onNodeWithText("Disabled watch").assertIsNotEnabled().performTouchInput { click() }
        compose.onNodeWithContentDescription("Disabled actions").assertIsNotEnabled().performTouchInput { click() }
        assertEquals(0, clicks)
    }

    @Test fun reducedMotionSuppressesPressCompressionAndCanChangeLive() {
        val source = MutableInteractionSource()
        var reduced by mutableStateOf(false)
        var scale: State<Float>? = null
        compose.setContent { MaterialTheme {
            CompositionLocalProvider(LocalCinematicReducedMotion provides reduced) {
                scale = rememberCinematicPressScale(source)
                Box(Modifier.size(80.dp).testTag("press").clickable(interactionSource = source, indication = null) {})
            }
        } }
        compose.onNodeWithTag("press").performTouchInput { down(center) }
        compose.waitForIdle()
        compose.runOnIdle { assertEquals(0.98f, scale!!.value, 0.001f); reduced = true }
        compose.waitForIdle()
        compose.runOnIdle { assertEquals(1f, scale!!.value, 0.001f) }
        compose.onNodeWithTag("press").performTouchInput { cancel() }
    }

    @Test fun scrollingCancelsCardPressWithoutOpeningAnime() {
        var clicks = 0
        compose.setContent { MaterialTheme {
            LazyColumn(Modifier.height(240.dp).testTag("rail")) {
                items(30, key = { it }) { Text("Anime $it", Modifier.fillMaxWidth().height(80.dp).cinematicCardAction("Anime $it", onClick = { clicks++ })) }
            }
        } }
        compose.onNodeWithTag("rail").performTouchInput { swipeUp() }
        assertEquals(0, clicks)
        compose.onAllNodes(hasClickAction()).onFirst().performClick()
        assertEquals(1, clicks)
    }

    @Test fun episodeDrawerDismissesImmediatelyAndOnlyOnce() {
        var dismisses = 0
        compose.setContent { MaterialTheme {
            PlayerEpisodeDrawer("Episodes", { dismisses++ }) { Text("Episode 7") }
        } }
        compose.onNodeWithText("Episode 7").assertIsDisplayed()
        compose.onNodeWithContentDescription("Close episodes").performClick()
        assertEquals(1, dismisses)
        compose.onNodeWithContentDescription("Close episodes").performClick()
        assertEquals(1, dismisses)
    }

    @Test fun hudShowHideDoesNotDelayVisibleControlCallbacks() {
        var visible by mutableStateOf(false)
        var clicks = 0
        compose.setContent { MaterialTheme {
            androidx.compose.animation.AnimatedVisibility(visible,
                enter = androidx.compose.animation.fadeIn(playerControlsEnterAnimationSpec()),
                exit = androidx.compose.animation.fadeOut(playerControlsExitAnimationSpec())) {
                CinematicPrimaryButton("Pause HUD", { clicks++ })
            }
        } }
        compose.onNodeWithText("Pause HUD").assertDoesNotExist()
        compose.runOnIdle { visible = true }
        compose.onNodeWithText("Pause HUD").performClick()
        assertEquals(1, clicks)
        compose.runOnIdle { visible = false }
        compose.onNodeWithText("Pause HUD").assertDoesNotExist()
    }
    @Test fun feedbackGlyphAndSelectedStateFollowTheActualCallback() {
        var reaction by mutableStateOf(eu.kanade.domain.feedback.Reaction.NEUTRAL)
        var calls = 0
        compose.setContent { MaterialTheme {
            eu.kanade.presentation.feedback.FeedbackMenuControl(reaction, false) {
                calls++
                reaction = if (reaction == it) eu.kanade.domain.feedback.Reaction.NEUTRAL else it
            }
        } }
        compose.onNodeWithContentDescription("anime feedback: neutral").performClick()
        compose.onNodeWithText("Like anime").performClick()
        compose.onNodeWithContentDescription("anime feedback: like").assertIsDisplayed().performClick()
        compose.onNodeWithText("Like anime").assertIsSelected().performClick()
        compose.onNodeWithContentDescription("anime feedback: neutral").assertIsDisplayed()
        assertEquals(2, calls)
    }

    @Test fun systemAnimationPreferenceUpdatesWithoutRecreatingTheme() {
        val resolver = org.robolectric.RuntimeEnvironment.getApplication().contentResolver
        val original = android.provider.Settings.Global.getFloat(resolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        var enabled = false
        try {
            android.provider.Settings.Global.putFloat(resolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
            compose.setContent { CinematicMotionProvider { enabled = cinematicMotionEnabled() } }
            compose.runOnIdle { assertTrue(enabled) }
            compose.runOnIdle {
                android.provider.Settings.Global.putFloat(resolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
            }
            compose.waitForIdle()
            compose.runOnIdle { assertFalse(enabled) }
        } finally {
            android.provider.Settings.Global.putFloat(resolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, original)
        }
    }

    @Test fun verifiedContentReplacementSettlesOnceAndKeepsCallbacksLive() {
        var identity by mutableIntStateOf(1)
        var refresh by mutableIntStateOf(0)
        var opacity: androidx.compose.animation.core.Animatable<Float, androidx.compose.animation.core.AnimationVector1D>? = null
        compose.setContent { MaterialTheme {
            opacity = rememberContentReplacementMotion(identity)
            Column {
                Button(onClick = { identity++ }) { Text("Verified season $identity") }
                Text("Refresh $refresh")
            }
        } }
        compose.mainClock.autoAdvance = false
        compose.runOnIdle { assertEquals(1f, opacity!!.value, 0f) }
        compose.onNodeWithText("Verified season 1").performClick()
        compose.mainClock.advanceTimeBy(48)
        compose.onNodeWithText("Verified season 2").assertExists().performClick()
        compose.mainClock.advanceTimeBy(300)
        compose.onNodeWithText("Verified season 3").assertExists()
        compose.runOnIdle { assertEquals(1f, opacity!!.value, 0f); refresh++ }
        compose.mainClock.advanceTimeBy(32)
        compose.runOnIdle { assertEquals(1f, opacity!!.value, 0f) }
        compose.mainClock.autoAdvance = true
    }

    @Test fun rapidDetailsBackAndReopenKeepsTheCurrentDestinationInteractive() {
        navigation()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("A open").performClick()
        compose.mainClock.advanceTimeBy(32)
        compose.onNodeWithText("Back from Details").performClick()
        compose.mainClock.advanceTimeBy(32)
        compose.onNodeWithText("A open").performClick()
        compose.mainClock.advanceTimeBy(400)
        compose.onNodeWithText("Back from Details").assertIsDisplayed().performClick()
        compose.mainClock.advanceTimeBy(400)
        compose.onNodeWithText("A count 0").assertIsDisplayed()
        compose.onNodeWithText("Back from Details").assertDoesNotExist()
        compose.mainClock.autoAdvance = true
    }

}
