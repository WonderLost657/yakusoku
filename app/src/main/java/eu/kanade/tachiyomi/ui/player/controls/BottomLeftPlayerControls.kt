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

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.vivvvek.seeker.Segment
import eu.kanade.presentation.theme.CinematicIconButton
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.tachiyomi.ui.player.Sheets
import eu.kanade.tachiyomi.ui.player.controls.components.CurrentChapter
import eu.kanade.tachiyomi.ui.player.settings.PlayerPreferences
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

@Composable
fun BottomLeftPlayerControls(
    playbackSpeed: Float,
    currentChapter: Segment?,
    onLockControls: () -> Unit,
    onCycleRotation: () -> Unit,
    onPlaybackSpeedChange: (Float) -> Unit,
    onOpenSheet: (Sheets) -> Unit,
    modifier: Modifier = Modifier,
) {
    val playerPreferences = remember { Injekt.get<PlayerPreferences>() }
    val clickEvent = LocalPlayerButtonsClickEvent.current

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Authoritative Stitch Lock Screen Pill
        Surface(
            modifier = Modifier
                .heightIn(min = 48.dp)
                .clip(CinematicTokens.ShapeCard)
                .clickable {
                    clickEvent()
                    onLockControls()
                },
            shape = CinematicTokens.ShapeCard,
            color = CinematicTokens.Surface.copy(alpha = 0.88f),
            border = BorderStroke(1.dp, CinematicTokens.Divider),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.LockOpen,
                    contentDescription = null,
                    tint = CinematicTokens.AccentGold,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = "Lock",
                    style = CinematicTokens.LabelMediumStyle.copy(
                        fontWeight = FontWeight.Medium,
                        color = CinematicTokens.TextPrimary,
                    ),
                )
            }
        }

        CinematicIconButton(
            icon = Icons.Default.ScreenRotation,
            contentDescription = "Cycle Rotation",
            onClick = onCycleRotation,
            size = CinematicTokens.CompactIconSurface,
            iconSize = 18.dp,
            tint = CinematicTokens.TextPrimary,
            containerColor = CinematicTokens.SurfaceContainerLowest.copy(alpha = 0.78f),
            border = BorderStroke(1.dp, CinematicTokens.SubtleBorder.copy(alpha = 0.7f)),
        )

        // Authoritative Stitch Playback Speed Chip
        Surface(
            modifier = Modifier
                .heightIn(min = 48.dp)
                .clip(CinematicTokens.ShapePill)
                .combinedClickable(
                    onClick = {
                        clickEvent()
                        onOpenSheet(Sheets.PlaybackSpeed)
                    },
                    onLongClick = {
                        clickEvent()
                        onOpenSheet(Sheets.PlaybackSpeed)
                    },
                ),
            shape = CinematicTokens.ShapePill,
            color = CinematicTokens.SurfaceContainerLowest.copy(alpha = 0.78f),
            border = BorderStroke(1.dp, CinematicTokens.SubtleBorder.copy(alpha = 0.7f)),
        ) {
            Text(
                text = "${playbackSpeed}x",
                style = CinematicTokens.LabelMediumStyle.copy(
                    fontWeight = FontWeight.Bold,
                    color = CinematicTokens.TextPrimary,
                ),
                modifier = Modifier.wrapContentHeight(Alignment.CenterVertically).padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }

        AnimatedVisibility(
            visible = currentChapter != null && playerPreferences.showCurrentChapter().get(),
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            CurrentChapter(
                chapter = currentChapter!!,
                onClick = { onOpenSheet(Sheets.Chapters) },
            )
        }
    }
}
