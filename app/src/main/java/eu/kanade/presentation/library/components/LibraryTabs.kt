package eu.kanade.presentation.library.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import eu.kanade.presentation.category.visualName
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.cinematicPressFeedback
import eu.kanade.presentation.theme.kineticSpring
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
                val interactionSource = remember { MutableInteractionSource() }

                val scale = animateFloatAsState(
                    targetValue = if (isSelected) 1.04f else 1.0f,
                    animationSpec = kineticSpring(),
                    label = "tab_scale",
                ).value

                val borderBrush = if (isSelected) {
                    CinematicTokens.specularBorderBrush(highlightAlpha = 0.5f, baseAlpha = 0.15f)
                } else {
                    CinematicTokens.specularBorderBrush(highlightAlpha = 0.2f, baseAlpha = 0.04f)
                }

                val backgroundModifier = if (isSelected) {
                    Modifier.background(
                        CinematicTokens.luminousGlowBrush(
                            CinematicTokens.ElectricViolet,
                            CinematicTokens.LuminousIndigo,
                        ),
                    )
                } else {
                    Modifier.background(CinematicTokens.GlassSurface)
                }

                Box(
                    modifier = Modifier
                        .scale(scale)
                        .clip(CinematicTokens.ShapePill)
                        .border(1.dp, borderBrush, CinematicTokens.ShapePill)
                        .then(backgroundModifier)
                        .cinematicPressFeedback(interactionSource)
                        .clickable(
                            interactionSource = interactionSource,
                            indication = androidx.compose.foundation.LocalIndication.current,
                            onClick = { onTabItemClick(index) },
                        )
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = category.visualName,
                            style = CinematicTokens.LabelMediumStyle.copy(
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) Color.White else CinematicTokens.TextPrimary,
                            ),
                        )
                        if (count != null && count > 0) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(
                                        if (isSelected) {
                                            Color.White.copy(alpha = 0.25f)
                                        } else {
                                            CinematicTokens.SurfaceContainerHighest
                                        },
                                    )
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = count.toString(),
                                    style = CinematicTokens.LabelTagStyle.copy(
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isSelected) Color.White else CinematicTokens.TextSecondary,
                                    ),
                                )
                            }
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = CinematicTokens.SubtleBorder.copy(alpha = 0.25f))
    }
}
