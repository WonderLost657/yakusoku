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

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.IconButton
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.theme.CinematicIconButton
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.tachiyomi.ui.player.controls.components.AutoPlaySwitch

@Composable
fun TopRightPlayerControls(
    // auto-play
    autoPlayEnabled: Boolean,
    onToggleAutoPlay: (Boolean) -> Unit,

    // subtitles
    onSubtitlesClick: () -> Unit,
    onSubtitlesLongClick: () -> Unit,
    currentSubtitleTrackText: String? = null,

    // audio
    onAudioClick: () -> Unit,
    onAudioLongClick: () -> Unit,
    currentAudioTrackText: String? = null,

    // video
    onQualityClick: () -> Unit,
    isEpisodeOnline: Boolean?,

    // aspect ratio
    onAspectClick: (() -> Unit)? = null,

    // playback speed
    playbackSpeed: Float? = null,
    onPlaybackSpeedClick: (() -> Unit)? = null,
    onPlaybackSpeedLongClick: (() -> Unit)? = null,

    // episodes drawer trigger
    onEpisodesClick: (() -> Unit)? = null,

    // more
    onMoreClick: () -> Unit,
    onMoreLongClick: () -> Unit,

    feedback: @Composable () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val clickEvent = LocalPlayerButtonsClickEvent.current
    var showSecondary by remember { mutableStateOf(false) }

    Row(
        modifier = modifier.horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Authoritative Stitch Audio Selector Pill
        FrostedTrackPill(
            icon = Icons.Filled.GraphicEq,
            iconTint = CinematicTokens.AccentGold,
            text = currentAudioTrackText ?: "Audio",
            onClick = onAudioClick,
            onLongClick = onAudioLongClick,
        )

        // Authoritative Stitch Subtitles Selector Pill
        FrostedTrackPill(
            icon = Icons.Filled.Subtitles,
            iconTint = CinematicTokens.PrimaryCoral,
            text = currentSubtitleTrackText ?: "Subtitles",
            onClick = onSubtitlesClick,
            onLongClick = onSubtitlesLongClick,
        )

        // Authoritative Stitch Playback Speed Pill
        if (playbackSpeed != null && onPlaybackSpeedClick != null) {
            Surface(
                modifier = Modifier
                    .sizeIn(minHeight = 48.dp)
                    .clip(CinematicTokens.ShapePill)
                    .combinedClickable(
                        onClick = {
                            clickEvent()
                            onPlaybackSpeedClick()
                        },
                        onLongClick = onPlaybackSpeedLongClick,
                    ),
                shape = CinematicTokens.ShapePill,
                color = CinematicTokens.SurfaceContainerLowest.copy(alpha = 0.60f),
                border = BorderStroke(1.dp, CinematicTokens.SubtleBorder.copy(alpha = 0.6f)),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                ) {
                    Text(
                        text = "${playbackSpeed}x",
                        style = CinematicTokens.LabelMediumStyle.copy(
                            fontWeight = FontWeight.SemiBold,
                            color = CinematicTokens.TextPrimary,
                        ),
                    )
                }
            }
        }

        // Authoritative Stitch Episodes Drawer Trigger Pill
        if (onEpisodesClick != null) {
            Surface(
                modifier = Modifier
                    .sizeIn(minHeight = 48.dp)
                    .clip(CinematicTokens.ShapePill)
                    .clickable {
                        clickEvent()
                        onEpisodesClick()
                    },
                shape = CinematicTokens.ShapePill,
                color = CinematicTokens.SurfaceContainerLowest.copy(alpha = 0.60f),
                border = BorderStroke(1.dp, CinematicTokens.SubtleBorder.copy(alpha = 0.6f)),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.VideoLibrary,
                        contentDescription = null,
                        tint = CinematicTokens.PrimaryCoral,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "Episodes",
                        style = CinematicTokens.LabelMediumStyle.copy(
                            fontWeight = FontWeight.Medium,
                            color = CinematicTokens.TextPrimary,
                        ),
                    )
                }
            }
        }

        IconButton(onClick = { clickEvent(); showSecondary = !showSecondary },
            modifier = Modifier.semantics { stateDescription = if (showSecondary) "Expanded" else "Collapsed" }) {
            Icon(Icons.Default.Tune, "More playback controls", tint = CinematicTokens.TextPrimary)
        }
        if (showSecondary) {
            feedback()
            AutoPlaySwitch(isChecked = autoPlayEnabled, onToggleAutoPlay = onToggleAutoPlay,
                modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp))
        if (isEpisodeOnline == true) {
            CinematicIconButton(
                icon = Icons.Default.HighQuality,
                contentDescription = "Quality",
                onClick = onQualityClick,
                size = 48.dp,
                iconSize = 20.dp,
                tint = CinematicTokens.TextPrimary,
                containerColor = CinematicTokens.SurfaceContainerLowest.copy(alpha = 0.60f),
                border = BorderStroke(1.dp, CinematicTokens.SubtleBorder.copy(alpha = 0.6f)),
            )
        }

        if (onAspectClick != null) {
            CinematicIconButton(
                icon = Icons.Default.AspectRatio,
                contentDescription = "Aspect Ratio",
                onClick = onAspectClick,
                size = 48.dp,
                iconSize = 20.dp,
                tint = CinematicTokens.TextPrimary,
                containerColor = CinematicTokens.SurfaceContainerLowest.copy(alpha = 0.60f),
                border = BorderStroke(1.dp, CinematicTokens.SubtleBorder.copy(alpha = 0.6f)),
            )
        }

        }

        CinematicIconButton(
            icon = Icons.Default.MoreVert,
            contentDescription = "More Options",
            onClick = onMoreClick,
            size = 48.dp,
            iconSize = 20.dp,
            tint = CinematicTokens.TextPrimary,
            containerColor = CinematicTokens.SurfaceContainerLowest.copy(alpha = 0.60f),
            border = BorderStroke(1.dp, CinematicTokens.SubtleBorder.copy(alpha = 0.6f)),
        )
    }
}

@Composable
private fun FrostedTrackPill(
    icon: ImageVector,
    iconTint: Color,
    text: String,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val clickEvent = LocalPlayerButtonsClickEvent.current
    Surface(
        modifier = modifier
            .sizeIn(minHeight = 48.dp)
            .clip(CinematicTokens.ShapePill)
            .combinedClickable(
                onClick = {
                    clickEvent()
                    onClick()
                },
                onLongClick = onLongClick,
            ),
        shape = CinematicTokens.ShapePill,
        color = CinematicTokens.SurfaceContainerLowest.copy(alpha = 0.60f),
        border = BorderStroke(1.dp, CinematicTokens.SubtleBorder.copy(alpha = 0.6f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = text,
                style = CinematicTokens.LabelMediumStyle.copy(
                    fontWeight = FontWeight.SemiBold,
                    color = CinematicTokens.TextPrimary,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 120.dp),
            )
        }
    }
}
