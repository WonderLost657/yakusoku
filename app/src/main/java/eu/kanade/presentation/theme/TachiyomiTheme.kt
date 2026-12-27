package eu.kanade.presentation.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material.ripple.RippleAlpha
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RippleConfiguration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.domain.ui.model.AppTheme
import eu.kanade.domain.ui.model.CinematicAccent
import eu.kanade.domain.ui.model.ThemeMode
import eu.kanade.presentation.theme.colorscheme.BaseColorScheme
import eu.kanade.presentation.theme.colorscheme.CloudflareColorScheme
import eu.kanade.presentation.theme.colorscheme.CottoncandyColorScheme
import eu.kanade.presentation.theme.colorscheme.DoomColorScheme
import eu.kanade.presentation.theme.colorscheme.GreenAppleColorScheme
import eu.kanade.presentation.theme.colorscheme.LavenderColorScheme
import eu.kanade.presentation.theme.colorscheme.MatrixColorScheme
import eu.kanade.presentation.theme.colorscheme.MidnightDuskColorScheme
import eu.kanade.presentation.theme.colorscheme.MochaColorScheme
import eu.kanade.presentation.theme.colorscheme.MonetColorScheme
import eu.kanade.presentation.theme.colorscheme.MonochromeColorScheme
import eu.kanade.presentation.theme.colorscheme.NordColorScheme
import eu.kanade.presentation.theme.colorscheme.SapphireColorScheme
import eu.kanade.presentation.theme.colorscheme.StrawberryColorScheme
import eu.kanade.presentation.theme.colorscheme.TachiyomiColorScheme
import eu.kanade.presentation.theme.colorscheme.TakoColorScheme
import eu.kanade.presentation.theme.colorscheme.TealTurqoiseColorScheme
import eu.kanade.presentation.theme.colorscheme.TidalWaveColorScheme
import eu.kanade.presentation.theme.colorscheme.YinYangColorScheme
import eu.kanade.presentation.theme.colorscheme.YotsubaColorScheme
import tachiyomi.presentation.core.util.collectAsState
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

@Composable
fun TachiyomiTheme(
    appTheme: AppTheme? = null,
    amoled: Boolean? = null,
    content: @Composable () -> Unit,
) {
    val uiPreferences = Injekt.get<UiPreferences>()
    val themeMode by uiPreferences.themeMode().collectAsState()
    val accent by uiPreferences.cinematicAccent().collectAsState()
    val surfaceStyle by uiPreferences.cinematicSurfaceStyle().collectAsState()
    val cornerStyle by uiPreferences.cinematicCornerStyle().collectAsState()
    val motionStyle by uiPreferences.cinematicMotionStyle().collectAsState()
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }
    val dynamicPrimary = if (accent == CinematicAccent.DYNAMIC) resolveDynamicAccentPrimary(isDark) else null
    val appearance = remember(accent, surfaceStyle, cornerStyle, motionStyle, dynamicPrimary, isDark) {
        resolveCinematicAppearance(
            accent = accent,
            surfaceStyle = surfaceStyle,
            cornerStyle = cornerStyle,
            motionStyle = motionStyle,
            dynamicPrimary = dynamicPrimary,
            isDark = isDark,
        )
    }
    BaseTachiyomiTheme(
        appTheme = appTheme ?: uiPreferences.appTheme().get(),
        isDark = isDark,
        isAmoled = amoled ?: uiPreferences.themeDarkAmoled().get(),
        appearance = appearance,
        content = content,
    )
}

@Composable
fun TachiyomiDarkOverlayTheme(
    content: @Composable () -> Unit,
) {
    val uiPreferences = Injekt.get<UiPreferences>()
    val accent by uiPreferences.cinematicAccent().collectAsState()
    val surfaceStyle by uiPreferences.cinematicSurfaceStyle().collectAsState()
    val cornerStyle by uiPreferences.cinematicCornerStyle().collectAsState()
    val motionStyle by uiPreferences.cinematicMotionStyle().collectAsState()
    val dynamicPrimary = if (accent == CinematicAccent.DYNAMIC) resolveDynamicAccentPrimary(isDark = true) else null
    val appearance = remember(accent, surfaceStyle, cornerStyle, motionStyle, dynamicPrimary) {
        resolveCinematicAppearance(
            accent = accent,
            surfaceStyle = surfaceStyle,
            cornerStyle = cornerStyle,
            motionStyle = motionStyle,
            dynamicPrimary = dynamicPrimary,
            isDark = true,
        )
    }
    BaseTachiyomiTheme(
        appTheme = uiPreferences.appTheme().get(),
        isDark = true,
        isAmoled = uiPreferences.themeDarkAmoled().get(),
        appearance = appearance,
        syncGlobalTokens = false,
        content = content,
    )
}

@Composable
fun TachiyomiPreviewTheme(
    appTheme: AppTheme = AppTheme.DEFAULT,
    isDark: Boolean = false,
    isAmoled: Boolean = false,
    appearance: CinematicAppearance = if (isDark) CinematicAppearance.Default else CinematicAppearance.DefaultLight,
    content: @Composable () -> Unit,
) = BaseTachiyomiTheme(appTheme, isDark, isAmoled, appearance, content = content)

@Composable
private fun BaseTachiyomiTheme(
    appTheme: AppTheme,
    isDark: Boolean,
    isAmoled: Boolean,
    appearance: CinematicAppearance = if (isDark) CinematicAppearance.Default else CinematicAppearance.DefaultLight,
    syncGlobalTokens: Boolean = true,
    content: @Composable () -> Unit,
) {
    val alignedAppearance = if (appearance.colors.isDark == isDark) {
        appearance
    } else {
        resolveCinematicAppearance(
            accent = appearance.accent,
            surfaceStyle = appearance.surfaceStyle,
            cornerStyle = appearance.cornerStyle,
            motionStyle = appearance.motionStyle,
            isDark = isDark,
        )
    }
    if (syncGlobalTokens) {
        CinematicTokens.updateActivePalette(alignedAppearance.toTokenPalette())
    }
    val baseScheme = getThemeColorScheme(appTheme, isDark, isAmoled)
    val effectiveScheme = if (appTheme == AppTheme.DEFAULT && !isAmoled) {
        applyCinematicAppearance(baseScheme, alignedAppearance, isDark)
    } else if (alignedAppearance.isCustomized) {
        applyCinematicAppearance(baseScheme, alignedAppearance, isDark)
    } else {
        baseScheme
    }
    val reducedMotion = LocalCinematicReducedMotion.current || alignedAppearance.isReducedMotion
    CompositionLocalProvider(
        LocalCinematicAppearance provides alignedAppearance,
        LocalCinematicReducedMotion provides reducedMotion,
    ) {
        MaterialTheme(
            colorScheme = effectiveScheme,
            typography = CinematicTypography,
            content = { CinematicMotionProvider(content) },
        )
    }
}

@Composable
@ReadOnlyComposable
private fun getThemeColorScheme(
    appTheme: AppTheme,
    isDark: Boolean,
    isAmoled: Boolean,
): ColorScheme {
    val colorScheme = if (appTheme == AppTheme.MONET) {
        MonetColorScheme(LocalContext.current)
    } else {
        colorSchemes.getOrDefault(appTheme, TachiyomiColorScheme)
    }
    return colorScheme.getColorScheme(
        isDark,
        isAmoled,
    )
}

private const val RIPPLE_DRAGGED_ALPHA = .1f
private const val RIPPLE_FOCUSED_ALPHA = .1f
private const val RIPPLE_HOVERED_ALPHA = .1f
private const val RIPPLE_PRESSED_ALPHA = .1f

val playerRippleConfiguration
    @Composable get() = RippleConfiguration(
        color = Color.White,
        rippleAlpha = RippleAlpha(
            draggedAlpha = RIPPLE_DRAGGED_ALPHA,
            focusedAlpha = RIPPLE_FOCUSED_ALPHA,
            hoveredAlpha = RIPPLE_HOVERED_ALPHA,
            pressedAlpha = RIPPLE_PRESSED_ALPHA,
        ),
    )

private val colorSchemes: Map<AppTheme, BaseColorScheme> = mapOf(
    AppTheme.DEFAULT to TachiyomiColorScheme,
    AppTheme.CLOUDFLARE to CloudflareColorScheme,
    AppTheme.COTTONCANDY to CottoncandyColorScheme,
    AppTheme.DOOM to DoomColorScheme,
    AppTheme.GREEN_APPLE to GreenAppleColorScheme,
    AppTheme.LAVENDER to LavenderColorScheme,
    AppTheme.MATRIX to MatrixColorScheme,
    AppTheme.MIDNIGHT_DUSK to MidnightDuskColorScheme,
    AppTheme.MONOCHROME to MonochromeColorScheme,
    AppTheme.MOCHA to MochaColorScheme,
    AppTheme.SAPPHIRE to SapphireColorScheme,
    AppTheme.NORD to NordColorScheme,
    AppTheme.STRAWBERRY_DAIQUIRI to StrawberryColorScheme,
    AppTheme.TAKO to TakoColorScheme,
    AppTheme.TEALTURQUOISE to TealTurqoiseColorScheme,
    AppTheme.TIDAL_WAVE to TidalWaveColorScheme,
    AppTheme.YINYANG to YinYangColorScheme,
    AppTheme.YOTSUBA to YotsubaColorScheme,
)
