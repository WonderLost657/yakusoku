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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.theme.CinematicShimmerBox
import eu.kanade.presentation.theme.CinematicTokens

@Composable
fun AnimeDetailsLoadingSkeleton(
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        userScrollEnabled = false,
    ) {
        // 1. Backdrop banner placeholder
        item {
            CinematicShimmerBox(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(240.dp),
                shape = RoundedCornerShape(0.dp),
            )
        }

        // 2. Poster + Title + Badges
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Poster
                CinematicShimmerBox(
                    modifier = Modifier
                        .width(105.dp)
                        .aspectRatio(CinematicTokens.PosterAspectRatio),
                    shape = CinematicTokens.ShapePoster,
                )

                // Info lines
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CinematicShimmerBox(
                        modifier = Modifier
                            .fillMaxWidth(0.9f)
                            .height(22.dp),
                    )
                    CinematicShimmerBox(
                        modifier = Modifier
                            .fillMaxWidth(0.6f)
                            .height(16.dp),
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CinematicShimmerBox(
                            modifier = Modifier
                                .width(56.dp)
                                .height(24.dp),
                            shape = CinematicTokens.ShapePill,
                        )
                        CinematicShimmerBox(
                            modifier = Modifier
                                .width(64.dp)
                                .height(24.dp),
                            shape = CinematicTokens.ShapePill,
                        )
                    }
                }
            }
        }

        // 3. CTA Action Buttons Row
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CinematicShimmerBox(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = CinematicTokens.ShapeMedium,
                )
                CinematicShimmerBox(
                    modifier = Modifier
                        .size(48.dp),
                    shape = CinematicTokens.ShapeMedium,
                )
                CinematicShimmerBox(
                    modifier = Modifier
                        .size(48.dp),
                    shape = CinematicTokens.ShapeMedium,
                )
            }
        }

        // 4. Synopsis paragraph placeholder
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                CinematicShimmerBox(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(14.dp),
                )
                CinematicShimmerBox(
                    modifier = Modifier
                        .fillMaxWidth(0.95f)
                        .height(14.dp),
                )
                CinematicShimmerBox(
                    modifier = Modifier
                        .fillMaxWidth(0.75f)
                        .height(14.dp),
                )
            }
        }

        // 5. Episode section header
        item {
            CinematicShimmerBox(
                modifier = Modifier
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .width(130.dp)
                    .height(20.dp),
            )
        }

        // 6. Episode items placeholder
        items(6) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CinematicShimmerBox(
                    modifier = Modifier
                        .width(112.dp)
                        .height(64.dp),
                    shape = CinematicTokens.ShapeSmall,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    CinematicShimmerBox(
                        modifier = Modifier
                            .fillMaxWidth(0.85f)
                            .height(14.dp),
                    )
                    CinematicShimmerBox(
                        modifier = Modifier
                            .fillMaxWidth(0.5f)
                            .height(12.dp),
                    )
                }
            }
        }
    }
}
