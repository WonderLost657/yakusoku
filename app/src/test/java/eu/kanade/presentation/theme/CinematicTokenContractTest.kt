package eu.kanade.presentation.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

class CinematicTokenContractTest {
    @Test
    fun approvedPaletteAndTypographyRolesStayMapped() {
        assertEquals(Color(0xFF090B0F), CinematicTokens.Canvas)
        assertEquals(Color(0xFF14171D), CinematicTokens.Surface)
        assertEquals(Color(0xFF1B1F26), CinematicTokens.ElevatedGraphite)
        assertEquals(Color(0xFF24262B), CinematicTokens.Divider)
        assertEquals(Color(0xFF1B1F26), CinematicTokens.SurfaceContainerHighV2)
        assertEquals(CinematicTokens.Divider, CinematicTokens.SurfaceContainerHighestV2)
        assertEquals(Color(0xFF282A2E), CinematicTokens.SurfaceContainerHighest)
        assertEquals(Color(0xFFD4B475), CinematicTokens.AccentGold)
        assertEquals(Color(0xFF19150D), CinematicTokens.Ink)

        assertEquals(34f, CinematicTypography.displayLarge.fontSize.value, 0f)
        assertEquals(42f, CinematicTypography.displayLarge.lineHeight.value, 0f)
        assertEquals(28f, CinematicTypography.headlineLarge.fontSize.value, 0f)
        assertEquals(36f, CinematicTypography.headlineLarge.lineHeight.value, 0f)
        assertEquals(20f, CinematicTypography.headlineMedium.fontSize.value, 0f)
        assertEquals(28f, CinematicTypography.headlineMedium.lineHeight.value, 0f)
        assertEquals(16f, CinematicTypography.titleMedium.fontSize.value, 0f)
        assertEquals(24f, CinematicTypography.titleMedium.lineHeight.value, 0f)
        assertEquals(15f, CinematicTypography.bodyLarge.fontSize.value, 0f)
        assertEquals(22f, CinematicTypography.bodyLarge.lineHeight.value, 0f)
        assertEquals(12f, CinematicTypography.bodySmall.fontSize.value, 0f)
        assertEquals(18f, CinematicTypography.bodySmall.lineHeight.value, 0f)
        assertEquals(30f, CinematicTokens.NumericStyle.fontSize.value, 0f)
        assertEquals(36f, CinematicTokens.NumericStyle.lineHeight.value, 0f)
    }

    @Test
    fun essentialTextAndStateColorsMeetContrastTargetsOnCoreSurfaces() {
        assertTrue(contrast(CinematicTokens.TextPrimary, CinematicTokens.Canvas) >= 4.5)
        assertTrue(contrast(CinematicTokens.TextSecondary, CinematicTokens.Surface) >= 4.5)
        assertTrue(contrast(CinematicTokens.AccentGold, CinematicTokens.Canvas) >= 3.0)
        assertTrue(contrast(CinematicTokens.Focus, CinematicTokens.Surface) >= 3.0)
        assertTrue(contrast(CinematicTokens.Outline, CinematicTokens.Surface) >= 3.0)
        assertTrue(contrast(CinematicTokens.Disabled, CinematicTokens.Canvas) >= 3.0)
        assertTrue(contrast(CinematicTokens.OnAccent, CinematicTokens.AccentGold) >= 4.5)
        assertTrue(contrast(CinematicTokens.Success, CinematicTokens.Surface) >= 3.0)
        assertTrue(contrast(CinematicTokens.Warning, CinematicTokens.Surface) >= 3.0)
        assertTrue(contrast(CinematicTokens.Error, CinematicTokens.Surface) >= 3.0)
    }

    private fun contrast(foreground: Color, background: Color): Double {
        fun luminance(color: Color): Double {
            val argb = color.toArgb()
            fun channel(value: Int): Double {
                val normalized = value / 255.0
                return if (normalized <= 0.04045) normalized / 12.92 else ((normalized + 0.055) / 1.055).pow(2.4)
            }
            val r = channel((argb shr 16) and 0xFF)
            val g = channel((argb shr 8) and 0xFF)
            val b = channel(argb and 0xFF)
            return 0.2126 * r + 0.7152 * g + 0.0722 * b
        }
        val pair = listOf(luminance(foreground), luminance(background)).sortedDescending()
        return (pair[0] + 0.05) / (pair[1] + 0.05)
    }

}
