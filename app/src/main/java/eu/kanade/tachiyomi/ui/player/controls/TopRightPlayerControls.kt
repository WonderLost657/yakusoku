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

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.theme.CinematicTokens
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.i18n.stringResource

@Composable
internal fun TopRightPlayerControls(
    autoPlayEnabled: Boolean,
    onToggleAutoPlay: (Boolean) -> Unit,
    onSubtitleSettings: () -> Unit,
    onAudioDelay: () -> Unit,
    onAspectClick: () -> Unit,
    onLock: () -> Unit,
    onRotation: () -> Unit,
    onPipClick: (() -> Unit)?,
    onMoreClick: () -> Unit,
    onFiltersClick: () -> Unit,
    onSettingsExpandedChange: (Boolean) -> Unit,
    feedback: @Composable () -> Unit = {},
) {
    var expanded by remember { mutableStateOf(false) }
    fun setExpanded(value: Boolean) {
        expanded = value
        onSettingsExpandedChange(value)
    }
    Row {
        PlayerAction(Icons.Default.LockOpen, stringResource(AYMR.strings.player_lock_controls), onLock)
        Box {
            PlayerAction(Icons.Default.Tune, stringResource(AYMR.strings.label_player_settings)) {
                setExpanded(true)
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { setExpanded(false) },
                containerColor = CinematicTokens.DarkElevatedGraphite,
                tonalElevation = 0.dp,
            ) {
                DropdownMenuItem(
                    text = { Text(stringResource(AYMR.strings.player_autoplay)) },
                    trailingIcon = { Switch(checked = autoPlayEnabled, onCheckedChange = null) },
                    onClick = { onToggleAutoPlay(!autoPlayEnabled) },
                )
                val actions = listOfNotNull(
                    AYMR.strings.player_aspect_ratio to onAspectClick,
                    AYMR.strings.player_rotate_screen to onRotation,
                    onPipClick?.let { AYMR.strings.pref_category_pip to it },
                    AYMR.strings.player_sheets_subtitles_settings_title to onSubtitleSettings,
                    AYMR.strings.player_sheets_audio_delay_title to onAudioDelay,
                    AYMR.strings.player_sheets_filters_title to onFiltersClick,
                    AYMR.strings.player_more_settings to onMoreClick,
                )
                actions.forEach { (label, action) ->
                    DropdownMenuItem(
                        text = { Text(stringResource(label), color = CinematicTokens.DarkTextPrimary) },
                        onClick = {
                            setExpanded(false)
                            action()
                        },
                    )
                }
                feedback()
            }
        }
    }
}
