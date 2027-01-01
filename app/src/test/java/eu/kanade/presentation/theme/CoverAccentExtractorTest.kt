package eu.kanade.presentation.theme

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoverAccentExtractorTest {

    @Test
    fun `returns null for empty black white and desaturated gray images`() {
        assertNull(CoverAccentExtractor.extractFromPixels(IntArray(0), isDark = true))
        assertNull(CoverAccentExtractor.extractFromPixels(IntArray(100) { 0xFF000000.toInt() }, isDark = true))
        assertNull(CoverAccentExtractor.extractFromPixels(IntArray(100) { 0xFFFFFFFF.toInt() }, isDark = false))
        assertNull(CoverAccentExtractor.extractFromPixels(IntArray(100) { 0xFF808080.toInt() }, isDark = true))
        assertNull(CoverAccentExtractor.extractFromPixels(IntArray(100) { 0xFF808080.toInt() }, isDark = false))
    }

    @Test
    fun `extracts high contrast accent for both dark and light surfaces across hues`() {
        val sampleColors = listOf(
            0xFFE53935.toInt(), // crimson
            0xFF1E88E5.toInt(), // cobalt
            0xFF43A047.toInt(), // emerald
            0xFFFB8C00.toInt(), // amber
            0xFF8E24AA.toInt(), // violet
        )
        val darkCanvas = 0xFF090B0F.toInt()
        val lightCanvas = 0xFFF7F5F2.toInt()

        for (argb in sampleColors) {
            val pixels = IntArray(200) { argb }
            val darkAccent = CoverAccentExtractor.extractFromPixels(pixels, isDark = true)
            val lightAccent = CoverAccentExtractor.extractFromPixels(pixels, isDark = false)

            assertNotNull(darkAccent)
            assertNotNull(lightAccent)
            darkAccent!!
            lightAccent!!

            assertTrue(
                "Dark accentText contrast < 4.5 for #${argb.toUInt().toString(16)}",
                CoverAccentExtractor.contrastRatioArgb(darkAccent.accentTextArgb, darkCanvas) >= 4.5,
            )
            assertTrue(
                "Light accentText contrast < 4.5 for #${argb.toUInt().toString(16)}",
                CoverAccentExtractor.contrastRatioArgb(lightAccent.accentTextArgb, lightCanvas) >= 4.5,
            )
            assertTrue(
                "Dark onAccent contrast < 4.5 for #${argb.toUInt().toString(16)}",
                CoverAccentExtractor.contrastRatioArgb(darkAccent.onAccentArgb, darkAccent.accentArgb) >= 4.5,
            )
            assertTrue(
                "Light onAccent contrast < 4.5 for #${argb.toUInt().toString(16)}",
                CoverAccentExtractor.contrastRatioArgb(lightAccent.onAccentArgb, lightAccent.accentArgb) >= 4.5,
            )
        }
    }

    @Test
    fun `ignores tiny near-white background pixels when vibrant hue exists`() {
        val pixels = IntArray(300) { idx ->
            if (idx < 250) 0xFFFFFFFF.toInt() else 0xFF1E88E5.toInt()
        }
        val extracted = CoverAccentExtractor.extractFromPixels(pixels, isDark = true)
        assertNotNull(extracted)
    }
}
