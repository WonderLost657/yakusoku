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

package eu.kanade.tachiyomi.ui.player.controls.components.sheets

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import eu.kanade.presentation.player.components.PlayerSheet
import eu.kanade.presentation.player.components.SliderItem
import eu.kanade.presentation.player.components.SwitchPreference
import eu.kanade.presentation.theme.CinematicFilterChip
import eu.kanade.presentation.theme.CinematicTextButton
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.tachiyomi.ui.player.settings.AudioPreferences
import eu.kanade.tachiyomi.ui.player.settings.PlayerPreferences
import `is`.xyz.mpv.MPVLib
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import kotlin.math.pow
import kotlin.math.roundToInt

@Composable
fun PlaybackSpeedSheet(
    speed: Float,
    onSpeedChange: (Float) -> Unit,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val preferences = remember { Injekt.get<PlayerPreferences>() }
    val audioPreferences = remember { Injekt.get<AudioPreferences>() }
    PlayerSheet(onDismissRequest = onDismissRequest) {
        Column(
            modifier
                .verticalScroll(rememberScrollState())
                .padding(vertical = MaterialTheme.padding.medium),
        ) {
            TrackSheetTitle(
                title = stringResource(AYMR.strings.player_sheets_speed_slider_label),
            )
            SliderItem(
                label = stringResource(AYMR.strings.player_sheets_speed_slider_label),
                value = speed,
                valueText = stringResource(AYMR.strings.player_speed, speed),
                onChange = onSpeedChange,
                max = 6f,
                min = 0.01f,
            )
            val presetPreference = preferences.speedPresets()
            val storedPresets by presetPreference.collectAsState()
            val presets = remember(storedPresets) {
                storedPresets.mapNotNull { it.toFloatOrNull()?.takeIf { value -> value in 0.01f..6f } }
                    .distinct().sorted()
            }
            val currentPreset = speed.toFixed(2)
            val matchingPresets = storedPresets.filter { it.toFloatOrNull() == currentPreset }.toSet()
            HorizontalDivider(color = CinematicTokens.DarkDivider)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .selectableGroup()
                    .padding(horizontal = MaterialTheme.padding.medium),
                horizontalArrangement = Arrangement.spacedBy(MaterialTheme.padding.extraSmall),
            ) {
                presets.forEach { preset ->
                    CinematicFilterChip(
                        selected = speed == preset,
                        onClick = { onSpeedChange(preset) },
                        label = stringResource(AYMR.strings.player_speed, preset),
                    )
                }
            }
            Row(Modifier.padding(horizontal = MaterialTheme.padding.medium)) {
                CinematicTextButton(
                    text = stringResource(
                        if (matchingPresets.isEmpty()) {
                            AYMR.strings.player_save_speed_preset
                        } else {
                            AYMR.strings.player_remove_speed_preset
                        },
                    ),
                    onClick = {
                        presetPreference.set(
                            if (matchingPresets.isEmpty()) {
                                storedPresets + currentPreset.toString()
                            } else {
                                storedPresets - matchingPresets
                            },
                        )
                    },
                )
                CinematicTextButton(
                    text = stringResource(AYMR.strings.player_reset_speed_presets),
                    onClick = { presetPreference.delete() },
                    contentColor = CinematicTokens.DarkTextSecondary,
                )
            }
            HorizontalDivider(color = CinematicTokens.DarkDivider)
            val pitchCorrection by audioPreferences.enablePitchCorrection().collectAsState()
            SwitchPreference(
                value = pitchCorrection,
                onValueChange = {
                    audioPreferences.enablePitchCorrection().set(it)
                    MPVLib.setPropertyBoolean("audio-pitch-correction", it)
                },
                content = {
                    Column(
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(text = stringResource(AYMR.strings.pref_audio_pitch_correction_title))
                        Text(
                            text = stringResource(AYMR.strings.pref_audio_pitch_correction_summary),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                },
            )
            Row(
                modifier = Modifier
                    .padding(horizontal = MaterialTheme.padding.medium),
                horizontalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small),
            ) {
                CinematicTextButton(
                    text = stringResource(AYMR.strings.player_sheets_speed_make_default),
                    modifier = Modifier.weight(1f),
                    onClick = { preferences.playerSpeed().set(speed) },
                )
                CinematicTextButton(
                    text = stringResource(MR.strings.action_reset),
                    onClick = {
                        preferences.playerSpeed().delete()
                        onSpeedChange(1f)
                    },
                    contentColor = CinematicTokens.DarkTextSecondary,
                )
            }
        }
    }
}

fun Float.toFixed(precision: Int = 1): Float {
    val factor = 10.0f.pow(precision)
    return (this * factor).roundToInt() / factor
}
