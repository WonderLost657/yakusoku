package eu.kanade.presentation.home

import eu.kanade.tachiyomi.ui.home.toHomeMediaItem
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class HeroArtworkTest {
    @Test fun `custom background and cover take priority over remote artwork`() {
        assertEquals(
            "custom background" to "custom cover",
            heroArtworkSources("custom background", "custom cover", "remote banner", "remote cover"),
        )
    }

    @Test fun `landscape banner precedes custom portrait cover when no custom background exists`() {
        assertEquals(
            "remote banner" to "custom cover",
            heroArtworkSources(null, "custom cover", "remote banner", "remote cover"),
        )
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

    @Test fun `blank custom and remote artwork cannot mask a valid poster`() {
        assertEquals(null to "poster", heroArtworkSources(" ", "", "  ", "poster"))
    }

    @Test fun `banner only source survives absence of poster`() {
        assertEquals("banner" to null, heroArtworkSources(null, null, "banner", null))
    }

    @Test fun `a tiny poster cannot replace a better banner merely because it is portrait`() {
        assertTrue(heroArtworkScore(1900, 400, 1080, 1000) > heroArtworkScore(230, 345, 1080, 1000))
    }

    @Test fun `sufficient portrait beats panoramic crop on a tall phone stage`() {
        assertTrue(heroArtworkScore(1200, 1600, 1080, 1000) > heroArtworkScore(1900, 400, 1080, 1000))
    }

    @Test fun `usable wide banner crops deliberately instead of becoming a thin strip`() {
        assertTrue(canFillHero(1900, 400, 320f, 420f))
        assertEquals(androidx.compose.ui.layout.ContentScale.Crop, heroContentScale(1900, 400, 320, 420))
    }

    @Test fun `small poster is fitted without enlargement and sufficient art may fill`() {
        assertEquals(androidx.compose.ui.layout.ContentScale.Inside, heroContentScale(230, 345, 1080, 1000))
        assertEquals(androidx.compose.ui.layout.ContentScale.Crop, heroContentScale(1600, 900, 1280, 720))
    }

    @Test fun `provider supplied landscape background is retained by home presentation mapping`() {
        val provider = eu.kanade.tachiyomi.animesource.model.SAnime.create().apply {
            title = "Fixture"
            url = "/fixture"
            thumbnail_url = "https://example.invalid/cover.jpg"
            background_url = "https://example.invalid/banner.jpg"
        }
        val item = provider.toHomeMediaItem()
        assertEquals(provider.background_url, item.bannerUrl)
        assertEquals(provider.thumbnail_url, item.coverUrl)
    }
}
