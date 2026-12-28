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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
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

@Immutable
data class CinematicTokenPalette(
    val isDark: Boolean,
    val canvas: Color,
    val surface: Color,
    val elevatedGraphite: Color,
    val elevatedSurface: Color,
    val divider: Color,
    val accentGold: Color,
    val accentGoldText: Color,
    val ink: Color,
    val onAccent: Color,
    val coralContainer: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val surfaceContainerHighest: Color,
    val secondaryContainer: Color,
    val outline: Color,
    val disabled: Color,
    val success: Color,
    val successContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val error: Color,
    val errorContainer: Color,
    val info: Color,
)

/** Authoritative Stage 11E dark palette (exact hexes byte-for-byte). */
val DarkTokenPalette = CinematicTokenPalette(
    isDark = true,
    canvas = Color(0xFF090B0F),
    surface = Color(0xFF14171D),
    elevatedGraphite = Color(0xFF1B1F26),
    elevatedSurface = Color(0xFF1E2024),
    divider = Color(0xFF24262B),
    accentGold = Color(0xFFD4B475),
    accentGoldText = Color(0xFFF1CF8E),
    ink = Color(0xFF19150D),
    onAccent = Color(0xFF19150D),
    coralContainer = Color(0xFF2B2416),
    textPrimary = Color(0xFFF4F3EF),
    textSecondary = Color(0xFFA5A6AD),
    surfaceContainerHighest = Color(0xFF282A2E),
    secondaryContainer = Color(0xFF282A2E),
    outline = Color(0xFF777B84),
    disabled = Color(0xFF777B84),
    success = Color(0xFF9CC9A7),
    successContainer = Color(0xFF203127),
    warning = Color(0xFFE8BE75),
    warningContainer = Color(0xFF342A1B),
    error = Color(0xFFFFB4AB),
    errorContainer = Color(0xFF3A2022),
    info = Color(0xFFD6C4A5),
)

/** Warm editorial light palette with strong WCAG AA+ contrast. */
val LightTokenPalette = CinematicTokenPalette(
    isDark = false,
    canvas = Color(0xFFF7F6F2),
    surface = Color(0xFFFFFFFF),
    elevatedGraphite = Color(0xFFEAE7E0),
    elevatedSurface = Color(0xFFF0EEE8),
    divider = Color(0xFFDFDCD3),
    accentGold = Color(0xFF9F7A2A),
    accentGoldText = Color(0xFF8A671C),
    ink = Color(0xFFFFFFFF),
    onAccent = Color(0xFFFFFFFF),
    coralContainer = Color(0xFFF3EBD8),
    textPrimary = Color(0xFF16181D),
    textSecondary = Color(0xFF565B66),
    surfaceContainerHighest = Color(0xFFE3DFD6),
    secondaryContainer = Color(0xFFEBE8E0),
    outline = Color(0xFF747985),
    disabled = Color(0xFF8C909B),
    success = Color(0xFF1F6E3D),
    successContainer = Color(0xFFDDF3E4),
    warning = Color(0xFF996300),
    warningContainer = Color(0xFFFAECCF),
    error = Color(0xFFB3261E),
    errorContainer = Color(0xFFFCE2E0),
    info = Color(0xFF5C4B2C),
)

@Suppress("ktlint:standard:property-naming")
object CinematicTokens {

    // Immutable dark-only constants for surfaces like the video player and text over artwork.
    val DarkCanvas: Color = DarkTokenPalette.canvas
    val DarkSurface: Color = DarkTokenPalette.surface
    val DarkElevatedGraphite: Color = DarkTokenPalette.elevatedGraphite
    val DarkElevatedSurface: Color = DarkTokenPalette.elevatedSurface
    val DarkDivider: Color = DarkTokenPalette.divider
    val DarkAccentGold: Color = DarkTokenPalette.accentGold
    val DarkAccentGoldText: Color = DarkTokenPalette.accentGoldText
    val DarkOnAccent: Color = DarkTokenPalette.onAccent
    val DarkCoralContainer: Color = DarkTokenPalette.coralContainer
    val DarkSurfaceContainerHighest: Color = DarkTokenPalette.surfaceContainerHighest
    val DarkTextPrimary: Color = DarkTokenPalette.textPrimary
    val DarkTextSecondary: Color = DarkTokenPalette.textSecondary
    val DarkError: Color = DarkTokenPalette.error
    val OnArtworkPrimary: Color = Color(0xFFF4F3EF)
    val OnArtworkSecondary: Color = Color(0xFFD2D4DA)

    // Snapshot-state backing palette so all @Composable callers recompose on theme change.
    private var activePalette by mutableStateOf(DarkTokenPalette)

    internal fun currentPalette(): CinematicTokenPalette = activePalette

    internal fun updateActivePalette(palette: CinematicTokenPalette) {
        if (activePalette != palette) {
            activePalette = palette
        }
    }

    // =========================================================================
    // 1. Authoritative Reactive Color Palette
    // =========================================================================

    /** Primary viewport canvas (#090B0F dark / #F7F6F2 light). */
    val Canvas: Color get() = activePalette.canvas

    /** Primary viewport background matching Canvas. */
    val Background: Color get() = activePalette.canvas

    /** List containers, sheets, dialogs, search inputs. */
    val Surface: Color get() = activePalette.surface

    /** Approved raised surface. */
    val ElevatedGraphite: Color get() = activePalette.elevatedGraphite

    /** Container alias matching Surface. */
    val SurfaceContainer: Color get() = activePalette.surface

    /** Active input focus, skeleton shimmer bars. */
    val ElevatedSurface: Color get() = activePalette.elevatedSurface

    /** 1dp structural hairlines, progress tracks, quiet outlines. */
    val Divider: Color get() = activePalette.divider

    /** Primary accent (Champagne Gold default). */
    val AccentGold: Color get() = activePalette.accentGold

    /** Readable text accent on active surface. */
    val AccentGoldText: Color get() = activePalette.accentGoldText

    /** Approved ink on accent CTA fills. */
    val Ink: Color get() = activePalette.ink
    val OnAccent: Color get() = activePalette.onAccent

    /** Primary accent alias mapped to AccentGold. */
    val PrimaryCoral: Color get() = activePalette.accentGold

    /** Subtle accent-tinted container on active canvas. */
    val CoralContainer: Color get() = activePalette.coralContainer

    /** Primary foreground text. */
    val TextPrimary: Color get() = activePalette.textPrimary

    /** Secondary muted text. */
    val TextSecondary: Color get() = activePalette.textSecondary

    /** Muted text alias. */
    val TextMuted: Color get() = activePalette.textSecondary

    /** Quiet hairline border. */
    val SubtleBorder: Color get() = activePalette.divider

    // =========================================================================
    // Material3 Surface Ladder & Semantic Roles
    // =========================================================================

    val CanvasDeepDark: Color get() = DarkCanvas
    val SurfaceContainerLowest: Color get() = activePalette.canvas
    val SurfaceContainerLow: Color get() = activePalette.surface

    // Existing surface aliases stay stable. New v2 surfaces are additive.
    val SurfaceContainerHigh: Color get() = activePalette.elevatedSurface
    val SurfaceContainerHighest: Color get() = activePalette.surfaceContainerHighest
    val SecondaryContainer: Color get() = activePalette.secondaryContainer
    val SurfaceContainerHighV2: Color get() = activePalette.elevatedGraphite
    val SurfaceContainerHighestV2: Color get() = activePalette.divider
    val SecondaryContainerV2: Color get() = activePalette.elevatedGraphite

    val OnPrimaryContainer: Color get() = activePalette.onAccent
    val OnSecondaryContainer: Color get() = activePalette.textPrimary
    val OnPrimaryCoral: Color get() = activePalette.onAccent
    val WarmIvory: Color get() = activePalette.textPrimary
    val Outline: Color get() = activePalette.outline
    val OutlineVariant: Color get() = activePalette.divider
    val Focus: Color get() = activePalette.accentGold
    val Selected: Color get() = activePalette.accentGold
    val Disabled: Color get() = activePalette.disabled
    val Scrim: Color get() = DarkCanvas.copy(alpha = if (activePalette.isDark) 0.72f else 0.50f)
    val ArtworkScrimEnd: Color get() = DarkCanvas.copy(alpha = 0.86f)

    // Semantic status colors
    val Success: Color get() = activePalette.success
    val SuccessContainer: Color get() = activePalette.successContainer
    val Warning: Color get() = activePalette.warning
    val WarningContainer: Color get() = activePalette.warningContainer
    val Error: Color get() = activePalette.error
    val ErrorContainer: Color get() = activePalette.errorContainer
    val Info: Color get() = activePalette.info

    // Legacy palette aliases kept for source compatibility
    val ObsidianBlack: Color get() = activePalette.canvas
    val DeepMidnight: Color get() = activePalette.surface
    val CharcoalSurface: Color get() = activePalette.surface
    val ElectricViolet: Color get() = activePalette.accentGold
    val LuminousIndigo: Color get() = activePalette.info
    val CyanHighlight: Color get() = activePalette.accentGoldText
    val WarmCoral: Color get() = activePalette.error
    val SoftWhite: Color get() = activePalette.textPrimary

    val GlassSubtle: Color get() = activePalette.surface
    val GlassStandard: Color get() = activePalette.surface
    val GlassElevated: Color get() = activePalette.surface
    val GlassCinematic: Color get() = activePalette.canvas
    val GlassSurface: Color get() = activePalette.surface
    val GlassDockSurface: Color get() = activePalette.canvas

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
    val InkBlack: Color get() = activePalette.canvas
    val MidnightCharcoal: Color get() = activePalette.surface
    val DeepSlate: Color get() = activePalette.elevatedSurface
    val YakusokuCoral: Color get() = activePalette.accentGold
    val AccentCoral: Color get() = activePalette.error
    val MutedGray: Color get() = activePalette.textSecondary
    val SoftBorder: Color get() = activePalette.divider
    val StarGold: Color get() = activePalette.accentGold

    val BackgroundDark: Color get() = activePalette.canvas
    val SurfaceDark: Color get() = activePalette.surface
    val SurfaceVariantDark: Color get() = activePalette.surfaceContainerHighest
    val PrimaryAccent: Color get() = activePalette.accentGold
    val TextPrimaryDark: Color get() = activePalette.textPrimary
    val TextSecondaryDark: Color get() = activePalette.textSecondary
    val BorderDark: Color get() = activePalette.divider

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
        val topScrim = if (backgroundColor.luminance() > 0.5f) {
            DarkCanvas.copy(alpha = 0.28f)
        } else {
            backgroundColor.copy(alpha = 0.65f)
        }
        val midFade = if (backgroundColor.luminance() > 0.5f) 0.58f else 0.76f
        return Brush.verticalGradient(
            0.0f to topScrim,
            0.24f to Color.Transparent,
            0.48f to Color.Transparent,
            midFade to backgroundColor.copy(alpha = 0.90f),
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

    internal fun shimmerGradientRange(targetValue: Float): ClosedFloatingPointRange<Float> =
        (-targetValue * 0.4f)..(targetValue * 1.4f)

    internal fun shimmerColors(
        elevatedSurface: Color,
        surfaceContainerHighest: Color,
        accent: Color,
    ): List<Color> {
        val highlight = lerp(surfaceContainerHighest, accent, 0.05f)
        return listOf(elevatedSurface, highlight, elevatedSurface)
    }

    internal fun buildShimmerBrush(
        colors: List<Color>,
        offset: Float?,
        targetValue: Float,
    ): Brush {
        return if (offset == null) {
            Brush.linearGradient(colors = colors)
        } else {
            val band = targetValue * 0.45f
            Brush.linearGradient(
                colors = colors,
                start = Offset(x = offset - band, y = offset - band),
                end = Offset(x = offset + band, y = offset + band),
            )
        }
    }

    @Composable
    fun shimmerBrush(targetValue: Float = 1000f): Brush {
        val colors = CinematicTheme.colors
        val stops = shimmerColors(
            elevatedSurface = colors.elevatedSurface,
            surfaceContainerHighest = colors.surfaceContainerHighest,
            accent = colors.accent,
        )
        if (!cinematicMotionEnabled() || LocalCinematicAppearance.current.isReducedMotion) {
            return buildShimmerBrush(colors = stops, offset = null, targetValue = targetValue)
        }
        val range = shimmerGradientRange(targetValue)
        val transition = rememberInfiniteTransition(label = "yakusoku_shimmer")
        val offset by transition.animateFloat(
            initialValue = range.start,
            targetValue = range.endInclusive,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1250, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "yakusoku_shimmer_offset",
        )
        return buildShimmerBrush(colors = stops, offset = offset, targetValue = targetValue)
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
        color = Color.Unspecified,
    )

    val DisplayHeroMobileStyle = TextStyle(
        fontFamily = ManropeFont,
        fontWeight = FontWeight.Bold,
        fontSize = 34.sp,
        lineHeight = 42.sp,
        letterSpacing = (-0.5).sp,
        color = Color.Unspecified,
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

    private val japaneseTitleBase = TextStyle(
        fontFamily = ManropeFont,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 21.sp,
        letterSpacing = 0.2.sp,
        color = Color.Unspecified,
    )

    val JapaneseTitleStyle: TextStyle
        get() = japaneseTitleBase.copy(color = AccentGold)

    private val japaneseSubtitleBase = TextStyle(
        fontFamily = ManropeFont,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.2.sp,
        color = Color.Unspecified,
    )

    val JapaneseSubtitleStyle: TextStyle
        get() = japaneseSubtitleBase.copy(color = AccentGold)

    val BrandWordmarkStyle = TextStyle(
        fontFamily = ManropeFont,
        fontWeight = FontWeight.Bold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.25).sp,
        color = Color.Unspecified,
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
