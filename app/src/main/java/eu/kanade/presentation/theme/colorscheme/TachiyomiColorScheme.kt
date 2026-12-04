package eu.kanade.presentation.theme.colorscheme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import eu.kanade.presentation.theme.CinematicTokens

/**
 * Midnight Sakura semantic theme, mapped from Astryx color roles to Material 3.
 * Astryx background-body/surface/card/text/accent roles map to Compose surfaces,
 * content colors, and primary/secondary roles. Values stay centralized here.
 */
internal object TachiyomiColorScheme : BaseColorScheme() {

    override val darkScheme = darkColorScheme(
        primary = Color(0xFFCEBFFF),
        onPrimary = Color(0xFF25164F),
        primaryContainer = Color(0xFF473B70),
        onPrimaryContainer = Color(0xFFF5F0FF),
        inversePrimary = Color(0xFF604D98),
        secondary = CinematicTokens.AccentGold,
        onSecondary = Color(0xFF4A2032),
        secondaryContainer = Color(0xFF512C3E),
        onSecondaryContainer = Color(0xFFFFD9E6),
        tertiary = Color(0xFFB6C8F4),
        onTertiary = Color(0xFF1E2E55),
        tertiaryContainer = Color(0xFF34466F),
        onTertiaryContainer = Color(0xFFDCE2FF),
        background = CinematicTokens.Background,
        onBackground = CinematicTokens.TextPrimary,
        surface = CinematicTokens.Surface,
        onSurface = CinematicTokens.TextPrimary,
        surfaceVariant = CinematicTokens.SurfaceContainerHighest,
        onSurfaceVariant = CinematicTokens.TextSecondary,
        surfaceTint = CinematicTokens.PrimaryCoral,
        inverseSurface = CinematicTokens.TextPrimary,
        inverseOnSurface = CinematicTokens.Background,
        error = CinematicTokens.Error, // #FF5252
        onError = Color(0xFF690005),
        errorContainer = Color(0xFF93000A),
        onErrorContainer = Color(0xFFFFDAD6),
        outline = Color(0xFF535568),
        outlineVariant = Color(0xFF383B4B),
        surfaceContainerLowest = Color(0xFF090B11),
        surfaceContainerLow = Color(0xFF10131C),
        surfaceContainer = CinematicTokens.SurfaceContainer,
        surfaceContainerHigh = CinematicTokens.ElevatedSurface,
        surfaceContainerHighest = Color(0xFF333747),
    )

    override val lightScheme = lightColorScheme(
        primary = Color(0xFF604D98),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFEAE2FF),
        onPrimaryContainer = Color(0xFF25164F),
        inversePrimary = Color(0xFFCEBFFF),
        secondary = Color(0xFF89536A),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFFFD9E6),
        onSecondaryContainer = Color(0xFF351326),
        tertiary = Color(0xFF4C5F89),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFDCE2FF),
        onTertiaryContainer = Color(0xFF101F45),
        background = Color(0xFFFAF8FF),
        onBackground = Color(0xFF1A1B25),
        surface = Color(0xFFFAF8FF),
        onSurface = Color(0xFF1A1B25),
        surfaceVariant = Color(0xFFE8E4F1),
        onSurfaceVariant = Color(0xFF494858),
        surfaceTint = Color(0xFF604D98),
        inverseSurface = Color(0xFF382E2E),
        inverseOnSurface = Color(0xFFFEEDEB),
        error = Color(0xFFBA1A1A),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFFFDAD6),
        onErrorContainer = Color(0xFF410002),
        outline = Color(0xFF797586),
        outlineVariant = Color(0xFFCAC5D6),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFF5F2FA),
        surfaceContainer = Color(0xFFEFECF4), // Navigation bar background
        surfaceContainerHigh = Color(0xFFE9E6EE),
        surfaceContainerHighest = Color(0xFFE3E0E8),
    )
}
