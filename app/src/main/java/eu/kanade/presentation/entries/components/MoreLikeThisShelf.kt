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

package eu.kanade.presentation.entries.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.theme.CinematicArtworkTransitionKey
import eu.kanade.presentation.theme.CinematicAsyncArtwork
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.LocalCinematicAppearance
import eu.kanade.tachiyomi.metadata.anilist.AnilistRecommendation
import eu.kanade.tachiyomi.ui.discovery.RankedRecommendation

@Composable
fun MoreLikeThisShelf(
    items: List<RankedRecommendation>,
    onItemClick: (AnilistRecommendation) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return
    val appearance = LocalCinematicAppearance.current
    val colors = appearance.colors
    val shapes = appearance.shapes

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 16.dp, bottom = 12.dp),
    ) {
        Text(
            text = "More Like This",
            style = CinematicTokens.SectionHeadingStyle,
            color = colors.textPrimary,
            modifier = Modifier.padding(horizontal = CinematicTokens.OuterMarginPhone, vertical = 8.dp),
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = CinematicTokens.OuterMarginPhone),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(
                items = items,
                key = { "mlt-${it.item.type.orEmpty()}-${it.item.id}" },
            ) { ranked ->
                val rec = ranked.item
                val avgScore = rec.averageScore
                val pillLabel = when {
                    ranked.matchPercent != null -> "${ranked.matchPercent}% match"
                    avgScore != null && avgScore > 0 -> "★ $avgScore%"
                    else -> null
                }
                Column(
                    modifier = Modifier
                        .width(116.dp)
                        .clip(shapes.poster)
                        .clickable { onItemClick(rec) },
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(CinematicTokens.PosterAspectRatio)
                            .clip(shapes.poster)
                            .background(colors.elevatedSurface),
                    ) {
                        CinematicAsyncArtwork(
                            transitionKey = CinematicArtworkTransitionKey(rec.id.toLong()),
                            model = rec.coverImageUrl,
                            title = rec.preferredTitle,
                            aspectRatio = CinematicTokens.PosterAspectRatio,
                            shape = shapes.poster,
                            contentDescription = rec.preferredTitle,
                            modifier = Modifier.fillMaxSize(),
                        )
                        if (pillLabel != null) {
                            Surface(
                                shape = shapes.pill,
                                color = colors.surface.copy(alpha = 0.88f),
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = colors.accent.copy(alpha = if (colors.isDark) 0.42f else 0.35f),
                                ),
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(6.dp),
                            ) {
                                Text(
                                    text = pillLabel,
                                    style = CinematicTokens.LabelTagStyle.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.accentText,
                                    ),
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = rec.preferredTitle,
                        style = CinematicTokens.BodySmallStyle.copy(
                            fontWeight = FontWeight.Medium,
                            color = colors.textPrimary,
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
