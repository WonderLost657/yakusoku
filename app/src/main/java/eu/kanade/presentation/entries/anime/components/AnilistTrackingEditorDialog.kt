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

package eu.kanade.presentation.entries.anime.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.presentation.components.AdaptiveSheet
import eu.kanade.presentation.components.TabbedDialogPaddings
import eu.kanade.presentation.theme.CinematicCircularProgressIndicator
import eu.kanade.presentation.theme.CinematicFilterChip
import eu.kanade.presentation.theme.CinematicPrimaryButton
import eu.kanade.presentation.theme.CinematicSecondaryButton
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.tachiyomi.data.track.anilist.Anilist
import eu.kanade.tachiyomi.ui.entries.anime.AnimeScreenModel
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.secondaryItemAlpha

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AnilistTrackingEditorDialog(
    dialog: AnimeScreenModel.Dialog.EditAnilistTracking,
    onDismissRequest: () -> Unit,
    onSave: (status: Long, progress: Double, score: Double) -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedStatus by remember(dialog.status) { mutableLongStateOf(dialog.status) }
    var progressVal by remember(dialog.progress) { mutableDoubleStateOf(dialog.progress) }
    var progressText by remember(dialog.progress) { mutableStateOf(dialog.progress.toInt().toString()) }
    var scoreVal by remember(dialog.score) { mutableDoubleStateOf(dialog.score) }
    var scoreText by remember(dialog.score) {
        mutableStateOf(if (dialog.score > 0) dialog.score.toInt().toString() else "0")
    }

    val statuses = remember {
        listOf(
            Anilist.WATCHING to "Watching",
            Anilist.PLAN_TO_WATCH to "Planning",
            Anilist.COMPLETED to "Completed",
            Anilist.ON_HOLD to "Paused",
            Anilist.DROPPED to "Dropped",
            Anilist.REWATCHING to "Repeating",
        )
    }

    AdaptiveSheet(
        modifier = modifier,
        onDismissRequest = {
            if (!dialog.isSaving) onDismissRequest()
        },
    ) {
        Column(
            modifier = Modifier
                .padding(
                    vertical = TabbedDialogPaddings.Vertical,
                    horizontal = TabbedDialogPaddings.Horizontal,
                )
                .fillMaxWidth(),
        ) {
            Text(
                text = if (dialog.isTracked) "Edit AniList Tracking" else "Add to AniList",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )

            Spacer(Modifier.height(4.dp))

            Text(
                text = dialog.anime.title,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.secondaryItemAlpha(),
            )

            Spacer(Modifier.height(16.dp))

            // Status Section
            Text(
                text = "Status",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(8.dp))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                statuses.forEach { (statusId, statusLabel) ->
                    CinematicFilterChip(
                        selected = selectedStatus == statusId,
                        onClick = {
                            if (!dialog.isSaving) {
                                selectedStatus = statusId
                                if (statusId == Anilist.COMPLETED && dialog.totalEpisodes > 0) {
                                    progressVal = dialog.totalEpisodes.toDouble()
                                    progressText = dialog.totalEpisodes.toString()
                                }
                            }
                        },
                        label = statusLabel,
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            // Episode Progress Section
            Text(
                text = buildString {
                    append("Episode Progress")
                    if (dialog.totalEpisodes > 0) {
                        append(" (Total: ${dialog.totalEpisodes})")
                    }
                },
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                IconButton(
                    onClick = {
                        val current = progressVal.toInt()
                        if (current > 0) {
                            val newProgress = (current - 1).coerceAtLeast(0)
                            progressVal = newProgress.toDouble()
                            progressText = newProgress.toString()
                        }
                    },
                    enabled = !dialog.isSaving && progressVal > 0,
                ) {
                    Icon(Icons.Default.Remove, contentDescription = "Decrease episode")
                }

                OutlinedTextField(
                    value = progressText,
                    onValueChange = { input ->
                        val filtered = input.filter { it.isDigit() }
                        progressText = filtered
                        val parsed = filtered.toDoubleOrNull() ?: 0.0
                        progressVal = parsed
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    enabled = !dialog.isSaving,
                    label = { Text("Episode") },
                )

                IconButton(
                    onClick = {
                        val current = progressVal.toInt()
                        val maxEp = dialog.totalEpisodes
                        if (maxEp <= 0 || current < maxEp) {
                            val newProgress = current + 1
                            progressVal = newProgress.toDouble()
                            progressText = newProgress.toString()
                        }
                    },
                    enabled = !dialog.isSaving && (dialog.totalEpisodes <= 0 || progressVal < dialog.totalEpisodes),
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Increase episode")
                }
            }

            Spacer(Modifier.height(16.dp))

            // Score Section
            Text(
                text = "Score (0 - 100)",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                IconButton(
                    onClick = {
                        val current = scoreVal.toInt()
                        if (current > 0) {
                            val newScore = (current - 5).coerceAtLeast(0)
                            scoreVal = newScore.toDouble()
                            scoreText = newScore.toString()
                        }
                    },
                    enabled = !dialog.isSaving && scoreVal > 0,
                ) {
                    Icon(Icons.Default.Remove, contentDescription = "Decrease score")
                }

                OutlinedTextField(
                    value = scoreText,
                    onValueChange = { input ->
                        val filtered = input.filter { it.isDigit() }
                        scoreText = filtered
                        val parsed = filtered.toDoubleOrNull() ?: 0.0
                        scoreVal = parsed
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    enabled = !dialog.isSaving,
                    label = { Text("Score") },
                )

                IconButton(
                    onClick = {
                        val current = scoreVal.toInt()
                        if (current < 100) {
                            val newScore = (current + 5).coerceAtMost(100)
                            scoreVal = newScore.toDouble()
                            scoreText = newScore.toString()
                        }
                    },
                    enabled = !dialog.isSaving && scoreVal < 100,
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Increase score")
                }
            }

            // Error display
            if (dialog.errorMessage != null) {
                Spacer(Modifier.height(12.dp))
                Text(
                    text = dialog.errorMessage,
                    style = CinematicTokens.BodySmallStyle,
                    color = CinematicTokens.Error,
                )
            }

            Spacer(Modifier.height(20.dp))

            // Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CinematicSecondaryButton(
                    text = stringResource(MR.strings.action_cancel),
                    onClick = onDismissRequest,
                    modifier = Modifier.weight(1f),
                    enabled = !dialog.isSaving,
                )

                if (dialog.isSaving) {
                    Button(
                        onClick = {},
                        modifier = Modifier.weight(1f),
                        enabled = false,
                        shape = CinematicTokens.ShapeMedium,
                        colors = ButtonDefaults.buttonColors(
                            disabledContainerColor = CinematicTokens.PrimaryCoral.copy(alpha = 0.6f),
                            disabledContentColor = CinematicTokens.Background,
                        ),
                    ) {
                        CinematicCircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = CinematicTokens.Background,
                        )
                    }
                } else {
                    CinematicPrimaryButton(
                        text = if (dialog.isTracked) "Save" else "Add",
                        onClick = {
                            val parsedProgress = progressText.toDoubleOrNull() ?: progressVal
                            val parsedScore = scoreText.toDoubleOrNull() ?: scoreVal
                            onSave(selectedStatus, parsedProgress, parsedScore)
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}
