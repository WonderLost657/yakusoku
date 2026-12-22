package eu.kanade.presentation.theme

import android.os.Build
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import eu.kanade.domain.ui.model.CinematicAccent
import eu.kanade.domain.ui.model.CinematicCornerStyle
import eu.kanade.domain.ui.model.CinematicMotionStyle
import eu.kanade.domain.ui.model.CinematicSurfaceStyle

@Immutable
data class CinematicAppearanceColors(
    val canvas: Color,
    val surface: Color,
    val elevatedSurface: Color,
    val elevatedGraphite: Color,
    val surfaceContainerHighest: Color,
    val secondaryContainer: Color,
    val divider: Color,
    val accent: Color,
    val accentText: Color,
    val onAccent: Color,
) {
    fun heroScrim(): Brush = CinematicTokens.heroScrim(canvas)

    fun bottomCardScrim(): Brush = Brush.verticalGradient(
        0.0f to Color.Transparent,
        0.55f to canvas.copy(alpha = 0.45f),
        1.0f to canvas.copy(alpha = 0.90f),
    )

    fun horizontalCardScrim(): Brush = Brush.horizontalGradient(
        0.0f to canvas.copy(alpha = 0.85f),
        0.5f to canvas.copy(alpha = 0.45f),
        1.0f to Color.Transparent,
    )
}

@Immutable
data class CinematicAppearanceShapes(
    val radiusXSmall: Dp,
    val radiusSmall: Dp,
    val radiusMedium: Dp,
    val radiusPoster: Dp,
    val radiusCard: Dp,
    val radiusLarge: Dp,
    val radiusSheetTop: Dp,
    val xSmall: RoundedCornerShape,
    val small: RoundedCornerShape,
    val medium: RoundedCornerShape,
    val poster: RoundedCornerShape,
    val card: RoundedCornerShape,
    val large: RoundedCornerShape,
    val sheet: RoundedCornerShape,
    val button: RoundedCornerShape,
    val posterV2: RoundedCornerShape,
    val landscapeArtwork: RoundedCornerShape,
    val groupedSurface: RoundedCornerShape,
    val dialog: RoundedCornerShape,
    val pill: RoundedCornerShape,
)

@Immutable
data class CinematicAppearance(
    val accent: CinematicAccent = CinematicAccent.CHAMPAGNE_GOLD,
    val surfaceStyle: CinematicSurfaceStyle = CinematicSurfaceStyle.OBSIDIAN_NOIR,
    val cornerStyle: CinematicCornerStyle = CinematicCornerStyle.SOFT,
    val motionStyle: CinematicMotionStyle = CinematicMotionStyle.FLUID,
    val colors: CinematicAppearanceColors = DefaultColors,
    val shapes: CinematicAppearanceShapes = DefaultShapes,
) {
    val isReducedMotion: Boolean
        get() = motionStyle == CinematicMotionStyle.REDUCED

    val isCustomized: Boolean
        get() = accent != CinematicAccent.CHAMPAGNE_GOLD ||
            surfaceStyle != CinematicSurfaceStyle.OBSIDIAN_NOIR ||
            cornerStyle != CinematicCornerStyle.SOFT ||
            motionStyle != CinematicMotionStyle.FLUID

    companion object {
        // Exact Stage 11E CinematicTokens defaults (byte-for-byte).
        val DefaultColors = CinematicAppearanceColors(
            canvas = CinematicTokens.Canvas,
            surface = CinematicTokens.Surface,
            elevatedSurface = CinematicTokens.ElevatedSurface,
            elevatedGraphite = CinematicTokens.ElevatedGraphite,
            surfaceContainerHighest = CinematicTokens.SurfaceContainerHighest,
            secondaryContainer = CinematicTokens.SecondaryContainer,
            divider = CinematicTokens.Divider,
            accent = CinematicTokens.AccentGold,
            accentText = CinematicTokens.AccentGoldText,
            onAccent = CinematicTokens.OnAccent,
        )

        val DefaultShapes = CinematicAppearanceShapes(
            radiusXSmall = CinematicTokens.RadiusXSmall,
            radiusSmall = CinematicTokens.RadiusSmall,
            radiusMedium = CinematicTokens.RadiusMedium,
            radiusPoster = CinematicTokens.RadiusPoster,
            radiusCard = CinematicTokens.RadiusCard,
            radiusLarge = CinematicTokens.RadiusLarge,
            radiusSheetTop = CinematicTokens.RadiusSheetTop,
            xSmall = CinematicTokens.ShapeXSmall,
            small = CinematicTokens.ShapeSmall,
            medium = CinematicTokens.ShapeMedium,
            poster = CinematicTokens.ShapePoster,
            card = CinematicTokens.ShapeCard,
            large = CinematicTokens.ShapeLarge,
            sheet = CinematicTokens.ShapeSheet,
            button = CinematicTokens.ShapeButton,
            posterV2 = CinematicTokens.ShapePosterV2,
            landscapeArtwork = CinematicTokens.ShapeLandscapeArtwork,
            groupedSurface = CinematicTokens.ShapeGroupedSurface,
            dialog = CinematicTokens.ShapeDialog,
            pill = CinematicTokens.ShapePill,
        )

        val Default = CinematicAppearance()
    }
}

data class CinematicAccentPalette(
    val accent: Color,
    val accentText: Color,
    val onAccent: Color,
)

data class CinematicSurfacePalette(
    val canvas: Color,
    val surface: Color,
    val elevatedSurface: Color,
    val elevatedGraphite: Color,
    val surfaceContainerHighest: Color,
    val secondaryContainer: Color,
    val divider: Color,
)

fun resolveCinematicAccentColors(
    accent: CinematicAccent,
    dynamicPrimary: Color? = null,
    sdkInt: Int = Build.VERSION.SDK_INT,
): CinematicAccentPalette = when (accent) {
    CinematicAccent.CHAMPAGNE_GOLD -> CinematicAccentPalette(
        accent = CinematicTokens.AccentGold,
        accentText = CinematicTokens.AccentGoldText,
        onAccent = CinematicTokens.OnAccent,
    )
    CinematicAccent.CRIMSON_VELVET -> CinematicAccentPalette(
        accent = Color(0xFFE05A6D),
        accentText = Color(0xFFF28B9A),
        onAccent = Color(0xFF140608),
    )
    CinematicAccent.SAKURA_ROSE -> CinematicAccentPalette(
        accent = Color(0xFFE598B2),
        accentText = Color(0xFFF3C1D2),
        onAccent = Color(0xFF1D0B12),
    )
    CinematicAccent.EMERALD_JADE -> CinematicAccentPalette(
        accent = Color(0xFF52C49B),
        accentText = Color(0xFF83D9B9),
        onAccent = Color(0xFF061B13),
    )
    CinematicAccent.COBALT_DUSK -> CinematicAccentPalette(
        accent = Color(0xFF6B9EFF),
        accentText = Color(0xFF9AC0FF),
        onAccent = Color(0xFF07142B),
    )
    CinematicAccent.MOONLIT_SILVER -> CinematicAccentPalette(
        accent = Color(0xFFC8D0DC),
        accentText = Color(0xFFE2E7EE),
        onAccent = Color(0xFF12151B),
    )
    CinematicAccent.DYNAMIC -> {
        if (sdkInt >= Build.VERSION_CODES.S && dynamicPrimary != null) {
            val onAccent = if (dynamicPrimary.luminance() > 0.22f) Color(0xFF14171D) else CinematicTokens.TextPrimary
            val accentText = lerp(dynamicPrimary, CinematicTokens.TextPrimary, 0.35f)
            CinematicAccentPalette(
                accent = dynamicPrimary,
                accentText = accentText,
                onAccent = onAccent,
            )
        } else {
            resolveCinematicAccentColors(CinematicAccent.CHAMPAGNE_GOLD)
        }
    }
}

fun resolveCinematicSurfaceColors(
    surfaceStyle: CinematicSurfaceStyle,
): CinematicSurfacePalette = when (surfaceStyle) {
    // Matches Stage 11E CinematicTokens.Canvas (#090B0F) and Surface (#14171D) byte-for-byte.
    CinematicSurfaceStyle.OBSIDIAN_NOIR -> CinematicSurfacePalette(
        canvas = CinematicTokens.Canvas,
        surface = CinematicTokens.Surface,
        elevatedSurface = CinematicTokens.ElevatedSurface,
        elevatedGraphite = CinematicTokens.ElevatedGraphite,
        surfaceContainerHighest = CinematicTokens.SurfaceContainerHighest,
        secondaryContainer = CinematicTokens.SecondaryContainer,
        divider = CinematicTokens.Divider,
    )
    CinematicSurfaceStyle.AMOLED_BLACK -> CinematicSurfacePalette(
        canvas = Color(0xFF000000),
        surface = Color(0xFF0C0E13),
        elevatedSurface = Color(0xFF14171F),
        elevatedGraphite = Color(0xFF11141B),
        surfaceContainerHighest = Color(0xFF1C2029),
        secondaryContainer = Color(0xFF1A1E27),
        divider = Color(0xFF1A1E27),
    )
    CinematicSurfaceStyle.MIDNIGHT_SLATE -> CinematicSurfacePalette(
        canvas = Color(0xFF10141E),
        surface = Color(0xFF191F2E),
        elevatedSurface = Color(0xFF222A3D),
        elevatedGraphite = Color(0xFF1E2536),
        surfaceContainerHighest = Color(0xFF2A3348),
        secondaryContainer = Color(0xFF283146),
        divider = Color(0xFF2A3245),
    )
}

fun resolveCinematicShapes(
    cornerStyle: CinematicCornerStyle,
): CinematicAppearanceShapes {
    if (cornerStyle == CinematicCornerStyle.SOFT) return CinematicAppearance.DefaultShapes
    val s = cornerStyle.scale
    val rXSmall = (CinematicTokens.RadiusXSmall.value * s).dp
    val rSmall = (CinematicTokens.RadiusSmall.value * s).dp
    val rMedium = (CinematicTokens.RadiusMedium.value * s).dp
    val rPoster = (CinematicTokens.RadiusPoster.value * s).dp
    val rCard = (CinematicTokens.RadiusCard.value * s).dp
    val rLarge = (CinematicTokens.RadiusLarge.value * s).dp
    val rSheetTop = (CinematicTokens.RadiusSheetTop.value * s).dp
    return CinematicAppearanceShapes(
        radiusXSmall = rXSmall,
        radiusSmall = rSmall,
        radiusMedium = rMedium,
        radiusPoster = rPoster,
        radiusCard = rCard,
        radiusLarge = rLarge,
        radiusSheetTop = rSheetTop,
        xSmall = RoundedCornerShape(rXSmall),
        small = RoundedCornerShape(rSmall),
        medium = RoundedCornerShape(rMedium),
        poster = RoundedCornerShape(rPoster),
        card = RoundedCornerShape(rCard),
        large = RoundedCornerShape(rLarge),
        sheet = RoundedCornerShape(topStart = rSheetTop, topEnd = rSheetTop),
        button = RoundedCornerShape((14f * s).dp),
        posterV2 = RoundedCornerShape((12f * s).dp),
        landscapeArtwork = RoundedCornerShape((16f * s).dp),
        groupedSurface = RoundedCornerShape((18f * s).dp),
        dialog = RoundedCornerShape((20f * s).dp),
        pill = CinematicTokens.ShapePill,
    )
}

fun resolveCinematicAppearance(
    accent: CinematicAccent = CinematicAccent.CHAMPAGNE_GOLD,
    surfaceStyle: CinematicSurfaceStyle = CinematicSurfaceStyle.OBSIDIAN_NOIR,
    cornerStyle: CinematicCornerStyle = CinematicCornerStyle.SOFT,
    motionStyle: CinematicMotionStyle = CinematicMotionStyle.FLUID,
    dynamicPrimary: Color? = null,
    sdkInt: Int = Build.VERSION.SDK_INT,
): CinematicAppearance {
    val effectiveAccent = if (accent == CinematicAccent.DYNAMIC &&
        (sdkInt < Build.VERSION_CODES.S || dynamicPrimary == null)
    ) {
        CinematicAccent.CHAMPAGNE_GOLD
    } else {
        accent
    }
    if (
        effectiveAccent == CinematicAccent.CHAMPAGNE_GOLD &&
        surfaceStyle == CinematicSurfaceStyle.OBSIDIAN_NOIR &&
        cornerStyle == CinematicCornerStyle.SOFT &&
        motionStyle == CinematicMotionStyle.FLUID
    ) {
        return CinematicAppearance.Default
    }
    val accentColors = resolveCinematicAccentColors(effectiveAccent, dynamicPrimary, sdkInt)
    val surfaceColors = resolveCinematicSurfaceColors(surfaceStyle)
    return CinematicAppearance(
        accent = effectiveAccent,
        surfaceStyle = surfaceStyle,
        cornerStyle = cornerStyle,
        motionStyle = motionStyle,
        colors = CinematicAppearanceColors(
            canvas = surfaceColors.canvas,
            surface = surfaceColors.surface,
            elevatedSurface = surfaceColors.elevatedSurface,
            elevatedGraphite = surfaceColors.elevatedGraphite,
            surfaceContainerHighest = surfaceColors.surfaceContainerHighest,
            secondaryContainer = surfaceColors.secondaryContainer,
            divider = surfaceColors.divider,
            accent = accentColors.accent,
            accentText = accentColors.accentText,
            onAccent = accentColors.onAccent,
        ),
        shapes = resolveCinematicShapes(cornerStyle),
    )
}

@Composable
@ReadOnlyComposable
fun resolveDynamicAccentPrimary(): Color? {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        dynamicDarkColorScheme(LocalContext.current).primary
    } else {
        null
    }
}

fun applyCinematicAppearance(
    base: ColorScheme,
    appearance: CinematicAppearance,
    isDark: Boolean,
): ColorScheme {
    if (!isDark) return base
    val c = appearance.colors
    return base.copy(
        primary = c.accent,
        onPrimary = c.onAccent,
        primaryContainer = c.accent,
        onPrimaryContainer = c.onAccent,
        inversePrimary = c.accent,
        surfaceTint = c.accent,
        background = c.canvas,
        surface = c.canvas,
        surfaceVariant = c.elevatedSurface,
        secondaryContainer = c.secondaryContainer,
        outlineVariant = c.divider,
        surfaceContainerLowest = c.canvas,
        surfaceContainerLow = c.surface,
        surfaceContainer = c.surface,
        surfaceContainerHigh = c.elevatedSurface,
        surfaceContainerHighest = c.surfaceContainerHighest,
    )
}

val LocalCinematicAppearance = staticCompositionLocalOf { CinematicAppearance.Default }

object CinematicTheme {
    val appearance: CinematicAppearance
        @Composable
        @ReadOnlyComposable
        get() = LocalCinematicAppearance.current

    val colors: CinematicAppearanceColors
        @Composable
        @ReadOnlyComposable
        get() = LocalCinematicAppearance.current.colors

    val shapes: CinematicAppearanceShapes
        @Composable
        @ReadOnlyComposable
        get() = LocalCinematicAppearance.current.shapes
}
