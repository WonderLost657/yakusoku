package eu.kanade.presentation.more.settings.screen

import eu.kanade.domain.ui.UiPreferences
import eu.kanade.domain.ui.model.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.io.File
import java.time.LocalDate

class SettingsAppearanceScreenTest {

    private val repoRoot: File
        get() = generateSequence(File(System.getProperty("user.dir"))) { it.parentFile }
            .first { File(it, "app/src/main/AndroidManifest.xml").exists() }

    @Test
    fun `formatThemeModePillLabel covers all theme modes`() {
        assertEquals("Theme: System", formatThemeModePillLabel(ThemeMode.SYSTEM))
        assertEquals("Theme: Light", formatThemeModePillLabel(ThemeMode.LIGHT))
        assertEquals("Theme: Dark", formatThemeModePillLabel(ThemeMode.DARK))
    }

    @Test
    fun `formatDateFormatPreview formats blank default and explicit pattern`() {
        val sampleDate = LocalDate.of(2026, 12, 27)
        val expectedDefault = "Default (${UiPreferences.dateFormat("").format(sampleDate)})"

        assertEquals(expectedDefault, formatDateFormatPreview("", sampleDate))
        assertEquals("yyyy-MM-dd (2026-12-27)", formatDateFormatPreview("yyyy-MM-dd", sampleDate))
        assertEquals("dd/MM/yy (27/12/26)", formatDateFormatPreview("dd/MM/yy", sampleDate))
    }

    @Test
    fun `settingsAppearanceScreen contains no Cinematic Noir copy or legacy aniyomi urls`() {
        val source = File(
            repoRoot,
            "app/src/main/java/eu/kanade/presentation/more/settings/screen/SettingsAppearanceScreen.kt",
        ).readText()

        assertFalse("SettingsAppearanceScreen must not expose Cinematic Noir copy", source.contains("Cinematic Noir"))
        assertFalse("SettingsAppearanceScreen must not reference aniyomi.org", source.contains("aniyomi.org"))
    }
}
