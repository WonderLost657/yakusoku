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

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import eu.kanade.presentation.theme.cinematicPressFeedback
import eu.kanade.presentation.theme.cinematicMotionEnabled
import androidx.compose.animation.core.snap
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kanade.tachiyomi.ui.entries.anime.model.AnimeSeriesGroup
import eu.kanade.tachiyomi.ui.entries.anime.model.AnimeSeriesInstallment
import eu.kanade.tachiyomi.ui.entries.anime.model.RelationshipType
import eu.kanade.tachiyomi.ui.entries.anime.model.canonicalId

/** Selection is owned by the screen model; a failed verified navigation never changes this value. */
@Composable
fun AnimeSeasonSelector(
    seriesGroup: AnimeSeriesGroup,
    selectedInstallment: AnimeSeriesInstallment?,
    isSwitchingSeason: Boolean,
    onSelectInstallment: (AnimeSeriesInstallment) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (seriesGroup.installments.size + seriesGroup.relatedMedia.size <= 1) return
    // Never infer selection from a position or silently show a different season.
    val pressSource = remember { MutableInteractionSource() }
    val motion = cinematicMotionEnabled()
    val current = selectedInstallment
    var expanded by rememberSaveable(seriesGroup.seriesId) { mutableStateOf(false) }
    LaunchedEffect(current?.canonicalId) { expanded = false }
    Box(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        FilledTonalButton(
            interactionSource = pressSource,
            onClick = { expanded = !expanded },
            shape = eu.kanade.presentation.theme.CinematicTokens.ShapeMedium,
            enabled = true,
            modifier = Modifier.cinematicPressFeedback(pressSource).testTag("season_trigger").fillMaxWidth().heightIn(min = 48.dp).semantics {
                stateDescription = when {
                    isSwitchingSeason -> "Loading season"
                    expanded -> "Expanded"
                    else -> "Collapsed"
                }
            },
        ) {
            Text(
                text = current?.displayLabel ?: "Select season",
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            if (isSwitchingSeason) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            } else {
                val rotation by androidx.compose.animation.core.animateFloatAsState(
                    if (expanded) 180f else 0f,
                    animationSpec = if (motion) eu.kanade.presentation.theme.CinematicTokens.fastTween() else snap(),
                    label = "seasonChevron",
                )
                Icon(
                    Icons.Default.ExpandMore,
                    contentDescription = null,
                    modifier = Modifier.then(Modifier.rotate(rotation)),
                )
            }
        }
        // Material's anchored popup provides focus, dismissal, scrolling and opening/closing motion.
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.testTag("season_menu").heightIn(max = 360.dp).widthIn(max = 360.dp),
        ) {
            seriesGroup.installments.forEach { installment ->
                key(installment.canonicalAnilistId, installment.id) {
                    val isSelected = current != null &&
                        if (current.canonicalId != null) {
                            installment.canonicalId == current.canonicalId
                        } else {
                            installment.id == current.id
                        }
                    DropdownMenuItem(
                        text = {
                            Column {
                                Text(installment.displayLabel, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                if (installment.relationshipType == RelationshipType.UPCOMING) {
                                    Text("Upcoming", style = MaterialTheme.typography.labelMedium)
                                } else if (installment.canonicalId == null || installment.franchiseId == null) {
                                    Text(
                                        "Unavailable — season could not be verified",
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                }
                            }
                        },
                        trailingIcon = { if (isSelected) Icon(Icons.Default.Check, null) },
                        modifier = Modifier.testTag("season_${installment.id}").semantics { selected = isSelected },
                        enabled =
                        installment.canonicalId != null &&
                            installment.franchiseId != null &&
                            installment.relationshipType != RelationshipType.UPCOMING,
                        onClick = {
                            expanded = false
                            if (!isSelected || isSwitchingSeason) onSelectInstallment(installment)
                        },
                    )
                }
            }

            if (seriesGroup.relatedMedia.isNotEmpty()) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                DropdownMenuItem(
                    text = {
                        Text(
                            text = "Movies & Specials",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    },
                    enabled = false,
                    onClick = {},
                )
                seriesGroup.relatedMedia.forEach { related ->
                    key(related.canonicalAnilistId, related.id) {
                        val isSelected = current != null &&
                            if (current.canonicalId != null) {
                                related.canonicalId == current.canonicalId
                            } else {
                                related.id == current.id
                            }
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(related.displayLabel, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    val subtitleText = when {
                                        related.relationshipType == RelationshipType.UPCOMING -> "Upcoming"
                                        related.format != null -> related.format
                                        else -> null
                                    }
                                    if (subtitleText != null) {
                                        Text(subtitleText, style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            },
                            trailingIcon = { if (isSelected) Icon(Icons.Default.Check, null) },
                            modifier = Modifier.testTag("season_${related.id}").semantics { selected = isSelected },
                            enabled = related.canonicalId != null &&
                                related.franchiseId != null &&
                                related.relationshipType != RelationshipType.UPCOMING,
                            onClick = {
                                expanded = false
                                if (!isSelected || isSwitchingSeason) onSelectInstallment(related)
                            },
                        )
                    }
                }
            }
        }
    }
}
