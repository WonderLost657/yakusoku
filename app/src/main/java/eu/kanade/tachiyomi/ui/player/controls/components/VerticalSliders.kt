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

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeMute
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.BrightnessHigh
import androidx.compose.material.icons.filled.BrightnessLow
import androidx.compose.material.icons.filled.BrightnessMedium
import androidx.compose.material.icons.filled.ModeNight
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.theme.CinematicTokens
import java.text.NumberFormat
import kotlin.math.roundToInt

private fun percentage(value: Float, range: ClosedFloatingPointRange<Float>): Float {
    return ((value - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f)
}

private fun percentage(value: Int, range: ClosedRange<Int>): Float {
    return ((value - range.start).toFloat() / (range.endInclusive - range.start)).coerceIn(0f, 1f)
}

@Composable
fun VerticalSlider(
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
    fillColor: Color = CinematicTokens.DarkAccentGold,
    overflowValue: Float? = null,
    overflowRange: ClosedFloatingPointRange<Float>? = null,
) {
    require(range.contains(value)) { "Value must be within the provided range" }
    VerticalSliderInternal(
        percentage = percentage(value, range),
        fillColor = fillColor,
        overflowPercentage = overflowValue?.let { ov -> overflowRange?.let { or -> percentage(ov, or) } },
        modifier = modifier,
    )
}

@Composable
fun VerticalSlider(
    value: Int,
    range: ClosedRange<Int>,
    modifier: Modifier = Modifier,
    fillColor: Color = CinematicTokens.DarkAccentGold,
    overflowValue: Int? = null,
    overflowRange: ClosedRange<Int>? = null,
) {
    require(range.contains(value)) { "Value must be within the provided range" }
    VerticalSliderInternal(
        percentage = percentage(value, range),
        fillColor = fillColor,
        overflowPercentage = overflowValue?.let { ov -> overflowRange?.let { or -> percentage(ov, or) } },
        modifier = modifier,
    )
}

@Composable
private fun VerticalSliderInternal(
    percentage: Float,
    fillColor: Color,
    modifier: Modifier = Modifier,
    overflowPercentage: Float? = null,
) {
    Box(
        modifier = modifier
            .width(6.dp)
            .height(112.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(CinematicTokens.DarkSurfaceContainerHighest.copy(alpha = 0.6f)),
        contentAlignment = Alignment.BottomCenter,
    ) {
        val targetHeight by animateFloatAsState(percentage, label = "vsliderheight")
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(targetHeight)
                .clip(RoundedCornerShape(3.dp))
                .background(fillColor),
        )
        if (overflowPercentage != null) {
            val overflowHeight by animateFloatAsState(
                targetValue = overflowPercentage,
                label = "vslideroverflowheight",
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(overflowHeight)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color(0xFFE53935)),
            )
        }
    }
}

@Composable
fun BrightnessSlider(
    brightness: Float,
    positiveRange: ClosedFloatingPointRange<Float>,
    negativeRange: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.shadow(elevation = 16.dp, shape = RoundedCornerShape(16.dp)),
        shape = RoundedCornerShape(16.dp),
        color = CinematicTokens.DarkCanvas.copy(alpha = 0.85f),
        border = BorderStroke(1.dp, CinematicTokens.DarkDivider),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = when (percentage(brightness, positiveRange)) {
                    in -1f..0f -> Icons.Default.ModeNight
                    in 0f..0.3f -> Icons.Default.BrightnessLow
                    in 0.3f..0.6f -> Icons.Default.BrightnessMedium
                    in 0.6f..1f -> Icons.Default.BrightnessHigh
                    else -> Icons.Default.BrightnessMedium
                },
                contentDescription = null,
                tint = CinematicTokens.DarkAccentGold,
                modifier = Modifier.size(20.dp),
            )
            VerticalSlider(
                value = brightness.coerceIn(0f, 1f),
                range = positiveRange,
                fillColor = CinematicTokens.DarkAccentGold,
                overflowRange = negativeRange,
                overflowValue = (-brightness).coerceIn(0f..0.75f),
            )
            Text(
                text = "${(brightness * 100).toInt()}%",
                style = CinematicTokens.LabelTagStyle.copy(
                    fontWeight = FontWeight.Bold,
                    color = CinematicTokens.DarkTextSecondary,
                ),
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
fun VolumeSlider(
    volume: Int,
    mpvVolume: Int,
    range: ClosedRange<Int>,
    boostRange: ClosedRange<Int>?,
    modifier: Modifier = Modifier,
    displayAsPercentage: Boolean = false,
) {
    val percentage = (percentage(volume, range) * 100).roundToInt()
    val boostVolume = mpvVolume - 100
    val (deviceVolumeString, boostVolumeString) = getVolumeSliderText(
        volume,
        boostVolume,
        percentage,
        displayAsPercentage,
    )

    Surface(
        modifier = modifier.shadow(elevation = 16.dp, shape = RoundedCornerShape(16.dp)),
        shape = RoundedCornerShape(16.dp),
        color = CinematicTokens.DarkCanvas.copy(alpha = 0.85f),
        border = BorderStroke(1.dp, CinematicTokens.DarkDivider),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = when (percentage) {
                    0 -> Icons.AutoMirrored.Default.VolumeOff
                    in 0..30 -> Icons.AutoMirrored.Default.VolumeMute
                    in 30..60 -> Icons.AutoMirrored.Default.VolumeDown
                    in 60..100 -> Icons.AutoMirrored.Default.VolumeUp
                    else -> Icons.AutoMirrored.Default.VolumeOff
                },
                contentDescription = null,
                tint = CinematicTokens.DarkAccentGold,
                modifier = Modifier.size(20.dp),
            )
            Box {
                VerticalSlider(
                    value = if (displayAsPercentage) percentage else volume,
                    range = if (displayAsPercentage) 0..100 else range,
                    fillColor = CinematicTokens.DarkAccentGold,
                    overflowValue = boostVolume,
                    overflowRange = boostRange,
                )

                if (boostVolumeString.isNotBlank()) {
                    Text(
                        text = boostVolumeString,
                        style = CinematicTokens.LabelTagStyle.copy(
                            color = Color(0xFFE53935),
                            fontWeight = FontWeight.Bold,
                            shadow = Shadow(
                                color = Color.Black,
                                offset = Offset(1f, 1f),
                                blurRadius = 4f,
                            ),
                        ),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(vertical = 2.dp),
                    )
                }
            }
            Text(
                text = deviceVolumeString,
                style = CinematicTokens.LabelTagStyle.copy(
                    fontWeight = FontWeight.Bold,
                    color = CinematicTokens.DarkTextSecondary,
                ),
                textAlign = TextAlign.Center,
            )
        }
    }
}

val getVolumeSliderText: @Composable (Int, Int, Int, Boolean) -> Pair<String, String> =
    { volume, boostVolume, percentageInt, displayAsPercentage ->
        val percentFormat = remember { NumberFormat.getPercentInstance() }
        val integerFormat = remember { NumberFormat.getIntegerInstance() }
        val percentage = percentageInt / 100f

        val deviceVolumeString = if (displayAsPercentage) {
            percentFormat.format(percentage)
        } else {
            "$percentageInt%"
        }

        val boostVolumeString = when (boostVolume) {
            0 -> ""
            in 0..1000 -> "+${integerFormat.format(boostVolume)}"
            in -100..-1 -> "-${integerFormat.format(-boostVolume)}"
            else -> integerFormat.format(boostVolume)
        }

        Pair(deviceVolumeString, boostVolumeString)
    }
