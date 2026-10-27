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

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Shared cinematic design tokens for Yakusoku.
 *
 * Centralizes layout metrics, corner radii, elevation, gradient scrims,
 * and semantic color constants inspired by modern dark streaming platforms.
 */
object CinematicTokens {

    // =========================================================================
    // 1. Color Palette (Cinematic Dark Baseline)
    // =========================================================================

    val BackgroundDark = Color(0xFF0D0E12)
    val SurfaceDark = Color(0xFF16171E)
    val SurfaceVariantDark = Color(0xFF1F2029)
    val PrimaryAccent = Color(0xFFE50914) // Netflix crimson
    val TextPrimaryDark = Color(0xFFF5F5F7)
    val TextSecondaryDark = Color(0xFFA0A0AB)
    val BorderDark = Color(0xFF2E303A)
    val StarGold = Color(0xFFFFB800)

    // =========================================================================
    // 2. Corner Radii
    // =========================================================================

    val RadiusSmall: Dp = 6.dp
    val RadiusMedium: Dp = 10.dp
    val RadiusPoster: Dp = 12.dp
    val RadiusCard: Dp = 14.dp
    val RadiusLarge: Dp = 16.dp
    val RadiusPill: Dp = 24.dp
    val RadiusFull: Dp = 999.dp

    val ShapeSmall = RoundedCornerShape(RadiusSmall)
    val ShapeMedium = RoundedCornerShape(RadiusMedium)
    val ShapePoster = RoundedCornerShape(RadiusPoster)
    val ShapeCard = RoundedCornerShape(RadiusCard)
    val ShapeLarge = RoundedCornerShape(RadiusLarge)
    val ShapePill = RoundedCornerShape(RadiusPill)

    // =========================================================================
    // 3. Spacing & Insets
    // =========================================================================

    val SpacingTiny: Dp = 4.dp
    val SpacingSmall: Dp = 8.dp
    val SpacingMedium: Dp = 12.dp
    val SpacingNormal: Dp = 16.dp
    val SpacingLarge: Dp = 20.dp
    val SpacingXLarge: Dp = 24.dp

    val ScreenPaddingHorizontal: Dp = 16.dp
    val ScreenPaddingVertical: Dp = 12.dp

    // =========================================================================
    // 4. Card & Poster Dimensions
    // =========================================================================

    val PosterWidth: Dp = 138.dp
    val PosterAspectRatio: Float = 2f / 3f

    val HeroHeight: Dp = 430.dp
    val ContinueWatchingWidth: Dp = 224.dp
    val ContinueWatchingThumbnailHeight: Dp = 126.dp

    val ScheduleThumbnailWidth: Dp = 80.dp

    // =========================================================================
    // 5. Shared Gradients & Scrims
    // =========================================================================

    /**
     * Vertical scrim gradient for the Hero Banner to ensure legibility of titles and CTA buttons.
     */
    fun heroScrim(backgroundColor: Color): Brush {
        return Brush.verticalGradient(
            0.0f to Color.Black.copy(alpha = 0.55f),
            0.35f to Color.Transparent,
            0.70f to backgroundColor.copy(alpha = 0.75f),
            1.0f to backgroundColor,
        )
    }

    /**
     * Bottom overlay gradient for thumbnail cards with subtitle/title overlays.
     */
    fun bottomCardScrim(): Brush {
        return Brush.verticalGradient(
            0.0f to Color.Transparent,
            0.5f to Color.Black.copy(alpha = 0.45f),
            1.0f to Color.Black.copy(alpha = 0.85f),
        )
    }

    /**
     * Shimmer placeholder brush for smooth loading skeleton transitions.
     */
    @Composable
    fun shimmerBrush(
        targetValue: Float = 1000f,
    ): Brush {
        val isDark = isSystemInDarkTheme()
        val shimmerColors = if (isDark) {
            listOf(
                Color(0xFF1E2028),
                Color(0xFF2C2E3A),
                Color(0xFF1E2028),
            )
        } else {
            listOf(
                Color(0xFFE2E4EB),
                Color(0xFFF0F1F7),
                Color(0xFFE2E4EB),
            )
        }

        val transition = rememberInfiniteTransition(label = "shimmerTransition")
        val translateAnim by transition.animateFloat(
            initialValue = 0f,
            targetValue = targetValue,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1100, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "shimmerTranslate",
        )

        return Brush.linearGradient(
            colors = shimmerColors,
            start = Offset.Zero,
            end = Offset(x = translateAnim, y = translateAnim),
        )
    }

    // =========================================================================
    // 6. Typography Helpers
    // =========================================================================

    @Composable
    fun sectionTitleStyle(): TextStyle = MaterialTheme.typography.titleLarge.copy(
        fontWeight = FontWeight.Bold,
        fontSize = 19.sp,
        letterSpacing = (-0.2).sp,
        color = MaterialTheme.colorScheme.onBackground,
    )

    @Composable
    fun cardTitleStyle(): TextStyle = MaterialTheme.typography.bodyMedium.copy(
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        color = MaterialTheme.colorScheme.onBackground,
    )

    @Composable
    fun cardSubtitleStyle(): TextStyle = MaterialTheme.typography.bodySmall.copy(
        fontSize = 11.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
