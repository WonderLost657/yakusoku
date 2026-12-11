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

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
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
    onSettingsExpandedChange: (Boolean) -> Unit = {},
) {
    val clickEvent = LocalPlayerButtonsClickEvent.current
    var expanded by remember { mutableStateOf(false) }
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        CinematicIconButton(
            icon = Icons.Default.GraphicEq,
            contentDescription = "Audio: ${currentAudioTrackText ?: "Default"}",
            onClick = {
                clickEvent()
                onAudioClick()
            },
            size = CinematicTokens.CompactIconSurface,
        )
        CinematicIconButton(
            icon = Icons.Default.Subtitles,
            contentDescription = "Subtitles: ${currentSubtitleTrackText ?: "Off"}",
            onClick = {
                clickEvent()
                onSubtitlesClick()
            },
            size = CinematicTokens.CompactIconSurface,
        )
        Box {
            CinematicIconButton(
                icon = Icons.Default.Tune,
                contentDescription = "Playback settings",
                onClick = {
                    clickEvent()
                    expanded = true
                    onSettingsExpandedChange(true)
                },
                size = CinematicTokens.CompactIconSurface,
            )
            androidx.compose.material3.DropdownMenu(expanded = expanded, onDismissRequest = {
                expanded = false
                onSettingsExpandedChange(false)
            }) {
                if (playbackSpeed != null && onPlaybackSpeedClick != null) {
                    androidx.compose.material3.DropdownMenuItem(
                        text = { Text("Speed · $playbackSpeed×") },
                        onClick = {
                            expanded = false
                            onSettingsExpandedChange(false)
                            clickEvent()
                            onPlaybackSpeedClick()
                        },
                    )
                }
                if (isEpisodeOnline == true) {
                    androidx.compose.material3.DropdownMenuItem(
                        text = { Text("Quality") },
                        onClick = {
                            expanded = false
                            onSettingsExpandedChange(false)
                            clickEvent()
                            onQualityClick()
                        },
                    )
                }
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text("Autoplay") },
                    trailingIcon = {
                        androidx.compose.material3.Switch(
                            checked = autoPlayEnabled,
                            onCheckedChange = {
                                clickEvent()
                                onToggleAutoPlay(it)
                            },
                        )
                    },
                    onClick = {
                        clickEvent()
                        onToggleAutoPlay(!autoPlayEnabled)
                    },
                )
                if (onAspectClick != null) {
                    androidx.compose.material3.DropdownMenuItem(
                        text = { Text("Aspect ratio") },
                        onClick = {
                            expanded = false
                            onSettingsExpandedChange(false)
                            clickEvent()
                            onAspectClick()
                        },
                    )
                }
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text("Subtitle settings") },
                    onClick = {
                        expanded = false
                        onSettingsExpandedChange(false)
                        clickEvent()
                        onSubtitlesLongClick()
                    },
                )
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text("Audio delay") },
                    onClick = {
                        expanded = false
                        onSettingsExpandedChange(false)
                        clickEvent()
                        onAudioLongClick()
                    },
                )
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text("Video filters") },
                    onClick = {
                        expanded = false
                        onSettingsExpandedChange(false)
                        clickEvent()
                        onMoreLongClick()
                    },
                )
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text("More settings") },
                    onClick = {
                        expanded = false
                        onSettingsExpandedChange(false)
                        clickEvent()
                        onMoreClick()
                    },
                )
                feedback()
            }
        }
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
