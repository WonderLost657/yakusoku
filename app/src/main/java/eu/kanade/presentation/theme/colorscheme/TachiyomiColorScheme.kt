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
        primary = CinematicTokens.PrimaryCoral, // #F55D69 (Stitch primary)
        onPrimary = CinematicTokens.OnPrimaryCoral, // #FFFFFF
        primaryContainer = CinematicTokens.PrimaryCoral, // #F55D69 (Stitch primary container)
        onPrimaryContainer = CinematicTokens.OnPrimaryContainer, // #5B0012
        inversePrimary = Color(0xFFFFB4AB),
        secondary = Color(0xFFFBB4B7), // Stitch secondary
        onSecondary = Color(0xFF44292B),
        secondaryContainer = CinematicTokens.SecondaryContainer, // #6A383B (Stitch secondary container)
        onSecondaryContainer = CinematicTokens.OnSecondaryContainer, // #E7A3A6
        tertiary = CinematicTokens.AccentGold, // #FFB800 (Star Gold)
        onTertiary = Color(0xFF432C00),
        tertiaryContainer = Color(0xFF604100),
        onTertiaryContainer = Color(0xFFFFDF9E),
        background = CinematicTokens.Background, // #111318 (Stitch background)
        onBackground = CinematicTokens.TextPrimary, // #E2E2E9 (Stitch primary text)
        surface = Color(0xFF111318), // #111318 (Stitch surface)
        onSurface = CinematicTokens.TextPrimary, // #E2E2E9
        surfaceVariant = CinematicTokens.SurfaceContainerHighest, // #33353A
        onSurfaceVariant = CinematicTokens.TextSecondary, // #A5A5AD (Stitch secondary text)
        surfaceTint = CinematicTokens.PrimaryCoral,
        inverseSurface = CinematicTokens.TextPrimary,
        inverseOnSurface = CinematicTokens.Background,
        error = Color(0xFFFFB4AB),
        onError = Color(0xFF690005),
        errorContainer = Color(0xFF93000A),
        onErrorContainer = Color(0xFFFFDAD6),
        outline = CinematicTokens.SubtleBorder, // #282A33 (Stitch subtle border)
        outlineVariant = CinematicTokens.OutlineVariant, // #594141
        surfaceContainerLowest = CinematicTokens.SurfaceContainerLowest, // #0C0E13
        surfaceContainerLow = Color(0xFF191B21), // #191B21
        surfaceContainer = CinematicTokens.SurfaceContainer, // #1E2025
        surfaceContainerHigh = CinematicTokens.ElevatedSurface, // #282A2F
        surfaceContainerHighest = CinematicTokens.SurfaceContainerHighest, // #33353A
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
