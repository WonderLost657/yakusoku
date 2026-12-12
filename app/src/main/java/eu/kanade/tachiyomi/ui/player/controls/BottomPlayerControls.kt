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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.vivvvek.seeker.Segment
import eu.kanade.presentation.theme.CinematicIconButton
import eu.kanade.presentation.theme.CinematicPrimaryButton
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.tachiyomi.ui.player.Sheets
import eu.kanade.tachiyomi.ui.player.controls.components.CurrentChapter
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.i18n.stringResource

@Composable
internal fun BottomPlayerControls(
    skipLabel: String?,
    onSkip: () -> Unit,
    chapter: Segment?,
    playbackSpeed: Float,
    audioLabel: String?,
    subtitleLabel: String?,
    isEpisodeOnline: Boolean,
    onEpisodes: () -> Unit,
    onOpenSheet: (Sheets) -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        if (skipLabel != null || chapter != null) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                if (chapter != null) {
                    CurrentChapter(chapter, modifier = Modifier.widthIn(max = 208.dp)) {
                        onOpenSheet(Sheets.Chapters)
                    }
                }
                if (skipLabel != null) {
                    CinematicPrimaryButton(text = skipLabel, onClick = onSkip)
                }
            }
        }
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            PlayerAction(Icons.Default.VideoLibrary, stringResource(AYMR.strings.episodes), onEpisodes)
            val audio = stringResource(AYMR.strings.pref_player_audio)
            PlayerAction(Icons.Default.GraphicEq, audioLabel?.let { "$audio · $it" } ?: audio) {
                onOpenSheet(Sheets.AudioTracks)
            }
            val subtitles = stringResource(AYMR.strings.pref_player_subtitle)
            PlayerAction(Icons.Default.Subtitles, subtitleLabel?.let { "$subtitles · $it" } ?: subtitles) {
                onOpenSheet(Sheets.SubtitleTracks)
            }
            val speed = stringResource(AYMR.strings.player_sheets_speed_slider_label)
            PlayerAction(Icons.Default.Speed, "$speed · ${playbackSpeed}×") {
                onOpenSheet(Sheets.PlaybackSpeed)
            }
            if (isEpisodeOnline) {
                PlayerAction(Icons.Default.HighQuality, stringResource(AYMR.strings.player_quality_and_servers)) {
                    onOpenSheet(Sheets.QualityTracks)
                }
            }
        }
    }
}

@Composable
internal fun PlayerAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    val clickEvent = LocalPlayerButtonsClickEvent.current
    CinematicIconButton(
        icon = icon,
        contentDescription = label,
        onClick = {
            clickEvent()
            onClick()
        },
        containerColor = Color.Transparent,
        iconSize = 24.dp,
    )
}
