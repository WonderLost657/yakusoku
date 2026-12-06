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
import androidx.compose.foundation.border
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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import eu.kanade.presentation.theme.CinematicCircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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
    episodeSubtitle: String? = null,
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
                .background(CinematicTokens.Canvas.copy(alpha = 0.80f)),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                modifier = Modifier
                    .padding(20.dp)
                    .widthIn(max = 460.dp)
                    .fillMaxWidth()
                    .heightIn(max = 580.dp),
                shape = RoundedCornerShape(12.dp),
                color = CinematicTokens.Surface,
                border = BorderStroke(1.dp, CinematicTokens.Divider),
                shadowElevation = 0.dp,
            ) {
                Column {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 16.dp),
                    ) {
                        if (state is StreamSelectorUiState.Failed) {
                            Row(
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.WarningAmber,
                                    contentDescription = null,
                                    tint = CinematicTokens.AccentGold,
                                    modifier = Modifier.padding(top = 2.dp).size(22.dp),
                                )
                                Text(
                                    text = stringResource(
                                        if (state.message.isNullOrBlank()) AYMR.strings.stream_selector_empty
                                        else AYMR.strings.player_unable_to_play,
                                    ),
                                    style = MaterialTheme.typography.headlineSmall.copy(
                                        color = CinematicTokens.TextPrimary,
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                )
                            }
                        } else {
                            Text(
                                text = stringResource(AYMR.strings.stream_selector_title),
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    color = CinematicTokens.TextPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                            )
                            if (!episodeSubtitle.isNullOrBlank()) {
                                Text(
                                    text = episodeSubtitle,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = CinematicTokens.TextSecondary,
                                        fontFeatureSettings = "tnum",
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(top = 4.dp),
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = CinematicTokens.Divider)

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
            .padding(horizontal = 20.dp, vertical = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        CinematicCircularProgressIndicator(
            modifier = Modifier.size(22.dp),
            strokeWidth = 2.dp,
            color = CinematicTokens.AccentGold,
        )
        Text(
            text = stringResource(AYMR.strings.stream_selector_resolving),
            style = MaterialTheme.typography.bodyMedium.copy(color = CinematicTokens.TextPrimary),
        )
    }
}

@Composable
private fun FailedContent(
    message: String?,
    onRetry: () -> Unit,
    onDismissRequest: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(20.dp),
    ) {
        Text(
            text = message?.takeIf { it.isNotBlank() }
                ?.let { stringResource(AYMR.strings.stream_selector_failed, it) }
                ?: stringResource(AYMR.strings.stream_selector_empty),
            style = MaterialTheme.typography.bodyMedium.copy(color = CinematicTokens.TextSecondary),
            modifier = Modifier.padding(bottom = 20.dp),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onDismissRequest) {
                Text(
                    stringResource(AYMR.strings.stream_selector_cancel),
                    color = CinematicTokens.TextSecondary,
                )
            }
            eu.kanade.presentation.theme.CinematicPrimaryButton(
                text = stringResource(AYMR.strings.stream_selector_retry),
                onClick = onRetry,
            )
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
            .selectableGroup()
            .weight(1f, fill = false),
    ) {
        indexed.forEachIndexed { groupIdx, (group, entries) ->
            if (groupIdx > 0) {
                item(key = "div-${group.name}") {
                    HorizontalDivider(color = CinematicTokens.Divider)
                }
            }
            item(key = "header-${group.name}") {
                Text(
                    text = groupLabel(group),
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = CinematicTokens.TextSecondary,
                        fontWeight = FontWeight.Medium,
                    ),
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 4.dp),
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

    HorizontalDivider(color = CinematicTokens.Divider)
    Text(
        text = "Confirmed choice is remembered for this episode and source.",
        style = MaterialTheme.typography.bodySmall.copy(color = CinematicTokens.TextSecondary),
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, bottom = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(onClick = onDismissRequest) {
            Text(
                stringResource(AYMR.strings.stream_selector_cancel),
                color = CinematicTokens.TextSecondary,
            )
        }
        eu.kanade.presentation.theme.CinematicPrimaryButton(
            text = stringResource(AYMR.strings.stream_selector_play),
            onClick = onConfirm,
            enabled = state.selectedIndex in state.variants.indices,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun VariantRow(
    variant: StreamVariant,
    selected: Boolean,
    recommended: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .heightIn(min = 52.dp)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = variant.video.videoTitle,
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = CinematicTokens.TextPrimary,
                    fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                    fontFeatureSettings = "tnum",
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (recommended || variantMeta(variant).isNotEmpty()) {
                val metaText = listOfNotNull(
                    stringResource(AYMR.strings.stream_selector_recommended).takeIf { recommended },
                    variantMeta(variant).takeIf { it.isNotEmpty() },
                ).joinToString(" · ")
                Text(
                    text = metaText,
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = if (recommended) CinematicTokens.AccentGold else CinematicTokens.TextSecondary,
                        fontFeatureSettings = "tnum",
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .border(
                    width = if (selected) 2.dp else 1.dp,
                    color = if (selected) CinematicTokens.AccentGold else CinematicTokens.Divider,
                    shape = CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(CinematicTokens.AccentGold),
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
