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

package eu.kanade.presentation.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.ripple.rememberRipple
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// =============================================================================
// 1. Primary & Secondary Buttons
// =============================================================================

/**
 * Authoritative Yakusoku Primary CTA Button.
 *
 * High-emphasis action button with Yakusoku Coral background, crisp white typography,
 * subtle brand glow/shadow, and optional leading icon.
 */
@Composable
fun CinematicPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    shape: Shape = CinematicTokens.ShapeMedium,
    contentPadding: PaddingValues = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = shape,
        colors = ButtonDefaults.buttonColors(
            containerColor = CinematicTokens.PrimaryCoral,
            contentColor = CinematicTokens.OnPrimaryCoral,
            disabledContainerColor = CinematicTokens.SurfaceContainerHighest,
            disabledContentColor = CinematicTokens.TextSecondary.copy(alpha = 0.5f),
        ),
        elevation = ButtonDefaults.buttonElevation(
            defaultElevation = 4.dp,
            pressedElevation = 2.dp,
        ),
        contentPadding = contentPadding,
        modifier = modifier.shadow(
            elevation = if (enabled) 6.dp else 0.dp,
            shape = shape,
            ambientColor = CinematicTokens.PrimaryCoral.copy(alpha = 0.35f),
            spotColor = CinematicTokens.PrimaryCoral.copy(alpha = 0.35f),
        ),
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = CinematicTokens.LabelLargeStyle.copy(
                fontWeight = FontWeight.Bold,
                color = CinematicTokens.OnPrimaryCoral,
            ),
        )
    }
}

/**
 * Secondary Frosted Button.
 *
 * Medium-emphasis button with dark container, subtle 1dp border, and primary text.
 */
@Composable
fun CinematicSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    shape: Shape = CinematicTokens.ShapeMedium,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = shape,
        colors = ButtonDefaults.buttonColors(
            containerColor = CinematicTokens.SurfaceContainer,
            contentColor = CinematicTokens.TextPrimary,
            disabledContainerColor = CinematicTokens.Surface,
            disabledContentColor = CinematicTokens.TextSecondary.copy(alpha = 0.5f),
        ),
        border = BorderStroke(1.dp, CinematicTokens.SubtleBorder),
        contentPadding = contentPadding,
        modifier = modifier,
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = CinematicTokens.TextPrimary,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(
            text = text,
            style = CinematicTokens.LabelLargeStyle.copy(
                fontWeight = FontWeight.SemiBold,
                color = CinematicTokens.TextPrimary,
            ),
        )
    }
}

/**
 * Frosted Icon Action Button.
 *
 * Circular or rounded disc button used for search, cast, share, edit, and back navigation.
 * Adheres to Stitch elevated disc treatments with optional border support and enabled state handling.
 */
@Composable
fun CinematicIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = CinematicTokens.TextPrimary,
    containerColor: Color = CinematicTokens.ElevatedSurface,
    border: BorderStroke? = null,
    shape: Shape = CircleShape,
    size: Dp = 40.dp,
    iconSize: Dp = 20.dp,
) {
    val borderModifier = if (border != null) Modifier.border(border, shape) else Modifier
    IconButton(
        onClick = onClick,
        enabled = enabled,
        colors = IconButtonDefaults.iconButtonColors(
            containerColor = containerColor,
            contentColor = tint,
            disabledContainerColor = containerColor.copy(alpha = 0.38f),
            disabledContentColor = tint.copy(alpha = 0.38f),
        ),
        modifier = modifier
            .size(size)
            .clip(shape)
            .then(borderModifier),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (enabled) tint else tint.copy(alpha = 0.38f),
            modifier = Modifier.size(iconSize),
        )
    }
}

// =============================================================================
// 2. Content Surfaces & Card Containers
// =============================================================================

/**
 * Standard Cinematic Surface Container.
 *
 * Wraps content with authentic dark surfaces, 1dp subtle border, and rounded corners.
 */
@Composable
fun CinematicSurface(
    modifier: Modifier = Modifier,
    shape: Shape = CinematicTokens.ShapeCard,
    backgroundColor: Color = CinematicTokens.Surface,
    borderColor: Color = CinematicTokens.SubtleBorder,
    borderWidth: Dp = 1.dp,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier,
        shape = shape,
        color = backgroundColor,
        border = BorderStroke(borderWidth, borderColor),
    ) {
        content()
    }
}

/**
 * 2:3 Aspect Ratio Anime Poster Container.
 *
 * Standardized vertical poster card with 12dp rounded corners, 1dp subtle outline,
 * and bottom gradient scrim for overlay badges and titles.
 *
 * Supports adaptive sizing (e.g. within adaptive/fixed grid layouts) by defaulting
 * [width] to [Dp.Unspecified] so parents or callers determine width, while supporting
 * fixed-width rails when [width] is explicitly specified.
 */
@Composable
fun CinematicPosterCard(
    modifier: Modifier = Modifier,
    width: Dp = Dp.Unspecified,
    aspectRatio: Float = CinematicTokens.PosterAspectRatio,
    shape: Shape = CinematicTokens.ShapePoster,
    onClick: (() -> Unit)? = null,
    topBadge: (@Composable BoxScope.() -> Unit)? = null,
    bottomOverlay: (@Composable BoxScope.() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.97f else 1.0f,
        animationSpec = CinematicTokens.selectionFeedbackTween(),
        label = "posterPressScale",
    )
    val clickModifier = if (onClick != null) Modifier.clickable(interactionSource = interactionSource, indication = null, onClick = onClick) else Modifier
    val widthModifier = if (width != Dp.Unspecified) Modifier.width(width) else Modifier
    Box(
        modifier = modifier
            .then(widthModifier)
            .aspectRatio(aspectRatio)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(shape)
            .border(BorderStroke(1.dp, CinematicTokens.SubtleBorder), shape)
            .background(CinematicTokens.Surface)
            .then(clickModifier),
    ) {
        content()

        // Bottom gradient scrim
        if (bottomOverlay != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(CinematicTokens.bottomCardScrim()),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(8.dp),
            ) {
                bottomOverlay()
            }
        }

        // Top badges slot
        if (topBadge != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp),
            ) {
                topBadge()
            }
        }
    }
}

/**
 * 16:9 Aspect Ratio Landscape Episode Container.
 *
 * Standardized video card for Continue Watching and Episode listings, featuring
 * 14dp rounded corners, 1dp subtle border, and integrated bottom progress bar slot.
 */
@Composable
fun CinematicEpisodeCard(
    modifier: Modifier = Modifier,
    progressFraction: Float? = null,
    shape: Shape = CinematicTokens.ShapeCard,
    onClick: (() -> Unit)? = null,
    durationBadge: String? = null,
    centerOverlay: (@Composable BoxScope.() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val clickModifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    Box(
        modifier = modifier
            .aspectRatio(16f / 9f)
            .clip(shape)
            .border(BorderStroke(1.dp, CinematicTokens.SubtleBorder), shape)
            .background(CinematicTokens.Surface)
            .then(clickModifier),
    ) {
        content()

        // Optional center play disc or action
        if (centerOverlay != null) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                centerOverlay()
            }
        }

        // Duration chip in bottom-right corner
        if (durationBadge != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 8.dp, bottom = if (progressFraction != null) 10.dp else 8.dp),
            ) {
                CinematicTag(
                    text = durationBadge,
                    backgroundColor = CinematicTokens.SurfaceContainerLowest.copy(alpha = 0.9f),
                    textColor = CinematicTokens.TextPrimary,
                )
            }
        }

        // Bottom progress bar
        if (progressFraction != null && progressFraction > 0f) {
            CinematicLinearProgressIndicator(
                progress = progressFraction.coerceIn(0f, 1f),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(4.dp),
            )
        }
    }
}

// =============================================================================
// 3. Filter Chips & Status Badges
// =============================================================================

/**
 * Interactive Cinematic Filter Chip.
 *
 * Pill chip adhering to the Stitch genre and day selector patterns:
 * - Active: Coral/Deep Rose container with high-contrast text and active dot indicator.
 * - Inactive: SurfaceContainer background with SubtleBorder and muted text.
 */
@Composable
fun CinematicFilterChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    shape: Shape = CinematicTokens.ShapePill,
) {
    val containerColor = if (selected) {
        CinematicTokens.SecondaryContainer
    } else {
        CinematicTokens.SurfaceContainer
    }
    val contentColor = if (selected) {
        CinematicTokens.TextPrimary
    } else {
        CinematicTokens.TextSecondary
    }
    val borderStroke = if (selected) {
        BorderStroke(1.dp, CinematicTokens.PrimaryCoral)
    } else {
        BorderStroke(1.dp, CinematicTokens.SubtleBorder)
    }

    Surface(
        modifier = modifier
            .clip(shape)
            .clickable(onClick = onClick),
        shape = shape,
        color = containerColor,
        border = borderStroke,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (selected) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(CinematicTokens.PrimaryCoral),
                )
            } else if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(14.dp),
                )
            }
            Text(
                text = label,
                style = CinematicTokens.LabelMediumStyle.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = contentColor,
                ),
            )
        }
    }
}

/**
 * Compact Micro Tag / Status Badge.
 *
 * Used for supported anime broadcast & stream metadata badges: "NEW SOON", "PREMIERE", "SIMULCAST", "1080p", "SUB/DUB", "TV", "OVA".
 */
@Composable
fun CinematicTag(
    text: String,
    modifier: Modifier = Modifier,
    backgroundColor: Color = CinematicTokens.SecondaryContainer,
    textColor: Color = CinematicTokens.TextPrimary,
    shape: Shape = CinematicTokens.ShapeSmall,
) {
    Surface(
        modifier = modifier,
        shape = shape,
        color = backgroundColor,
    ) {
        Text(
            text = text,
            style = CinematicTokens.LabelTagStyle.copy(
                color = textColor,
                fontSize = 10.sp,
                lineHeight = 12.sp,
            ),
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.5.dp),
        )
    }
}

/**
 * Community Score / Rating Badge.
 *
 * Renders golden star icon + score rating (e.g. "★ 8.9") in a frosted chip.
 */
@Composable
fun RatingBadge(
    score: String,
    modifier: Modifier = Modifier,
    backgroundColor: Color = CinematicTokens.SurfaceContainerLowest.copy(alpha = 0.85f),
    starColor: Color = CinematicTokens.AccentGold,
    textColor: Color = CinematicTokens.AccentGold,
) {
    Surface(
        modifier = modifier,
        shape = CinematicTokens.ShapeSmall,
        color = backgroundColor,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.Star,
                contentDescription = null,
                tint = starColor,
                modifier = Modifier.size(11.dp),
            )
            Text(
                text = score,
                style = CinematicTokens.LabelTagStyle.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    color = textColor,
                ),
            )
        }
    }
}

/**
 * Unread Episode Count Badge.
 *
 * Vibrant Yakusoku Coral circular badge for unwatched indicators.
 */
@Composable
fun UnreadCounterBadge(
    count: Int,
    modifier: Modifier = Modifier,
) {
    if (count <= 0) return
    Box(
        modifier = modifier
            .clip(CinematicTokens.ShapePill)
            .background(CinematicTokens.PrimaryCoral)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = if (count > 99) "99+" else count.toString(),
            style = CinematicTokens.LabelTagStyle.copy(
                fontWeight = FontWeight.ExtraBold,
                fontSize = 9.sp,
                color = Color.White,
            ),
        )
    }
}

// =============================================================================
// 4. Progress & Loading Indicators
// =============================================================================

/**
 * Restyled Linear Progress Bar.
 *
 * Uses SurfaceContainerHighest background track with vibrant Yakusoku Coral progress.
 */
@Composable
fun CinematicLinearProgressIndicator(
    progress: Float,
    modifier: Modifier = Modifier,
    color: Color = CinematicTokens.PrimaryCoral,
    trackColor: Color = CinematicTokens.SurfaceContainerHighest,
) {
    Box(
        modifier = modifier
            .clip(CinematicTokens.ShapeSmall)
            .background(trackColor),
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(progress.coerceIn(0f, 1f))
                .clip(CinematicTokens.ShapeSmall)
                .background(color),
        )
    }
}

/**
 * Restyled Circular Progress Indicator with Yakusoku Coral tint.
 */
@Composable
fun CinematicCircularProgressIndicator(
    modifier: Modifier = Modifier,
    color: Color = CinematicTokens.PrimaryCoral,
    strokeWidth: Dp = 3.dp,
) {
    CircularProgressIndicator(
        modifier = modifier,
        color = color,
        strokeWidth = strokeWidth,
        trackColor = CinematicTokens.SurfaceContainerHighest,
    )
}

/**
 * Shimmer Loading Skeleton Box.
 */
@Composable
fun CinematicShimmerBox(
    modifier: Modifier = Modifier,
    shape: Shape = CinematicTokens.ShapeSmall,
) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(CinematicTokens.shimmerBrush()),
    )
}

// =============================================================================
// 5. Dialogs & Bottom Sheet Containers
// =============================================================================

/**
 * Standardized Bottom Sheet Drag Handle.
 */
@Composable
fun CinematicBottomSheetDragHandle(
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .padding(vertical = 8.dp)
            .size(width = 36.dp, height = 4.dp)
            .clip(CinematicTokens.ShapePill)
            .background(CinematicTokens.TextSecondary.copy(alpha = 0.35f)),
    )
}

/**
 * Standardized Bottom Sheet / Dialog Content Container.
 */
@Composable
fun CinematicDialogContainer(
    modifier: Modifier = Modifier,
    shape: Shape = CinematicTokens.ShapeLarge,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier,
        shape = shape,
        color = CinematicTokens.ElevatedSurface,
        border = BorderStroke(1.dp, CinematicTokens.SubtleBorder),
    ) {
        content()
    }
}
