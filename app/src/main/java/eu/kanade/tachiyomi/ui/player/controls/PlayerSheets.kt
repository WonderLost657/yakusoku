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

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.vivvvek.seeker.Segment
import eu.kanade.presentation.player.components.LocalPlayerSheetTabs
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.tachiyomi.ui.player.ArtType
import eu.kanade.tachiyomi.ui.player.Decoder
import eu.kanade.tachiyomi.ui.player.Panels
import eu.kanade.tachiyomi.ui.player.PlayerViewModel.VideoTrack
import eu.kanade.tachiyomi.ui.player.Sheets
import eu.kanade.tachiyomi.ui.player.controls.components.sheets.AudioTracksSheet
import eu.kanade.tachiyomi.ui.player.controls.components.sheets.ChaptersSheet
import eu.kanade.tachiyomi.ui.player.controls.components.sheets.HosterState
import eu.kanade.tachiyomi.ui.player.controls.components.sheets.MoreSheet
import eu.kanade.tachiyomi.ui.player.controls.components.sheets.PlaybackSpeedSheet
import eu.kanade.tachiyomi.ui.player.controls.components.sheets.QualitySheet
import eu.kanade.tachiyomi.ui.player.controls.components.sheets.ScreenshotSheet
import eu.kanade.tachiyomi.ui.player.controls.components.sheets.SubtitlesSheet
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import tachiyomi.domain.custombuttons.model.CustomButton
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.i18n.stringResource
import java.io.InputStream

@Composable
fun PlayerSheets(
    sheetShown: Sheets,

    // subtitles sheet
    subtitles: ImmutableList<VideoTrack>,
    selectedSubtitles: ImmutableList<Int>,
    onAddSubtitle: (Uri) -> Unit,
    onSelectSubtitle: (Int) -> Unit,

    // audio sheet
    audioTracks: ImmutableList<VideoTrack>,
    selectedAudio: Int,
    onAddAudio: (Uri) -> Unit,
    onSelectAudio: (Int) -> Unit,

    // video sheet
    isLoadingHosters: Boolean,
    hosterState: List<HosterState>,
    expandedState: List<Boolean>,
    selectedVideoIndex: Pair<Int, Int>,
    onClickHoster: (Int) -> Unit,
    onClickVideo: (Int, Int) -> Unit,
    displayHosters: Pair<Boolean, Boolean>,

    // chapters sheet
    chapter: Segment?,
    chapters: ImmutableList<Segment>,
    onSeekToChapter: (Int) -> Unit,

    // Decoders sheet
    decoder: Decoder,
    onUpdateDecoder: (Decoder) -> Unit,

    // Speed sheet
    speed: Float,
    onSpeedChange: (Float) -> Unit,

    // More sheet
    sleepTimerTimeRemaining: Int,
    onStartSleepTimer: (Int) -> Unit,
    buttons: ImmutableList<CustomButton>,

    // Screenshot sheet
    isLocalSource: Boolean,
    showSubtitles: Boolean,
    onToggleShowSubtitles: (Boolean) -> Unit,
    cachePath: String,
    onSetAsArt: (ArtType, (() -> InputStream)) -> Unit,
    onShare: (() -> InputStream) -> Unit,
    onSave: (() -> InputStream) -> Unit,
    takeScreenshot: (String, Boolean) -> InputStream?,
    onDismissScreenshot: () -> Unit,

    onOpenPanel: (Panels) -> Unit,
    onDismissRequest: () -> Unit,
    dismissSheet: Boolean,
    onSwitchSheet: ((Sheets) -> Unit)? = null,
) {
    val isTrackSettingsSheet = sheetShown == Sheets.QualityTracks ||
        sheetShown == Sheets.AudioTracks ||
        sheetShown == Sheets.SubtitleTracks ||
        sheetShown == Sheets.PlaybackSpeed
    val sheetTabsComposable: (@Composable () -> Unit)? = if (isTrackSettingsSheet && onSwitchSheet != null) {
        {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .selectableGroup()
                    .padding(horizontal = 8.dp),
            ) {
                listOf(
                    Sheets.QualityTracks to AYMR.strings.player_quality_tab,
                    Sheets.AudioTracks to AYMR.strings.pref_player_audio,
                    Sheets.SubtitleTracks to AYMR.strings.pref_player_subtitle,
                    Sheets.PlaybackSpeed to AYMR.strings.player_sheets_speed_slider_label,
                ).forEach { (tabSheet, label) ->
                    val active = sheetShown == tabSheet
                    Column(
                        modifier = Modifier
                            .selectable(selected = active, role = Role.Tab) { onSwitchSheet(tabSheet) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier.heightIn(min = 48.dp).padding(horizontal = 12.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(label),
                                style = CinematicTokens.LabelLargeStyle.copy(
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (active) {
                                        CinematicTokens.DarkAccentGold
                                    } else {
                                        CinematicTokens.DarkTextSecondary
                                    },
                                ),
                                maxLines = 1,
                            )
                        }
                        HorizontalDivider(
                            thickness = 2.dp,
                            color = if (active) CinematicTokens.DarkAccentGold else Color.Transparent,
                        )
                    }
                }
            }
        }
    } else {
        null
    }
    CompositionLocalProvider(LocalPlayerSheetTabs provides sheetTabsComposable) {
        when (sheetShown) {
            Sheets.None -> {}
            Sheets.SubtitleTracks -> {
                val subtitlesPicker = rememberLauncherForActivityResult(
                    ActivityResultContracts.OpenDocument(),
                ) {
                    if (it == null) return@rememberLauncherForActivityResult
                    onAddSubtitle(it)
                }
                SubtitlesSheet(
                    tracks = subtitles.toImmutableList(),
                    selectedTracks = selectedSubtitles,
                    onSelect = onSelectSubtitle,
                    onAddSubtitle = { subtitlesPicker.launch(arrayOf("*/*")) },
                    onOpenSubtitleSettings = { onOpenPanel(Panels.SubtitleSettings) },
                    onOpenSubtitleDelay = { onOpenPanel(Panels.SubtitleDelay) },
                    onDismissRequest = onDismissRequest,
                )
            }

            Sheets.AudioTracks -> {
                val audioPicker = rememberLauncherForActivityResult(
                    ActivityResultContracts.OpenDocument(),
                ) {
                    if (it == null) return@rememberLauncherForActivityResult
                    onAddAudio(it)
                }
                AudioTracksSheet(
                    tracks = audioTracks,
                    selectedId = selectedAudio,
                    onSelect = onSelectAudio,
                    onAddAudioTrack = { audioPicker.launch(arrayOf("*/*")) },
                    onOpenDelayPanel = { onOpenPanel(Panels.AudioDelay) },
                    onDismissRequest = onDismissRequest,
                )
            }

            Sheets.QualityTracks -> {
                QualitySheet(
                    isLoadingHosters = isLoadingHosters,
                    hosterState = hosterState,
                    expandedState = expandedState,
                    selectedVideoIndex = selectedVideoIndex,
                    onClickHoster = onClickHoster,
                    onClickVideo = onClickVideo,
                    displayHosters = displayHosters,
                    onDismissRequest = onDismissRequest,
                    dismissSheet = dismissSheet,
                )
            }

            Sheets.Chapters -> {
                if (chapter == null) return@CompositionLocalProvider
                ChaptersSheet(
                    chapters = chapters,
                    currentChapter = chapter,
                    onClick = { onSeekToChapter(chapters.indexOf(it)) },
                    onDismissRequest = onDismissRequest,
                    dismissSheet = dismissSheet,
                )
            }

            Sheets.More -> {
                MoreSheet(
                    selectedDecoder = decoder,
                    onSelectDecoder = onUpdateDecoder,
                    remainingTime = sleepTimerTimeRemaining,
                    onStartTimer = onStartSleepTimer,
                    onDismissRequest = onDismissRequest,
                    onEnterFiltersPanel = { onOpenPanel(Panels.VideoFilters) },
                    customButtons = buttons,
                )
            }

            Sheets.PlaybackSpeed -> {
                PlaybackSpeedSheet(
                    speed,
                    onSpeedChange = onSpeedChange,
                    onDismissRequest = onDismissRequest,
                )
            }

            Sheets.Screenshot -> {
                ScreenshotSheet(
                    isLocalSource = isLocalSource,
                    hasSubTracks = subtitles.isNotEmpty(),
                    showSubtitles = showSubtitles,
                    onToggleShowSubtitles = onToggleShowSubtitles,
                    cachePath = cachePath,
                    onSetAsArt = onSetAsArt,
                    onShare = onShare,
                    onSave = onSave,
                    takeScreenshot = takeScreenshot,
                    onDismissRequest = onDismissScreenshot,
                )
            }
        }
    }
}
