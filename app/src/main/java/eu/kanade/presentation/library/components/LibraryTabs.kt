package eu.kanade.presentation.library.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.PagerState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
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
    val currentPageIndex = pagerState.currentPage.coerceAtMost(categories.lastIndex)
    val listState = rememberLazyListState()

    LaunchedEffect(currentPageIndex) {
        listState.animateScrollToItem(currentPageIndex)
    }

    Column(
        modifier = Modifier.zIndex(1f),
    ) {
        LazyRow(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            itemsIndexed(categories) { index, category ->
                val isSelected = currentPageIndex == index
                val count = getNumberOfItemsForCategory(category)
                val label = if (count != null && count > 0) "${category.visualName} ($count)" else category.visualName

                Surface(
                    modifier = Modifier
                        .clip(CinematicTokens.ShapePill)
                        .clickable { onTabItemClick(index) },
                    shape = CinematicTokens.ShapePill,
                    color = if (isSelected) CinematicTokens.PrimaryCoral else CinematicTokens.SurfaceContainer,
                    border = if (isSelected) null else BorderStroke(1.dp, CinematicTokens.SubtleBorder.copy(alpha = 0.5f)),
                ) {
                    Text(
                        text = label,
                        style = CinematicTokens.LabelMediumStyle.copy(
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) CinematicTokens.OnPrimaryCoral else CinematicTokens.TextPrimary,
                        ),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    )
                }
            }
        }

        HorizontalDivider(color = CinematicTokens.SubtleBorder.copy(alpha = 0.3f))
    }
}
