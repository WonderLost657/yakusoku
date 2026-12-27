package eu.kanade.presentation.more.settings.screen

import eu.kanade.tachiyomi.ui.reader.setting.ReadingMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.io.File

class SettingsReaderScreenTest {

    private val repoRoot: File
        get() = generateSequence(File(System.getProperty("user.dir") ?: ".")) { it.parentFile }
            .first { File(it, "app/src/main/AndroidManifest.xml").exists() }

    @Test
    fun `settingsReaderScreen contains no Cinematic Noir or aniyomi org copy`() {
        val source = File(
            repoRoot,
            "app/src/main/java/eu/kanade/presentation/more/settings/screen/SettingsReaderScreen.kt",
        ).readText()

        assertFalse("SettingsReaderScreen must not expose Cinematic Noir copy", source.contains("Cinematic Noir"))
        assertFalse("SettingsReaderScreen must not reference aniyomi.org", source.contains("aniyomi.org"))
    }

    @Test
    fun `defaultViewerLayoutTab maps webtoon and continuous vertical to Webtoon and others to Paged`() {
        assertEquals(ReaderViewerTab.WEBTOON, defaultViewerLayoutTab(ReadingMode.WEBTOON.flagValue))
        assertEquals(ReaderViewerTab.WEBTOON, defaultViewerLayoutTab(ReadingMode.CONTINUOUS_VERTICAL.flagValue))
        assertEquals(ReaderViewerTab.PAGED, defaultViewerLayoutTab(ReadingMode.LEFT_TO_RIGHT.flagValue))
        assertEquals(ReaderViewerTab.PAGED, defaultViewerLayoutTab(ReadingMode.RIGHT_TO_LEFT.flagValue))
        assertEquals(ReaderViewerTab.PAGED, defaultViewerLayoutTab(ReadingMode.VERTICAL.flagValue))
        assertEquals(ReaderViewerTab.PAGED, defaultViewerLayoutTab(ReadingMode.DEFAULT.flagValue))
        assertEquals(ReaderViewerTab.PAGED, defaultViewerLayoutTab(999))
    }

    @Test
    fun `overview pill formatting helpers produce concise status strings`() {
        assertEquals("Mode: Right to left", formatReadingModePillText("Right to left"))
        assertEquals("Mode: Webtoon", formatReadingModePillText("Webtoon"))
        assertEquals("Theme: Black", formatReaderThemePillText("Black"))
        assertEquals("Theme: Automatic", formatReaderThemePillText("Automatic"))
        assertEquals("Orientation: Free", formatReaderOrientationPillText("Free"))
        assertEquals("Orientation: Portrait", formatReaderOrientationPillText("Portrait"))
    }
}
