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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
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
    ActiveFiltersRow(
        items = filters.toActiveFilterItems(),
        onRemoveFilter = onRemoveFilter,
        onClearAll = onClearAll,
        modifier = modifier,
    )
}

@Composable
fun ActiveFiltersRow(
    items: List<ActiveFilterItem>,
    onRemoveFilter: (FilterCategory, String) -> Unit,
    onClearAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return

    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = CinematicTokens.OuterMarginPhone, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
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
                onClick = onClearAll,
                shape = CinematicTokens.ShapeSmall,
                color = CinematicTokens.Surface,
                border = BorderStroke(1.dp, CinematicTokens.Divider),
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Clear all",
                        style = CinematicTokens.LabelMediumStyle,
                        color = CinematicTokens.TextSecondary,
                    )
                }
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
        modifier = modifier.heightIn(min = 48.dp),
        shape = CinematicTokens.ShapeSmall,
        color = CinematicTokens.Surface,
        border = BorderStroke(1.dp, CinematicTokens.AccentGold),
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = 48.dp)
                .clickable(onClick = onRemove)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = item.label,
                style = CinematicTokens.LabelMediumStyle.copy(fontWeight = FontWeight.Medium),
                color = CinematicTokens.AccentGoldText,
            )
            Icon(
                imageVector = Icons.Outlined.Close,
                contentDescription = "Remove filter",
                tint = CinematicTokens.AccentGoldText,
                modifier = Modifier.size(14.dp),
            )
        }
    }
}
