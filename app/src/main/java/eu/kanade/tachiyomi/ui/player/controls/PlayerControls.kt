/*
 * Copyright 2024 Abdallah Mehiz
 * https://github.com/abdallahmehiz/mpvKt
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package eu.kanade.tachiyomi.ui.player.controls

import eu.kanade.presentation.theme.LocalCinematicReducedMotion
import eu.kanade.presentation.theme.cinematicMotionEnabled
import androidx.compose.ui.draw.drawBehind
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.constraintlayout.compose.ConstraintLayout
import androidx.constraintlayout.compose.Dimension
import eu.kanade.presentation.more.settings.screen.player.custombutton.getButtons
import eu.kanade.presentation.theme.CinematicIconButton
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.playerRippleConfiguration
import eu.kanade.tachiyomi.ui.player.Dialogs
import eu.kanade.tachiyomi.ui.player.Panels
import eu.kanade.tachiyomi.ui.player.PlayerActivity
import eu.kanade.tachiyomi.ui.player.PlayerUpdates
import eu.kanade.tachiyomi.ui.player.PlayerViewModel
import eu.kanade.tachiyomi.ui.player.StreamSelector
import eu.kanade.tachiyomi.ui.player.Sheets
import eu.kanade.tachiyomi.ui.player.VideoAspect
import eu.kanade.tachiyomi.ui.player.controls.components.BrightnessOverlay
import eu.kanade.tachiyomi.ui.player.controls.components.BrightnessSlider
import eu.kanade.tachiyomi.ui.player.controls.components.ControlsButton
import eu.kanade.tachiyomi.ui.player.controls.components.SeekbarWithTimers
import eu.kanade.tachiyomi.ui.player.controls.components.TextPlayerUpdate
import eu.kanade.tachiyomi.ui.player.controls.components.ThumbnailPreview
import eu.kanade.tachiyomi.ui.player.controls.components.VolumeSlider
import eu.kanade.tachiyomi.ui.player.controls.components.dialogs.StreamSelectorDialog
import eu.kanade.tachiyomi.ui.player.controls.components.sheets.toFixed
import eu.kanade.tachiyomi.ui.player.settings.AudioPreferences
import eu.kanade.tachiyomi.ui.player.settings.GesturePreferences
import eu.kanade.tachiyomi.ui.player.settings.PlayerPreferences
import eu.kanade.tachiyomi.ui.player.settings.SubtitlePreferences
import `is`.xyz.mpv.MPVLib
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.update
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState
import tachiyomi.source.local.entries.anime.LocalAnimeSource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

@Suppress("CompositionLocalAllowlist")
val LocalPlayerButtonsClickEvent = staticCompositionLocalOf { {} }

@Composable
fun PlayerControls(
    viewModel: PlayerViewModel,
    onBackPress: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = MaterialTheme.padding
    val playerPreferences = remember { Injekt.get<PlayerPreferences>() }
    val gesturePreferences = remember { Injekt.get<GesturePreferences>() }
    val audioPreferences = remember { Injekt.get<AudioPreferences>() }
    val subtitlePreferences = remember { Injekt.get<SubtitlePreferences>() }
    val interactionSource = remember { MutableInteractionSource() }

    val controlsShown by viewModel.controlsShown.collectAsState()
    val areControlsLocked by viewModel.areControlsLocked.collectAsState()
    val seekBarShown by viewModel.seekBarShown.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val isLoadingEpisode by viewModel.isLoadingEpisode.collectAsState()
    val duration by viewModel.duration.collectAsState()
    val position by viewModel.pos.collectAsState()
    val seekPosition by viewModel.seekPosition.collectAsState()
    val isSeeking by viewModel.isSeeking.collectAsState()
    val paused by viewModel.paused.collectAsState()
    val gestureSeekAmount by viewModel.gestureSeekAmount.collectAsState()
    val doubleTapSeekAmount by viewModel.doubleTapSeekAmount.collectAsState()
    val seekText by viewModel.seekText.collectAsState()
    val currentChapter by viewModel.currentChapter.collectAsState()
    val indexedChapters by viewModel.chapters.collectAsState()
    val currentBrightness by viewModel.currentBrightness.collectAsState()

    val accessibilityManager = androidx.compose.ui.platform.LocalAccessibilityManager.current
    val activeSheet by viewModel.sheetShown.collectAsState()
    val activePanel by viewModel.panelShown.collectAsState()
    val activeDialog by viewModel.dialogShown.collectAsState()
    val playerTimeToDisappear by playerPreferences.playerTimeToDisappear().collectAsState()
    var resetControls by remember { mutableStateOf(true) }
    var settingsExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(controlsShown, areControlsLocked) {
        if (!controlsShown || areControlsLocked) settingsExpanded = false
    }

    val customButtons by viewModel.customButtons.collectAsState()

    val chapters = remember(indexedChapters) {
        indexedChapters.map { it.toSegment() }.toImmutableList()
    }

    LaunchedEffect(
        controlsShown,
        paused,
        isSeeking,
        resetControls,
        activeSheet,
        activePanel,
        activeDialog,
        settingsExpanded,
    ) {
        if (controlsShown &&
            !paused &&
            !isSeeking &&
            !settingsExpanded &&
            activeSheet == Sheets.None &&
            activePanel == Panels.None &&
            activeDialog == Dialogs.None
        ) {
            val timeout = accessibilityManager?.calculateRecommendedTimeoutMillis(
                playerTimeToDisappear.toLong(),
                containsIcons = true,
                containsText = true,
                containsControls = true,
            ) ?: playerTimeToDisappear.toLong()
            delay(timeout)
            viewModel.hideControls()
        }
    }

    val playerReducedMotion by playerPreferences.reduceMotion().collectAsState()
    val motion = cinematicMotionEnabled() && !playerReducedMotion
    val hudScrim = remember {
        Brush.verticalGradient(
            0f to CinematicTokens.CanvasDeepDark.copy(alpha = 0.90f),
            0.15f to CinematicTokens.CanvasDeepDark.copy(alpha = 0.40f),
            0.30f to Color.Transparent,
            0.70f to Color.Transparent,
            0.85f to CinematicTokens.CanvasDeepDark.copy(alpha = 0.50f),
            1f to CinematicTokens.CanvasDeepDark.copy(alpha = 0.95f),
        )
    }
    val transparentOverlay = animateFloatAsState(
        if (controlsShown && !areControlsLocked) .8f else 0f,
        animationSpec = playerControlsExitAnimationSpec(motion),
        label = "controls_transparent_overlay",
    )
    GestureHandler(
        viewModel = viewModel,
        interactionSource = interactionSource,
    )
    DoubleTapToSeekOvals(doubleTapSeekAmount, seekText, interactionSource)
    CompositionLocalProvider(
        LocalCinematicReducedMotion provides !motion,
        LocalRippleConfiguration provides playerRippleConfiguration,
        LocalPlayerButtonsClickEvent provides { resetControls = !resetControls },
        LocalContentColor provides Color.White,
    ) {
        CompositionLocalProvider(
            LocalLayoutDirection provides LayoutDirection.Ltr,
        ) {
            ConstraintLayout(
                modifier = modifier
                    .fillMaxSize()
                    .drawBehind {
                        drawRect(brush = hudScrim, alpha = transparentOverlay.value)
                    }
                    .padding(horizontal = MaterialTheme.padding.medium),
            ) {
                val (topLeftControls, topRightControls) = createRefs()
                val (volumeSlider, brightnessSlider) = createRefs()
                val unlockControlsButton = createRef()
                val (bottomRightControls, bottomLeftControls) = createRefs()
                val centerControls = createRef()
                val thumbnail = createRef()
                val seekbar = createRef()
                val (playerUpdates) = createRefs()

                val hasPreviousEpisode by viewModel.hasPreviousEpisode.collectAsState()
                val hasNextEpisode by viewModel.hasNextEpisode.collectAsState()
                val isBrightnessSliderShown by viewModel.isBrightnessSliderShown.collectAsState()
                val isVolumeSliderShown by viewModel.isVolumeSliderShown.collectAsState()
                val brightness by viewModel.currentBrightness.collectAsState()
                val volume by viewModel.currentVolume.collectAsState()
                val mpvVolume by viewModel.currentMPVVolume.collectAsState()
                val swapVolumeAndBrightness by gesturePreferences.swapVolumeBrightness().collectAsState()
                val reduceMotion = !motion

                LaunchedEffect(volume, mpvVolume, isVolumeSliderShown) {
                    delay(2000)
                    if (isVolumeSliderShown) viewModel.isVolumeSliderShown.update { false }
                }
                LaunchedEffect(brightness, isBrightnessSliderShown) {
                    delay(2000)
                    if (isBrightnessSliderShown) viewModel.isBrightnessSliderShown.update { false }
                }
                AnimatedVisibility(
                    isBrightnessSliderShown,
                    enter =
                    if (!reduceMotion) {
                        slideInHorizontally(playerControlsEnterAnimationSpec(motion)) {
                            if (swapVolumeAndBrightness) -it else it
                        } +
                            fadeIn(
                                playerControlsEnterAnimationSpec(motion),
                            )
                    } else {
                        fadeIn(playerControlsEnterAnimationSpec(motion))
                    },
                    exit =
                    if (!reduceMotion) {
                        slideOutHorizontally(playerControlsExitAnimationSpec(motion)) {
                            if (swapVolumeAndBrightness) -it else it
                        } +
                            fadeOut(
                                playerControlsExitAnimationSpec(motion),
                            )
                    } else {
                        fadeOut(playerControlsExitAnimationSpec(motion))
                    },
                    modifier = Modifier.constrainAs(brightnessSlider) {
                        if (swapVolumeAndBrightness) {
                            start.linkTo(parent.start, spacing.medium)
                        } else {
                            end.linkTo(parent.end, spacing.medium)
                        }
                        top.linkTo(parent.top)
                        bottom.linkTo(parent.bottom)
                    },
                ) {
                    BrightnessSlider(
                        brightness = brightness,
                        positiveRange = 0f..1f,
                        negativeRange = 0f..0.75f,
                    )
                }

                AnimatedVisibility(
                    isVolumeSliderShown,
                    enter =
                    if (!reduceMotion) {
                        slideInHorizontally(playerControlsEnterAnimationSpec(motion)) {
                            if (swapVolumeAndBrightness) it else -it
                        } +
                            fadeIn(
                                playerControlsEnterAnimationSpec(motion),
                            )
                    } else {
                        fadeIn(playerControlsEnterAnimationSpec(motion))
                    },
                    exit =
                    if (!reduceMotion) {
                        slideOutHorizontally(playerControlsExitAnimationSpec(motion)) {
                            if (swapVolumeAndBrightness) it else -it
                        } +
                            fadeOut(
                                playerControlsExitAnimationSpec(motion),
                            )
                    } else {
                        fadeOut(playerControlsExitAnimationSpec(motion))
                    },
                    modifier = Modifier.constrainAs(volumeSlider) {
                        if (swapVolumeAndBrightness) {
                            end.linkTo(parent.end, spacing.medium)
                        } else {
                            start.linkTo(parent.start, spacing.medium)
                        }
                        top.linkTo(parent.top)
                        bottom.linkTo(parent.bottom)
                    },
                ) {
                    val boostCap by audioPreferences.volumeBoostCap().collectAsState()
                    val displayVolumeAsPercentage by playerPreferences.displayVolPer().collectAsState()
                    VolumeSlider(
                        volume = volume,
                        mpvVolume = mpvVolume,
                        range = 0..viewModel.maxVolume,
                        boostRange = if (boostCap > 0) 0..audioPreferences.volumeBoostCap().get() else null,
                        displayAsPercentage = displayVolumeAsPercentage,
                    )
                }

                val currentPlayerUpdate by viewModel.playerUpdate.collectAsState()
                val aspectRatio by playerPreferences.aspectState().collectAsState()
                LaunchedEffect(currentPlayerUpdate, aspectRatio) {
                    if (currentPlayerUpdate is PlayerUpdates.DoubleSpeed || currentPlayerUpdate is PlayerUpdates.None) {
                        return@LaunchedEffect
                    }
                    delay(2000)
                    viewModel.playerUpdate.update { PlayerUpdates.None }
                }
                AnimatedVisibility(
                    currentPlayerUpdate !is PlayerUpdates.None,
                    enter = fadeIn(playerControlsEnterAnimationSpec(motion)),
                    exit = fadeOut(playerControlsExitAnimationSpec(motion)),
                    modifier = Modifier.constrainAs(playerUpdates) {
                        linkTo(parent.start, parent.end)
                        linkTo(parent.top, parent.bottom, bias = 0.2f)
                    },
                ) {
                    when (currentPlayerUpdate) {
                        // is PlayerUpdates.DoubleSpeed -> DoubleSpeedPlayerUpdate()
                        is PlayerUpdates.AspectRatio -> TextPlayerUpdate(stringResource(aspectRatio.titleRes))
                        is PlayerUpdates.ShowText -> TextPlayerUpdate(
                            (currentPlayerUpdate as PlayerUpdates.ShowText).value,
                        )
                        is PlayerUpdates.ShowTextResource -> TextPlayerUpdate(
                            stringResource((currentPlayerUpdate as PlayerUpdates.ShowTextResource).textResource),
                        )
                        else -> {}
                    }
                }

                AnimatedVisibility(
                    controlsShown && areControlsLocked,
                    enter = fadeIn(playerControlsEnterAnimationSpec(motion)),
                    exit = fadeOut(playerControlsExitAnimationSpec(motion)),
                    modifier = Modifier.constrainAs(unlockControlsButton) {
                        bottom.linkTo(parent.bottom, spacing.medium)
                        start.linkTo(parent.start, spacing.medium)
                    },
                ) {
                    androidx.compose.material3.Surface(
                        onClick = { viewModel.unlockControls() },
                        shape = CinematicTokens.ShapePill,
                        color = CinematicTokens.Canvas.copy(alpha = 0.86f),
                        border = BorderStroke(1.dp, CinematicTokens.Divider),
                    ) {
                        androidx.compose.foundation.layout.Row(
                            modifier = Modifier
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp),
                        ) {
                            androidx.compose.material3.Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = "Unlock Controls",
                                tint = CinematicTokens.AccentGold,
                                modifier = Modifier.size(18.dp),
                            )
                            androidx.compose.material3.Text(
                                text = "Locked",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = CinematicTokens.TextSecondary,
                                ),
                            )
                        }
                    }
                }
                AnimatedVisibility(
                    visible =
                    (controlsShown && !areControlsLocked || gestureSeekAmount != null) ||
                        isLoading ||
                        isLoadingEpisode,
                    enter = fadeIn(playerControlsEnterAnimationSpec(motion)),
                    exit = fadeOut(playerControlsExitAnimationSpec(motion)),
                    modifier = Modifier.constrainAs(centerControls) {
                        end.linkTo(parent.absoluteRight)
                        start.linkTo(parent.absoluteLeft)
                        top.linkTo(parent.top)
                        bottom.linkTo(parent.bottom)
                    },
                ) {
                    val showLoadingCircle by playerPreferences.showLoadingCircle().collectAsState()
                    MiddlePlayerControls(
                        hasPrevious = hasPreviousEpisode,
                        onSkipPrevious = { viewModel.changeEpisode(true) },
                        hasNext = hasNextEpisode,
                        onSkipNext = { viewModel.changeEpisode(false) },
                        isLoading = isLoading,
                        isLoadingEpisode = isLoadingEpisode,
                        controlsShown = controlsShown,
                        areControlsLocked = areControlsLocked,
                        showLoadingCircle = showLoadingCircle,
                        paused = paused,
                        gestureSeekAmount = gestureSeekAmount,
                        onPlayPauseClick = viewModel::pauseUnpause,
                        onRewind10 = { viewModel.seekBy(-10) },
                        onForward10 = { viewModel.seekBy(10) },
                        enter = fadeIn(playerControlsEnterAnimationSpec(motion)),
                        exit = fadeOut(playerControlsExitAnimationSpec(motion)),
                    )
                }

                AnimatedVisibility(
                    visible = (controlsShown || seekBarShown) && !areControlsLocked,
                    enter = if (!reduceMotion) {
                        slideInVertically(playerControlsEnterAnimationSpec(motion)) { it / 5 } +
                            fadeIn(playerControlsEnterAnimationSpec(motion))
                    } else {
                        fadeIn(playerControlsEnterAnimationSpec(motion))
                    },
                    exit = if (!reduceMotion) {
                        slideOutVertically(playerControlsExitAnimationSpec(motion)) { it / 5 } +
                            fadeOut(playerControlsExitAnimationSpec(motion))
                    } else {
                        fadeOut(playerControlsExitAnimationSpec(motion))
                    },
                    modifier = Modifier.constrainAs(seekbar) {
                        start.linkTo(parent.start)
                        end.linkTo(parent.end)
                        width = Dimension.fillToConstraints
                        bottom.linkTo(parent.bottom, spacing.medium)
                    },
                ) {
                    val invertDuration by playerPreferences.invertDuration().collectAsState()
                    val readAhead by viewModel.readAhead.collectAsState()
                    val preciseSeeking by gesturePreferences.playerSmoothSeek().collectAsState()
                    SeekbarWithTimers(
                        playerPosition = position,
                        seekPosition = seekPosition,
                        isGestureSeeking = gestureSeekAmount != null,
                        isSeeking = isSeeking,
                        duration = duration,
                        readAheadValue = readAhead,
                        onValueChange = {
                            viewModel.updateSeekPos(it)
                            viewModel.updateIsSeeking(true)
                        },
                        onValueChangeFinished = {
                            viewModel.updatePlayBackPos(it)
                            viewModel.updateIsSeeking(false)
                            viewModel.seekTo(it.toInt(), preciseSeeking)
                        },
                        timersInverted = Pair(false, invertDuration),
                        durationTimerOnClick = { playerPreferences.invertDuration().set(!invertDuration) },
                        chapters = chapters,
                    )
                }

                val mediaTitle by viewModel.mediaTitle.collectAsState()
                val animeTitle by viewModel.animeTitle.collectAsState()
                AnimatedVisibility(
                    controlsShown && !areControlsLocked,
                    enter = if (!reduceMotion) {
                        slideInHorizontally(playerControlsEnterAnimationSpec(motion)) { -it } +
                            fadeIn(playerControlsEnterAnimationSpec(motion))
                    } else {
                        fadeIn(playerControlsEnterAnimationSpec(motion))
                    },
                    exit = if (!reduceMotion) {
                        slideOutHorizontally(playerControlsExitAnimationSpec(motion)) { -it } +
                            fadeOut(playerControlsExitAnimationSpec(motion))
                    } else {
                        fadeOut(playerControlsExitAnimationSpec(motion))
                    },
                    modifier = Modifier.constrainAs(topLeftControls) {
                        top.linkTo(parent.top, spacing.medium)
                        start.linkTo(parent.start)
                        width = Dimension.fillToConstraints
                        end.linkTo(topRightControls.start)
                    },
                ) {
                    val video by viewModel.currentVideo.collectAsState()
                    val qualityTag = remember(video) {
                        video?.let(StreamSelector::resolutionHeight)?.takeIf { it > 0 }?.let { "${it}p" }
                    }
                    TopLeftPlayerControls(
                        animeTitle = animeTitle,
                        mediaTitle = mediaTitle,
                        qualityTag = qualityTag,
                        onTitleClick = { viewModel.showEpisodeListDialog() },
                        onBackClick = onBackPress,
                    )
                }
                // Top right controls
                val autoPlayEnabled by playerPreferences.autoplayEnabled().collectAsState()
                val isEpisodeOnline by viewModel.isEpisodeOnline.collectAsState()
                val playbackSpeed by viewModel.playbackSpeed.collectAsState()
                AnimatedVisibility(
                    controlsShown && !areControlsLocked,
                    enter = if (!reduceMotion) {
                        slideInHorizontally(playerControlsEnterAnimationSpec(motion)) { it } +
                            fadeIn(playerControlsEnterAnimationSpec(motion))
                    } else {
                        fadeIn(playerControlsEnterAnimationSpec(motion))
                    },
                    exit = if (!reduceMotion) {
                        slideOutHorizontally(playerControlsExitAnimationSpec(motion)) { it } +
                            fadeOut(playerControlsExitAnimationSpec(motion))
                    } else {
                        fadeOut(playerControlsExitAnimationSpec(motion))
                    },
                    modifier = Modifier.constrainAs(topRightControls) {
                        top.linkTo(parent.top, spacing.medium)
                        end.linkTo(parent.end)
                    },
                ) {
                    val audioTracks by viewModel.audioTracks.collectAsState()
                    val selectedAudio by viewModel.selectedAudio.collectAsState()
                    val subtitleTracks by viewModel.subtitleTracks.collectAsState()
                    val selectedSubtitles by viewModel.selectedSubtitles.collectAsState()

                    val currentAudioText = remember(audioTracks, selectedAudio) {
                        audioTracks.find { it.id == selectedAudio }?.let {
                            it.language?.takeIf { l -> l.isNotBlank() }?.uppercase() ?: it.name
                        }
                    }
                    val currentSubtitleText = remember(subtitleTracks, selectedSubtitles) {
                        if (selectedSubtitles.first == -1) {
                            "Off"
                        } else {
                            subtitleTracks.find { it.id == selectedSubtitles.first }?.let {
                                it.language?.takeIf { l -> l.isNotBlank() }?.uppercase() ?: it.name
                            }
                        }
                    }

                    val feedbackAnime by viewModel.currentAnime.collectAsState()
                    val feedbackEpisode by viewModel.currentEpisode.collectAsState()
                    TopRightPlayerControls(
                        onSettingsExpandedChange = { settingsExpanded = it },
                        feedback = {
                            feedbackAnime?.id?.let {
                                eu.kanade.presentation.feedback.LocalFeedbackMenu(it, feedbackEpisode?.id)
                            }
                        },
                        autoPlayEnabled = autoPlayEnabled,
                        onToggleAutoPlay = { viewModel.setAutoPlay(it) },
                        onSubtitlesClick = { viewModel.showSheet(Sheets.SubtitleTracks) },
                        onSubtitlesLongClick = { viewModel.showPanel(Panels.SubtitleSettings) },
                        currentSubtitleTrackText = currentSubtitleText,
                        onAudioClick = { viewModel.showSheet(Sheets.AudioTracks) },
                        onAudioLongClick = { viewModel.showPanel(Panels.AudioDelay) },
                        currentAudioTrackText = currentAudioText,
                        onQualityClick = { viewModel.showSheet(Sheets.QualityTracks) },
                        isEpisodeOnline = isEpisodeOnline,
                        onAspectClick = {
                            viewModel.changeVideoAspect(
                                when (aspectRatio) {
                                    VideoAspect.Fit -> VideoAspect.Stretch
                                    VideoAspect.Stretch -> VideoAspect.Crop
                                    VideoAspect.Crop -> VideoAspect.Fit
                                },
                            )
                        },
                        playbackSpeed = playbackSpeed,
                        onPlaybackSpeedClick = { viewModel.showSheet(Sheets.PlaybackSpeed) },
                        onPlaybackSpeedLongClick = { viewModel.showSheet(Sheets.PlaybackSpeed) },
                        onEpisodesClick = { viewModel.showEpisodeListDialog() },
                        onMoreClick = { viewModel.showSheet(Sheets.More) },
                        onMoreLongClick = { viewModel.showPanel(Panels.VideoFilters) },
                    )
                }
                // Bottom right controls
                val skipIntroButton by viewModel.skipIntroText.collectAsState()
                AnimatedVisibility(
                    controlsShown && !areControlsLocked,
                    enter = if (!reduceMotion) {
                        slideInHorizontally(playerControlsEnterAnimationSpec(motion)) { it } +
                            fadeIn(playerControlsEnterAnimationSpec(motion))
                    } else {
                        fadeIn(playerControlsEnterAnimationSpec(motion))
                    },
                    exit = if (!reduceMotion) {
                        slideOutHorizontally(playerControlsExitAnimationSpec(motion)) { it } +
                            fadeOut(playerControlsExitAnimationSpec(motion))
                    } else {
                        fadeOut(playerControlsExitAnimationSpec(motion))
                    },
                    modifier = Modifier.constrainAs(bottomRightControls) {
                        bottom.linkTo(seekbar.top)
                        end.linkTo(seekbar.end)
                    },
                ) {
                    val activity = LocalContext.current as PlayerActivity
                    BottomRightPlayerControls(
                        skipIntroButton = skipIntroButton,
                        onPressSkipIntroButton = viewModel::onSkipIntro,
                        isPipAvailable = activity.isPipSupportedAndEnabled,
                        onPipClick = {
                            if (!viewModel.isLoadingEpisode.value) {
                                activity.enterPictureInPictureMode(activity.createPipParams())
                            }
                        },
                        onAspectClick = {
                            viewModel.changeVideoAspect(
                                when (aspectRatio) {
                                    VideoAspect.Fit -> VideoAspect.Stretch
                                    VideoAspect.Stretch -> VideoAspect.Crop
                                    VideoAspect.Crop -> VideoAspect.Fit
                                },
                            )
                        },
                        onEpisodesClick = { viewModel.showEpisodeListDialog() },
                    )
                }
                // Bottom left controls
                AnimatedVisibility(
                    controlsShown && !areControlsLocked,
                    enter = if (!reduceMotion) {
                        slideInHorizontally(playerControlsEnterAnimationSpec(motion)) { -it } +
                            fadeIn(playerControlsEnterAnimationSpec(motion))
                    } else {
                        fadeIn(playerControlsEnterAnimationSpec(motion))
                    },
                    exit = if (!reduceMotion) {
                        slideOutHorizontally(playerControlsExitAnimationSpec(motion)) { -it } +
                            fadeOut(playerControlsExitAnimationSpec(motion))
                    } else {
                        fadeOut(playerControlsExitAnimationSpec(motion))
                    },
                    modifier = Modifier.constrainAs(bottomLeftControls) {
                        bottom.linkTo(seekbar.top)
                        start.linkTo(seekbar.start)
                        width = Dimension.fillToConstraints
                        end.linkTo(bottomRightControls.start)
                    },
                ) {
                    BottomLeftPlayerControls(
                        playbackSpeed,
                        currentChapter = currentChapter?.toSegment(),
                        onLockControls = viewModel::lockControls,
                        onCycleRotation = viewModel::cycleScreenRotations,
                        onPlaybackSpeedChange = {
                            MPVLib.setPropertyDouble("speed", it.toDouble())
                        },
                        onOpenSheet = viewModel::showSheet,
                    )
                }

                val thumbnailImage by viewModel.thumbnailImage.collectAsState()
                ThumbnailPreview(
                    visible = isSeeking,
                    image = thumbnailImage,
                    positionS = seekPosition.toLong(),
                    durationS = duration.toLong(),
                    chapters = chapters,
                    modifier = Modifier.fillMaxWidth().constrainAs(thumbnail) {
                        bottom.linkTo(seekbar.top, spacing.medium)
                    },
                )
            }
        }

        val sheetShown by viewModel.sheetShown.collectAsState()
        val dismissSheet by viewModel.dismissSheet.collectAsState()
        val subtitles by viewModel.subtitleTracks.collectAsState()
        val selectedSubtitles by viewModel.selectedSubtitles.collectAsState()
        val audioTracks by viewModel.audioTracks.collectAsState()
        val selectedAudio by viewModel.selectedAudio.collectAsState()
        val isLoadingHosters by viewModel.isLoadingHosters.collectAsState()
        val hosterState by viewModel.hosterState.collectAsState()
        val expandedState by viewModel.hosterExpandedList.collectAsState()
        val selectedHosterVideoIndex by viewModel.selectedHosterVideoIndex.collectAsState()
        val decoder by viewModel.currentDecoder.collectAsState()
        val speed by viewModel.playbackSpeed.collectAsState()
        val sleepTimerTimeRemaining by viewModel.remainingTime.collectAsState()
        val showSubtitles by subtitlePreferences.screenshotSubtitles().collectAsState()
        val currentSource by viewModel.currentSource.collectAsState()
        val showFailedHosters by playerPreferences.showFailedHosters().collectAsState()
        val emptyHosters by playerPreferences.showEmptyHosters().collectAsState()

        PlayerSheets(
            sheetShown = sheetShown,
            subtitles = subtitles.toImmutableList(),
            selectedSubtitles = selectedSubtitles.toList().toImmutableList(),
            onAddSubtitle = viewModel::addSubtitle,
            onSelectSubtitle = viewModel::selectSub,
            audioTracks = audioTracks.toImmutableList(),
            selectedAudio = selectedAudio,
            onAddAudio = viewModel::addAudio,
            onSelectAudio = viewModel::selectAudio,

            isLoadingHosters = isLoadingHosters,

            hosterState = hosterState,
            expandedState = expandedState,
            selectedVideoIndex = selectedHosterVideoIndex,
            onClickHoster = viewModel::onHosterClicked,
            onClickVideo = viewModel::onVideoClicked,
            displayHosters = Pair(showFailedHosters, emptyHosters),

            chapter = currentChapter?.toSegment(),
            chapters = chapters,
            onSeekToChapter = {
                viewModel.selectChapter(it)
                viewModel.dismissSheet()
                viewModel.unpause()
            },
            decoder = decoder,
            onUpdateDecoder = viewModel::updateDecoder,
            speed = speed,
            onSpeedChange = { MPVLib.setPropertyDouble("speed", it.toFixed(2).toDouble()) },
            sleepTimerTimeRemaining = sleepTimerTimeRemaining,
            onStartSleepTimer = viewModel::startTimer,
            buttons = customButtons.getButtons().toImmutableList(),

            isLocalSource = currentSource?.id == LocalAnimeSource.ID,
            showSubtitles = showSubtitles,
            onToggleShowSubtitles = { subtitlePreferences.screenshotSubtitles().set(it) },
            cachePath = viewModel.cachePath,
            onSetAsArt = viewModel::setAsArt,
            onShare = { viewModel.shareImage(it, viewModel.pos.value.toInt()) },
            onSave = { viewModel.saveImage(it, viewModel.pos.value.toInt()) },
            takeScreenshot = viewModel::takeScreenshot,
            onDismissScreenshot = {
                viewModel.showSheet(Sheets.None)
                viewModel.unpause()
            },
            onOpenPanel = viewModel::showPanel,
            onDismissRequest = { viewModel.showSheet(Sheets.None) },
            dismissSheet = dismissSheet,
            onSwitchSheet = viewModel::showSheet,
        )
        val panel by viewModel.panelShown.collectAsState()
        PlayerPanels(
            panelShown = panel,
            onDismissRequest = { viewModel.showPanel(Panels.None) },
        )

        val activity = LocalContext.current as PlayerActivity
        val dialog by viewModel.dialogShown.collectAsState()
        val anime by viewModel.currentAnime.collectAsState()
        val playlist by viewModel.currentPlaylist.collectAsState()

        PlayerDialogs(
            dialogShown = dialog,
            episodeDisplayMode = anime?.displayMode,
            episodeList = playlist,
            currentEpisodeIndex = viewModel.getCurrentEpisodeIndex(),
            dateRelativeTime = viewModel.relativeTime,
            dateFormat = viewModel.dateFormat,
            onBookmarkClicked = viewModel::bookmarkEpisode,
            onFillermarkClicked = viewModel::fillermarkEpisode,
            onEpisodeClicked = {
                viewModel.showDialog(Dialogs.None)
                activity.changeEpisode(it)
            },
            onDismissRequest = { viewModel.showDialog(Dialogs.None) },
        )

        val streamSelector by viewModel.streamSelector.collectAsState()
        val selectorAnimeTitle by viewModel.animeTitle.collectAsState()
        val selectorMediaTitle by viewModel.mediaTitle.collectAsState()
        val selectorSubtitle = remember(selectorAnimeTitle, selectorMediaTitle) {
            listOfNotNull(
                selectorAnimeTitle.takeIf { it.isNotBlank() },
                selectorMediaTitle.takeIf { it.isNotBlank() },
            ).joinToString(", ").ifBlank { null }
        }
        streamSelector?.let { selectorState ->
            StreamSelectorDialog(
                state = selectorState,
                episodeSubtitle = selectorSubtitle,
                onSelect = viewModel::selectStreamVariant,
                onConfirm = viewModel::confirmStreamSelection,
                onRetry = viewModel::retryStreamSelection,
                onDismissRequest = viewModel::cancelStreamSelection,
            )
        }

        BrightnessOverlay(
            brightness = currentBrightness,
        )
    }
}

fun <T> playerControlsExitAnimationSpec(motionEnabled: Boolean = true): FiniteAnimationSpec<T> = tween(
    durationMillis = if (motionEnabled) CinematicTokens.DurationFastMs else 0,
    easing = CinematicTokens.EasingStandard,
)

fun <T> playerControlsEnterAnimationSpec(motionEnabled: Boolean = true): FiniteAnimationSpec<T> = tween(
    durationMillis = if (motionEnabled) CinematicTokens.DurationReleaseMs else 0,
    easing = CinematicTokens.EasingDecelerate,
)
