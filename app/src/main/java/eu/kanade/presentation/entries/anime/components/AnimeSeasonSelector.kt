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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.theme.CinematicFilterChip
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.tachiyomi.ui.entries.anime.model.AnimeSeriesGroup
import eu.kanade.tachiyomi.ui.entries.anime.model.AnimeSeriesInstallment

/**
 * Cinematic horizontal bleed rail for franchise season and arc navigation,
 * adhering to Google Stitch "Timeline & Arcs" specifications.
 */
@Composable
fun AnimeSeasonSelector(
    seriesGroup: AnimeSeriesGroup,
    selectedInstallment: AnimeSeriesInstallment?,
    isSwitchingSeason: Boolean,
    onSelectInstallment: (AnimeSeriesInstallment) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (seriesGroup.installments.size <= 1) return

    val current = selectedInstallment
        ?: seriesGroup.defaultInstallment
        ?: seriesGroup.primaryInstallment
        ?: seriesGroup.installments.first()

    val seasonCount = seriesGroup.installments.size

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Section Header: "Timeline & Arcs" + Total Seasons count
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Timeline & Arcs",
                    style = CinematicTokens.AnimeTitleMediumStyle.copy(
                        fontWeight = FontWeight.Bold,
                        color = CinematicTokens.TextPrimary,
                    ),
                )
                if (isSwitchingSeason) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 1.5.dp,
                        color = CinematicTokens.PrimaryCoral,
                    )
                }
            }

            Text(
                text = "$seasonCount Seasons",
                style = CinematicTokens.LabelTagStyle.copy(
                    color = CinematicTokens.TextSecondary,
                ),
            )
        }

        // Horizontal Bleed Rail of CinematicFilterChips
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items(
                items = seriesGroup.installments,
                key = { it.id },
            ) { installment ->
                val isSelected = (installment.id == current.id)

                CinematicFilterChip(
                    selected = isSelected,
                    onClick = {
                        if (!isSelected && !isSwitchingSeason) {
                            onSelectInstallment(installment)
                        }
                    },
                    label = installment.displayLabel,
                )
            }
        }
    }
}
