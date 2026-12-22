package eu.kanade.presentation.theme

import android.app.Application
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.Navigator
import cafe.adriel.voyager.navigator.currentOrThrow
import cafe.adriel.voyager.navigator.tab.LocalTabNavigator
import cafe.adriel.voyager.navigator.tab.Tab
import cafe.adriel.voyager.navigator.tab.TabNavigator
import cafe.adriel.voyager.navigator.tab.TabOptions
import eu.kanade.domain.ui.MediaMode
import eu.kanade.presentation.util.DefaultNavigatorScreenTransition
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.ui.player.HosterVariants
import eu.kanade.tachiyomi.ui.player.StreamSelector
import eu.kanade.tachiyomi.ui.player.StreamSelectorState
import eu.kanade.tachiyomi.ui.player.StreamSelectorUiState
import eu.kanade.tachiyomi.ui.player.controls.BottomPlayerControls
import eu.kanade.tachiyomi.ui.player.controls.TopRightPlayerControls
import eu.kanade.tachiyomi.ui.player.controls.components.SeekbarWithTimers
import eu.kanade.tachiyomi.ui.player.controls.components.dialogs.EpisodeListDialog
import eu.kanade.tachiyomi.ui.player.controls.components.dialogs.PlayerEpisodeDrawer
import eu.kanade.tachiyomi.ui.player.controls.components.dialogs.StreamSelectorDialog
import eu.kanade.tachiyomi.ui.player.controls.playerControlsEnterAnimationSpec
import eu.kanade.tachiyomi.ui.player.controls.playerControlsExitAnimationSpec
import kotlinx.collections.immutable.persistentListOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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
        compose.setContent {
            MaterialTheme {
                TopRightPlayerControls(
                    autoPlayEnabled = false,
                    onToggleAutoPlay = {},
                    onSubtitleSettings = {},
                    onAudioDelay = { audioDelayOpened = true },
                    onAspectClick = {},
                    onLock = {},
                    onRotation = {},
                    onPipClick = null,
                    onMoreClick = {},
                    onFiltersClick = {},
                    onSettingsExpandedChange = { expanded = it },
                )
            }
        }
        compose.onNodeWithContentDescription("Player settings").performClick()
        compose.runOnIdle { assertTrue(expanded) }
        compose.onNodeWithText("Audio delay").performClick()
        compose.runOnIdle {
            assertFalse(expanded)
            assertTrue(audioDelayOpened)
        }
    }

    @Test fun episodeDrawerDisplaysStoredWatchedAndPartialProgress() {
        val watched = eu.kanade.tachiyomi.data.database.models.anime.EpisodeImpl().apply {
            id = 1
            name = "Watched episode"
            seen = true
        }
        val partial = eu.kanade.tachiyomi.data.database.models.anime.EpisodeImpl().apply {
            id = 2
            name = "Partial episode"
            last_second_seen = 65_000
        }
        compose.setContent {
            MaterialTheme {
                EpisodeListDialog(
                    displayMode = null, currentEpisodeIndex = 1, episodeList = listOf(watched, partial),
                    dateRelativeTime = false, dateFormat = java.time.format.DateTimeFormatter.ISO_LOCAL_DATE,
                    onBookmarkClicked = { _, _ -> }, onFillermarkClicked = { _, _ -> },
                    onEpisodeClicked = {}, onDismissRequest = {},
                )
            }
        }
        compose.onNodeWithText("Watched").assertExists()
        compose.onNodeWithText("Watched ${`is`.xyz.mpv.Utils.prettyTime(65)}").assertExists()
    }

    @Test fun playerSkipAndEpisodesActionsHaveMinimumTouchHeight() {
        compose.setContent {
            MaterialTheme {
                Box(Modifier.width(264.dp)) {
                    BottomPlayerControls(
                        skipLabel = "Skip intro",
                        onSkip = {},
                        chapter = dev.vivvvek.seeker.Segment("Opening", 0f),
                        playbackSpeed = 1f,
                        audioLabel = "EN",
                        subtitleLabel = null,
                        isEpisodeOnline = true,
                        onEpisodes = {},
                        onOpenSheet = {},
                    )
                }
            }
        }
        compose.onNodeWithText("Skip intro").assertHeightIsAtLeast(48.dp)
        compose.onNodeWithContentDescription("Episodes").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        compose.onNodeWithContentDescription("Quality and servers").assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp)
    }

    @Test fun selectorSelectionRequiresSeparateConfirmationAndDoesNotShowDisabledMemory() {
        val variants = StreamSelector.buildVariants(
            listOf(
                HosterVariants(
                    0,
                    "",
                    listOf(
                        Video(videoUrl = "https://example.test/a", videoTitle = "Unknown variant"),
                        Video(videoUrl = "https://example.test/b", videoTitle = "Dub variant", resolution = 1080),
                    ),
                ),
            ),
        )
        var selected by mutableIntStateOf(0)
        var confirmed = -1

        compose.setContent {
            MaterialTheme {
                StreamSelectorDialog(
                    state = StreamSelectorUiState.Ready(StreamSelectorState(variants, selected, 0)),
                    onSelect = { selected = it },
                    onConfirm = { confirmed = selected },
                    onRetry = {},
                    onDismissRequest = {},
                )
            }
        }
        compose.onNodeWithText("Dub variant").assertIsSelected()
        compose.onNodeWithText("Unknown variant").performClick().assertIsSelected()
        compose.onNodeWithText("Unknown server · Unknown resolution").assertExists()
        compose.onNodeWithText("Eligible choices are remembered after the stream loads.")
            .assertDoesNotExist()
        compose.runOnIdle { assertEquals(-1, confirmed) }
        compose.onNodeWithText("Play").performClick()
        compose.runOnIdle { assertEquals(1, confirmed) }
    }

    @Test fun selectorExposesCancelWhileResolvingAndRetryAfterFailure() {
        var state by mutableStateOf<StreamSelectorUiState>(StreamSelectorUiState.Resolving)
        var cancellations = 0
        var retries = 0
        compose.setContent {
            MaterialTheme {
                StreamSelectorDialog(
                    state = state,
                    onSelect = {},
                    onConfirm = {},
                    onRetry = { retries++ },
                    onDismissRequest = { cancellations++ },
                )
            }
        }
        compose.onNodeWithText("Cancel").performClick()
        compose.runOnIdle {
            assertEquals(1, cancellations)
            state = StreamSelectorUiState.Failed("https://example.test/private")
        }
        compose.onNodeWithText("https://example.test/private", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Retry").performClick()
        compose.runOnIdle { assertEquals(1, retries) }
    }

    @Test fun timelineCommitsOneIntentionalSeekAcrossPlaybackUpdates() {
        var position by mutableFloatStateOf(4f)
        val completed = mutableListOf<Float>()
        compose.setContent {
            MaterialTheme {
                SeekbarWithTimers(
                    playerPosition = position,
                    seekPosition = 0f,
                    isGestureSeeking = false,
                    duration = 60f,
                    readAheadValue = 20f,
                    onValueChange = {},
                    onValueChangeFinished = { completed += it },
                    timersInverted = false to false,
                    durationTimerOnClick = {},
                    chapters = persistentListOf(),
                )
            }
        }
        compose.runOnIdle { position = 5f }
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress))
            .performSemanticsAction(SemanticsActions.SetProgress) { setProgress ->
                assertTrue(setProgress(30f))
            }
        compose.runOnIdle { position = 31f }
        compose.runOnIdle { assertEquals(listOf(30f), completed) }
    }

    private class TestTab(private val name: String) : Tab {
        override val key = name
        override val options: TabOptions @Composable get() =
            remember {
                TabOptions(
                    if (name == "A") 0u else 1u,
                    name,
                    null,
                )
            }

        @Composable override fun Content() {
            val tabs = LocalTabNavigator.current
            val root = LocalNavigator.currentOrThrow
            var count by rememberSaveable { mutableIntStateOf(0) }
            val scroll = rememberLazyListState()
            Column {
                Button(onClick = { count++ }) { Text("$name count $count") }
                Button(
                    onClick =
                    { tabs.current = TestTab(if (name == "A") "B" else "A") },
                ) { Text("$name switch") }
                Button(onClick = { root.push(Detail()) }) { Text("$name open") }
                LazyColumn(Modifier.height(220.dp).testTag("$name list"), state = scroll) {
                    items(50, key = { it }) { Text("$name row $it", Modifier.height(48.dp)) }
                }
            }
        }
    }

    @Test fun mediaRetargetHidesOutgoingActionsAndRestoresScroll() {
        compose.setContent {
            TabNavigator(TestTab("A")) { tabs ->
                val mode = if (tabs.current.key == "A") MediaMode.ANIME else MediaMode.MANGA
                val motion = updateTransition(MediaDestination(mode, tabs.current))
                CinematicTabContent(tabs, transition = motion)
            }
        }
        compose.onNodeWithTag("A list").performScrollToIndex(15)
        compose.onNodeWithText("A count 0").performClick()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("A switch").performSemanticsAction(SemanticsActions.OnClick)
        compose.mainClock.advanceTimeBy(64)
        compose.onNodeWithText("A switch").assertDoesNotExist()
        compose.onNodeWithText("B switch").performSemanticsAction(SemanticsActions.OnClick)
        compose.mainClock.advanceTimeBy(400)
        compose.onNodeWithText("B switch").assertDoesNotExist()
        compose.onNodeWithText("A row 15").assertIsDisplayed()
        compose.onNodeWithText("A count 1").assertIsDisplayed()
        compose.mainClock.autoAdvance = true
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
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalCinematicReducedMotion provides reduced) {
                    Navigator(
                        Main(),
                        disposeBehavior =
                        cafe.adriel.voyager.navigator.NavigatorDisposeBehavior(
                            disposeNestedNavigators =
                            false,
                            disposeSteps = true,
                        ),
                    ) { DefaultNavigatorScreenTransition(it) }
                }
            }
        }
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
        compose.setContent {
            MaterialTheme {
                scale = rememberCinematicPressScale(source)
                Box(
                    Modifier.size(80.dp).testTag("press").cinematicPressFeedback(source)
                        .clickable(interactionSource = source, indication = null) { clicks++ },
                )
            }
        }
        compose.mainClock.autoAdvance = false
        compose.onNodeWithTag("press").performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(140)
        compose.runOnIdle {
            assertEquals(0.98f, scale!!.value, 0.001f)
            assertEquals(0, clicks)
        }
        compose.onNodeWithTag("press").performTouchInput { up() }
        compose.mainClock.advanceTimeBy(240)
        compose.runOnIdle {
            assertEquals(1f, scale!!.value, 0.001f)
            assertEquals(1, clicks)
        }
        compose.onNodeWithTag("press").performTouchInput {
            down(center)
            cancel()
        }
        compose.mainClock.advanceTimeBy(240)
        compose.runOnIdle {
            assertEquals(1f, scale!!.value, 0.001f)
            assertEquals(1, clicks)
        }
        compose.mainClock.autoAdvance = true
    }

    @Test fun disabledPrimaryAndIconNeverInvokeActions() {
        var clicks = 0
        compose.setContent {
            MaterialTheme {
                Column {
                    CinematicPrimaryButton("Disabled watch", { clicks++ }, enabled = false)
                    CinematicIconButton(Icons.Default.MoreVert, "Disabled actions", { clicks++ }, enabled = false)
                }
            }
        }
        compose.onNodeWithText("Disabled watch").assertIsNotEnabled().performTouchInput { click() }
        compose.onNodeWithContentDescription("Disabled actions").assertIsNotEnabled()
            .performTouchInput { click() }
        assertEquals(0, clicks)
    }

    @Test fun reducedMotionSuppressesPressCompressionAndCanChangeLive() {
        val source = MutableInteractionSource()
        var reduced by mutableStateOf(false)
        var scale: State<Float>? = null
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalCinematicReducedMotion provides reduced) {
                    scale = rememberCinematicPressScale(source)
                    Box(
                        Modifier.size(80.dp).testTag("press").clickable(
                            interactionSource = source,
                            indication = null,
                        ) {},
                    )
                }
            }
        }
        compose.onNodeWithTag("press").performTouchInput { down(center) }
        compose.waitForIdle()
        compose.runOnIdle {
            assertEquals(0.98f, scale!!.value, 0.001f)
            reduced = true
        }
        compose.waitForIdle()
        compose.runOnIdle { assertEquals(1f, scale!!.value, 0.001f) }
        compose.onNodeWithTag("press").performTouchInput { cancel() }
    }

    @Test fun scrollingCancelsCardPressWithoutOpeningAnime() {
        var clicks = 0
        compose.setContent {
            MaterialTheme {
                LazyColumn(Modifier.height(240.dp).testTag("rail")) {
                    items(30, key = { it }) {
                        Text(
                            "Anime $it",
                            Modifier.fillMaxWidth().height(80.dp)
                                .cinematicCardAction("Anime $it", onClick = { clicks++ }),
                        )
                    }
                }
            }
        }
        compose.onNodeWithTag("rail").performTouchInput { swipeUp() }
        assertEquals(0, clicks)
        compose.onAllNodes(hasClickAction()).onFirst().performClick()
        assertEquals(1, clicks)
    }

    @Test fun episodeDrawerDismissesImmediatelyAndOnlyOnce() {
        var dismisses = 0
        compose.setContent {
            MaterialTheme {
                PlayerEpisodeDrawer("Episodes", { dismisses++ }) { Text("Episode 7") }
            }
        }
        compose.onNodeWithText("Episode 7").assertIsDisplayed()
        compose.onNodeWithContentDescription("Close episodes").performClick()
        assertEquals(1, dismisses)
        compose.onNodeWithContentDescription("Close episodes").performClick()
        assertEquals(1, dismisses)
    }

    @Test fun hudShowHideDoesNotDelayVisibleControlCallbacks() {
        var visible by mutableStateOf(false)
        var clicks = 0
        compose.setContent {
            MaterialTheme {
                androidx.compose.animation.AnimatedVisibility(
                    visible,
                    enter = androidx.compose.animation.fadeIn(playerControlsEnterAnimationSpec()),
                    exit = androidx.compose.animation.fadeOut(playerControlsExitAnimationSpec()),
                ) {
                    CinematicPrimaryButton("Pause HUD", { clicks++ })
                }
            }
        }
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
        compose.setContent {
            MaterialTheme {
                eu.kanade.presentation.feedback.FeedbackMenuControl(reaction, false) {
                    calls++
                    reaction = if (reaction == it) eu.kanade.domain.feedback.Reaction.NEUTRAL else it
                }
            }
        }
        compose.onNodeWithContentDescription("anime feedback: neutral").performClick()
        compose.onNodeWithText("Like anime").performClick()
        compose.onNodeWithContentDescription("anime feedback: like").assertIsDisplayed().performClick()
        compose.onNodeWithText("Like anime").assertIsSelected().performClick()
        compose.onNodeWithContentDescription("anime feedback: neutral").assertIsDisplayed()
        assertEquals(2, calls)
    }

    @Test fun systemAnimationPreferenceUpdatesWithoutRecreatingTheme() {
        val resolver = org.robolectric.RuntimeEnvironment.getApplication().contentResolver
        val original = android.provider.Settings.Global.getFloat(
            resolver,
            android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        )
        var enabled = false
        try {
            android.provider.Settings.Global.putFloat(
                resolver,
                android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            )
            compose.setContent { CinematicMotionProvider { enabled = cinematicMotionEnabled() } }
            compose.runOnIdle { assertTrue(enabled) }
            compose.runOnIdle {
                android.provider.Settings.Global.putFloat(
                    resolver,
                    android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
                    0f,
                )
            }
            compose.waitForIdle()
            compose.runOnIdle { assertFalse(enabled) }
        } finally {
            android.provider.Settings.Global.putFloat(
                resolver,
                android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
                original,
            )
        }
    }

    @Test fun verifiedContentReplacementSettlesOnceAndKeepsCallbacksLive() {
        var identity by mutableIntStateOf(1)
        var refresh by mutableIntStateOf(0)
        var opacity: androidx.compose.animation.core.Animatable<
            Float,
            androidx.compose.animation.core
                .AnimationVector1D,
            >? = null
        compose.setContent {
            MaterialTheme {
                opacity = rememberContentReplacementMotion(identity)
                Column {
                    Button(onClick = { identity++ }) { Text("Verified season $identity") }
                    Text("Refresh $refresh")
                }
            }
        }
        compose.mainClock.autoAdvance = false
        compose.runOnIdle { assertEquals(1f, opacity!!.value, 0f) }
        compose.onNodeWithText("Verified season 1").performClick()
        compose.mainClock.advanceTimeBy(48)
        compose.onNodeWithText("Verified season 2").assertExists().performClick()
        compose.mainClock.advanceTimeBy(300)
        compose.onNodeWithText("Verified season 3").assertExists()
        compose.runOnIdle {
            assertEquals(1f, opacity!!.value, 0f)
            refresh++
        }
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

    @Test fun exitingDestinationDoesNotInterceptPointerInput() {
        var outgoingClicks = 0
        val tabA = object : Tab {
            override val key = "outgoing"
            override val options: TabOptions @Composable get() = remember {
                TabOptions(
                    0u,
                    "Outgoing",
                    null,
                )
            }

            @Composable override fun Content() {
                val tabs = LocalTabNavigator.current
                Box(Modifier.fillMaxSize()) {
                    Button(
                        onClick = { outgoingClicks++ },
                        modifier = Modifier.size(160.dp).testTag("outgoing-button"),
                    ) { Text("Outgoing action") }
                    Button(
                        onClick = {
                            tabs.current = object : Tab {
                                override val key = "incoming"
                                override val options: TabOptions @Composable get() =
                                    remember {
                                        TabOptions(
                                            1u,
                                            "Incoming",
                                            null,
                                        )
                                    }

                                @Composable override fun Content() {
                                    // Transparent non-clickable overlay covering the same region
                                    Box(Modifier.fillMaxSize().testTag("incoming-surface"))
                                }
                            }
                        },
                        modifier = Modifier.offset(y = 200.dp),
                    ) { Text("Switch to incoming") }
                }
            }
        }
        compose.setContent {
            MaterialTheme {
                TabNavigator(tabA) { tabs -> CinematicTabContent(tabs) }
            }
        }
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("Switch to incoming").performClick()
        compose.mainClock.advanceTimeBy(40)
        // Tap where the outgoing button sat while the transition is still mid-flight.
        compose.onNodeWithTag("incoming-surface").performTouchInput {
            click(androidx.compose.ui.geometry.Offset(80f, 80f))
        }
        compose.mainClock.advanceTimeBy(400)
        compose.runOnIdle { assertEquals(0, outgoingClicks) }
        compose.mainClock.autoAdvance = true
    }

    @Test fun ordinaryCardActionDoesNotVibrateWhileLongPressMay() {
        var hapticCalls = 0
        var clicks = 0
        val spyHaptic = object : androidx.compose.ui.hapticfeedback.HapticFeedback {
            override fun performHapticFeedback(
                hapticFeedbackType: androidx.compose.ui.hapticfeedback
                    .HapticFeedbackType,
            ) {
                hapticCalls++
            }
        }
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(
                    androidx.compose.ui.platform
                        .LocalHapticFeedback provides spyHaptic,
                ) {
                    Box(
                        Modifier
                            .size(120.dp)
                            .cinematicCardAction("Anime card", onClick = { clicks++ }),
                    )
                }
            }
        }
        compose.onNodeWithContentDescription("Anime card").performClick()
        compose.runOnIdle {
            assertEquals(1, clicks)
            assertEquals(0, hapticCalls)
        }
    }

    @Test fun kineticDialogDestructiveConfirmMeetsTouchTargetUnderReducedMotion() {
        var confirmed = 0
        compose.setContent {
            TachiyomiPreviewTheme(isDark = true) {
                CompositionLocalProvider(LocalCinematicReducedMotion provides true) {
                    KineticDialog(
                        onDismissRequest = {},
                        title = "Delete history?",
                        message = "This cannot be undone.",
                        confirmText = "Delete",
                        onConfirm = { confirmed++ },
                        isDestructive = true,
                    )
                }
            }
        }
        compose.onNodeWithText("Delete").assertHeightIsAtLeast(48.dp).performClick()
        compose.runOnIdle { assertEquals(1, confirmed) }
    }
}
