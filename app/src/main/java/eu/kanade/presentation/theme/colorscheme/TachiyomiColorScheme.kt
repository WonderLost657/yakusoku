package eu.kanade.presentation.theme.colorscheme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import eu.kanade.presentation.theme.CinematicTokens

/**
 * Authoritative Cinematic Noir semantic theme (Stitch dd216b4510d9432499bdf3e87ecef9d1).
 */
internal object TachiyomiColorScheme : BaseColorScheme() {

    override val darkScheme = darkColorScheme(
        primary = CinematicTokens.AccentGold,
        onPrimary = CinematicTokens.OnAccent,
        primaryContainer = CinematicTokens.AccentGold,
        onPrimaryContainer = CinematicTokens.OnAccent,
        inversePrimary = CinematicTokens.AccentGold,
        secondary = Color(0xFFD6C4A5),
        onSecondary = CinematicTokens.OnAccent,
        secondaryContainer = CinematicTokens.SecondaryContainer,
        onSecondaryContainer = CinematicTokens.TextPrimary,
        tertiary = Color(0xFFD6C4A5),
        onTertiary = CinematicTokens.OnAccent,
        tertiaryContainer = CinematicTokens.SecondaryContainer,
        onTertiaryContainer = CinematicTokens.TextPrimary,
        background = CinematicTokens.Canvas,
        onBackground = CinematicTokens.TextPrimary,
        surface = CinematicTokens.Canvas,
        onSurface = CinematicTokens.TextPrimary,
        surfaceVariant = CinematicTokens.ElevatedSurface,
        onSurfaceVariant = CinematicTokens.TextSecondary,
        surfaceTint = CinematicTokens.AccentGold,
        inverseSurface = CinematicTokens.Surface,
        inverseOnSurface = CinematicTokens.TextPrimary,
        error = CinematicTokens.Error,
        onError = Color(0xFF690005),
        errorContainer = CinematicTokens.ErrorContainer,
        onErrorContainer = Color(0xFFFFDAD6),
        outline = CinematicTokens.TextSecondary,
        outlineVariant = CinematicTokens.Divider,
        surfaceContainerLowest = CinematicTokens.Canvas,
        surfaceContainerLow = CinematicTokens.Surface,
        surfaceContainer = CinematicTokens.Surface,
        surfaceContainerHigh = CinematicTokens.ElevatedSurface,
        surfaceContainerHighest = CinematicTokens.SurfaceContainerHighest,
    )

    // Light fallback keeps neutral obsidian/gold semantics; Cinematic Noir is dark-first.
    override val lightScheme = lightColorScheme(
        primary = Color(0xFF745B25),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFFFDEA1),
        onPrimaryContainer = Color(0xFF261900),
        inversePrimary = CinematicTokens.AccentGold,
        secondary = Color(0xFF6A5D44),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFF3E0C0),
        onSecondaryContainer = Color(0xFF231A07),
        tertiary = Color(0xFF5A5243),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFE5DEC9),
        onTertiaryContainer = Color(0xFF1A160B),
        background = Color(0xFFF9F8F5),
        onBackground = Color(0xFF14171D),
        surface = Color(0xFFF9F8F5),
        onSurface = Color(0xFF14171D),
        surfaceVariant = Color(0xFFEBE8E1),
        onSurfaceVariant = Color(0xFF52545C),
        surfaceTint = Color(0xFF745B25),
        inverseSurface = Color(0xFF1E2024),
        inverseOnSurface = Color(0xFFF4F3EF),
        error = Color(0xFFBA1A1A),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFFFDAD6),
        onErrorContainer = Color(0xFF410002),
        outline = Color(0xFF787670),
        outlineVariant = Color(0xFFD6D3CC),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFF4F2EC),
        surfaceContainer = Color(0xFFEEECE5),
        surfaceContainerHigh = Color(0xFFE8E5DE),
        surfaceContainerHighest = Color(0xFFE2DFD7),
    )
}
