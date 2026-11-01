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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.theme.CinematicIconButton
import eu.kanade.presentation.theme.CinematicTag
import eu.kanade.presentation.theme.CinematicTokens

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp

@Composable
fun TopLeftPlayerControls(
    animeTitle: String,
    mediaTitle: String,
    onTitleClick: () -> Unit,
    onBackClick: () -> Unit,
    qualityTag: String? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        CinematicIconButton(
            icon = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = "Back",
            onClick = onBackClick,
            size = 44.dp,
            iconSize = 24.dp,
            tint = CinematicTokens.TextPrimary,
            containerColor = CinematicTokens.SurfaceContainerLowest.copy(alpha = 0.60f),
            border = BorderStroke(1.dp, CinematicTokens.SubtleBorder.copy(alpha = 0.7f)),
        )
        Column(
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier
                .weight(1f, fill = false)
                .clickable(onClick = onTitleClick),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = animeTitle.ifBlank { "Yakusoku Cinema" },
                    style = CinematicTokens.AnimeTitleMediumStyle.copy(
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFF5F0EB),
                        letterSpacing = (-0.02).sp,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                CinematicTag(
                    text = "SUB",
                    backgroundColor = CinematicTokens.CoralContainer.copy(alpha = 0.20f),
                    textColor = CinematicTokens.PrimaryCoral,
                    shape = CinematicTokens.ShapePill,
                )
            }
            if (mediaTitle.isNotBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = mediaTitle,
                        style = CinematicTokens.LabelMediumStyle.copy(
                            fontWeight = FontWeight.Medium,
                            color = Color(0xFFC4B5B5),
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (qualityTag != null) {
                        Text(
                            text = "•",
                            style = CinematicTokens.LabelMediumStyle.copy(
                                color = CinematicTokens.TextSecondary.copy(alpha = 0.4f),
                            ),
                        )
                        CinematicTag(
                            text = qualityTag,
                            backgroundColor = CinematicTokens.SurfaceContainerLowest.copy(alpha = 0.70f),
                            textColor = CinematicTokens.PrimaryCoral,
                        )
                    }
                }
            }
        }
    }
}

@Preview
@Composable
fun TopLeftPlayerControlsPreview() {
    TopLeftPlayerControls(
        animeTitle = "Frieren: Beyond Journey's End",
        mediaTitle = "E14 • Privilege of the Young",
        onTitleClick = {},
        onBackClick = {},
    )
}
