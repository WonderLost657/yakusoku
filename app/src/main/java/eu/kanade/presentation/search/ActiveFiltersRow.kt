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

package eu.kanade.presentation.search

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.tachiyomi.ui.search.ActiveFilterItem
import eu.kanade.tachiyomi.ui.search.FilterCategory
import eu.kanade.tachiyomi.ui.search.SearchFilterState

@Composable
fun ActiveFiltersRow(
    filters: SearchFilterState,
    onRemoveFilter: (FilterCategory, String) -> Unit,
    onClearAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val items = filters.toActiveFilterItems()
    if (items.isEmpty()) return

    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items(items, key = { "${it.category.name}_${it.value}" }) { item ->
            ActiveFilterChip(
                item = item,
                onRemove = { onRemoveFilter(item.category, item.value) },
            )
        }

        item(key = "clear_all_chip") {
            Surface(
                modifier = Modifier
                    .clip(CinematicTokens.ShapePill)
                    .clickable(onClick = onClearAll),
                shape = CinematicTokens.ShapePill,
                color = CinematicTokens.SurfaceContainerHighest,
                border = BorderStroke(1.dp, CinematicTokens.SubtleBorder),
            ) {
                Text(
                    text = "Clear all",
                    style = CinematicTokens.LabelMediumStyle.copy(
                        fontWeight = FontWeight.Medium,
                    ),
                    color = CinematicTokens.TextSecondary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
        }
    }
}

@Composable
private fun ActiveFilterChip(
    item: ActiveFilterItem,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.clip(CinematicTokens.ShapePill),
        shape = CinematicTokens.ShapePill,
        color = CinematicTokens.CoralContainer,
        border = BorderStroke(1.dp, CinematicTokens.PrimaryCoral.copy(alpha = 0.6f)),
    ) {
        Row(
            modifier = Modifier.padding(start = 10.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = "${item.category.displayName}: ",
                style = CinematicTokens.LabelTagStyle.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Normal,
                ),
                color = CinematicTokens.PrimaryCoral.copy(alpha = 0.8f),
            )
            Text(
                text = item.label,
                style = CinematicTokens.LabelTagStyle.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                ),
                color = CinematicTokens.TextPrimary,
            )
            Box(
                modifier = Modifier
                    .size(16.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onRemove),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = "Remove filter",
                    tint = CinematicTokens.TextPrimary,
                    modifier = Modifier.size(12.dp),
                )
            }
        }
    }
}
