package eu.kanade.presentation.theme

import android.app.Application
import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.Navigator
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.domain.ui.model.CinematicAccent
import eu.kanade.domain.ui.model.CinematicCornerStyle
import eu.kanade.domain.ui.model.CinematicMotionStyle
import eu.kanade.domain.ui.model.CinematicSurfaceStyle
import eu.kanade.presentation.more.settings.Preference
import eu.kanade.presentation.more.settings.PreferenceScreen
import eu.kanade.presentation.more.settings.screen.CinematicAppearanceCustomizer
import eu.kanade.presentation.more.settings.screen.SettingsAppearanceScreen
import eu.kanade.presentation.theme.colorscheme.TachiyomiColorScheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import tachiyomi.core.common.preference.AndroidPreferenceStore
import tachiyomi.core.common.preference.InMemoryPreferenceStore
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.addSingleton
import kotlin.math.pow

@ConscryptMode(ConscryptMode.Mode.OFF)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class CinematicAppearanceTest {

    @get:Rule val compose = createComposeRule()

    @Before
    @After
    fun resetCinematicTokens() {
        CinematicTokens.updateActivePalette(DarkTokenPalette)
    }

    @Test
    fun defaultAppearanceMatchesStage11ECinematicTokens() {
        val appearance = resolveCinematicAppearance()
        assertEquals(CinematicAccent.CHAMPAGNE_GOLD, appearance.accent)
        assertEquals(CinematicSurfaceStyle.OBSIDIAN_NOIR, appearance.surfaceStyle)
        assertEquals(CinematicCornerStyle.SOFT, appearance.cornerStyle)
        assertEquals(CinematicMotionStyle.FLUID, appearance.motionStyle)
        assertFalse(appearance.isReducedMotion)
        assertFalse(appearance.isCustomized)

        assertEquals(CinematicTokens.Canvas, appearance.colors.canvas)
        assertEquals(CinematicTokens.Surface, appearance.colors.surface)
        assertEquals(CinematicTokens.ElevatedSurface, appearance.colors.elevatedSurface)
        assertEquals(CinematicTokens.ElevatedGraphite, appearance.colors.elevatedGraphite)
        assertEquals(CinematicTokens.SurfaceContainerHighest, appearance.colors.surfaceContainerHighest)
        assertEquals(CinematicTokens.SecondaryContainer, appearance.colors.secondaryContainer)
        assertEquals(CinematicTokens.Divider, appearance.colors.divider)
        assertEquals(CinematicTokens.AccentGold, appearance.colors.accent)
        assertEquals(CinematicTokens.AccentGoldText, appearance.colors.accentText)
        assertEquals(CinematicTokens.OnAccent, appearance.colors.onAccent)

        assertEquals(CinematicTokens.RadiusPoster, appearance.shapes.radiusPoster)
        assertEquals(CinematicTokens.RadiusCard, appearance.shapes.radiusCard)
        assertEquals(CinematicTokens.RadiusMedium, appearance.shapes.radiusMedium)
        assertEquals(CinematicTokens.RadiusLarge, appearance.shapes.radiusLarge)
    }

    @Test
    fun accentPalettesResolveExactColorsAndContrast() {
        val expected = mapOf(
            CinematicAccent.CHAMPAGNE_GOLD to Color(0xFFD4B475),
            CinematicAccent.CRIMSON_VELVET to Color(0xFFE05A6D),
            CinematicAccent.SAKURA_ROSE to Color(0xFFE598B2),
            CinematicAccent.EMERALD_JADE to Color(0xFF52C49B),
            CinematicAccent.COBALT_DUSK to Color(0xFF6B9EFF),
            CinematicAccent.MOONLIT_SILVER to Color(0xFFC8D0DC),
        )
        expected.forEach { (accent, color) ->
            val palette = resolveCinematicAccentColors(accent)
            assertEquals("Accent $accent hex mismatch", color, palette.accent)
            assertTrue(
                "onAccent contrast for $accent should be >= 4.5",
                contrast(palette.onAccent, palette.accent) >= 4.5,
            )
            CinematicSurfaceStyle.entries.forEach { surface ->
                val surfaceColors = resolveCinematicSurfaceColors(surface)
                assertTrue(
                    "Accent $accent vs $surface canvas contrast should be >= 3.0",
                    contrast(palette.accent, surfaceColors.canvas) >= 3.0,
                )
            }
        }
    }

    @Test
    fun dynamicAccentUsesSystemPrimaryOnApi31PlusAndFallsBackBelowApi31() {
        val customPrimary = Color(0xFF8AB4F8)
        val modern = resolveCinematicAppearance(
            accent = CinematicAccent.DYNAMIC,
            dynamicPrimary = customPrimary,
            sdkInt = 31,
        )
        assertEquals(CinematicAccent.DYNAMIC, modern.accent)
        assertEquals(customPrimary, modern.colors.accent)
        assertTrue(modern.isCustomized)

        val legacy = resolveCinematicAppearance(
            accent = CinematicAccent.DYNAMIC,
            dynamicPrimary = customPrimary,
            sdkInt = 30,
        )
        assertEquals(CinematicAccent.CHAMPAGNE_GOLD, legacy.accent)
        assertEquals(CinematicTokens.AccentGold, legacy.colors.accent)
        assertFalse(legacy.isCustomized)
    }

    @Test
    fun surfacesAndCornerScalesResolveAccurately() {
        val obsidian = resolveCinematicSurfaceColors(CinematicSurfaceStyle.OBSIDIAN_NOIR)
        assertEquals(Color(0xFF090B0F), obsidian.canvas)
        assertEquals(CinematicTokens.Surface, obsidian.surface)

        val amoled = resolveCinematicSurfaceColors(CinematicSurfaceStyle.AMOLED_BLACK)
        assertEquals(Color(0xFF000000), amoled.canvas)
        assertEquals(Color(0xFF0C0E13), amoled.surface)

        val slate = resolveCinematicSurfaceColors(CinematicSurfaceStyle.MIDNIGHT_SLATE)
        assertEquals(Color(0xFF10141E), slate.canvas)
        assertEquals(Color(0xFF191F2E), slate.surface)

        assertEquals(12f, resolveCinematicShapes(CinematicCornerStyle.SOFT).radiusPoster.value, 0.001f)
        assertEquals(9f, resolveCinematicShapes(CinematicCornerStyle.BALANCED).radiusPoster.value, 0.001f)
        assertEquals(5.4f, resolveCinematicShapes(CinematicCornerStyle.SHARP).radiusPoster.value, 0.001f)
    }

    @Test
    fun preferencesPersistAndFallbackSafelyOnInvalidValues() {
        val context = org.robolectric.RuntimeEnvironment.getApplication()
        val sharedPrefs = context.getSharedPreferences("appearance_test_prefs", Context.MODE_PRIVATE)
        sharedPrefs.edit().clear().commit()
        val store = AndroidPreferenceStore(context, sharedPrefs)
        val prefs = UiPreferences(store)

        prefs.cinematicAccent().set(CinematicAccent.EMERALD_JADE)
        prefs.cinematicSurfaceStyle().set(CinematicSurfaceStyle.AMOLED_BLACK)
        prefs.cinematicCornerStyle().set(CinematicCornerStyle.SHARP)
        prefs.cinematicMotionStyle().set(CinematicMotionStyle.REDUCED)

        val reloaded = UiPreferences(AndroidPreferenceStore(context, sharedPrefs))
        assertEquals(CinematicAccent.EMERALD_JADE, reloaded.cinematicAccent().get())
        assertEquals(CinematicSurfaceStyle.AMOLED_BLACK, reloaded.cinematicSurfaceStyle().get())
        assertEquals(CinematicCornerStyle.SHARP, reloaded.cinematicCornerStyle().get())
        assertEquals(CinematicMotionStyle.REDUCED, reloaded.cinematicMotionStyle().get())

        sharedPrefs.edit()
            .putString("pref_cinematic_accent", "UNKNOWN_VALUE")
            .putString("pref_cinematic_surface_style", "INVALID")
            .putString("pref_cinematic_corner_style", "INVALID")
            .putString("pref_cinematic_motion_style", "INVALID")
            .commit()
        val fallbackPrefs = UiPreferences(AndroidPreferenceStore(context, sharedPrefs))
        assertEquals(CinematicAccent.CHAMPAGNE_GOLD, fallbackPrefs.cinematicAccent().get())
        assertEquals(CinematicSurfaceStyle.OBSIDIAN_NOIR, fallbackPrefs.cinematicSurfaceStyle().get())
        assertEquals(CinematicCornerStyle.SOFT, fallbackPrefs.cinematicCornerStyle().get())
        assertEquals(CinematicMotionStyle.FLUID, fallbackPrefs.cinematicMotionStyle().get())
    }

    @Test
    fun applyCinematicAppearanceUpdatesDarkMaterialScheme() {
        val custom = resolveCinematicAppearance(
            accent = CinematicAccent.COBALT_DUSK,
            surfaceStyle = CinematicSurfaceStyle.AMOLED_BLACK,
            cornerStyle = CinematicCornerStyle.BALANCED,
            motionStyle = CinematicMotionStyle.REDUCED,
        )
        val updated = applyCinematicAppearance(TachiyomiColorScheme.darkScheme, custom, isDark = true)
        assertEquals(custom.colors.accent, updated.primary)
        assertEquals(custom.colors.onAccent, updated.onPrimary)
        assertEquals(Color(0xFF000000), updated.background)
        assertEquals(Color(0xFF000000), updated.surface)
        assertEquals(custom.colors.elevatedSurface, updated.surfaceVariant)
        assertEquals(custom.colors.secondaryContainer, updated.secondaryContainer)
    }

    @Test
    fun reducedMotionStyleForcesCinematicMotionDisabled() {
        val resolver = org.robolectric.RuntimeEnvironment.getApplication().contentResolver
        val original = android.provider.Settings.Global.getFloat(
            resolver,
            android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        )
        var motionEnabled = true
        var primaryColor = Color.Unspecified
        try {
            android.provider.Settings.Global.putFloat(
                resolver,
                android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            )
            val reducedAppearance = resolveCinematicAppearance(
                accent = CinematicAccent.CRIMSON_VELVET,
                motionStyle = CinematicMotionStyle.REDUCED,
            )
            compose.setContent {
                CompositionLocalProvider(LocalCinematicReducedMotion provides false) {
                    TachiyomiPreviewTheme(isDark = true, appearance = reducedAppearance) {
                        motionEnabled = cinematicMotionEnabled()
                        primaryColor = MaterialTheme.colorScheme.primary
                    }
                }
            }
            compose.runOnIdle {
                assertFalse(motionEnabled)
                assertEquals(Color(0xFFE05A6D), primaryColor)
            }
        } finally {
            android.provider.Settings.Global.putFloat(
                resolver,
                android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
                original,
            )
        }
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp")
    fun customizerLivePreviewHidesDynamicBelowApi31AndResetsToDefault() {
        var accent by mutableStateOf(CinematicAccent.CHAMPAGNE_GOLD)
        var surface by mutableStateOf(CinematicSurfaceStyle.OBSIDIAN_NOIR)
        var corner by mutableStateOf(CinematicCornerStyle.SOFT)
        var motion by mutableStateOf(CinematicMotionStyle.FLUID)

        compose.setContent {
            val appearance = resolveCinematicAppearance(accent, surface, corner, motion)
            TachiyomiPreviewTheme(isDark = true, appearance = appearance) {
                CinematicAppearanceCustomizer(
                    appearance = appearance,
                    showDynamic = false,
                    onSelectAccent = { accent = it },
                    onSelectSurface = { surface = it },
                    onSelectCorner = { corner = it },
                    onSelectMotion = { motion = it },
                    onResetDefaults = {
                        accent = CinematicAccent.CHAMPAGNE_GOLD
                        surface = CinematicSurfaceStyle.OBSIDIAN_NOIR
                        corner = CinematicCornerStyle.SOFT
                        motion = CinematicMotionStyle.FLUID
                    },
                )
            }
        }

        compose.onNodeWithTag("accent_swatch_DYNAMIC").assertDoesNotExist()
        compose.onNodeWithTag("appearance_reset_button").assertDoesNotExist()
        compose.onNodeWithText("Gold · Obsidian").assertIsDisplayed()

        compose.onNodeWithTag("accent_swatch_EMERALD_JADE").performClick()
        compose.onNodeWithTag("surface_option_AMOLED_BLACK").performClick()
        compose.onNodeWithTag("segment_sharp").performClick()
        compose.onNodeWithTag("segment_reduced").performClick()

        compose.onNodeWithText("Emerald · AMOLED").assertIsDisplayed()
        compose.onNodeWithText("Sharp curves · Reduced motion").assertIsDisplayed()
        compose.onNodeWithTag("accent_swatch_EMERALD_JADE").assertIsSelected()
        compose.onNodeWithTag("surface_option_AMOLED_BLACK").assertIsSelected()
        compose.onNodeWithText("Reset to defaults").assertIsDisplayed()
        compose.onNodeWithText("Cinematic Noir", substring = true, ignoreCase = true).assertDoesNotExist()
        compose.onNodeWithText("Cinematic Noir Studio", substring = true, ignoreCase = true).assertDoesNotExist()
        compose.onNodeWithText("Noir", substring = true, ignoreCase = true).assertDoesNotExist()
        compose.onNodeWithTag("appearance_reset_button").assertIsDisplayed().performClick()

        compose.onNodeWithText("Gold · Obsidian").assertIsDisplayed()
        compose.onNodeWithText("Soft curves · Fluid motion").assertIsDisplayed()
        compose.onNodeWithTag("appearance_reset_button").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp")
    fun appearanceScreenPlacesCustomizerInsideThemeSectionWithoutNoirCopy() {
        val prefs = UiPreferences(InMemoryPreferenceStore())
        prefs.cinematicAccent().set(CinematicAccent.EMERALD_JADE)
        Injekt.addSingleton(prefs)

        lateinit var preferences: List<Preference>
        val root = object : Screen {
            override val key: String = "appearance_test_root"

            @Composable
            override fun Content() {}
        }

        compose.setContent {
            TachiyomiPreviewTheme(isDark = true) {
                Navigator(root) {
                    preferences = SettingsAppearanceScreen.getPreferences()
                    PreferenceScreen(items = preferences)
                }
            }
        }

        compose.runOnIdle {
            val groups = preferences.filterIsInstance<Preference.PreferenceGroup>()
            assertEquals(3, groups.size)
            assertEquals("Theme", groups[0].title)
            assertTrue(groups[0].preferenceItems.any { it.title == "Appearance customizer" })
            assertFalse(groups.any { it.title.contains("Noir", ignoreCase = true) })
        }

        compose.onNodeWithText("Theme").assertIsDisplayed()
        compose.onNodeWithText("Cinematic Noir Studio", substring = true, ignoreCase = true).assertDoesNotExist()
        compose.onNodeWithText("Cinematic Noir", substring = true, ignoreCase = true).assertDoesNotExist()
        compose.onNodeWithText("Reset to Default Noir", substring = true, ignoreCase = true).assertDoesNotExist()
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
