package eu.kanade.tachiyomi.ui.player.controls

import eu.kanade.presentation.theme.cinematicPressFeedback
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.theme.CinematicCircularProgressIndicator
import eu.kanade.presentation.theme.CinematicIconButton
import eu.kanade.presentation.theme.CinematicTokens
import `is`.xyz.mpv.Utils
import kotlin.math.abs

@Composable
fun MiddlePlayerControls(
    // previous
    hasPrevious: Boolean,
    onSkipPrevious: () -> Unit,

    // middle
    isLoading: Boolean,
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
            shape = CinematicTokens.ShapePill,
            color = CinematicTokens.DeepMidnight.copy(alpha = 0.94f),
            border = BorderStroke(1.dp, CinematicTokens.specularBorderBrush(highlightAlpha = 0.45f, baseAlpha = 0.12f)),
            shadowElevation = 24.dp,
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
                        tint = CinematicTokens.PrimaryCoral,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = "${if (isForward) "+" else "-"}${Utils.prettyTime(abs(gestureSeekAmount.second))}",
                        style = CinematicTokens.ScreenHeadingStyle.copy(
                            fontWeight = FontWeight.Bold,
                            color = CinematicTokens.TextPrimary,
                        ),
                    )
                }
                Text(
                    text = "${Utils.prettyTime(gestureSeekAmount.first + gestureSeekAmount.second)} • ACCURATE SEEK",
                    style = CinematicTokens.LabelTagStyle.copy(
                        color = CinematicTokens.TextSecondary,
                    ),
                    textAlign = TextAlign.Center,
                )
            }
        }
        return
    }

    // Buffering & Loading State
    if ((isLoading || isLoadingEpisode) && showLoadingCircle) {
        CinematicCircularProgressIndicator(
            modifier = modifier.size(64.dp),
            color = CinematicTokens.PrimaryCoral,
            strokeWidth = 3.5.dp,
        )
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
            horizontalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            // 1. Previous Episode Button (w-12 h-12)
            CinematicIconButton(
                icon = Icons.Filled.SkipPrevious,
                contentDescription = "Previous Episode",
                onClick = onSkipPrevious,
                enabled = hasPrevious,
                size = 48.dp,
                iconSize = 28.dp,
                tint = CinematicTokens.TextPrimary,
                containerColor = CinematicTokens.GlassDockSurface,
                border = BorderStroke(1.dp, CinematicTokens.specularBorderBrush(highlightAlpha = 0.35f, baseAlpha = 0.08f)),
            )

            // 2. Rewind 10s Button (w-14 h-14)
            if (onRewind10 != null) {
                CinematicIconButton(
                    icon = Icons.Filled.Replay10,
                    contentDescription = "Rewind 10s",
                    onClick = onRewind10,
                    size = 56.dp,
                    iconSize = 36.dp,
                    tint = CinematicTokens.TextPrimary,
                    containerColor = CinematicTokens.GlassDockSurface,
                    border = BorderStroke(1.dp, CinematicTokens.specularBorderBrush(highlightAlpha = 0.35f, baseAlpha = 0.08f)),
                )
            }

            // 3. Center Play/Pause Coral Circle (w-20 h-20 80dp Signature Kinetic Treatment)
            val interaction = remember { MutableInteractionSource() }
            val centerGlow = CinematicTokens.luminousGlowBrush(CinematicTokens.PrimaryCoral, CinematicTokens.AccentCoral)
            Box(
                modifier = Modifier
                    .size(80.dp)
                    .shadow(
                        elevation = 20.dp,
                        shape = CircleShape,
                        ambientColor = CinematicTokens.PrimaryCoral.copy(alpha = 0.50f),
                        spotColor = CinematicTokens.PrimaryCoral.copy(alpha = 0.50f),
                    )
                    .clip(CircleShape)
                    .background(centerGlow)
                    .border(
                        2.dp,
                        CinematicTokens.specularBorderBrush(highlightAlpha = 0.65f, baseAlpha = 0.20f),
                        CircleShape,
                    )
                    .cinematicPressFeedback(interaction)
                    .clickable(
                        interactionSource = interaction,
                        indication = ripple(color = Color.White),
                        onClick = {
                            clickEvent()
                            onPlayPauseClick()
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (paused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                    contentDescription = if (paused) "Play" else "Pause",
                    tint = Color.White,
                    modifier = Modifier.size(42.dp),
                )
            }

            // 4. Forward 10s Button (w-14 h-14)
            if (onForward10 != null) {
                CinematicIconButton(
                    icon = Icons.Filled.Forward10,
                    contentDescription = "Forward 10s",
                    onClick = onForward10,
                    size = 56.dp,
                    iconSize = 36.dp,
                    tint = CinematicTokens.TextPrimary,
                    containerColor = CinematicTokens.GlassDockSurface,
                    border = BorderStroke(1.dp, CinematicTokens.specularBorderBrush(highlightAlpha = 0.35f, baseAlpha = 0.08f)),
                )
            }

            // 5. Next Episode Button (w-12 h-12)
            CinematicIconButton(
                icon = Icons.Filled.SkipNext,
                contentDescription = "Next Episode",
                onClick = onSkipNext,
                enabled = hasNext,
                size = 48.dp,
                iconSize = 28.dp,
                tint = CinematicTokens.TextPrimary,
                containerColor = CinematicTokens.GlassDockSurface,
                border = BorderStroke(1.dp, CinematicTokens.specularBorderBrush(highlightAlpha = 0.35f, baseAlpha = 0.08f)),
            )
        }
    }
}
