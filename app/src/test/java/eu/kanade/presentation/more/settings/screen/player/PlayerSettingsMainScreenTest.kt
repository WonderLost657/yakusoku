package eu.kanade.presentation.more.settings.screen.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

class PlayerSettingsMainScreenTest {

    private val repoRoot: File
        get() = generateSequence(File(System.getProperty("user.dir"))) { it.parentFile }
            .first { File(it, "app/src/main/AndroidManifest.xml").exists() }

    @Test
    fun `playerSettingsMainScreen contains no Cinematic Noir copy`() {
        val source = File(
            repoRoot,
            "app/src/main/java/eu/kanade/presentation/more/settings/screen/player/PlayerSettingsMainScreen.kt",
        ).readText()

        assertFalse(
            "PlayerSettingsMainScreen must not expose Cinematic Noir copy",
            source.contains("Cinematic Noir"),
        )
    }

    @Test
    fun `formatHwDecodeLabel reports enabled and disabled states`() {
        assertEquals("HW Decode: On", formatHwDecodeLabel(tryHwDecoding = true))
        assertEquals("HW Decode: Off", formatHwDecodeLabel(tryHwDecoding = false))
    }

    @Test
    fun `formatPlayerSpeedLabel formats standard and fractional playback speeds`() {
        assertEquals("Speed: 1.0x", formatPlayerSpeedLabel(1f))
        assertEquals("Speed: 1.25x", formatPlayerSpeedLabel(1.25f))
        assertEquals("Speed: 1.5x", formatPlayerSpeedLabel(1.5f))
        assertEquals("Speed: 0.75x", formatPlayerSpeedLabel(0.75f))
        assertEquals("Speed: 2.0x", formatPlayerSpeedLabel(2f))
        assertEquals("Speed: 1.0x", formatPlayerSpeedLabel(0f))
        assertEquals("Speed: 1.0x", formatPlayerSpeedLabel(Float.NaN))
    }

    @Test
    fun `formatPreferredAudioLabel handles empty single multiple and iso3 codes`() {
        assertNull(formatPreferredAudioLabel(""))
        assertNull(formatPreferredAudioLabel(" ,  , "))
        assertEquals("Audio: Japanese", formatPreferredAudioLabel("ja"))
        assertEquals("Audio: Japanese", formatPreferredAudioLabel("jpn"))
        assertEquals("Audio: Japanese, English", formatPreferredAudioLabel("jpn, eng"))
        assertEquals("Audio: Japanese, English", formatPreferredAudioLabel(" ja , en "))
        assertEquals("Audio: XYZ", formatPreferredAudioLabel("xyz"))
    }
}
