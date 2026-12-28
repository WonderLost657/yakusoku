/*
 * Copyright 2026 Yakusoku Contributors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package eu.kanade.presentation.theme

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import eu.kanade.domain.ui.model.CinematicAccent
import eu.kanade.domain.ui.model.CinematicCornerStyle
import eu.kanade.domain.ui.model.CinematicMotionStyle
import eu.kanade.domain.ui.model.CinematicSurfaceStyle
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import tachiyomi.presentation.core.screens.LoadingScreen
import java.io.File

@ConscryptMode(ConscryptMode.Mode.OFF)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class LoadingAnimationsTest {

    @get:Rule val compose = createComposeRule()

    @After
    fun restoreDarkPalette() {
        CinematicTokens.updateActivePalette(DarkTokenPalette)
    }

    @Test
    fun shimmerGradientRangeSweepsSymmetricallyAcrossTarget() {
        val range = CinematicTokens.shimmerGradientRange(1000f)
        assertEquals(-400f, range.start, 0.001f)
        assertEquals(1400f, range.endInclusive, 0.001f)
    }

    @Test
    fun shimmerColorsProvideOpaqueVisibleStopsInDarkAndLightModes() {
        listOf(DarkTokenPalette, LightTokenPalette).forEach { palette ->
            val stops = CinematicTokens.shimmerColors(
                elevatedSurface = palette.elevatedSurface,
                surfaceContainerHighest = palette.surfaceContainerHighest,
                accent = palette.accentGold,
            )
            assertEquals(3, stops.size)
            assertEquals(palette.elevatedSurface, stops[0])
            assertEquals(palette.elevatedSurface, stops[2])
            assertNotEquals(stops[0], stops[1])
            assertEquals(1f, stops[1].alpha, 0.001f)
        }
    }

    @Test
    fun reducedMotionReturnsDeterministicStaticShimmerBrush() {
        val stops = CinematicTokens.shimmerColors(
            elevatedSurface = DarkTokenPalette.elevatedSurface,
            surfaceContainerHighest = DarkTokenPalette.surfaceContainerHighest,
            accent = DarkTokenPalette.accentGold,
        )
        val first = CinematicTokens.buildShimmerBrush(colors = stops, offset = null, targetValue = 1000f)
        val second = CinematicTokens.buildShimmerBrush(colors = stops, offset = null, targetValue = 1000f)
        val animated = CinematicTokens.buildShimmerBrush(colors = stops, offset = 500f, targetValue = 1000f)
        assertEquals(first, second)
        assertNotEquals(first, animated)
    }

    @Test
    fun shimmerBrushRespectsReducedMotionInLightAndDarkThemes() {
        var darkState by mutableStateOf(false)
        val matches = mutableMapOf<Boolean, Boolean>()
        compose.setContent {
            val isDark = darkState
            val appearance = resolveCinematicAppearance(
                accent = CinematicAccent.CHAMPAGNE_GOLD,
                surfaceStyle = CinematicSurfaceStyle.OBSIDIAN_NOIR,
                cornerStyle = CinematicCornerStyle.SOFT,
                motionStyle = CinematicMotionStyle.REDUCED,
                isDark = isDark,
            )
            TachiyomiPreviewTheme(isDark = isDark) {
                CompositionLocalProvider(
                    LocalCinematicAppearance provides appearance,
                    LocalCinematicReducedMotion provides true,
                ) {
                    val expectedStops = CinematicTokens.shimmerColors(
                        elevatedSurface = appearance.colors.elevatedSurface,
                        surfaceContainerHighest = appearance.colors.surfaceContainerHighest,
                        accent = appearance.colors.accent,
                    )
                    val expected = CinematicTokens.buildShimmerBrush(expectedStops, offset = null, 1000f)
                    val actual = CinematicTokens.shimmerBrush(1000f)
                    matches[isDark] = (expected == actual)
                }
            }
        }
        compose.waitForIdle()
        assertTrue("Expected static shimmer brush in Light reduced motion", matches[false] == true)
        compose.runOnUiThread { darkState = true }
        compose.waitForIdle()
        assertTrue("Expected static shimmer brush in Dark reduced motion", matches[true] == true)
    }

    @Test
    fun loadingSkeletonsAndLoadingScreenRenderWithReducedMotionInBothThemes() {
        val message = "Fetching details..."
        var darkState by mutableStateOf(false)
        compose.setContent {
            val isDark = darkState
            val appearance = resolveCinematicAppearance(
                accent = CinematicAccent.CHAMPAGNE_GOLD,
                surfaceStyle = CinematicSurfaceStyle.OBSIDIAN_NOIR,
                cornerStyle = CinematicCornerStyle.SOFT,
                motionStyle = CinematicMotionStyle.REDUCED,
                isDark = isDark,
            )
            TachiyomiPreviewTheme(isDark = isDark) {
                CompositionLocalProvider(
                    LocalCinematicAppearance provides appearance,
                    LocalCinematicReducedMotion provides true,
                ) {
                    MediaDetailLoadingSkeleton()
                    PosterGridLoadingSkeleton(columns = 3, rows = 2)
                    ListRowsLoadingSkeleton(rowCount = 4)
                    LoadingScreen(message = message)
                }
            }
        }
        compose.onNodeWithText(message).assertExists()
        compose.runOnUiThread { darkState = true }
        compose.onNodeWithText(message).assertExists()
    }

    @Test
    fun modifiedLoadingFilesDoNotIntroduceForbiddenStrings() {
        val repoRoot = generateSequence(File(System.getProperty("user.dir") ?: ".")) { it.parentFile }
            .firstOrNull { File(it, "settings.gradle.kts").exists() }
            ?: return

        val checkedFiles = listOf(
            "presentation-core/src/main/java/tachiyomi/presentation/core/screens/LoadingScreen.kt",
            "app/src/main/java/eu/kanade/presentation/theme/CinematicComponents.kt",
            "app/src/main/java/eu/kanade/tachiyomi/ui/entries/anime/AnimeScreen.kt",
            "app/src/main/java/eu/kanade/tachiyomi/ui/entries/manga/MangaScreen.kt",
            "app/src/main/java/eu/kanade/presentation/browse/anime/BrowseAnimeSourceScreen.kt",
            "app/src/main/java/eu/kanade/presentation/browse/manga/BrowseMangaSourceScreen.kt",
            "app/src/main/java/eu/kanade/tachiyomi/ui/browse/anime/extension/ExtensionHubScreen.kt",
            "app/src/main/java/eu/kanade/tachiyomi/ui/browse/manga/extension/MangaHub.kt",
            "app/src/main/java/eu/kanade/presentation/browse/anime/AnimeSourcesScreen.kt",
            "app/src/main/java/eu/kanade/presentation/browse/manga/MangaSourcesScreen.kt",
        )

        checkedFiles.forEach { relPath ->
            val file = File(repoRoot, relPath)
            assertTrue("Missing file: $relPath", file.exists())
            val content = file.readText()
            assertTrue("Forbidden string 'aniyomi.org' found in $relPath", !content.contains("aniyomi.org"))
            assertTrue("Forbidden string 'Cinematic Noir' found in $relPath", !content.contains("Cinematic Noir"))
        }

        val tokensFile = File(repoRoot, "app/src/main/java/eu/kanade/presentation/theme/CinematicTokens.kt")
        val tokensContent = tokensFile.readText()
        assertTrue("Forbidden string 'aniyomi.org' found in CinematicTokens.kt", !tokensContent.contains("aniyomi.org"))
        val cinematicNoirCount = Regex("Cinematic Noir").findAll(tokensContent).count()
        assertTrue(
            "Unexpected new 'Cinematic Noir' reference in CinematicTokens.kt (count=$cinematicNoirCount)",
            cinematicNoirCount <= 2,
        )
    }
}
