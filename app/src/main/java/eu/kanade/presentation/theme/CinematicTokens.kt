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

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Authoritative cinematic design tokens for Yakusoku.
 *
 * Grounded in the seven-screen Google Stitch designs and sampled brand identity.
 * Centralizes layout metrics, corner radii, elevation, gradient scrims,
 * motion specifications, typography hierarchy, and canonical color palette.
 */
object CinematicTokens {

    // =========================================================================
    // 1. Canonical Reference Palette (Google Stitch Master Tokens)
    // =========================================================================

    /** Background: Authoritative dark canvas base tone (#111318) */
    val Background = Color(0xFF111318)

    /** Surface: Card containers and primary content rail surfaces (#1A1B21) */
    val Surface = Color(0xFF1A1B21)

    /** Surface Container: General containers, search input backgrounds, and chips (#1E2025) */
    val SurfaceContainer = Color(0xFF1E2025)

    /** Elevated Surface: Modal bottom sheets, dialogs, and elevated action panels (#282A2F) */
    val ElevatedSurface = Color(0xFF282A2F)

    /** Primary Coral: Signature Torii gate horizon accent, CTA buttons, active tabs, progress (#F55D69) */
    val PrimaryCoral = Color(0xFFF55D69)

    /** Coral Container: Subdued deep red surface for selected pills and active tags (#3D1418) */
    val CoralContainer = Color(0xFF3D1418)

    /** Accent Gold: Community ratings, score stars, and golden premiere badges (#FFB800) */
    val AccentGold = Color(0xFFFFB800)

    /** Primary Text: Crisp, high-contrast primary typography (#E2E2E9) */
    val TextPrimary = Color(0xFFE2E2E9)

    /** Secondary Text: Subtitles, metadata labels, and inactive iconography (#A5A5AD) */
    val TextSecondary = Color(0xFFA5A5AD)

    /** Subtle Border: Restrained 1dp charcoal-slate outline for clean subtle boundary definition (#282A33) */
    val SubtleBorder = Color(0xFF282A33)

    // =========================================================================
    // Specialized Tones with Clear Semantic Roles
    // =========================================================================

    /** Canvas Deep Dark: Master logo squircle & 0-light MPV video player canvas (#08090B) */
    val CanvasDeepDark = Color(0xFF08090B)

    /** Surface Container Lowest: Deepest surface for video frame previews and badge backing (#0C0E13) */
    val SurfaceContainerLowest = Color(0xFF0C0E13)

    /** Surface Container Highest: Elevated surface variant, inactive progress tracks, and switches (#33353A) */
    val SurfaceContainerHighest = Color(0xFF33353A)

    /** Secondary Container: Deep rose container for "NEW SOON" badges and franchise sync pills (#6A383B) */
    val SecondaryContainer = Color(0xFF6A383B)

    /** On Primary Container: Deep text on coral container (#5B0012) */
    val OnPrimaryContainer = Color(0xFF5B0012)

    /** On Secondary Container: Light rose text on secondary container (#E7A3A6) */
    val OnSecondaryContainer = Color(0xFFE7A3A6)

    /** On Primary Coral: Pure white text/icon color for high-emphasis coral buttons (#FFFFFF) */
    val OnPrimaryCoral = Color(0xFFFFFFFF)

    /** Warm Ivory: Logo lettering, brand wordmark, and crisp light elements (#F4EEE6) */
    val WarmIvory = Color(0xFFF4EEE6)

    /** Outline Variant: Muted secondary border for active filter chips and focus rings (#594141) */
    val OutlineVariant = Color(0xFF594141)

    // =========================================================================
    // Backward-Compatibility Aliases
    // =========================================================================

    val InkBlack = CanvasDeepDark
    val MidnightCharcoal = Surface
    val DeepSlate = ElevatedSurface
    val YakusokuCoral = PrimaryCoral
    val MutedGray = TextSecondary
    val SoftBorder = SubtleBorder
    val StarGold = AccentGold

    val BackgroundDark = Background
    val SurfaceDark = Surface
    val SurfaceVariantDark = SurfaceContainerHighest
    val PrimaryAccent = PrimaryCoral
    val TextPrimaryDark = TextPrimary
    val TextSecondaryDark = TextSecondary
    val BorderDark = SubtleBorder

    // =========================================================================
    // 2. Corner Radii & Geometries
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
    // 3. Spacing & Insets Scale
    // =========================================================================

    val SpacingTiny: Dp = 4.dp
    val SpacingSmall: Dp = 8.dp
    val SpacingMedium: Dp = 12.dp
    val SpacingNormal: Dp = 16.dp
    val SpacingLarge: Dp = 20.dp
    val SpacingXLarge: Dp = 24.dp
    val SpacingSection: Dp = 32.dp

    val ScreenPaddingHorizontal: Dp = 16.dp
    val ScreenPaddingVertical: Dp = 12.dp

    // =========================================================================
    // 4. Content Dimensions
    // =========================================================================

    val PosterWidth: Dp = 138.dp
    val PosterAspectRatio: Float = 2f / 3f

    val HeroHeight: Dp = 420.dp
    val ContinueWatchingWidth: Dp = 224.dp
    val ContinueWatchingThumbnailHeight: Dp = 126.dp

    val ScheduleThumbnailWidth: Dp = 80.dp

    // =========================================================================
    // 5. Shared Gradients & Scrims
    // =========================================================================

    /**
     * Vertical multi-stop scrim gradient for the Hero Banner ensuring legibility of titles and CTAs.
     */
    fun heroScrim(backgroundColor: Color = Background): Brush {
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
                Color(0xFF1E2025),
                Color(0xFF2C2E3A),
                Color(0xFF1E2025),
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
    // 6. Typography Scale & Hierarchy
    // =========================================================================

    val DisplayHeroStyle = TextStyle(
        fontWeight = FontWeight.ExtraBold,
        fontSize = 36.sp,
        lineHeight = 44.sp,
        letterSpacing = (-0.5).sp,
        color = WarmIvory,
    )

    val DisplayHeroMobileStyle = TextStyle(
        fontWeight = FontWeight.ExtraBold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.4).sp,
        color = WarmIvory,
    )

    val ScreenHeadingStyle = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.3).sp,
        color = Color.Unspecified,
    )

    val SectionHeadingStyle = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.2).sp,
        color = Color.Unspecified,
    )

    val AnimeTitleMediumStyle = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.sp,
        color = Color.Unspecified,
    )

    val AnimeTitleSmallStyle = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.sp,
        color = Color.Unspecified,
    )

    val BodyLargeStyle = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        color = Color.Unspecified,
    )

    val BodyMediumStyle = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        color = Color.Unspecified,
    )

    val BodySmallStyle = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        color = Color.Unspecified,
    )

    val LabelLargeStyle = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.1.sp,
        color = Color.Unspecified,
    )

    val LabelMediumStyle = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.2.sp,
        color = Color.Unspecified,
    )

    val LabelTagStyle = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.4.sp,
        color = Color.Unspecified,
    )

    val JapaneseTitleStyle = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.5.sp,
        color = PrimaryCoral,
    )

    val JapaneseSubtitleStyle = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.5.sp,
        color = PrimaryCoral,
    )

    val BrandWordmarkStyle = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = 2.5.sp,
        color = WarmIvory,
    )

    // Composable helpers for existing callers
    @Composable
    fun sectionTitleStyle(): TextStyle = SectionHeadingStyle.copy(
        color = MaterialTheme.colorScheme.onBackground,
    )

    @Composable
    fun cardTitleStyle(): TextStyle = AnimeTitleSmallStyle.copy(
        color = MaterialTheme.colorScheme.onBackground,
    )

    @Composable
    fun cardSubtitleStyle(): TextStyle = BodySmallStyle.copy(
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    @Composable
    fun brandHeadingStyle(): TextStyle = BrandWordmarkStyle

    @Composable
    fun brandJapaneseSubtitleStyle(): TextStyle = JapaneseSubtitleStyle

    // =========================================================================
    // 7. Motion Specifications
    // =========================================================================

    const val DurationInstantMs = 100
    const val DurationFastMs = 200
    const val DurationMediumMs = 300
    const val DurationLongMs = 450

    val EasingStandard = FastOutSlowInEasing
    val EasingDecelerate = CubicBezierEasing(0.0f, 0.0f, 0.2f, 1.0f)
    val EasingEmphasized = CubicBezierEasing(0.2f, 0.0f, 0.0f, 1.0f)

    fun <T> fastTween() = tween<T>(durationMillis = DurationFastMs, easing = EasingStandard)
    fun <T> mediumTween() = tween<T>(durationMillis = DurationMediumMs, easing = EasingEmphasized)
    fun <T> selectionFeedbackTween() = tween<T>(durationMillis = DurationFastMs, easing = EasingDecelerate)
}

/**
 * Authoritative Material 3 Typography instance configured with Yakusoku's cinematic scale.
 */
val CinematicTypography = Typography(
    displayLarge = CinematicTokens.DisplayHeroStyle,
    displayMedium = CinematicTokens.DisplayHeroMobileStyle,
    headlineLarge = CinematicTokens.ScreenHeadingStyle,
    headlineMedium = CinematicTokens.SectionHeadingStyle,
    headlineSmall = CinematicTokens.AnimeTitleMediumStyle,
    titleLarge = CinematicTokens.SectionHeadingStyle,
    titleMedium = CinematicTokens.AnimeTitleMediumStyle,
    titleSmall = CinematicTokens.AnimeTitleSmallStyle,
    bodyLarge = CinematicTokens.BodyLargeStyle,
    bodyMedium = CinematicTokens.BodyMediumStyle,
    bodySmall = CinematicTokens.BodySmallStyle,
    labelLarge = CinematicTokens.LabelLargeStyle,
    labelMedium = CinematicTokens.LabelMediumStyle,
    labelSmall = CinematicTokens.LabelTagStyle,
)
