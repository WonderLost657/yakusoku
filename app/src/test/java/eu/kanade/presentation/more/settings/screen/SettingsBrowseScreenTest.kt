package eu.kanade.presentation.more.settings.screen

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.io.File

class SettingsBrowseScreenTest {

    private val repoRoot: File
        get() = generateSequence(File(System.getProperty("user.dir"))) { it.parentFile }
            .first { File(it, "app/src/main/AndroidManifest.xml").exists() }

    @Test
    fun `settingsBrowseScreen contains no Cinematic Noir copy or legacy aniyomi urls`() {
        val source = File(
            repoRoot,
            "app/src/main/java/eu/kanade/presentation/more/settings/screen/SettingsBrowseScreen.kt",
        ).readText()

        assertFalse("SettingsBrowseScreen must not expose Cinematic Noir copy", source.contains("Cinematic Noir"))
        assertFalse("SettingsBrowseScreen must not reference aniyomi.org", source.contains("aniyomi.org"))
    }

    @Test
    fun `formatInstalledExtensionsSummary handles none anime-only manga-only and both`() {
        assertEquals("No extensions installed yet", formatInstalledExtensionsSummary(0, 0))
        assertEquals("3 anime installed", formatInstalledExtensionsSummary(3, 0))
        assertEquals("5 manga installed", formatInstalledExtensionsSummary(0, 5))
        assertEquals("3 anime · 5 manga installed", formatInstalledExtensionsSummary(3, 5))
    }

    @Test
    fun `formatNsfwStatusLabel reports hidden and shown states`() {
        assertEquals("NSFW: Hidden", formatNsfwStatusLabel(showNsfw = false))
        assertEquals("NSFW: Shown", formatNsfwStatusLabel(showNsfw = true))
    }
}
