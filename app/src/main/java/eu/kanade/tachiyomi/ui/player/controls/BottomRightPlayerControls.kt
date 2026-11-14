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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.presentation.theme.CinematicIconButton
import eu.kanade.presentation.theme.CinematicTokens

@Composable
fun BottomRightPlayerControls(
    skipIntroButton: String?,
    onPressSkipIntroButton: () -> Unit,
    isPipAvailable: Boolean,
    onAspectClick: () -> Unit,
    onPipClick: () -> Unit,
    onEpisodesClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val clickEvent = LocalPlayerButtonsClickEvent.current

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Authoritative Stitch Prominent Skip Intro Yakusoku Coral Action Pill
        if (skipIntroButton != null) {
            Surface(
                modifier = Modifier
                    .clip(CinematicTokens.ShapePill)
                    .clickable {
                        clickEvent()
                        onPressSkipIntroButton()
                    }
                    .shadow(
                        elevation = 8.dp,
                        shape = CinematicTokens.ShapePill,
                        ambientColor = CinematicTokens.PrimaryCoral.copy(alpha = 0.35f),
                        spotColor = CinematicTokens.PrimaryCoral.copy(alpha = 0.35f),
                    ),
                shape = CinematicTokens.ShapePill,
                color = CinematicTokens.PrimaryCoral,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.FastForward,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = skipIntroButton,
                        style = CinematicTokens.LabelMediumStyle.copy(
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            letterSpacing = 0.5.sp,
                        ),
                    )
                }
            }
        }

        if (isPipAvailable) {
            CinematicIconButton(
                icon = Icons.Default.PictureInPictureAlt,
                contentDescription = "Picture in Picture",
                onClick = onPipClick,
                size = CinematicTokens.CompactIconSurface,
                iconSize = 18.dp,
                tint = CinematicTokens.TextPrimary,
                containerColor = CinematicTokens.SurfaceContainerHighest.copy(alpha = 0.5f),
                border = BorderStroke(1.dp, CinematicTokens.SubtleBorder.copy(alpha = 0.7f)),
            )
        }

        CinematicIconButton(
            icon = Icons.Default.AspectRatio,
            contentDescription = "Aspect Ratio",
            onClick = onAspectClick,
            size = CinematicTokens.CompactIconSurface,
            iconSize = 18.dp,
            tint = CinematicTokens.TextPrimary,
            containerColor = CinematicTokens.SurfaceContainerHighest.copy(alpha = 0.5f),
            border = BorderStroke(1.dp, CinematicTokens.SubtleBorder.copy(alpha = 0.7f)),
        )

        // Authoritative Stitch Episodes Queue Trigger Button
        if (onEpisodesClick != null) {
            Surface(
                modifier = Modifier
                    .clip(CinematicTokens.ShapePill)
                    .clickable {
                        clickEvent()
                        onEpisodesClick()
                    },
                shape = CinematicTokens.ShapePill,
                color = CinematicTokens.SurfaceContainerHighest.copy(alpha = 0.65f),
                border = BorderStroke(1.dp, CinematicTokens.SubtleBorder.copy(alpha = 0.7f)),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.VideoLibrary,
                        contentDescription = null,
                        tint = CinematicTokens.TextPrimary,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "Episodes",
                        style = CinematicTokens.LabelMediumStyle.copy(
                            fontWeight = FontWeight.SemiBold,
                            color = CinematicTokens.TextPrimary,
                        ),
                    )
                }
            }
        }
    }
}
