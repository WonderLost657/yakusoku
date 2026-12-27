package eu.kanade.presentation.theme

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.junit4.createComposeRule
import eu.kanade.domain.ui.model.CinematicAccent
import eu.kanade.domain.ui.model.CinematicCornerStyle
import eu.kanade.domain.ui.model.CinematicMotionStyle
import eu.kanade.domain.ui.model.CinematicSurfaceStyle
import eu.kanade.presentation.theme.colorscheme.TachiyomiColorScheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import kotlin.math.pow

@ConscryptMode(ConscryptMode.Mode.OFF)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class LightModeThemeTest {

    @get:Rule val compose = createComposeRule()

    @After
    fun restoreDarkPalette() {
        CinematicTokens.updateActivePalette(DarkTokenPalette)
    }

    @Test
    fun allLightSurfaceAndAccentCombinationsMeetContrastTargets() {
        val accents = CinematicAccent.entries.filterNot { it == CinematicAccent.DYNAMIC }
        CinematicSurfaceStyle.entries.forEach { surface ->
            accents.forEach { accent ->
                val appearance = resolveCinematicAppearance(
                    accent = accent,
                    surfaceStyle = surface,
                    isDark = false,
                )
                val c = appearance.colors
                assertFalse("Expected light appearance for $accent / $surface", c.isDark)
                assertTrue(
                    "Canvas luminance for $surface should be > 0.8f (was ${c.canvas.luminance()})",
                    c.canvas.luminance() > 0.8f,
                )
                assertTrue(
                    "textPrimary luminance for $surface should be < 0.15f (was ${c.textPrimary.luminance()})",
                    c.textPrimary.luminance() < 0.15f,
                )
                assertTrue(
                    "textPrimary vs canvas contrast for $accent / $surface must be >= 4.5",
                    contrast(c.textPrimary, c.canvas) >= 4.5,
                )
                assertTrue(
                    "textPrimary vs surface contrast for $accent / $surface must be >= 4.5",
                    contrast(c.textPrimary, c.surface) >= 4.5,
                )
                assertTrue(
                    "textSecondary vs canvas contrast for $accent / $surface must be >= 4.5",
                    contrast(c.textSecondary, c.canvas) >= 4.5,
                )
                assertTrue(
                    "textSecondary vs surface contrast for $accent / $surface must be >= 4.5",
                    contrast(c.textSecondary, c.surface) >= 4.5,
                )
                assertTrue(
                    "accent vs canvas contrast for $accent / $surface must be >= 3.0",
                    contrast(c.accent, c.canvas) >= 3.0,
                )
            }
        }
    }

    @Test
    fun applyCinematicAppearanceUpdatesLightColorScheme() {
        val custom = resolveCinematicAppearance(
            accent = CinematicAccent.EMERALD_JADE,
            surfaceStyle = CinematicSurfaceStyle.AMOLED_BLACK,
            cornerStyle = CinematicCornerStyle.BALANCED,
            motionStyle = CinematicMotionStyle.FLUID,
            isDark = false,
        )
        val updated = applyCinematicAppearance(TachiyomiColorScheme.lightScheme, custom, isDark = false)
        assertEquals(custom.colors.accent, updated.primary)
        assertEquals(custom.colors.onAccent, updated.onPrimary)
        assertEquals(Color(0xFFFFFFFF), updated.background)
        assertEquals(Color(0xFFFFFFFF), updated.surface)
        assertEquals(Color(0xFFF6F7F9), updated.surfaceContainer)
        assertEquals(custom.colors.textPrimary, updated.onBackground)
        assertEquals(custom.colors.textPrimary, updated.onSurface)
        assertEquals(custom.colors.textSecondary, updated.onSurfaceVariant)
        assertEquals(custom.colors.outline, updated.outline)
        assertEquals(custom.colors.error, updated.error)
    }

    @Test
    fun cinematicTokensUpdateActivePaletteSwitchesAndRestoresCleanly() {
        CinematicTokens.updateActivePalette(DarkTokenPalette)
        assertEquals(Color(0xFF090B0F), CinematicTokens.Canvas)
        assertEquals(Color(0xFFF4F3EF), CinematicTokens.TextPrimary)

        CinematicTokens.updateActivePalette(LightTokenPalette)
        assertEquals(Color(0xFFF7F6F2), CinematicTokens.Canvas)
        assertEquals(Color(0xFFFFFFFF), CinematicTokens.Surface)
        assertEquals(Color(0xFF16181D), CinematicTokens.TextPrimary)
        assertEquals(Color(0xFF565B66), CinematicTokens.TextSecondary)
        assertEquals(Color(0xFF090B0F), CinematicTokens.DarkCanvas)
        assertEquals(Color(0xFFF4F3EF), CinematicTokens.DarkTextPrimary)

        CinematicTokens.updateActivePalette(DarkTokenPalette)
        assertEquals(Color(0xFF090B0F), CinematicTokens.Canvas)
        assertEquals(Color(0xFFF4F3EF), CinematicTokens.TextPrimary)
    }

    @Test
    fun displayHeroStylesDoNotBakeDarkTextColor() {
        assertEquals(Color.Unspecified, CinematicTokens.DisplayHeroStyle.color)
        assertEquals(Color.Unspecified, CinematicTokens.DisplayHeroMobileStyle.color)
        assertEquals(Color.Unspecified, CinematicTokens.BrandWordmarkStyle.color)
    }

    @Test
    fun previewThemeLightModeSyncsTokensAndMaterialScheme() {
        var canvas = Color.Unspecified
        var text = Color.Unspecified
        var surface = Color.Unspecified
        compose.setContent {
            TachiyomiPreviewTheme(isDark = false) {
                canvas = CinematicTokens.Canvas
                text = CinematicTokens.TextPrimary
                surface = MaterialTheme.colorScheme.background
            }
        }
        compose.runOnIdle {
            assertEquals(LightTokenPalette.canvas, canvas)
            assertEquals(LightTokenPalette.textPrimary, text)
            assertEquals(LightTokenPalette.canvas, surface)
        }
    }

    @Test
    fun dynamicAccentUsesProvidedPrimaryInLightMode() {
        val primary = Color(0xFF2B59C3)
        val appearance = resolveCinematicAppearance(
            accent = CinematicAccent.DYNAMIC,
            dynamicPrimary = primary,
            sdkInt = 31,
            isDark = false,
        )
        assertFalse(appearance.colors.isDark)
        assertEquals(primary, appearance.colors.accent)
        assertEquals(Color.White, appearance.colors.onAccent)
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
