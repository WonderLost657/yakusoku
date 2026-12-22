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
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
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
 * Authoritative Cinematic Noir design tokens for Yakusoku.
 *
 * Stitch Project 871081121855311648 · Design System dd216b4510d9432499bdf3e87ecef9d1.
 */
private val ManropeFont = FontFamily(
    Font(R.font.manrope_regular, FontWeight.Normal),
    Font(R.font.manrope_medium, FontWeight.Medium),
    Font(R.font.manrope_semibold, FontWeight.SemiBold),
    Font(R.font.manrope_bold, FontWeight.Bold),
)

@Suppress("ktlint:standard:property-naming")
object CinematicTokens {

    // =========================================================================
    // 1. Authoritative Cinematic Noir Color Palette
    // =========================================================================

    /** Deepest obsidian canvas: #090B0F */
    val Canvas = Color(0xFF090B0F)

    /** Primary viewport background: #090B0F */
    val Background = Canvas

    /** List containers, sheets, dialogs, search inputs: #14171D */
    val Surface = Color(0xFF14171D)

    /** Approved raised surface: #1B1F26. */
    val ElevatedGraphite = Color(0xFF1B1F26)

    /** Container alias matching Surface (#14171D) */
    val SurfaceContainer = Surface

    /** Active input focus, skeleton shimmer bars: #1E2024 */
    val ElevatedSurface = Color(0xFF1E2024)

    /** 1dp structural hairlines, progress tracks, quiet outlines: #24262B */
    val Divider = Color(0xFF24262B)

    /** Champagne Gold primary accent: #D4B475 */
    val AccentGold = Color(0xFFD4B475)

    /** Champagne Gold text accent on dark surfaces: #F1CF8E */
    val AccentGoldText = Color(0xFFF1CF8E)

    /** Approved ink on Champagne CTA fills: #19150D */
    val Ink = Color(0xFF19150D)
    val OnAccent = Ink

    /** Primary accent alias mapped to Champagne Gold (#D4B475) */
    val PrimaryCoral = AccentGold

    /** Subtle warm gold-tinted container on dark canvas */
    val CoralContainer = Color(0xFF2B2416)

    /** Primary text warm alabaster white: #F4F3EF */
    val TextPrimary = Color(0xFFF4F3EF)

    /** Secondary muted slate text: #A5A6AD */
    val TextSecondary = Color(0xFFA5A6AD)

    /** Muted text alias (#A5A6AD) */
    val TextMuted = TextSecondary

    /** Quiet hairline border (#24262B) */
    val SubtleBorder = Divider

    // =========================================================================
    // Material3 Surface Ladder & Semantic Roles
    // =========================================================================

    val CanvasDeepDark = Canvas
    val SurfaceContainerLowest = Canvas
    val SurfaceContainerLow = Surface

    // Existing surface aliases stay stable. New v2 surfaces are additive.
    val SurfaceContainerHigh = ElevatedSurface
    val SurfaceContainerHighest = Color(0xFF282A2E)
    val SecondaryContainer = Color(0xFF282A2E)
    val SurfaceContainerHighV2 = ElevatedGraphite
    val SurfaceContainerHighestV2 = Divider
    val SecondaryContainerV2 = ElevatedGraphite

    val OnPrimaryContainer = OnAccent
    val OnSecondaryContainer = TextPrimary
    val OnPrimaryCoral = OnAccent
    val WarmIvory = TextPrimary
    val Outline = Color(0xFF777B84)
    val OutlineVariant = Divider
    val Focus = AccentGold
    val Selected = AccentGold
    val Disabled = Color(0xFF777B84)
    val Scrim = Canvas.copy(alpha = 0.72f)
    val ArtworkScrimEnd = Canvas.copy(alpha = 0.86f)

    // Semantic status colors
    val Success = Color(0xFF9CC9A7)
    val SuccessContainer = Color(0xFF203127)
    val Warning = Color(0xFFE8BE75)
    val WarningContainer = Color(0xFF342A1B)
    val Error = Color(0xFFFFB4AB)
    val ErrorContainer = Color(0xFF3A2022)
    val Info = Color(0xFFD6C4A5)

    // Legacy palette aliases kept for source compatibility (mapped strictly to Cinematic Noir)
    val ObsidianBlack = Canvas
    val DeepMidnight = Surface
    val CharcoalSurface = Surface
    val ElectricViolet = AccentGold
    val LuminousIndigo = Color(0xFFD6C4A5)
    val CyanHighlight = AccentGoldText
    val WarmCoral = Error
    val SoftWhite = TextPrimary

    val GlassSubtle = Surface
    val GlassStandard = Surface
    val GlassElevated = Surface
    val GlassCinematic = Canvas
    val GlassSurface = Surface
    val GlassDockSurface = Canvas

    fun specularBorderBrush(
        highlightAlpha: Float = 1f,
        baseAlpha: Float = 1f,
        accentAlpha: Float = 1f,
    ): Brush {
        return Brush.verticalGradient(
            0.0f to Divider.copy(alpha = highlightAlpha),
            1.0f to Divider.copy(alpha = baseAlpha),
        )
    }

    fun glassSubtleBorder(alpha: Float = 1f): Brush =
        Brush.verticalGradient(listOf(Divider.copy(alpha = alpha), Divider.copy(alpha = alpha)))

    fun glassElevatedBorder(
        topAlpha: Float = 1f,
        bottomAlpha: Float = 1f,
        accentColor: Color = Divider,
    ): Brush = Brush.verticalGradient(listOf(Divider.copy(alpha = topAlpha), Divider.copy(alpha = bottomAlpha)))

    fun luminousGlowBrush(
        startColor: Color = AccentGold.copy(alpha = 0.45f),
        endColor: Color = Divider,
    ): Brush = Brush.horizontalGradient(listOf(startColor, endColor))

    fun glassReflectionBrush(): Brush =
        Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent))

    fun ambientArtworkScrim(accent: Color? = null, baseColor: Color = Canvas): Brush {
        return Brush.verticalGradient(
            0.0f to baseColor.copy(alpha = 0.35f),
            0.45f to baseColor.copy(alpha = 0.78f),
            1.0f to baseColor,
        )
    }

    // Backward-Compatibility Aliases
    val InkBlack = Canvas
    val MidnightCharcoal = Surface
    val DeepSlate = ElevatedSurface
    val YakusokuCoral = AccentGold
    val AccentCoral = Error
    val MutedGray = TextSecondary
    val SoftBorder = Divider
    val StarGold = AccentGold

    val BackgroundDark = Background
    val SurfaceDark = Surface
    val SurfaceVariantDark = SurfaceContainerHighest
    val PrimaryAccent = AccentGold
    val TextPrimaryDark = TextPrimary
    val TextSecondaryDark = TextSecondary
    val BorderDark = Divider

    // =========================================================================
    // 2. Corner Radii & Geometries (Softer Cinematic Noir curves)
    // =========================================================================

    val RadiusXSmall: Dp = 6.dp
    val RadiusSmall: Dp = 10.dp
    val RadiusMedium: Dp = 12.dp
    val RadiusPoster: Dp = 12.dp
    val RadiusCard: Dp = 14.dp
    val RadiusLarge: Dp = 18.dp
    val RadiusSheetTop: Dp = 28.dp
    val RadiusPill: Dp = 999.dp
    val RadiusFull: Dp = 999.dp

    val ShapeXSmall = RoundedCornerShape(RadiusXSmall)
    val ShapeSmall = RoundedCornerShape(RadiusSmall)
    val ShapeMedium = RoundedCornerShape(RadiusMedium)
    val ShapePoster = RoundedCornerShape(RadiusPoster)
    val ShapeCard = RoundedCornerShape(RadiusCard)
    val ShapeLarge = RoundedCornerShape(RadiusLarge)
    val ShapeSheet = RoundedCornerShape(topStart = RadiusSheetTop, topEnd = RadiusSheetTop)
    val ShapePill = RoundedCornerShape(RadiusPill)

    // v2 roles; legacy shapes above stay stable for existing callers.
    val ShapeButton = RoundedCornerShape(14.dp)
    val ShapePosterV2 = RoundedCornerShape(12.dp)
    val ShapeLandscapeArtwork = RoundedCornerShape(16.dp)
    val ShapeGroupedSurface = RoundedCornerShape(18.dp)
    val ShapeDialog = RoundedCornerShape(20.dp)
    val ShapeSheetV2 = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

    // =========================================================================
    // 3. Spacing & Insets Scale
    // =========================================================================

    val SpacingTiny: Dp = 4.dp
    val SpacingSmall: Dp = 8.dp
    val SpacingMedium: Dp = 16.dp
    val SpacingNormal: Dp = 16.dp
    val SpacingLarge: Dp = 20.dp
    val SpacingXLarge: Dp = 24.dp
    val SpacingSection: Dp = 32.dp

    val OuterMarginPhone: Dp = 20.dp
    val GutterPhone: Dp = 16.dp
    val ScreenPaddingHorizontal: Dp = 20.dp
    val ScreenPaddingVertical: Dp = 12.dp
    val ScreenInsetCompact: Dp = 16.dp
    val ScreenInsetStandard: Dp = 20.dp
    val ScreenInsetExpanded: Dp = 24.dp
    val SectionSpacingCompact: Dp = 16.dp
    val RelatedSectionSpacing: Dp = 24.dp
    val RowHorizontalPadding: Dp = 16.dp
    val RowVerticalPadding: Dp = 12.dp
    val GridGutterCompact: Dp = 12.dp
    val GridGutterExpanded: Dp = 16.dp
    val NavigationItemGap: Dp = 8.dp

    val ElevationNone: Dp = 0.dp
    val ElevationLow: Dp = 0.dp
    val ElevationMedium: Dp = 0.dp
    val ElevationHigh: Dp = 0.dp
    val ElevationModal: Dp = 0.dp

    // =========================================================================
    // 4. Content Dimensions
    // =========================================================================

    val PosterWidth: Dp = 126.dp
    val PosterAspectRatio: Float = 2f / 3f

    val HeroHeight: Dp = 324.dp
    val ContinueWatchingWidth: Dp = 240.dp
    val ContinueWatchingThumbnailHeight: Dp = 135.dp
    val ProgressTrackHeight: Dp = 3.dp

    val ControlTouchTarget: Dp = 48.dp
    val ProminentPlayerControlTarget: Dp = 56.dp
    val SettingsRowMinHeight: Dp = 56.dp
    val CompactIconSurface: Dp = 36.dp
    val CompactIcon: Dp = 20.dp
    val CompactChipHeight: Dp = 34.dp
    val DateCellWidth: Dp = 60.dp
    val DateCellHeight: Dp = 54.dp
    val CompactCardRadius: Dp = RadiusCard
    val CompactCardPadding: Dp = SpacingSmall
    val ScheduleThumbnailWidth: Dp = 56.dp
    val ScheduleThumbnailHeight: Dp = 84.dp

    // =========================================================================
    // 5. Shared Gradients & Scrims
    // =========================================================================

    fun heroScrim(backgroundColor: Color = Canvas): Brush {
        return Brush.verticalGradient(
            0.0f to backgroundColor.copy(alpha = 0.65f),
            0.24f to Color.Transparent,
            0.48f to Color.Transparent,
            0.76f to backgroundColor.copy(alpha = 0.88f),
            1.0f to backgroundColor,
        )
    }

    fun bottomCardScrim(): Brush {
        return Brush.verticalGradient(
            0.0f to Color.Transparent,
            0.55f to Canvas.copy(alpha = 0.45f),
            1.0f to Canvas.copy(alpha = 0.90f),
        )
    }

    fun horizontalCardScrim(): Brush {
        return Brush.horizontalGradient(
            0.0f to Canvas.copy(alpha = 0.85f),
            0.5f to Canvas.copy(alpha = 0.45f),
            1.0f to Color.Transparent,
        )
    }

    fun accentGlow(): Brush = Brush.linearGradient(listOf(Color.Transparent, Color.Transparent))

    @Composable
    fun shimmerBrush(targetValue: Float = 1000f): Brush {
        val base = CinematicTheme.colors.elevatedSurface
        return Brush.linearGradient(listOf(base, CinematicTheme.colors.surfaceContainerHighest, base))
    }

    // =========================================================================
    // 6. Typography Scale & Hierarchy (Manrope)
    // =========================================================================

    val DisplayHeroStyle = TextStyle(
        fontFamily = ManropeFont,
        fontWeight = FontWeight.Bold,
        fontSize = 34.sp,
        lineHeight = 42.sp,
        letterSpacing = (-0.5).sp,
        color = TextPrimary,
    )

    val DisplayHeroMobileStyle = TextStyle(
        fontFamily = ManropeFont,
        fontWeight = FontWeight.Bold,
        fontSize = 34.sp,
        lineHeight = 42.sp,
        letterSpacing = (-0.5).sp,
        color = TextPrimary,
    )

    val ScreenHeadingStyle = TextStyle(
        fontFamily = ManropeFont,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.56).sp,
        color = Color.Unspecified,
    )

    val HeadlineMediumStyle = TextStyle(
        fontFamily = ManropeFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.33).sp,
        color = Color.Unspecified,
    )

    val SectionHeadingStyle = TextStyle(
        fontFamily = ManropeFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.18).sp,
        color = Color.Unspecified,
    )

    val AnimeTitleMediumStyle = TextStyle(
        fontFamily = ManropeFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.sp,
        color = Color.Unspecified,
    )

    val TitleMediumStyle = AnimeTitleMediumStyle

    val AnimeTitleSmallStyle = TextStyle(
        fontFamily = ManropeFont,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.sp,
        color = Color.Unspecified,
    )

    val BodyLargeStyle = TextStyle(
        fontFamily = ManropeFont,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.sp,
        color = Color.Unspecified,
    )

    val BodyMediumStyle = TextStyle(
        fontFamily = ManropeFont,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.sp,
        color = Color.Unspecified,
    )

    val SupportingStyle = BodyMediumStyle.copy(fontSize = 14.sp, lineHeight = 20.sp)

    val MetadataStyle = TextStyle(
        fontFamily = ManropeFont,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.sp,
        color = Color.Unspecified,
    )

    val NumericStyle = TextStyle(
        fontFamily = ManropeFont,
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        lineHeight = 36.sp,
        fontFeatureSettings = "tnum",
        color = Color.Unspecified,
    )

    val ButtonStyle = TextStyle(
        fontFamily = ManropeFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        color = Color.Unspecified,
    )

    val OverlineStyle = TextStyle(
        fontFamily = ManropeFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.66.sp,
        color = Color.Unspecified,
    )

    val BodySmallStyle = TextStyle(
        fontFamily = ManropeFont,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.12.sp,
        color = Color.Unspecified,
    )

    val LabelLargeStyle = TextStyle(
        fontFamily = ManropeFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.14.sp,
        color = Color.Unspecified,
    )

    val LabelMediumStyle = TextStyle(
        fontFamily = ManropeFont,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.24.sp,
        color = Color.Unspecified,
    )

    val LabelTagStyle = TextStyle(
        fontFamily = ManropeFont,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.66.sp,
        color = Color.Unspecified,
    )

    val JapaneseTitleStyle = TextStyle(
        fontFamily = ManropeFont,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 21.sp,
        letterSpacing = 0.2.sp,
        color = AccentGold,
    )

    val JapaneseSubtitleStyle = TextStyle(
        fontFamily = ManropeFont,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.2.sp,
        color = AccentGold,
    )

    val BrandWordmarkStyle = TextStyle(
        fontFamily = ManropeFont,
        fontWeight = FontWeight.Bold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.25).sp,
        color = TextPrimary,
    )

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
    // 7. Restrained Noir Motion Specifications
    // =========================================================================

    const val DurationPressMs = 90
    const val DurationReleaseMs = 160
    const val DurationTabMs = 200
    const val DurationNavigationMs = 240
    const val DurationArtworkMs = 160
    const val DurationCinematicMs = 220
    const val PressScale = 0.98f
    const val PressScaleElastic = 0.97f

    const val DurationInstantMs = 80
    const val DurationFastMs = 160
    const val DurationMediumMs = 220
    const val DurationLongMs = 280

    const val DurationSelectionMs = 150
    const val DurationTabV2Ms = 200
    const val DurationSharedArtworkMs = 320
    const val DurationExpandCollapseMs = 220
    const val DurationBottomSheetMs = 260
    const val DurationDialogMs = 180
    const val DurationScreenMs = 240
    const val DurationPlayerOverlayMs = 150
    const val DurationChartAppearanceMs = 180

    val EasingStandard = CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f)
    val EasingDecelerate = CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f)
    val EasingAccelerate = CubicBezierEasing(0.4f, 0.0f, 1.0f, 1.0f)
    val EasingEmphasized = CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f)

    const val SpringDampingPlayful = 0.85f
    const val SpringDampingBouncy = 0.85f
    const val SpringDampingBalanced = 0.90f
    const val SpringDampingSubtle = 0.90f
    const val SpringDampingRestrained = 1.0f
    const val SpringStiffnessResponsive = 500f
    const val SpringStiffnessGentle = 320f
    const val SpringStiffnessStiff = 550f

    fun <T> fastTween() = tween<T>(durationMillis = DurationFastMs, easing = EasingStandard)
    fun <T> mediumTween() = tween<T>(durationMillis = DurationMediumMs, easing = EasingEmphasized)
    fun <T> selectionFeedbackTween() = tween<T>(durationMillis = DurationSelectionMs, easing = EasingDecelerate)
    fun <T> tabEnterTween() = tween<T>(durationMillis = DurationTabV2Ms, easing = EasingDecelerate)
    fun <T> tabExitTween() = tween<T>(durationMillis = DurationSelectionMs, easing = EasingAccelerate)
    fun <T> dialogTween() = tween<T>(durationMillis = DurationDialogMs, easing = EasingDecelerate)
    fun <T> screenEnterTween() = tween<T>(durationMillis = DurationScreenMs, easing = EasingDecelerate)
    fun <T> screenExitTween() = tween<T>(durationMillis = DurationSelectionMs, easing = EasingAccelerate)
    fun <T> kineticSpring() = androidx.compose.animation.core.spring<T>(
        dampingRatio = SpringDampingRestrained,
        stiffness = SpringStiffnessResponsive,
    )
    fun <T> kineticSubtleSpring() = androidx.compose.animation.core.spring<T>(
        dampingRatio = SpringDampingRestrained,
        stiffness = SpringStiffnessResponsive,
    )
    fun <T> springPlayful() = androidx.compose.animation.core.spring<T>(
        dampingRatio = SpringDampingBalanced,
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

val CinematicTypography: Typography by lazy {
    Typography(
        displayLarge = CinematicTokens.DisplayHeroStyle,
        displayMedium = CinematicTokens.DisplayHeroMobileStyle,
        headlineLarge = CinematicTokens.ScreenHeadingStyle,
        headlineMedium = CinematicTokens.HeadlineMediumStyle,
        headlineSmall = CinematicTokens.SectionHeadingStyle,
        titleLarge = CinematicTokens.SectionHeadingStyle,
        titleMedium = CinematicTokens.AnimeTitleMediumStyle,
        titleSmall = CinematicTokens.AnimeTitleSmallStyle,
        bodyLarge = CinematicTokens.BodyLargeStyle,
        bodyMedium = CinematicTokens.BodyMediumStyle,
        bodySmall = CinematicTokens.MetadataStyle,
        labelLarge = CinematicTokens.ButtonStyle,
        labelMedium = CinematicTokens.MetadataStyle,
        labelSmall = CinematicTokens.OverlineStyle,
    )
}
