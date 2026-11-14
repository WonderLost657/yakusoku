package eu.kanade.presentation.theme.colorscheme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import eu.kanade.presentation.theme.CinematicTokens

/**
 * Authoritative Yakusoku Cinematic Color Scheme.
 * Grounded in canonical Google Stitch tokens and Japanese Torii brand palette.
 */
internal object TachiyomiColorScheme : BaseColorScheme() {

    override val darkScheme = darkColorScheme(
        primary = Color(0xFFC1C1FF), // #E85D75 (Yakusoku cinematic coral accent)
        onPrimary = Color(0xFF1200A9), // #FFFFFF
        primaryContainer = CinematicTokens.PrimaryCoral, // #E85D75
        onPrimaryContainer = CinematicTokens.OnPrimaryContainer, // #5B0012
        inversePrimary = Color(0xFF4849DA),
        secondary = Color(0xFFB9C8DE),
        onSecondary = Color(0xFF233143),
        secondaryContainer = CinematicTokens.SecondaryContainer, // #381C24
        onSecondaryContainer = CinematicTokens.OnSecondaryContainer, // #E7A3A6
        tertiary = Color(0xFFD2BBFF), // #FFB800 (Star Gold)
        onTertiary = Color(0xFF3F008E),
        tertiaryContainer = Color(0xFF8848F9),
        onTertiaryContainer = Color(0xFFFDF6FF),
        background = CinematicTokens.Background, // #09090B (Deep Obsidian Dark)
        onBackground = CinematicTokens.TextPrimary, // #F5F5F7 (Crisp high-contrast text)
        surface = CinematicTokens.Surface, // #141418 (Cinematic dark surface)
        onSurface = CinematicTokens.TextPrimary, // #F5F5F7
        surfaceVariant = CinematicTokens.SurfaceContainerHighest, // #24242C
        onSurfaceVariant = CinematicTokens.TextSecondary, // #A1A1AA (Secondary text)
        surfaceTint = CinematicTokens.PrimaryCoral,
        inverseSurface = CinematicTokens.TextPrimary,
        inverseOnSurface = CinematicTokens.Background,
        error = CinematicTokens.Error, // #FF5252
        onError = Color(0xFF690005),
        errorContainer = Color(0xFF93000A),
        onErrorContainer = Color(0xFFFFDAD6),
        outline = CinematicTokens.SubtleBorder, // #292930 (Subtle border/divider)
        outlineVariant = CinematicTokens.OutlineVariant, // #40404C
        surfaceContainerLowest = CinematicTokens.SurfaceContainerLowest, // #0C0C0E
        surfaceContainerLow = Color(0xFF191B22),
        surfaceContainer = CinematicTokens.SurfaceContainer, // #18181E
        surfaceContainerHigh = CinematicTokens.ElevatedSurface, // #1C1C22
        surfaceContainerHighest = CinematicTokens.SurfaceContainerHighest, // #24242C
    )

    override val lightScheme = lightColorScheme(
        primary = Color(0xFF4849DA), // High-contrast Yakusoku Coral for light mode
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFE1E0FF),
        onPrimaryContainer = Color(0xFF07006C),
        inversePrimary = Color(0xFFFFB4AB),
        secondary = Color(0xFF536174), // Unread badge
        onSecondary = Color(0xFFFFFFFF), // Unread badge text
        secondaryContainer = Color(0xFFE1E0FF), // Navigation bar selector pill & progress indicator (remaining)
        onSecondaryContainer = Color(0xFF0D1C2D), // Navigation bar selector icon
        tertiary = Color(0xFF8B5000), // Downloaded / premiere badge
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFFFDDB3),
        onTertiaryContainer = Color(0xFF2C1600),
        background = Color(0xFFFBF8FF),
        onBackground = Color(0xFF1B1B23),
        surface = Color(0xFFFBF8FF),
        onSurface = Color(0xFF1B1B23),
        surfaceVariant = Color(0xFFE5E1F0), // Navigation bar background (ThemePrefWidget)
        onSurfaceVariant = Color(0xFF484555),
        surfaceTint = Color(0xFF4849DA),
        inverseSurface = Color(0xFF382E2E),
        inverseOnSurface = Color(0xFFFEEDEB),
        error = Color(0xFFBA1A1A),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFFFDAD6),
        onErrorContainer = Color(0xFF410002),
        outline = Color(0xFF797586),
        outlineVariant = Color(0xFFC9C4D5),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFF5F2FA),
        surfaceContainer = Color(0xFFEFECF4), // Navigation bar background
        surfaceContainerHigh = Color(0xFFE9E6EE),
        surfaceContainerHighest = Color(0xFFE3E0E8),
    )
}
