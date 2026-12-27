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

package eu.kanade.tachiyomi.ui.player.controls.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.vivvvek.seeker.Seeker
import dev.vivvvek.seeker.SeekerDefaults
import dev.vivvvek.seeker.Segment
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.tachiyomi.animesource.model.ChapterType
import eu.kanade.tachiyomi.ui.player.controls.LocalPlayerButtonsClickEvent
import `is`.xyz.mpv.Utils
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

@Immutable
data class IndexedSegment(
    val name: String,
    val start: Float,
    val color: Color = Color.Unspecified,
    val index: Int = 0,
    val chapterType: ChapterType = ChapterType.Other,
) {
    companion object {
        val Unspecified = IndexedSegment(name = "", start = 0f)
    }

    fun toSegment(): Segment = Segment(name, start, color)
}

@Composable
fun SeekbarWithTimers(
    playerPosition: Float,
    seekPosition: Float,
    isGestureSeeking: Boolean,
    duration: Float,
    readAheadValue: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: (Float) -> Unit,
    timersInverted: Pair<Boolean, Boolean>,
    durationTimerOnClick: () -> Unit,
    chapters: ImmutableList<Segment>,
    modifier: Modifier = Modifier,
    inlineTimers: Boolean = false,
) {
    var dragPosition by remember { mutableStateOf<Float?>(null) }
    val position = if (isGestureSeeking) seekPosition else dragPosition ?: playerPosition

    val length = duration.takeIf { it.isFinite() && it > 0f } ?: 0f
    val elapsed = (position.takeIf { it.isFinite() } ?: 0f).coerceIn(0f, length)
    val markers = remember(chapters, length) { timelineSegments(chapters, length) }
    val clickEvent = LocalPlayerButtonsClickEvent.current
    val timeline: @Composable () -> Unit = {
        if (length > 0f) {
            Seeker(
                value = elapsed,
                range = 0f..length,
                onValueChange = {
                    dragPosition = it
                    onValueChange(it)
                },
                onValueChangeFinished = {
                    dragPosition?.let {
                        dragPosition = null
                        onValueChangeFinished(it)
                    }
                },
                readAheadValue = readAheadValue.takeIf(Float::isFinite)?.coerceIn(0f, length) ?: 0f,
                segments = markers,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                colors = SeekerDefaults.seekerColors(
                    progressColor = CinematicTokens.DarkAccentGold,
                    thumbColor = CinematicTokens.DarkTextPrimary,
                    trackColor = Color.White.copy(alpha = 0.24f),
                    readAheadColor = Color.White.copy(alpha = 0.45f),
                ),
            )
        } else {
            androidx.compose.material3.HorizontalDivider(
                modifier = Modifier.fillMaxWidth(),
                color = Color.White.copy(alpha = 0.26f),
            )
        }
    }
    val elapsedTimer: @Composable () -> Unit = {
        VideoTimer(elapsed.takeIf { length > 0f }, timersInverted.first)
    }
    val totalTimer: @Composable () -> Unit = {
        VideoTimer(
            value = (if (timersInverted.second) elapsed - length else length).takeIf { length > 0f },
            isInverted = timersInverted.second,
            onClick = {
                clickEvent()
                durationTimerOnClick()
            },
        )
    }
    if (inlineTimers) {
        Row(
            modifier = modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            elapsedTimer()
            Box(Modifier.weight(1f)) { timeline() }
            totalTimer()
        }
    } else {
        Column(modifier = modifier.fillMaxWidth()) {
            timeline()
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                elapsedTimer()
                totalTimer()
            }
        }
    }
}

internal fun timelineSegments(chapters: List<Segment>, duration: Float): List<Segment> {
    val valid = chapters.filter { it.start in 0f..duration }.sortedBy { it.start }
    return if (valid.isNotEmpty() && valid.first().start != 0f) {
        listOf(Segment("", 0f)) + valid
    } else {
        valid
    }
}

@Composable
private fun VideoTimer(value: Float?, isInverted: Boolean, onClick: (() -> Unit)? = null) {
    val style = CinematicTokens.LabelMediumStyle.copy(
        color = CinematicTokens.DarkTextPrimary,
        fontWeight = FontWeight.SemiBold,
        fontFeatureSettings = "tnum",
    )
    val text = value?.let { Utils.prettyTime(it.toInt(), isInverted) } ?: "—"
    if (onClick == null) {
        Text(text, style = style)
    } else {
        androidx.compose.foundation.layout.Box(
            modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).clickable(
                role = androidx.compose.ui.semantics.Role.Button,
                onClickLabel = tachiyomi.presentation.core.i18n.stringResource(
                    tachiyomi.i18n.aniyomi.AYMR.strings.player_toggle_duration_display,
                ),
                onClick = onClick,
            ),
            contentAlignment = Alignment.CenterEnd,
        ) {
            Text(text, style = style)
        }
    }
}

@Preview
@Composable
private fun PreviewSeekBar() {
    SeekbarWithTimers(
        5f,
        5f,
        false,
        20f,
        4f,
        {},
        {},
        Pair(false, true),
        {},
        persistentListOf(),
    )
}
