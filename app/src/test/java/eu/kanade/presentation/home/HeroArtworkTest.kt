package eu.kanade.presentation.home

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class HeroArtworkTest {
    @Test fun `custom background and cover take priority over remote artwork`() {
        assertEquals("custom background" to "custom cover", heroArtworkSources("custom background", "custom cover", "remote banner", "remote cover"))
    }
    @Test fun `custom cover remains primary when no custom background exists`() {
        assertEquals("custom cover" to "custom cover", heroArtworkSources(null, "custom cover", "remote banner", "remote cover"))
    }
    @Test fun `wide AniList banner cannot fill a tall dense phone hero`() {
        assertFalse(canFillHero(1900, 400, 1080f, 1260f))
    }

    @Test fun `large landscape can fill a landscape display`() {
        assertTrue(canFillHero(1920, 1080, 1280f, 720f))
    }

    @Test fun `small poster is never enlarged to a hero`() {
        assertFalse(canFillHero(230, 345, 1080f, 1260f))
    }

    @Test fun `reject invalid dimensions and excessive crop even without upscaling`() {
        assertFalse(canFillHero(0, 400, 1080f, 1260f))
        assertFalse(canFillHero(4000, 400, 320f, 400f))
    }
}
