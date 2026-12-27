package eu.kanade.tachiyomi.ui.player.controls

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.theme.CinematicCircularProgressIndicator
import eu.kanade.presentation.theme.CinematicIconButton
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.cinematicPressFeedback
import `is`.xyz.mpv.Utils
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.i18n.stringResource
import kotlin.math.abs

@Composable
fun MiddlePlayerControls(
    // previous
    hasPrevious: Boolean,
    onSkipPrevious: () -> Unit,

    // middle
    isLoading: Boolean,
    isBuffering: Boolean,
    isLoadingEpisode: Boolean,
    controlsShown: Boolean,
    areControlsLocked: Boolean,
    showLoadingCircle: Boolean,
    paused: Boolean,
    gestureSeekAmount: Pair<Int, Int>?,
    onPlayPauseClick: () -> Unit,

    // next
    hasNext: Boolean,
    onSkipNext: () -> Unit,

    enter: EnterTransition,
    exit: ExitTransition,
    modifier: Modifier = Modifier,
    onRewind10: (() -> Unit)? = null,
    onForward10: (() -> Unit)? = null,
) {
    val clickEvent = LocalPlayerButtonsClickEvent.current

    // Floating Accurate Seek Gesture Feedback
    if (gestureSeekAmount != null) {
        val isForward = gestureSeekAmount.second >= 0
        Surface(
            modifier = modifier,
            shape = CinematicTokens.ShapeCard,
            color = CinematicTokens.DarkSurface,
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = if (isForward) Icons.Filled.FastForward else Icons.Filled.FastRewind,
                        contentDescription = null,
                        tint = CinematicTokens.DarkAccentGold,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = "${if (isForward) "+" else "-"}${Utils.prettyTime(abs(gestureSeekAmount.second))}",
                        style = CinematicTokens.ScreenHeadingStyle.copy(
                            fontWeight = FontWeight.Bold,
                            color = CinematicTokens.DarkTextPrimary,
                            fontFeatureSettings = "tnum",
                        ),
                    )
                }
                Text(
                    text = "${Utils.prettyTime(gestureSeekAmount.first + gestureSeekAmount.second)}",
                    style = CinematicTokens.LabelTagStyle.copy(
                        color = CinematicTokens.DarkTextSecondary,
                        fontFeatureSettings = "tnum",
                    ),
                    textAlign = TextAlign.Center,
                )
            }
        }
        return
    }

    // Buffering & Loading State
    if ((isLoading || isLoadingEpisode) && showLoadingCircle) {
        Surface(
            modifier = modifier,
            shape = CinematicTokens.ShapeCard,
            color = CinematicTokens.DarkSurface.copy(alpha = 0.94f),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CinematicCircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    color = CinematicTokens.DarkAccentGold,
                    strokeWidth = 2.dp,
                )
                Text(
                    text = stringResource(
                        when {
                            isLoadingEpisode -> AYMR.strings.player_opening_episode
                            isBuffering -> AYMR.strings.player_buffering
                            else -> AYMR.strings.player_seeking
                        },
                    ),
                    style = CinematicTokens.BodyMediumStyle,
                    color = CinematicTokens.DarkTextPrimary,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        }
        return
    }

    // Authoritative Stitch Transport Controls Row
    AnimatedVisibility(
        visible = controlsShown && !areControlsLocked,
        enter = enter,
        exit = exit,
        modifier = modifier,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            CinematicIconButton(
                icon = Icons.Filled.SkipPrevious,
                contentDescription = stringResource(AYMR.strings.action_previous_episode),
                onClick = onSkipPrevious,
                enabled = hasPrevious,
                size = 48.dp,
                iconSize = 28.dp,
                tint = CinematicTokens.DarkTextPrimary,
                containerColor = CinematicTokens.DarkCanvas.copy(alpha = 0.7f),
            )

            if (onRewind10 != null) {
                CinematicIconButton(
                    icon = Icons.Filled.Replay10,
                    contentDescription = "Rewind 10s",
                    onClick = {
                        clickEvent()
                        onRewind10()
                    },
                    size = 56.dp,
                    iconSize = 26.dp,
                    shape = CircleShape,
                    tint = CinematicTokens.DarkTextPrimary,
                    containerColor = CinematicTokens.DarkCanvas.copy(alpha = 0.7f),
                )
            }

            CinematicIconButton(
                icon = if (paused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                contentDescription = if (paused) {
                    stringResource(
                        AYMR.strings.action_play,
                    )
                } else {
                    stringResource(tachiyomi.i18n.MR.strings.action_pause)
                },
                onClick = {
                    clickEvent()
                    onPlayPauseClick()
                },
                size = 64.dp,
                iconSize = 34.dp,
                shape = CircleShape,
                tint = CinematicTokens.DarkTextPrimary,
                containerColor = CinematicTokens.DarkCanvas.copy(alpha = 0.72f),
                border = BorderStroke(1.5.dp, CinematicTokens.DarkAccentGold),
            )

            if (onForward10 != null) {
                CinematicIconButton(
                    icon = Icons.Filled.Forward10,
                    contentDescription = "Forward 10s",
                    onClick = {
                        clickEvent()
                        onForward10()
                    },
                    size = 56.dp,
                    iconSize = 26.dp,
                    shape = CircleShape,
                    tint = CinematicTokens.DarkTextPrimary,
                    containerColor = CinematicTokens.DarkCanvas.copy(alpha = 0.7f),
                )
            }

            CinematicIconButton(
                icon = Icons.Filled.SkipNext,
                contentDescription = stringResource(AYMR.strings.action_next_episode),
                onClick = onSkipNext,
                enabled = hasNext,
                size = 48.dp,
                iconSize = 28.dp,
                tint = CinematicTokens.DarkTextPrimary,
                containerColor = CinematicTokens.DarkCanvas.copy(alpha = 0.7f),
            )
        }
    }
}
