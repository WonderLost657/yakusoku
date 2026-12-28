package eu.kanade.presentation.more.settings.screen

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import tachiyomi.domain.category.model.Category
import java.io.File

class SettingsLibraryScreenTest {

    private val repoRoot: File
        get() = generateSequence(File(System.getProperty("user.dir"))) { it.parentFile }
            .first { File(it, "app/src/main/AndroidManifest.xml").exists() }

    @Test
    fun `settingsLibraryScreen contains no Cinematic Noir copy`() {
        val source = File(
            repoRoot,
            "app/src/main/java/eu/kanade/presentation/more/settings/screen/SettingsLibraryScreen.kt",
        ).readText()

        assertFalse("SettingsLibraryScreen must not expose Cinematic Noir copy", source.contains("Cinematic Noir"))
    }

    @Test
    fun `formatUpdateCadenceLabel and overview text cover manual hourly and weekly intervals`() {
        assertEquals("Manual", formatUpdateCadenceLabel(0))
        assertEquals("Every hour", formatUpdateCadenceLabel(1))
        assertEquals("Every 6 hours", formatUpdateCadenceLabel(6))
        assertEquals("Every 12h", formatUpdateCadenceLabel(12))
        assertEquals("Every 24h", formatUpdateCadenceLabel(24))
        assertEquals("Every 48h", formatUpdateCadenceLabel(48))
        assertEquals("Every 72h", formatUpdateCadenceLabel(72))
        assertEquals("Weekly", formatUpdateCadenceLabel(168))
        assertEquals("Updates: Manual", formatUpdateCadenceOverviewText(0))
        assertEquals("Updates: Every hour", formatUpdateCadenceOverviewText(1))
        assertEquals("Updates: Every 6 hours", formatUpdateCadenceOverviewText(6))
        assertEquals("Updates: Every 24h", formatUpdateCadenceOverviewText(24))
        assertEquals("Updates: Weekly", formatUpdateCadenceOverviewText(168))
    }

    @Test
    fun `formatMultiSelectSummary handles empty single partial all and unknown keys`() {
        val entries = listOf(
            "wifi" to "On Wi-Fi",
            "unmetered" to "Unmetered",
            "charging" to "Charging",
        )

        assertEquals("None", formatMultiSelectSummary(emptySet(), entries))
        assertEquals("None", formatMultiSelectSummary(setOf("unknown"), entries))
        assertEquals("On Wi-Fi", formatMultiSelectSummary(setOf("wifi"), entries))
        assertEquals("2 selected", formatMultiSelectSummary(setOf("wifi", "charging"), entries))
        assertEquals("All", formatMultiSelectSummary(setOf("wifi", "unmetered", "charging"), entries))
    }

    @Test
    fun `countUserCategories excludes system category`() {
        val categories = listOf(
            Category(id = 0L, name = "Default", order = 0L, flags = 0L, hidden = false),
            Category(id = 1L, name = "Watching", order = 1L, flags = 0L, hidden = false),
            Category(id = 2L, name = "Plan to Watch", order = 2L, flags = 0L, hidden = false),
        )

        assertEquals(0, countUserCategories(emptyList()))
        assertEquals(0, countUserCategories(categories.take(1)))
        assertEquals(2, countUserCategories(categories))
    }
}
