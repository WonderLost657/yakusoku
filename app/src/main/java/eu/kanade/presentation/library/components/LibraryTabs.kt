package eu.kanade.presentation.library.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.category.visualName
import eu.kanade.presentation.theme.CinematicTokens
import tachiyomi.domain.category.model.Category

@Composable
internal fun LibraryTabs(
    categories: List<Category>,
    pagerState: PagerState,
    getNumberOfItemsForCategory: (Category) -> Int?,
    onTabItemClick: (Int) -> Unit,
) {
    if (categories.isEmpty()) return
    val currentPageIndex = pagerState.currentPage.coerceIn(categories.indices)
    val listState = rememberLazyListState()

    LaunchedEffect(currentPageIndex) {
        if (listState.layoutInfo.visibleItemsInfo.none { it.index == currentPageIndex }) {
            listState.scrollToItem(currentPageIndex)
        }
    }

    Column(modifier = Modifier.background(CinematicTokens.Canvas)) {
        LazyRow(
            state = listState,
            modifier = Modifier.fillMaxWidth().selectableGroup(),
            contentPadding = PaddingValues(horizontal = 12.dp),
        ) {
            itemsIndexed(categories, key = { _, category -> category.id }) { index, category ->
                val selected = currentPageIndex == index
                Box(
                    modifier = Modifier
                        .selectable(selected, role = Role.Tab, onClick = { onTabItemClick(index) })
                        .heightIn(min = 48.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = category.visualName,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (selected) CinematicTokens.AccentGold else CinematicTokens.TextSecondary,
                        )
                        getNumberOfItemsForCategory(category)?.let { count ->
                            Text(
                                text = count.toString(),
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = CinematicTokens.TextSecondary,
                            )
                        }
                    }
                    Box(Modifier.matchParentSize()) {
                        HorizontalDivider(
                            modifier = Modifier.align(Alignment.BottomCenter),
                            thickness = 2.dp,
                            color = if (selected) CinematicTokens.AccentGold else Color.Transparent,
                        )
                    }
                }
            }
        }
        HorizontalDivider(color = CinematicTokens.Divider)
    }
}
