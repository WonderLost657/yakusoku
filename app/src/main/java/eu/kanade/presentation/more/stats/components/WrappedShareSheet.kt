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

package eu.kanade.presentation.more.stats.components

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.theme.LocalCinematicAppearance
import eu.kanade.tachiyomi.ui.stats.TasteCardData
import eu.kanade.tachiyomi.ui.stats.TasteCardPalette
import eu.kanade.tachiyomi.ui.stats.TasteCardRenderer
import eu.kanade.tachiyomi.ui.stats.WrappedCardStyle
import eu.kanade.tachiyomi.ui.stats.YakusokuWrappedData
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WrappedShareSheet(
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = LocalCinematicAppearance.current.colors
    val palette = remember(colors) { TasteCardPalette.from(colors) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val styles = remember { WrappedCardStyle.entries }
    val pagerState = rememberPagerState(pageCount = { styles.size })

    var wrappedData by remember { mutableStateOf<YakusokuWrappedData?>(null) }
    var isSharing by remember { mutableStateOf(false) }
    var loadError by remember { mutableStateOf(false) }
    val previews = remember(palette) { mutableStateMapOf<WrappedCardStyle, Bitmap>() }

    LaunchedEffect(Unit) {
        try {
            wrappedData = TasteCardRenderer.loadWrappedData()
        } catch (_: Exception) {
            loadError = true
        }
    }

    LaunchedEffect(wrappedData, palette) {
        val data = wrappedData ?: return@LaunchedEffect
        styles.forEach { style ->
            if (!previews.containsKey(style)) {
                val bmp = TasteCardRenderer.renderWrappedBitmap(data, style, palette)
                previews[style] = bmp
            }
        }
    }

    DisposableEffect(palette) {
        onDispose {
            previews.values.forEach { bmp ->
                if (!bmp.isRecycled) bmp.recycle()
            }
            previews.clear()
        }
    }

    val currentStyle = styles[pagerState.currentPage]

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surface,
        contentColor = colors.textPrimary,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Yakusoku Wrapped",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary,
                        ),
                    )
                    Text(
                        text = "${currentStyle.title} · ${currentStyle.subtitle}",
                        style = MaterialTheme.typography.bodySmall.copy(color = colors.textSecondary),
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Close",
                        tint = colors.textSecondary,
                    )
                }
            }

            if (loadError) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(300.dp)
                        .padding(horizontal = 20.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Could not load local Wrapped stats.",
                        style = MaterialTheme.typography.bodyMedium.copy(color = colors.textSecondary),
                    )
                }
            } else {
                HorizontalPager(
                    state = pagerState,
                    contentPadding = PaddingValues(horizontal = 36.dp),
                    pageSpacing = 14.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) { page ->
                    val style = styles[page]
                    val bitmap = previews[style]
                    Surface(
                        color = colors.elevatedSurface,
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, colors.divider),
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(
                                TasteCardData.CARD_WIDTH.toFloat() / TasteCardData.CARD_HEIGHT.toFloat(),
                            ),
                    ) {
                        if (bitmap != null && !bitmap.isRecycled) {
                            Image(
                                bitmap = bitmap.asImageBitmap(),
                                contentDescription = "${style.title} preview card",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator(
                                    color = colors.accent,
                                    modifier = Modifier.size(28.dp),
                                    strokeWidth = 2.5.dp,
                                )
                            }
                        }
                    }
                }

                // Page dots
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    styles.forEachIndexed { idx, _ ->
                        val active = idx == pagerState.currentPage
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 4.dp)
                                .height(7.dp)
                                .width(if (active) 22.dp else 7.dp)
                                .clip(CircleShape)
                                .background(if (active) colors.accent else colors.divider),
                        )
                    }
                }
            }

            Button(
                onClick = {
                    val data = wrappedData ?: return@Button
                    if (!isSharing) {
                        isSharing = true
                        scope.launch {
                            try {
                                TasteCardRenderer.shareWrappedCard(context, data, currentStyle, palette)
                            } catch (_: Exception) {
                                context.toast("Could not share Wrapped card")
                            } finally {
                                isSharing = false
                            }
                        }
                    }
                },
                enabled = wrappedData != null && !isSharing && !loadError,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accent,
                    contentColor = colors.onAccent,
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .height(48.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Share,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (isSharing) {
                        "Rendering card..."
                    } else {
                        "Share Card ${pagerState.currentPage + 1}/3"
                    },
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                )
            }
        }
    }
}
