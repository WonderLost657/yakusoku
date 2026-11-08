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
        primary = CinematicTokens.PrimaryCoral, // #E85D75 (Yakusoku cinematic coral accent)
        onPrimary = CinematicTokens.OnPrimaryCoral, // #FFFFFF
        primaryContainer = CinematicTokens.PrimaryCoral, // #E85D75
        onPrimaryContainer = CinematicTokens.OnPrimaryContainer, // #5B0012
        inversePrimary = Color(0xFFFFB4AB),
        secondary = Color(0xFFFBB4B7),
        onSecondary = Color(0xFF44292B),
        secondaryContainer = CinematicTokens.SecondaryContainer, // #381C24
        onSecondaryContainer = CinematicTokens.OnSecondaryContainer, // #E7A3A6
        tertiary = CinematicTokens.AccentGold, // #FFB800 (Star Gold)
        onTertiary = Color(0xFF432C00),
        tertiaryContainer = Color(0xFF604100),
        onTertiaryContainer = Color(0xFFFFDF9E),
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
        surfaceContainerLow = Color(0xFF101014),
        surfaceContainer = CinematicTokens.SurfaceContainer, // #18181E
        surfaceContainerHigh = CinematicTokens.ElevatedSurface, // #1C1C22
        surfaceContainerHighest = CinematicTokens.SurfaceContainerHighest, // #24242C
    )

    override val lightScheme = lightColorScheme(
        primary = Color(0xFFB52336), // High-contrast Yakusoku Coral for light mode
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFFFDAD9),
        onPrimaryContainer = Color(0xFF410009),
        inversePrimary = Color(0xFFFFB4AB),
        secondary = Color(0xFF775656), // Unread badge
        onSecondary = Color(0xFFFFFFFF), // Unread badge text
        secondaryContainer = Color(0xFFFFDAD9), // Navigation bar selector pill & progress indicator (remaining)
        onSecondaryContainer = Color(0xFF2C1516), // Navigation bar selector icon
        tertiary = Color(0xFF8B5000), // Downloaded / premiere badge
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFFFDDB3),
        onTertiaryContainer = Color(0xFF2C1600),
        background = Color(0xFFFFF8F7),
        onBackground = Color(0xFF221919),
        surface = Color(0xFFFFF8F7),
        onSurface = Color(0xFF221919),
        surfaceVariant = Color(0xFFF4DDDD), // Navigation bar background (ThemePrefWidget)
        onSurfaceVariant = Color(0xFF524343),
        surfaceTint = Color(0xFFB52336),
        inverseSurface = Color(0xFF382E2E),
        inverseOnSurface = Color(0xFFFEEDEB),
        error = Color(0xFFBA1A1A),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFFFDAD6),
        onErrorContainer = Color(0xFF410002),
        outline = Color(0xFF857373),
        outlineVariant = Color(0xFFD7C1C1),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFFFF0F0),
        surfaceContainer = Color(0xFFF9EAE9), // Navigation bar background
        surfaceContainerHigh = Color(0xFFF4E4E4),
        surfaceContainerHighest = Color(0xFFEEDFDE),
    )
}
