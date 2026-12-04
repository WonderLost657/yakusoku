/*
 * Copyright 2026 Yakusoku Contributors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package eu.kanade.tachiyomi.ui.player.controls.components.dialogs

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import eu.kanade.presentation.theme.CinematicTag
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.tachiyomi.ui.player.StreamGroup
import eu.kanade.tachiyomi.ui.player.StreamSelector
import eu.kanade.tachiyomi.ui.player.StreamSelectorState
import eu.kanade.tachiyomi.ui.player.StreamSelectorUiState
import eu.kanade.tachiyomi.ui.player.StreamVariant
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.i18n.stringResource

/**
 * Pre-playback stream selector.
 *
 * Shows every variant the extension resolved, grouped by the labels the
 * extension already provided, and only starts playback once the user confirms.
 */
@Composable
fun StreamSelectorDialog(
    state: StreamSelectorUiState,
    onSelect: (Int) -> Unit,
    onConfirm: () -> Unit,
    onRetry: () -> Unit,
    onDismissRequest: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnClickOutside = false,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.55f)),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                modifier = Modifier
                    .padding(24.dp)
                    .widthIn(max = 460.dp)
                    .fillMaxWidth()
                    .heightIn(max = 560.dp),
                shape = RoundedCornerShape(24.dp),
                color = CinematicTokens.GlassElevated,
                border = BorderStroke(1.dp, CinematicTokens.glassElevatedBorder()),
            ) {
                Column(Modifier.padding(20.dp)) {
                    Text(
                        text = stringResource(AYMR.strings.stream_selector_title),
                        style = CinematicTokens.SectionHeadingStyle,
                        color = CinematicTokens.TextPrimary,
                    )
                    Spacer(Modifier.size(12.dp))

                    when (state) {
                        StreamSelectorUiState.Resolving -> ResolvingContent()
                        is StreamSelectorUiState.Failed -> FailedContent(
                            message = state.message,
                            onRetry = onRetry,
                            onDismissRequest = onDismissRequest,
                        )
                        is StreamSelectorUiState.Ready -> ReadyContent(
                            state = state.state,
                            onSelect = onSelect,
                            onConfirm = onConfirm,
                            onDismissRequest = onDismissRequest,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ResolvingContent() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(22.dp),
            strokeWidth = 2.dp,
            color = CinematicTokens.PrimaryCoral,
        )
        Text(
            text = stringResource(AYMR.strings.stream_selector_resolving),
            color = CinematicTokens.TextSecondary,
        )
    }
}

@Composable
private fun FailedContent(
    message: String?,
    onRetry: () -> Unit,
    onDismissRequest: () -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Text(
            text = message?.takeIf { it.isNotBlank() }
                ?.let { stringResource(AYMR.strings.stream_selector_failed, it) }
                ?: stringResource(AYMR.strings.stream_selector_empty),
            color = CinematicTokens.TextSecondary,
            modifier = Modifier.padding(vertical = 12.dp),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            TextButton(onClick = onDismissRequest) {
                Text(stringResource(AYMR.strings.stream_selector_cancel), color = CinematicTokens.TextSecondary)
            }
            TextButton(onClick = onRetry) {
                Text(stringResource(AYMR.strings.stream_selector_retry), color = CinematicTokens.PrimaryCoral)
            }
        }
    }
}

@Composable
private fun ColumnScope.ReadyContent(
    state: StreamSelectorState,
    onSelect: (Int) -> Unit,
    onConfirm: () -> Unit,
    onDismissRequest: () -> Unit,
) {
    val indexed = state.variants.withIndex()
        .sortedWith(
            compareBy({ StreamSelector.groupPriority(it.value.group) }, { it.index }),
        )
        .groupBy { it.value.group }
        .toList()
        .sortedBy { (group, _) -> StreamSelector.groupPriority(group) }

    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f, fill = false),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        indexed.forEach { (group, entries) ->
            item(key = "header-${group.name}") {
                Text(
                    text = groupLabel(group),
                    style = CinematicTokens.AnimeTitleSmallStyle,
                    color = CinematicTokens.TextMuted,
                    modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                )
            }
            items(
                items = entries,
                key = { "variant-${it.index}" },
            ) { entry ->
                VariantRow(
                    variant = entry.value,
                    selected = entry.index == state.selectedIndex,
                    recommended = entry.index == state.recommendedIndex,
                    onClick = { onSelect(entry.index) },
                )
            }
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(onClick = onDismissRequest) {
            Text(stringResource(AYMR.strings.stream_selector_cancel), color = CinematicTokens.TextSecondary)
        }
        Spacer(Modifier.size(8.dp))
        Button(
            onClick = onConfirm,
            colors = ButtonDefaults.buttonColors(
                containerColor = CinematicTokens.PrimaryCoral,
                contentColor = CinematicTokens.OnPrimaryCoral,
            ),
        ) {
            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.size(6.dp))
            Text(stringResource(AYMR.strings.stream_selector_play))
        }
    }
}

@Composable
private fun VariantRow(
    variant: StreamVariant,
    selected: Boolean,
    recommended: Boolean,
    onClick: () -> Unit,
) {
    val background = if (selected) {
        CinematicTokens.PrimaryCoral.copy(alpha = 0.18f)
    } else {
        CinematicTokens.SurfaceContainer.copy(alpha = 0.5f)
    }
    val border = if (selected) {
        BorderStroke(1.dp, CinematicTokens.PrimaryCoral)
    } else {
        BorderStroke(1.dp, Color.Transparent)
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = background,
        border = border,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = variant.video.videoTitle,
                    style = CinematicTokens.AnimeTitleSmallStyle,
                    color = CinematicTokens.TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val meta = variantMeta(variant)
                if (meta.isNotEmpty()) {
                    Text(
                        text = meta,
                        style = CinematicTokens.LabelTagStyle,
                        color = CinematicTokens.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (recommended) {
                Spacer(Modifier.size(8.dp))
                CinematicTag(
                    text = stringResource(AYMR.strings.stream_selector_recommended),
                    backgroundColor = CinematicTokens.CoralContainer,
                    textColor = CinematicTokens.TextPrimary,
                )
            }
        }
    }
}

@Composable
private fun groupLabel(group: StreamGroup): String = when (group) {
    StreamGroup.EnglishDub -> stringResource(AYMR.strings.stream_selector_group_english_dub)
    StreamGroup.JapaneseSub -> stringResource(AYMR.strings.stream_selector_group_japanese_sub)
    StreamGroup.OtherLanguage -> stringResource(AYMR.strings.stream_selector_group_other)
    StreamGroup.Unclassified -> stringResource(AYMR.strings.stream_selector_group_unclassified)
}

private fun variantMeta(variant: StreamVariant): String {
    val quality = variant.resolutionHeight?.let { "${it}p" }
    return listOfNotNull(variant.hosterName.takeIf { it.isNotBlank() }, quality)
        .distinct()
        .joinToString(" • ")
}
