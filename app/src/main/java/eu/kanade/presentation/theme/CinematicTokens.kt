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
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.tachiyomi.R

/**
 * Authoritative cinematic design tokens for Yakusoku.
 *
 * Mapped from the approved Stitch Android redesign export.
 * Centralizes layout metrics, corner radii, elevation, gradient scrims,
 * motion specifications, typography hierarchy, and canonical color palette.
 */
private val StitchFont = FontFamily(
    Font(R.font.inter, FontWeight.Normal),
    Font(R.font.inter, FontWeight.Medium),
    Font(R.font.inter, FontWeight.SemiBold),
    Font(R.font.inter, FontWeight.Bold),
    Font(R.font.inter, FontWeight.ExtraBold),
)

object CinematicTokens {

    // =========================================================================
    // 1. Stitch Obsidian / Indigo palette (legacy aliases retained for callers)
    // =========================================================================

    /** Background: #111319 from the shared Stitch palette. */
    val Background = Color(0xFF111319)

    /** Surface: #191B22 from the shared Stitch palette. */
    val Surface = Color(0xFF191B22)

    /** SurfaceContainer: #1E1F26 from the shared Stitch palette. */
    val SurfaceContainer = Color(0xFF1E1F26)

    /** ElevatedSurface: #282A30 from the shared Stitch palette. */
    val ElevatedSurface = Color(0xFF282A30)

    /** PrimaryCoral: #5D5FEF from the shared Stitch palette. */
    val PrimaryCoral = Color(0xFF5D5FEF)

    /** CoralContainer: #2E2BC2 from the shared Stitch palette. */
    val CoralContainer = Color(0xFF2E2BC2)

    /** AccentGold: #D2BBFF from the shared Stitch palette. */
    val AccentGold = Color(0xFFD2BBFF)

    /** TextPrimary: #E2E2EB from the shared Stitch palette. */
    val TextPrimary = Color(0xFFE2E2EB)

    /** TextSecondary: #C7C4D7 from the shared Stitch palette. */
    val TextSecondary = Color(0xFFC7C4D7)

    /** TextMuted: #908FA0 from the shared Stitch palette. */
    val TextMuted = Color(0xFF908FA0)

    /** SubtleBorder: #464555 from the shared Stitch palette. */
    val SubtleBorder = Color(0xFF464555)

    /** Divider: Semantic boundary line matching SubtleBorder (#292930) */
    val Divider = SubtleBorder

    // =========================================================================
    // Specialized Tones with Clear Semantic Roles
    // =========================================================================

    /** CanvasDeepDark: #0C0E14 from the shared Stitch palette. */
    val CanvasDeepDark = Color(0xFF0C0E14)

    /** SurfaceContainerLowest: #0C0E14 from the shared Stitch palette. */
    val SurfaceContainerLowest = Color(0xFF0C0E14)

    /** SurfaceContainerHighest: #33343B from the shared Stitch palette. */
    val SurfaceContainerHighest = Color(0xFF33343B)

    /** SecondaryContainer: #39485A from the shared Stitch palette. */
    val SecondaryContainer = Color(0xFF39485A)

    /** OnPrimaryContainer: #FAF7FF from the shared Stitch palette. */
    val OnPrimaryContainer = Color(0xFFFAF7FF)

    /** OnSecondaryContainer: #D4E4FA from the shared Stitch palette. */
    val OnSecondaryContainer = Color(0xFFD4E4FA)

    /** OnPrimaryCoral: #FFFFFF from the shared Stitch palette. */
    val OnPrimaryCoral = Color(0xFFFFFFFF)

    /** WarmIvory: #E2E2EB from the shared Stitch palette. */
    val WarmIvory = Color(0xFFE2E2EB)

    /** OutlineVariant: #908FA0 from the shared Stitch palette. */
    val OutlineVariant = Color(0xFF908FA0)

    // Semantic status colors
    val Success = Color(0xFF3ECF8E)
    val Warning = AccentGold
    val Error = Color(0xFFFFB4AB)
    val Info = Color(0xFF4A90E2)

    // =========================================================================
    // Kinetic Cinema Canonical Color Palette (Project Kinetic)
    // =========================================================================

    /** Obsidian black backdrop: #0B0C10 */
    val ObsidianBlack = Color(0xFF0B0C10)

    /** Deep midnight container: #0F1017 */
    val DeepMidnight = Color(0xFF0F1017)

    /** Rich charcoal surface: #161822 */
    val CharcoalSurface = Color(0xFF161822)

    /** Electric violet primary accent: #7059FF */
    val ElectricViolet = Color(0xFF7059FF)

    /** Luminous indigo secondary accent: #5D5FEF */
    val LuminousIndigo = Color(0xFF5D5FEF)

    /** Subtle cyan glowing highlight: #00E5FF */
    val CyanHighlight = Color(0xFF00E5FF)

    /** Selective warm coral highlight: #FF5376 */
    val WarmCoral = Color(0xFFFF5376)

    /** Soft white text: #F1F1F5 */
    val SoftWhite = Color(0xFFF1F1F5)

    // =========================================================================
    // Glossy Glass Surfaces & Specular Highlights (YKDS Liquid-Glass Tiers)
    // =========================================================================

    /** Glass Subtle: For small metadata chips, micro badges, and secondary controls */
    val GlassSubtle = Color(0x66161822)

    /** Glass Standard: For floating navigation, search capsules, and media actions */
    val GlassStandard = Color(0xCC161822)

    /** Glass Elevated: For bottom sheets, floating menus, and modal dialogs */
    val GlassElevated = Color(0xEB1E1F26)

    /** Glass Cinematic: Signature hero controls and featured content surfaces */
    val GlassCinematic = Color(0xF2111319)

    /** Translucent dark glass container background */
    val GlassSurface = GlassStandard

    /** Translucent elevated floating dock background */
    val GlassDockSurface = Color(0xE60F1017)

    /** Subtle specular gradient border for cards and modal surfaces */
    fun specularBorderBrush(
        highlightAlpha: Float = 0.28f,
        baseAlpha: Float = 0.08f,
        accentAlpha: Float = 0.20f,
    ): Brush {
        return Brush.verticalGradient(
            0.0f to Color.White.copy(alpha = highlightAlpha),
            0.4f to Color.White.copy(alpha = baseAlpha),
            1.0f to ElectricViolet.copy(alpha = accentAlpha),
        )
    }

    /** Directional fine border for subtle glass chips and labels */
    fun glassSubtleBorder(
        alpha: Float = 0.15f,
    ): Brush {
        return Brush.verticalGradient(
            0.0f to Color.White.copy(alpha = alpha),
            1.0f to Color.White.copy(alpha = alpha * 0.4f),
        )
    }

    /** Elevated glass border with prominent top specular sheen */
    fun glassElevatedBorder(
        topAlpha: Float = 0.35f,
        bottomAlpha: Float = 0.10f,
        accentColor: Color = ElectricViolet,
    ): Brush {
        return Brush.verticalGradient(
            0.0f to Color.White.copy(alpha = topAlpha),
            0.6f to Color.White.copy(alpha = bottomAlpha),
            1.0f to accentColor.copy(alpha = 0.25f),
        )
    }

    /** Luminous glow border brush with configurable gradient colors or default cyan/violet */
    fun luminousGlowBrush(
        startColor: Color = ElectricViolet.copy(alpha = 0.45f),
        endColor: Color = CyanHighlight.copy(alpha = 0.35f),
    ): Brush {
        return Brush.horizontalGradient(
            listOf(
                startColor,
                endColor,
                startColor,
            ),
        )
    }

    /** Subtle glass reflection brush */
    fun glassReflectionBrush(): Brush {
        return Brush.linearGradient(
            0.0f to Color.White.copy(alpha = 0.12f),
            0.5f to Color.White.copy(alpha = 0.02f),
            1.0f to Color.Transparent,
        )
    }

    /**
     * Ambient artwork lighting gradient helper.
     * Blends artwork accent color subtly into obsidian background.
     */
    fun ambientArtworkScrim(accent: Color? = null, baseColor: Color = Background): Brush {
        val ambient = accent ?: ElectricViolet
        return Brush.verticalGradient(
            0.0f to ambient.copy(alpha = 0.22f),
            0.35f to baseColor.copy(alpha = 0.70f),
            1.0f to baseColor,
        )
    }

    // =========================================================================
    // Backward-Compatibility Aliases
    // =========================================================================

    val InkBlack = CanvasDeepDark
    val MidnightCharcoal = Surface
    val DeepSlate = ElevatedSurface
    val YakusokuCoral = PrimaryCoral
    val AccentCoral = WarmCoral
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

    val RadiusXSmall: Dp = 4.dp
    val RadiusSmall: Dp = 6.dp
    val RadiusMedium: Dp = 10.dp
    val RadiusPoster: Dp = 8.dp
    val RadiusCard: Dp = 8.dp
    val RadiusLarge: Dp = 12.dp
    val RadiusPill: Dp = 12.dp
    val RadiusFull: Dp = 999.dp

    val ShapeXSmall = RoundedCornerShape(RadiusXSmall)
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

    // Elevation Metrics
    val ElevationNone: Dp = 0.dp
    val ElevationLow: Dp = 2.dp
    val ElevationMedium: Dp = 4.dp
    val ElevationHigh: Dp = 8.dp
    val ElevationModal: Dp = 16.dp

    // =========================================================================
    // 4. Content Dimensions
    // =========================================================================

    val PosterWidth: Dp = 124.dp
    val PosterAspectRatio: Float = 2f / 3f

    val HeroHeight: Dp = 380.dp
    val ContinueWatchingWidth: Dp = 260.dp
    val ContinueWatchingThumbnailHeight: Dp = 126.dp

    // Visual chrome is independent of the allocated, non-overlapping touch region.
    val ControlTouchTarget: Dp = 48.dp
    val CompactIconSurface: Dp = 32.dp
    val CompactIcon: Dp = 20.dp
    val CompactChipHeight: Dp = 34.dp
    val DateCellWidth: Dp = 60.dp
    val DateCellHeight: Dp = 56.dp
    val CompactCardRadius: Dp = RadiusLarge
    val CompactCardPadding: Dp = SpacingSmall
    val ScheduleThumbnailWidth: Dp = 56.dp
    val ScheduleThumbnailHeight: Dp = 80.dp

    // =========================================================================
    // 5. Shared Gradients & Scrims
    // =========================================================================

    /**
     * Vertical multi-stop scrim gradient for the Hero Banner ensuring legibility of titles and CTAs.
     */
    fun heroScrim(backgroundColor: Color = Background): Brush {
        return Brush.verticalGradient(
            0.0f to Color.Transparent,
            0.40f to Color.Transparent,
            0.75f to backgroundColor.copy(alpha = 0.65f),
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
     * Horizontal scrim gradient for landscape cards with text overlays.
     */
    fun horizontalCardScrim(): Brush {
        return Brush.horizontalGradient(
            0.0f to Color.Black.copy(alpha = 0.85f),
            0.5f to Color.Black.copy(alpha = 0.45f),
            1.0f to Color.Transparent,
        )
    }

    /**
     * Subtle signature brand accent glow brush.
     */
    fun accentGlow(): Brush {
        return Brush.linearGradient(
            colors = listOf(
                PrimaryCoral.copy(alpha = 0.35f),
                Color.Transparent,
            ),
        )
    }

    /**
     * Shimmer placeholder brush for smooth loading skeleton transitions.
     */
    @Composable
    fun shimmerBrush(
        targetValue: Float = 1000f,
    ): Brush {
        // Keep placeholders static and follow the selected app theme, not the system theme.
        val base = MaterialTheme.colorScheme.surfaceContainer
        return Brush.linearGradient(listOf(base, MaterialTheme.colorScheme.surfaceContainerHigh, base))
    }

    // =========================================================================
    // 6. Typography Scale & Hierarchy
    // =========================================================================

    val DisplayHeroStyle = TextStyle(
        fontFamily = StitchFont,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 28.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.5).sp,
        color = WarmIvory,
    )

    val DisplayHeroMobileStyle = TextStyle(
        fontFamily = StitchFont,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 24.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.4).sp,
        color = WarmIvory,
    )

    val ScreenHeadingStyle = TextStyle(
        fontFamily = StitchFont,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.3).sp,
        color = Color.Unspecified,
    )

    val SectionHeadingStyle = TextStyle(
        fontFamily = StitchFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.2).sp,
        color = Color.Unspecified,
    )

    val HeadlineMediumStyle = SectionHeadingStyle

    val AnimeTitleMediumStyle = TextStyle(
        fontFamily = StitchFont,
        fontWeight = FontWeight.Bold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.sp,
        color = Color.Unspecified,
    )

    val TitleMediumStyle = AnimeTitleMediumStyle

    val AnimeTitleSmallStyle = TextStyle(
        fontFamily = StitchFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.sp,
        color = Color.Unspecified,
    )

    val BodyLargeStyle = TextStyle(
        fontFamily = StitchFont,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        color = Color.Unspecified,
    )

    val BodyMediumStyle = TextStyle(
        fontFamily = StitchFont,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        color = Color.Unspecified,
    )

    val BodySmallStyle = TextStyle(
        fontFamily = StitchFont,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        color = Color.Unspecified,
    )

    val LabelLargeStyle = TextStyle(
        fontFamily = StitchFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.1.sp,
        color = Color.Unspecified,
    )

    val LabelMediumStyle = TextStyle(
        fontFamily = StitchFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.2.sp,
        color = Color.Unspecified,
    )

    val LabelTagStyle = TextStyle(
        fontFamily = StitchFont,
        fontWeight = FontWeight.Bold,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.4.sp,
        color = Color.Unspecified,
    )

    val JapaneseTitleStyle = TextStyle(
        fontFamily = StitchFont,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.5.sp,
        color = PrimaryCoral,
    )

    val JapaneseSubtitleStyle = TextStyle(
        fontFamily = StitchFont,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.5.sp,
        color = PrimaryCoral,
    )

    val BrandWordmarkStyle = TextStyle(
        fontFamily = StitchFont,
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
    // 7. Kinetic Motion Specifications
    // =========================================================================

    const val DurationPressMs = 100
    const val DurationReleaseMs = 180
    const val DurationTabMs = 220
    const val DurationNavigationMs = 280
    const val DurationArtworkMs = 240
    const val DurationCinematicMs = 450
    const val PressScale = 0.98f
    const val PressScaleElastic = 0.96f

    const val DurationInstantMs = 100
    const val DurationFastMs = 160
    const val DurationMediumMs = 240
    const val DurationLongMs = 320

    val EasingStandard = FastOutSlowInEasing
    val EasingDecelerate = CubicBezierEasing(0.0f, 0.0f, 0.2f, 1.0f)
    val EasingEmphasized = CubicBezierEasing(0.2f, 0.0f, 0.0f, 1.0f)

    // Spring constants for Project Kinetic
    const val SpringDampingPlayful = 0.65f
    const val SpringDampingBouncy = SpringDampingPlayful
    const val SpringDampingBalanced = 0.80f
    const val SpringDampingSubtle = 0.78f
    const val SpringDampingRestrained = 1.0f
    const val SpringStiffnessResponsive = 450f
    const val SpringStiffnessGentle = 260f
    const val SpringStiffnessStiff = 500f

    fun <T> fastTween() = tween<T>(durationMillis = DurationFastMs, easing = EasingStandard)
    fun <T> mediumTween() = tween<T>(durationMillis = DurationMediumMs, easing = EasingEmphasized)
    fun <T> selectionFeedbackTween() = tween<T>(durationMillis = DurationFastMs, easing = EasingDecelerate)
    fun <T> kineticSpring() = androidx.compose.animation.core.spring<T>(
        dampingRatio = SpringDampingBouncy,
        stiffness = SpringStiffnessResponsive,
    )
    fun <T> kineticSubtleSpring() = androidx.compose.animation.core.spring<T>(
        dampingRatio = SpringDampingSubtle,
        stiffness = SpringStiffnessResponsive,
    )
    fun <T> springPlayful() = androidx.compose.animation.core.spring<T>(
        dampingRatio = SpringDampingPlayful,
        stiffness = SpringStiffnessResponsive,
    )
    fun <T> springBalanced() = androidx.compose.animation.core.spring<T>(
        dampingRatio = SpringDampingBalanced,
        stiffness = SpringStiffnessResponsive,
    )
    fun <T> springRestrained() = androidx.compose.animation.core.spring<T>(
        dampingRatio = SpringDampingRestrained,
        stiffness = SpringStiffnessStiff,
    )
}

/**
 * Shared typography must be created after CinematicTokens finishes initializing.
 * Palette-first startup initializes this file through StitchFont; eager construction here
 * would read the singleton's not-yet-assigned TextStyles and retain null styles forever.
 */
val CinematicTypography: Typography by lazy {
    Typography(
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
}
