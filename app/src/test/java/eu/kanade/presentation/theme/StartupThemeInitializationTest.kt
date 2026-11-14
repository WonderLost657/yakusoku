package eu.kanade.presentation.theme

import android.app.Application
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

/** Fresh sandbox: ordinary component tests can mask static-init cycles by loading typography first. */
@ConscryptMode(ConscryptMode.Mode.OFF)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class, qualifiers = "w361dp-h801dp")
class StartupThemeInitializationTest {
    @Test fun productionThemeCanInitializeBeforeAnyTypographyOrComposable() {
        Class.forName("eu.kanade.presentation.theme.TachiyomiThemeKt")
        assertNotNull(CinematicTokens.DisplayHeroStyle.fontFamily)
        assertNotNull(CinematicTypography.displayLarge.fontFamily)
    }

    @Test
    @Config(sdk = [29], qualifiers = "w364dp-h804dp")
    fun typographyFirstAlsoInitializesEveryStyleAndIsCached() {
        val typography = CinematicTypography
        listOf(
            typography.displayLarge, typography.displayMedium, typography.headlineLarge,
            typography.headlineMedium, typography.headlineSmall, typography.titleLarge,
            typography.titleMedium, typography.titleSmall, typography.bodyLarge, typography.bodyMedium,
            typography.bodySmall, typography.labelLarge, typography.labelMedium, typography.labelSmall,
        )
            .forEach { assertNotNull(it) }
        assertSame(typography, CinematicTypography)
        assertNotNull(CinematicTokens.DisplayHeroStyle.fontFamily)
    }
}
