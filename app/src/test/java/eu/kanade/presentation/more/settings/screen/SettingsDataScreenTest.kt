package eu.kanade.presentation.more.settings.screen

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.io.File

class SettingsDataScreenTest {

    private val repoRoot: File
        get() = generateSequence(File(System.getProperty("user.dir"))) { it.parentFile }
            .first { File(it, "app/src/main/AndroidManifest.xml").exists() }

    @Test
    fun `settingsDataScreen contains no Cinematic Noir copy or legacy aniyomi urls`() {
        val source = File(
            repoRoot,
            "app/src/main/java/eu/kanade/presentation/more/settings/screen/SettingsDataScreen.kt",
        ).readText()

        assertFalse("SettingsDataScreen must not expose Cinematic Noir copy", source.contains("Cinematic Noir"))
        assertFalse("SettingsDataScreen must not reference aniyomi.org", source.contains("aniyomi.org"))
        assertFalse("SettingsDataScreen must not use aniyomi_library.csv", source.contains("aniyomi_library.csv"))
    }

    @Test
    fun `libraryCsvExportFilename uses yakusoku branding`() {
        assertEquals("yakusoku_library.csv", LIBRARY_CSV_EXPORT_FILENAME)
    }

    @Test
    fun `formatBackupIntervalLabel and pill text cover off hourly and weekly intervals`() {
        assertEquals("Off", formatBackupIntervalLabel(0))
        assertEquals("Every 6h", formatBackupIntervalLabel(6))
        assertEquals("Every 12h", formatBackupIntervalLabel(12))
        assertEquals("Every 24h", formatBackupIntervalLabel(24))
        assertEquals("Every 48h", formatBackupIntervalLabel(48))
        assertEquals("Weekly", formatBackupIntervalLabel(168))

        assertEquals("Backups: Off", formatBackupIntervalPillText(0))
        assertEquals("Backups: Every 24h", formatBackupIntervalPillText(24))
        assertEquals("Backups: Weekly", formatBackupIntervalPillText(168))
    }

    @Test
    fun `formatStorageStatusPillText reports ready and not set states`() {
        assertEquals("Storage: Ready", formatStorageStatusPillText(isStorageSet = true))
        assertEquals("Storage: Not set", formatStorageStatusPillText(isStorageSet = false))
    }

    @Test
    fun `formatCachePillText formats readable size`() {
        assertEquals("Cache: 0 B", formatCachePillText("0 B"))
        assertEquals("Cache: 24.5 MB", formatCachePillText("24.5 MB"))
    }
}
