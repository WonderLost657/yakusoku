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

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.ripple.rememberRipple
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButtonColors
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.rememberAsyncImagePainter
import coil3.compose.rememberConstraintsSizeResolver
import coil3.decode.DataSource
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.crossfade
import coil3.size.Precision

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
    shape: Shape = CinematicTheme.shapes.medium,
    contentPadding: PaddingValues = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
) {
    val pressSource = remember { MutableInteractionSource() }
    val colors = CinematicTheme.colors
    Button(
        interactionSource = pressSource,
        onClick = onClick,
        enabled = enabled,
        shape = shape,
        colors = ButtonDefaults.buttonColors(
            containerColor = colors.accent,
            contentColor = colors.onAccent,
            disabledContainerColor = colors.surfaceContainerHighest,
            disabledContentColor = CinematicTokens.TextSecondary.copy(alpha = 0.5f),
        ),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 0.dp),
        contentPadding = contentPadding,
        modifier = modifier.cinematicPressFeedback(pressSource, enabled).sizeIn(minHeight = 48.dp),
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
                fontWeight = FontWeight.SemiBold,
                color = LocalContentColor.current,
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
    shape: Shape = CinematicTheme.shapes.medium,
    contentPadding: PaddingValues = PaddingValues(
        horizontal = CinematicTokens.SpacingMedium,
        vertical = CinematicTokens.SpacingTiny,
    ),
) {
    val pressSource = remember { MutableInteractionSource() }
    val colors = CinematicTheme.colors
    Button(
        interactionSource = pressSource,
        onClick = onClick,
        enabled = enabled,
        shape = shape,
        colors = ButtonDefaults.buttonColors(
            containerColor = colors.surface,
            contentColor = CinematicTokens.TextPrimary,
            disabledContainerColor = colors.surface,
            disabledContentColor = CinematicTokens.TextSecondary.copy(alpha = 0.5f),
        ),
        border = BorderStroke(1.dp, colors.divider),
        contentPadding = contentPadding,
        modifier = modifier.cinematicPressFeedback(pressSource, enabled).sizeIn(minHeight = 48.dp),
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
    containerColor: Color = CinematicTheme.colors.elevatedSurface,
    border: BorderStroke? = null,
    shape: Shape = CinematicTheme.shapes.medium,
    size: Dp = CinematicTokens.CompactIconSurface,
    iconSize: Dp = CinematicTokens.CompactIcon,
) {
    val borderModifier = if (border != null) Modifier.border(border, shape) else Modifier
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .semantics { if (contentDescription != null) this.contentDescription = contentDescription }
            .sizeIn(minWidth = CinematicTokens.ControlTouchTarget, minHeight = CinematicTokens.ControlTouchTarget)
            .clip(shape)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(bounded = true),
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(size)
                .cinematicPressFeedback(interactionSource, enabled)
                .clip(shape)
                .background(if (enabled) containerColor else containerColor.copy(alpha = 0.38f))
                .then(borderModifier),
            contentAlignment = Alignment.Center,
        ) {
            androidx.compose.animation.Crossfade(
                targetState = icon,
                animationSpec =
                if (cinematicMotionEnabled()) {
                    CinematicTokens.fastTween()
                } else {
                    androidx.compose.animation.core
                        .snap()
                },
                label = "controlGlyph",
            ) { shown ->
                Icon(
                    imageVector = shown,
                    contentDescription = null,
                    tint = if (enabled) tint else tint.copy(alpha = 0.38f),
                    modifier = Modifier.size(iconSize),
                )
            }
        }
    }
}

/**
 * Outlined Action Button.
 *
 * Low-to-medium emphasis button with transparent container and 1dp subtle border.
 */
@Composable
fun CinematicOutlinedButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    shape: Shape = CinematicTheme.shapes.medium,
    contentPadding: PaddingValues = PaddingValues(
        horizontal = CinematicTokens.SpacingMedium,
        vertical = CinematicTokens.SpacingTiny,
    ),
) {
    val pressSource = remember { MutableInteractionSource() }
    val colors = CinematicTheme.colors
    OutlinedButton(
        interactionSource = pressSource,
        onClick = onClick,
        enabled = enabled,
        shape = shape,
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = Color.Transparent,
            contentColor = CinematicTokens.TextPrimary,
            disabledContentColor = CinematicTokens.TextSecondary.copy(alpha = 0.5f),
        ),
        border = BorderStroke(
            1.dp,
            if (enabled) colors.divider else colors.divider.copy(alpha = 0.5f),
        ),
        contentPadding = contentPadding,
        modifier = modifier.cinematicPressFeedback(
            pressSource,
            enabled,
        ).sizeIn(minHeight = CinematicTokens.ControlTouchTarget),
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (enabled) CinematicTokens.TextPrimary else CinematicTokens.TextSecondary.copy(alpha = 0.5f),
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(
            text = text,
            style = CinematicTokens.LabelLargeStyle.copy(
                fontWeight = FontWeight.SemiBold,
                color = if (enabled) CinematicTokens.TextPrimary else CinematicTokens.TextSecondary.copy(alpha = 0.5f),
            ),
        )
    }
}

/**
 * Minimalist Tertiary / Text Button.
 *
 * Clean text action with ripple feedback for "See All", "Cancel", and secondary options.
 */
@Composable
fun CinematicTextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    contentColor: Color = CinematicTheme.colors.accent,
    contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
) {
    val pressSource = remember { MutableInteractionSource() }
    TextButton(
        interactionSource = pressSource,
        onClick = onClick,
        enabled = enabled,
        shape = CinematicTheme.shapes.small,
        colors = ButtonDefaults.textButtonColors(
            contentColor = contentColor,
            disabledContentColor = CinematicTokens.TextMuted,
        ),
        contentPadding = contentPadding,
        modifier = modifier.cinematicPressFeedback(
            pressSource,
            enabled,
        ).sizeIn(minHeight = CinematicTokens.ControlTouchTarget),
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (enabled) contentColor else CinematicTokens.TextMuted,
                modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
        }
        Text(
            text = text,
            style = CinematicTokens.LabelMediumStyle.copy(
                fontWeight = FontWeight.SemiBold,
                color = if (enabled) contentColor else CinematicTokens.TextMuted,
            ),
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
    shape: Shape = CinematicTheme.shapes.card,
    backgroundColor: Color = CinematicTheme.colors.surface,
    borderColor: Color = CinematicTheme.colors.divider,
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
    shape: Shape = CinematicTheme.shapes.poster,
    onClick: (() -> Unit)? = null,
    topBadge: (@Composable BoxScope.() -> Unit)? = null,
    bottomOverlay: (@Composable BoxScope.() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = CinematicTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val clickModifier = if (onClick !=
        null
    ) {
        Modifier.clickable(
            interactionSource = interactionSource,
            indication = androidx.compose.foundation.LocalIndication.current,
            onClick = onClick,
        )
    } else {
        Modifier
    }
    val widthModifier = if (width != Dp.Unspecified) Modifier.width(width) else Modifier
    Box(
        modifier = modifier
            .then(widthModifier)
            .aspectRatio(aspectRatio)
            .then(if (onClick != null) Modifier.cinematicPressScale(interactionSource) else Modifier)
            .clip(shape)
            .border(BorderStroke(1.dp, colors.divider), shape)
            .background(colors.surface)
            .then(clickModifier),
    ) {
        content()

        // Bottom gradient scrim
        if (bottomOverlay != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.bottomCardScrim()),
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
    shape: Shape = CinematicTheme.shapes.card,
    onClick: (() -> Unit)? = null,
    durationBadge: String? = null,
    centerOverlay: (@Composable BoxScope.() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = CinematicTheme.colors
    val clickModifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    Box(
        modifier = modifier
            .aspectRatio(16f / 9f)
            .clip(shape)
            .border(BorderStroke(1.dp, colors.divider), shape)
            .background(colors.surface)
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
                    backgroundColor = colors.canvas.copy(alpha = 0.9f),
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
    enabled: Boolean = true,
    shape: Shape = CinematicTokens.ShapePill,
) {
    val colors = CinematicTheme.colors
    val pressSource = remember { MutableInteractionSource() }
    val containerColor = colors.surface
    val contentColor = when {
        !enabled -> CinematicTokens.Disabled
        selected -> colors.accentText
        else -> CinematicTokens.TextSecondary
    }
    val borderStroke = when {
        !enabled -> BorderStroke(1.dp, colors.divider.copy(alpha = 0.5f))
        selected -> BorderStroke(1.dp, colors.accent)
        else -> BorderStroke(1.dp, colors.divider)
    }

    Box(
        modifier = modifier
            .sizeIn(minHeight = CinematicTokens.ControlTouchTarget, minWidth = CinematicTokens.ControlTouchTarget)
            .clip(shape)
            .clickable(
                interactionSource = pressSource,
                indication = androidx.compose.foundation.LocalIndication.current,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics {
                this.selected = selected
                if (!enabled) this.disabled()
            },
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier.cinematicPressFeedback(pressSource, enabled),
            shape = shape,
            color = containerColor,
            border = borderStroke,
        ) {
            Row(
                modifier = Modifier.defaultMinSize(minHeight = CinematicTokens.CompactChipHeight).padding(
                    horizontal =
                    12.dp,
                    vertical = 6.dp,
                ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (selected) {
                    Icon(
                        imageVector = Icons.Outlined.Check,
                        contentDescription = null,
                        tint = contentColor,
                        modifier = Modifier.size(14.dp),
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
                        fontWeight = FontWeight.Medium,
                        color = contentColor,
                    ),
                )
            }
        }
    }
}

/**
 * Compact Micro Tag / Status Badge.
 *
 * Used for supported anime broadcast & stream metadata badges: "NEW SOON", "PREMIERE", "SIMULCAST", "1080p", "SUB/DUB",
 * "TV", "OVA".
 */
@Composable
fun CinematicTag(
    text: String,
    modifier: Modifier = Modifier,
    backgroundColor: Color = CinematicTheme.colors.secondaryContainer,
    textColor: Color = CinematicTokens.TextPrimary,
    shape: Shape = CinematicTheme.shapes.small,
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
    backgroundColor: Color = CinematicTheme.colors.canvas.copy(alpha = 0.85f),
    starColor: Color = CinematicTheme.colors.accent,
    textColor: Color = CinematicTheme.colors.accent,
) {
    Surface(
        modifier = modifier,
        shape = CinematicTheme.shapes.small,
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
    val colors = CinematicTheme.colors
    Box(
        modifier = modifier
            .clip(CinematicTokens.ShapePill)
            .background(colors.accent)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = if (count > 99) "99+" else count.toString(),
            style = CinematicTokens.LabelTagStyle.copy(
                fontWeight = FontWeight.ExtraBold,
                fontSize = 9.sp,
                color = colors.onAccent,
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
    color: Color = CinematicTheme.colors.accent,
    trackColor: Color = CinematicTheme.colors.divider,
) {
    Box(
        modifier = modifier
            .background(trackColor),
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(progress.coerceIn(0f, 1f))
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
    color: Color = CinematicTheme.colors.accent,
    strokeWidth: Dp = 3.dp,
) {
    CircularProgressIndicator(
        modifier = modifier,
        color = color,
        strokeWidth = strokeWidth,
        trackColor = CinematicTheme.colors.surfaceContainerHighest,
    )
}

/**
 * Shimmer Loading Skeleton Box.
 */
@Composable
fun CinematicShimmerBox(
    modifier: Modifier = Modifier,
    shape: Shape = CinematicTheme.shapes.small,
    brush: Brush = CinematicTokens.shimmerBrush(),
) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(brush),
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
    shape: Shape = CinematicTheme.shapes.large,
    content: @Composable () -> Unit,
) {
    val colors = CinematicTheme.colors
    Surface(
        modifier = modifier,
        shape = shape,
        color = colors.elevatedSurface,
        border = BorderStroke(1.dp, colors.divider),
    ) {
        content()
    }
}

/**
 * Glass Elevated container for all modal dialogs.
 */
@Composable
fun KineticDialogSurface(
    modifier: Modifier = Modifier,
    shape: Shape = CinematicTheme.shapes.dialog,
    content: @Composable () -> Unit,
) {
    val colors = CinematicTheme.colors
    val motionEnabled = cinematicMotionEnabled()
    val progress = remember { Animatable(if (motionEnabled) 0f else 1f) }
    LaunchedEffect(motionEnabled) {
        if (motionEnabled && progress.value < 1f) {
            progress.animateTo(1f, CinematicTokens.dialogTween())
        } else if (!motionEnabled) {
            progress.snapTo(1f)
        }
    }
    val scale = 0.98f + (0.02f * progress.value)
    Surface(
        modifier = modifier.graphicsLayer {
            alpha = progress.value
            scaleX = scale
            scaleY = scale
        },
        shape = shape,
        color = colors.surface,
        border = BorderStroke(1.dp, colors.divider),
    ) {
        content()
    }
}

/**
 * Authoritative Kinetic Dialog conforming to the YKDS Glass Elevated standard.
 */
@Composable
fun KineticDialog(
    onDismissRequest: () -> Unit,
    title: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    message: String? = null,
    confirmText: String? = "Confirm",
    onConfirm: (() -> Unit)? = null,
    confirmEnabled: Boolean = true,
    dismissText: String? = "Cancel",
    onDismiss: (() -> Unit)? = onDismissRequest,
    isDestructive: Boolean = false,
    content: @Composable (() -> Unit)? = null,
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        KineticDialogSurface(
            modifier = modifier
                .fillMaxWidth(0.92f)
                .padding(vertical = 16.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (icon != null) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isDestructive) {
                                        CinematicTokens.Error.copy(alpha = 0.15f)
                                    } else {
                                        CinematicTokens.AccentGold.copy(alpha = 0.15f)
                                    },
                                )
                                .border(
                                    BorderStroke(
                                        1.dp,
                                        if (isDestructive) {
                                            CinematicTokens.Error.copy(alpha = 0.35f)
                                        } else {
                                            CinematicTokens.AccentGold.copy(alpha = 0.35f)
                                        },
                                    ),
                                    CircleShape,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = if (isDestructive) CinematicTokens.Error else CinematicTokens.AccentGold,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    Text(
                        text = title,
                        style = CinematicTokens.HeadlineMediumStyle.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            color = CinematicTokens.TextPrimary,
                        ),
                        modifier = Modifier.weight(1f),
                    )
                }

                if (message != null) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = message,
                        style = CinematicTokens.BodyMediumStyle.copy(
                            color = CinematicTokens.TextSecondary,
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                        ),
                    )
                }

                if (content != null) {
                    Spacer(modifier = Modifier.height(16.dp))
                    content()
                }

                Spacer(modifier = Modifier.height(24.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (dismissText != null && onDismiss != null) {
                        CinematicTextButton(
                            text = dismissText,
                            onClick = onDismiss,
                            contentColor = CinematicTokens.TextSecondary,
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    if (confirmText != null && onConfirm != null) {
                        if (isDestructive) {
                            val destructiveSource = remember { MutableInteractionSource() }
                            OutlinedButton(
                                interactionSource = destructiveSource,
                                onClick = onConfirm,
                                enabled = confirmEnabled,
                                shape = CinematicTokens.ShapeMedium,
                                border = BorderStroke(
                                    1.dp,
                                    if (confirmEnabled) {
                                        CinematicTokens.Error.copy(
                                            alpha =
                                            0.45f,
                                        )
                                    } else {
                                        CinematicTokens.Divider
                                    },
                                ),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = CinematicTokens.ErrorContainer,
                                    contentColor = CinematicTokens.Error,
                                    disabledContainerColor = CinematicTokens.Surface,
                                    disabledContentColor = CinematicTokens.TextSecondary.copy(alpha = 0.5f),
                                ),
                                modifier = Modifier
                                    .cinematicPressFeedback(destructiveSource, confirmEnabled)
                                    .sizeIn(minHeight = CinematicTokens.ControlTouchTarget),
                            ) {
                                Text(
                                    text = confirmText,
                                    style = CinematicTokens.LabelLargeStyle.copy(fontWeight = FontWeight.SemiBold),
                                )
                            }
                        } else {
                            CinematicPrimaryButton(
                                text = confirmText,
                                onClick = onConfirm,
                                enabled = confirmEnabled,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Standardized bottom sheet surface adhering to YKDS Glass Elevated.
 */
@Composable
fun CinematicModalSheetSurface(
    modifier: Modifier = Modifier,
    shape: Shape = CinematicTheme.shapes.sheet,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = CinematicTheme.colors
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        color = colors.surface,
        border = BorderStroke(1.dp, colors.divider),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            CinematicBottomSheetDragHandle()
            content()
        }
    }
}

// =============================================================================
// 6. Landscape Cards & Section Components
// =============================================================================

/**
 * Cinematic 16:9 Landscape Card.
 *
 * Typically used for "Continue Watching", episodes, and wide banner content.
 * Supports image content slot, duration badge, progress bar, play button overlay,
 * and optional title/subtitle underneath.
 */
@Composable
fun CinematicLandscapeCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    subtitle: String? = null,
    durationBadge: String? = null,
    progressFraction: Float? = null,
    showPlayOverlay: Boolean = false,
    imageContent: @Composable BoxScope.() -> Unit,
) {
    val colors = CinematicTheme.colors
    val playOverlay: (@Composable BoxScope.() -> Unit)? = if (showPlayOverlay) {
        {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(colors.canvas.copy(alpha = 0.75f))
                    .border(BorderStroke(1.dp, colors.divider), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = "Play",
                    tint = colors.accent,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    } else {
        null
    }

    val pressSource = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .width(260.dp)
            .cinematicPressScale(pressSource)
            .clickable(
                interactionSource = pressSource,
                indication = androidx.compose.foundation.LocalIndication.current,
                onClick = onClick,
            ),
    ) {
        CinematicEpisodeCard(
            modifier = Modifier.fillMaxWidth(),
            shape = CinematicTheme.shapes.card,
            progressFraction = progressFraction,
            durationBadge = durationBadge,
            centerOverlay = playOverlay,
            content = imageContent,
        )

        if (title != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = title,
                style = CinematicTokens.TitleMediumStyle.copy(
                    fontSize = 14.sp,
                    lineHeight = 18.sp,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (subtitle != null) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = CinematicTokens.BodySmallStyle.copy(
                    color = CinematicTokens.TextSecondary,
                    fontSize = 12.sp,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Badge styling variants.
 */
enum class CinematicBadgeVariant {
    Primary,
    Secondary,
    Gold,
    Success,
    Warning,
    Error,
    Neutral,
    Outline,
}

/**
 * Unified Cinematic Badge component.
 */
@Composable
fun CinematicBadge(
    text: String,
    modifier: Modifier = Modifier,
    variant: CinematicBadgeVariant = CinematicBadgeVariant.Secondary,
    shape: Shape = CinematicTheme.shapes.small,
    leadingIcon: ImageVector? = null,
) {
    val colors = CinematicTheme.colors
    val (backgroundColor, textColor, borderColor) = when (variant) {
        CinematicBadgeVariant.Primary -> Triple(colors.accent, colors.onAccent, null)
        CinematicBadgeVariant.Secondary -> Triple(colors.secondaryContainer, CinematicTokens.TextPrimary, null)
        CinematicBadgeVariant.Gold -> Triple(
            colors.accent.copy(alpha = 0.2f),
            colors.accent,
            colors.accent.copy(alpha = 0.4f),
        )
        CinematicBadgeVariant.Success -> Triple(
            CinematicTokens.Success.copy(alpha = 0.18f),
            CinematicTokens.Success,
            CinematicTokens.Success.copy(alpha = 0.4f),
        )
        CinematicBadgeVariant.Warning -> Triple(
            CinematicTokens.Warning.copy(alpha = 0.18f),
            CinematicTokens.Warning,
            CinematicTokens.Warning.copy(alpha = 0.4f),
        )
        CinematicBadgeVariant.Error -> Triple(
            CinematicTokens.Error.copy(alpha = 0.18f),
            CinematicTokens.Error,
            CinematicTokens.Error.copy(alpha = 0.4f),
        )
        CinematicBadgeVariant.Neutral -> Triple(
            CinematicTokens.SurfaceContainerHighest,
            CinematicTokens.TextSecondary,
            null,
        )
        CinematicBadgeVariant.Outline -> Triple(
            Color.Transparent,
            CinematicTokens.TextPrimary,
            CinematicTokens.SubtleBorder,
        )
    }

    Surface(
        modifier = modifier,
        shape = shape,
        color = backgroundColor,
        border = borderColor?.let { BorderStroke(1.dp, it) },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = textColor,
                    modifier = Modifier.size(11.dp),
                )
            }
            Text(
                text = text,
                style = CinematicTokens.LabelTagStyle.copy(
                    color = textColor,
                    fontSize = 10.sp,
                    lineHeight = 12.sp,
                ),
            )
        }
    }
}

/**
 * Compact Genre Pill Chip.
 */
@Composable
fun CinematicGenreChip(
    text: String,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val colors = CinematicTheme.colors
    val containerColor = colors.surface
    val borderColor = if (selected) colors.accent else colors.divider
    val textColor = if (selected) colors.accentText else CinematicTokens.TextSecondary

    val baseModifier = modifier
        .then(if (onClick != null) Modifier.heightIn(min = CinematicTokens.ControlTouchTarget) else Modifier)
        .clip(CinematicTokens.ShapePill)
        .background(containerColor)
        .border(BorderStroke(1.dp, borderColor), CinematicTokens.ShapePill)

    val finalModifier = if (onClick != null) {
        baseModifier.clickable(role = Role.Button, onClick = onClick)
    } else {
        baseModifier
    }

    Box(
        modifier = finalModifier.padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = CinematicTokens.LabelMediumStyle.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = textColor,
                fontSize = 12.sp,
            ),
        )
    }
}

/**
 * Standardized Cinematic Section Header with accent bar and optional action.
 */
@Composable
fun CinematicSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    badgeText: String? = null,
    actionText: String? = null,
    onActionClick: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = CinematicTokens.OuterMarginPhone, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f, fill = false)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = title,
                    style = CinematicTokens.SectionHeadingStyle,
                    color = CinematicTokens.TextPrimary,
                )
                if (badgeText != null) {
                    CinematicBadge(
                        text = badgeText,
                        variant = CinematicBadgeVariant.Secondary,
                    )
                }
            }
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = CinematicTokens.BodySmallStyle.copy(
                        color = CinematicTokens.TextSecondary,
                    ),
                )
            }
        }

        if (actionText != null && onActionClick != null) {
            CinematicTextButton(
                text = actionText,
                onClick = onActionClick,
                icon = Icons.AutoMirrored.Outlined.ArrowForward,
            )
        }
    }
}

// =============================================================================
// 7. Loading Placeholders & Skeletons
// =============================================================================

/**
 * Poster card shimmer placeholder skeleton (2:3 standard anime poster aspect).
 */
@Composable
fun CinematicPosterPlaceholder(
    modifier: Modifier = Modifier,
    aspectRatio: Float = 2f / 3f,
    shape: Shape = CinematicTokens.ShapeMedium,
) {
    Box(
        modifier = modifier
            .aspectRatio(aspectRatio)
            .clip(shape)
            .border(BorderStroke(1.dp, CinematicTokens.SubtleBorder), shape)
            .background(CinematicTokens.shimmerBrush()),
    )
}

/**
 * Landscape card shimmer placeholder skeleton (16:9 banner aspect).
 */
@Composable
fun CinematicLandscapePlaceholder(
    modifier: Modifier = Modifier,
    aspectRatio: Float = 16f / 9f,
    shape: Shape = CinematicTokens.ShapeMedium,
) {
    Column(
        modifier = modifier.width(260.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(aspectRatio)
                .clip(shape)
                .border(BorderStroke(1.dp, CinematicTokens.SubtleBorder), shape)
                .background(CinematicTokens.shimmerBrush()),
        )
        Spacer(modifier = Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth(0.75f)
                .height(14.dp)
                .clip(CinematicTokens.ShapeSmall)
                .background(CinematicTokens.shimmerBrush()),
        )
        Spacer(modifier = Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth(0.4f)
                .height(12.dp)
                .clip(CinematicTokens.ShapeSmall)
                .background(CinematicTokens.shimmerBrush()),
        )
    }
}

/**
 * Horizontal Rail shimmer placeholder skeleton.
 */
@Composable
fun CinematicRailPlaceholder(
    modifier: Modifier = Modifier,
    itemCount: Int = 4,
    isLandscape: Boolean = false,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(width = 3.dp, height = 18.dp)
                    .clip(CinematicTokens.ShapePill)
                    .background(CinematicTokens.shimmerBrush()),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(width = 140.dp, height = 18.dp)
                    .clip(CinematicTokens.ShapeSmall)
                    .background(CinematicTokens.shimmerBrush()),
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(itemCount) {
                if (isLandscape) {
                    CinematicLandscapePlaceholder()
                } else {
                    CinematicPosterPlaceholder(
                        modifier = Modifier.width(130.dp),
                    )
                }
            }
        }
    }
}

/**
 * Reusable content-shaped loading skeleton for anime & manga detail screens.
 */
@Composable
fun MediaDetailLoadingSkeleton(
    modifier: Modifier = Modifier,
) {
    val brush = CinematicTokens.shimmerBrush()
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(CinematicTheme.colors.canvas),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
        userScrollEnabled = false,
    ) {
        item(key = "detail_hero") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.Top,
            ) {
                CinematicShimmerBox(
                    modifier = Modifier
                        .width(110.dp)
                        .aspectRatio(CinematicTokens.PosterAspectRatio),
                    shape = CinematicTheme.shapes.poster,
                    brush = brush,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CinematicShimmerBox(
                        modifier = Modifier
                            .fillMaxWidth(0.92f)
                            .height(22.dp),
                        brush = brush,
                    )
                    CinematicShimmerBox(
                        modifier = Modifier
                            .fillMaxWidth(0.62f)
                            .height(16.dp),
                        brush = brush,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CinematicShimmerBox(
                            modifier = Modifier
                                .width(54.dp)
                                .height(24.dp),
                            shape = CinematicTheme.shapes.pill,
                            brush = brush,
                        )
                        CinematicShimmerBox(
                            modifier = Modifier
                                .width(66.dp)
                                .height(24.dp),
                            shape = CinematicTheme.shapes.pill,
                            brush = brush,
                        )
                        CinematicShimmerBox(
                            modifier = Modifier
                                .width(50.dp)
                                .height(24.dp),
                            shape = CinematicTheme.shapes.pill,
                            brush = brush,
                        )
                    }
                }
            }
        }

        item(key = "detail_actions") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                repeat(3) {
                    CinematicShimmerBox(
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp),
                        shape = CinematicTheme.shapes.medium,
                        brush = brush,
                    )
                }
            }
        }

        item(key = "detail_synopsis") {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CinematicShimmerBox(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(14.dp),
                    brush = brush,
                )
                CinematicShimmerBox(
                    modifier = Modifier
                        .fillMaxWidth(0.94f)
                        .height(14.dp),
                    brush = brush,
                )
                CinematicShimmerBox(
                    modifier = Modifier
                        .fillMaxWidth(0.68f)
                        .height(14.dp),
                    brush = brush,
                )
            }
        }

        items(count = 5, key = { "detail_row_$it" }) { index ->
            val titleFraction = when (index % 3) {
                0 -> 0.84f
                1 -> 0.70f
                else -> 0.78f
            }
            val subtitleFraction = when (index % 3) {
                0 -> 0.48f
                1 -> 0.56f
                else -> 0.40f
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CinematicShimmerBox(
                    modifier = Modifier
                        .size(width = 72.dp, height = 46.dp),
                    shape = CinematicTheme.shapes.small,
                    brush = brush,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    CinematicShimmerBox(
                        modifier = Modifier
                            .fillMaxWidth(titleFraction)
                            .height(15.dp),
                        brush = brush,
                    )
                    CinematicShimmerBox(
                        modifier = Modifier
                            .fillMaxWidth(subtitleFraction)
                            .height(12.dp),
                        brush = brush,
                    )
                }
            }
        }
    }
}

/**
 * Reusable poster-grid loading skeleton for Browse / Search screens.
 */
@Composable
fun PosterGridLoadingSkeleton(
    columns: Int = 3,
    rows: Int = 4,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(12.dp),
) {
    val safeColumns = columns.coerceAtLeast(1)
    val totalItems = safeColumns * rows.coerceAtLeast(1)
    val brush = CinematicTokens.shimmerBrush()
    LazyVerticalGrid(
        columns = GridCells.Fixed(safeColumns),
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = modifier
            .fillMaxSize()
            .background(CinematicTheme.colors.canvas),
        userScrollEnabled = false,
    ) {
        items(
            count = totalItems,
            key = { "poster_grid_skeleton_$it" },
            contentType = { "poster_grid_skeleton_item" },
        ) { index ->
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                CinematicShimmerBox(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(CinematicTokens.PosterAspectRatio),
                    shape = CinematicTheme.shapes.poster,
                    brush = brush,
                )
                CinematicShimmerBox(
                    modifier = Modifier
                        .fillMaxWidth(if (index % 2 == 0) 0.88f else 0.72f)
                        .height(13.dp),
                    brush = brush,
                )
                CinematicShimmerBox(
                    modifier = Modifier
                        .fillMaxWidth(0.48f)
                        .height(11.dp),
                    brush = brush,
                )
            }
        }
    }
}

/**
 * Reusable row-list loading skeleton for Extension Hub, Sources, and Tracker Search screens.
 */
@Composable
fun ListRowsLoadingSkeleton(
    rowCount: Int = 6,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
) {
    val brush = CinematicTokens.shimmerBrush()
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(CinematicTheme.colors.canvas),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(14.dp),
        userScrollEnabled = false,
    ) {
        items(
            count = rowCount.coerceAtLeast(0),
            key = { "list_row_skeleton_$it" },
            contentType = { "list_row_skeleton_item" },
        ) { index ->
            val titleFraction = when (index % 3) {
                0 -> 0.78f
                1 -> 0.60f
                else -> 0.70f
            }
            val subtitleFraction = when (index % 3) {
                0 -> 0.48f
                1 -> 0.38f
                else -> 0.54f
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CinematicShimmerBox(
                    modifier = Modifier.size(44.dp),
                    shape = CinematicTheme.shapes.small,
                    brush = brush,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    CinematicShimmerBox(
                        modifier = Modifier
                            .fillMaxWidth(titleFraction)
                            .height(15.dp),
                        brush = brush,
                    )
                    CinematicShimmerBox(
                        modifier = Modifier
                            .fillMaxWidth(subtitleFraction)
                            .height(12.dp),
                        brush = brush,
                    )
                }
                CinematicShimmerBox(
                    modifier = Modifier
                        .width(64.dp)
                        .height(28.dp),
                    shape = CinematicTheme.shapes.pill,
                    brush = brush,
                )
            }
        }
    }
}

// =============================================================================
// 8. Empty & Error States
// =============================================================================

/**
 * Cinematic Empty State with icon container, headline, description, and action button.
 */
@Composable
fun CinematicEmptyState(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector = Icons.Outlined.Info,
    actionText: String? = null,
    onActionClick: (() -> Unit)? = null,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(16.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(CinematicTokens.SurfaceContainer)
                    .border(BorderStroke(1.dp, CinematicTokens.SubtleBorder), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = CinematicTokens.TextMuted,
                    modifier = Modifier.size(32.dp),
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = title,
                style = CinematicTokens.HeadlineMediumStyle.copy(
                    fontSize = 18.sp,
                    color = CinematicTokens.TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                ),
                textAlign = TextAlign.Center,
            )
            if (subtitle != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = subtitle,
                    style = CinematicTokens.BodyMediumStyle.copy(
                        color = CinematicTokens.TextSecondary,
                        fontSize = 14.sp,
                    ),
                    textAlign = TextAlign.Center,
                )
            }
            if (actionText != null && onActionClick != null) {
                Spacer(modifier = Modifier.height(20.dp))
                CinematicPrimaryButton(
                    text = actionText,
                    onClick = onActionClick,
                )
            }
        }
    }
}

/**
 * Cinematic Error State with error badge, headline, message, and retry button.
 */
@Composable
fun CinematicErrorState(
    message: String,
    modifier: Modifier = Modifier,
    title: String = "Something Went Wrong",
    onRetry: (() -> Unit)? = null,
    retryText: String = "Try Again",
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(16.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(CinematicTokens.Error.copy(alpha = 0.12f))
                    .border(BorderStroke(1.dp, CinematicTokens.Error.copy(alpha = 0.35f)), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.ErrorOutline,
                    contentDescription = null,
                    tint = CinematicTokens.Error,
                    modifier = Modifier.size(32.dp),
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = title,
                style = CinematicTokens.HeadlineMediumStyle.copy(
                    fontSize = 18.sp,
                    color = CinematicTokens.TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                ),
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = message,
                style = CinematicTokens.BodyMediumStyle.copy(
                    color = CinematicTokens.TextSecondary,
                    fontSize = 14.sp,
                ),
                textAlign = TextAlign.Center,
            )
            if (onRetry != null) {
                Spacer(modifier = Modifier.height(20.dp))
                CinematicPrimaryButton(
                    text = retryText,
                    onClick = onRetry,
                    icon = Icons.Outlined.Refresh,
                )
            }
        }
    }
}

@Composable
fun cinematicSwitchColors(): SwitchColors {
    val colors = CinematicTheme.colors
    return SwitchDefaults.colors(
        checkedThumbColor = colors.onAccent,
        checkedTrackColor = colors.accent,
        checkedBorderColor = colors.accent,
        uncheckedThumbColor = CinematicTokens.TextSecondary,
        uncheckedTrackColor = colors.elevatedSurface,
        uncheckedBorderColor = colors.divider,
        disabledCheckedThumbColor = colors.onAccent.copy(alpha = 0.5f),
        disabledCheckedTrackColor = colors.accent.copy(alpha = 0.4f),
        disabledUncheckedThumbColor = CinematicTokens.TextMuted,
        disabledUncheckedTrackColor = colors.surface,
    )
}

@Composable
fun cinematicRadioColors(): RadioButtonColors {
    val colors = CinematicTheme.colors
    return RadioButtonDefaults.colors(
        selectedColor = colors.accent,
        unselectedColor = CinematicTokens.TextSecondary,
        disabledSelectedColor = colors.accent.copy(alpha = 0.5f),
        disabledUnselectedColor = CinematicTokens.TextMuted,
    )
}

@Composable
fun cinematicOutlinedTextFieldColors(): TextFieldColors {
    val colors = CinematicTheme.colors
    return OutlinedTextFieldDefaults.colors(
        focusedTextColor = CinematicTokens.TextPrimary,
        unfocusedTextColor = CinematicTokens.TextPrimary,
        disabledTextColor = CinematicTokens.TextMuted,
        focusedContainerColor = colors.surface,
        unfocusedContainerColor = colors.surface,
        focusedBorderColor = colors.accent,
        unfocusedBorderColor = colors.divider,
        errorBorderColor = CinematicTokens.Error,
        focusedLabelColor = colors.accent,
        unfocusedLabelColor = CinematicTokens.TextSecondary,
        focusedPlaceholderColor = CinematicTokens.TextSecondary,
        unfocusedPlaceholderColor = CinematicTokens.TextSecondary,
        cursorColor = colors.accent,
    )
}

/** Stable, cache-free placeholder for missing or failed poster and landscape artwork. */
@Composable
fun CinematicArtworkFallback(
    title: String,
    modifier: Modifier = Modifier,
    aspectRatio: Float = CinematicTokens.PosterAspectRatio,
    shape: Shape = CinematicTokens.ShapePosterV2,
) {
    Box(
        modifier = modifier
            .aspectRatio(aspectRatio)
            .clip(shape)
            .background(CinematicTokens.ElevatedGraphite)
            .semantics { contentDescription = "$title artwork unavailable" },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = title.trim().take(1).uppercase(),
            style = CinematicTokens.DisplayHeroStyle.copy(color = CinematicTokens.TextSecondary),
        )
    }
}

/** Stable transition identity. Never derive this key from artwork URL or load order. */
data class CinematicArtworkTransitionKey(val canonicalAnimeId: Long)

fun canonicalAnimeTransitionKey(
    localAnimeId: Long?,
    mediaId: Long? = null,
    fallbackKey: String? = null,
): CinematicArtworkTransitionKey {
    val id = when {
        localAnimeId != null && localAnimeId > 0L -> localAnimeId
        mediaId != null && mediaId > 0L -> -mediaId
        !fallbackKey.isNullOrBlank() -> fallbackKey.hashCode().toLong()
        else -> 0L
    }
    return CinematicArtworkTransitionKey(id)
}

/** Crossfade fallback for shared artwork when no shared-element scope is available. */
@Composable
fun CinematicArtworkTransition(
    key: CinematicArtworkTransitionKey,
    artworkLoaded: Boolean,
    modifier: Modifier = Modifier,
    snap: Boolean = false,
    fallbackContent: @Composable () -> Unit,
    artworkContent: @Composable () -> Unit,
) {
    androidx.compose.animation.Crossfade(
        targetState = key to artworkLoaded,
        modifier = modifier,
        animationSpec = if (!snap && cinematicMotionEnabled()) {
            tween(CinematicTokens.DurationSharedArtworkMs, easing = CinematicTokens.EasingDecelerate)
        } else {
            snap()
        },
        label = "cinematicArtworkTransition",
    ) { (_, loaded) ->
        if (loaded) artworkContent() else fallbackContent()
    }
}

/**
 * Single-request Coil artwork with canonical-ID crossfade and [CinematicArtworkFallback].
 * Memory-cached images and reduced-motion states resolve immediately without blank flashes.
 */
@Composable
fun CinematicAsyncArtwork(
    transitionKey: CinematicArtworkTransitionKey,
    model: Any?,
    title: String,
    modifier: Modifier = Modifier,
    aspectRatio: Float? = CinematicTokens.PosterAspectRatio,
    shape: Shape = CinematicTokens.ShapePoster,
    contentDescription: String? = title,
    contentScale: ContentScale = ContentScale.Crop,
    filterQuality: FilterQuality = FilterQuality.Medium,
) {
    val context = LocalContext.current
    val hasModel = model != null && (model !is String || model.isNotBlank())
    val aspectModifier = if (aspectRatio != null && aspectRatio > 0f) {
        Modifier.aspectRatio(aspectRatio)
    } else {
        Modifier
    }
    val fallbackAspect = aspectRatio?.takeIf { it > 0f } ?: CinematicTokens.PosterAspectRatio
    val fallbackSemantics = if (contentDescription == null) Modifier.clearAndSetSemantics {} else Modifier

    val sizeResolver = rememberConstraintsSizeResolver()
    Box(
        modifier = modifier
            .then(aspectModifier)
            .clip(shape)
            .background(CinematicTokens.Surface)
            .then(sizeResolver),
    ) {
        if (!hasModel) {
            CinematicArtworkFallback(
                title = title,
                modifier = Modifier.fillMaxSize().then(fallbackSemantics),
                aspectRatio = fallbackAspect,
                shape = shape,
            )
        } else {
            val request = remember(model, context, sizeResolver) {
                (if (model is ImageRequest) model.newBuilder() else ImageRequest.Builder(context).data(model))
                    .size(sizeResolver)
                    .precision(Precision.INEXACT)
                    .allowHardware(true)
                    .crossfade(false)
                    .build()
            }
            var loaded by remember(transitionKey, request) { mutableStateOf(false) }
            var fromMemory by remember(transitionKey, request) { mutableStateOf(false) }
            var failed by remember(transitionKey, request) { mutableStateOf(false) }
            val painter = rememberAsyncImagePainter(
                model = request,
                filterQuality = filterQuality,
                onSuccess = {
                    loaded = true
                    failed = false
                    fromMemory = it.result.dataSource == DataSource.MEMORY_CACHE
                },
                onError = {
                    loaded = false
                    failed = true
                },
            )
            CinematicArtworkTransition(
                key = transitionKey,
                artworkLoaded = loaded && !failed,
                snap = fromMemory,
                modifier = Modifier.fillMaxSize(),
                fallbackContent = {
                    CinematicArtworkFallback(
                        title = title,
                        modifier = Modifier.fillMaxSize().then(fallbackSemantics),
                        aspectRatio = fallbackAspect,
                        shape = shape,
                    )
                },
                artworkContent = {
                    Image(
                        painter = painter,
                        contentDescription = contentDescription,
                        contentScale = contentScale,
                        modifier = Modifier.fillMaxSize(),
                    )
                },
            )
        }
    }
}

/** Shared search field with a labeled clear action and theme-owned focus treatment. */
@Composable
fun CinematicSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    clearLabel: String = "Clear search",
    enabled: Boolean = true,
    keyboardOptions: androidx.compose.foundation.text.KeyboardOptions =
        androidx.compose.foundation.text.KeyboardOptions.Default,
    keyboardActions: androidx.compose.foundation.text.KeyboardActions =
        androidx.compose.foundation.text.KeyboardActions.Default,
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = modifier.fillMaxWidth().sizeIn(minHeight = CinematicTokens.ControlTouchTarget),
        enabled = enabled,
        singleLine = true,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        shape = CinematicTheme.shapes.groupedSurface,
        label = { Text(label) },
        placeholder = placeholder?.let { value -> { Text(value) } },
        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
        trailingIcon = if (query.isNotEmpty()) {
            {
                CinematicIconButton(
                    icon = Icons.Outlined.Close,
                    contentDescription = clearLabel,
                    onClick = { onQueryChange("") },
                    enabled = enabled,
                    containerColor = Color.Transparent,
                    size = CinematicTokens.CompactIconSurface,
                    iconSize = 20.dp,
                )
            }
        } else {
            null
        },
        colors = cinematicOutlinedTextFieldColors(),
    )
}

/** Reusable settings row; caller owns preference state and any trailing control. */
@Composable
fun CinematicSettingsRow(
    title: String,
    modifier: Modifier = Modifier,
    summary: String? = null,
    enabled: Boolean = true,
    selected: Boolean? = null,
    onClick: (() -> Unit)? = null,
    trailingContent: (@Composable (enabled: Boolean) -> Unit)? = null,
) {
    val rowModifier = modifier
        .fillMaxWidth()
        .sizeIn(minHeight = CinematicTokens.SettingsRowMinHeight)
        .then(
            if (onClick != null) {
                Modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            } else {
                Modifier
            },
        )
        .semantics {
            if (selected != null) this.selected = selected
            if (!enabled) this.disabled()
        }
    Row(
        modifier = rowModifier.padding(
            horizontal = CinematicTokens.RowHorizontalPadding,
            vertical = CinematicTokens.RowVerticalPadding,
        ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(CinematicTokens.SpacingMedium),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = CinematicTokens.AnimeTitleMediumStyle,
                color = if (enabled) CinematicTokens.TextPrimary else CinematicTokens.Disabled,
            )
            if (summary != null) {
                Text(
                    text = summary,
                    style = CinematicTokens.SupportingStyle,
                    color = CinematicTokens.TextSecondary,
                )
            }
        }
        if (selected == true) {
            Icon(
                imageVector = Icons.Outlined.Check,
                contentDescription = null,
                tint = CinematicTheme.colors.accent,
                modifier = Modifier.size(20.dp),
            )
        }
        trailingContent?.invoke(enabled)
    }
}
