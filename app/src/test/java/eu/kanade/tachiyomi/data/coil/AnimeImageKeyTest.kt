package eu.kanade.tachiyomi.data.coil

import coil3.request.Options
import eu.kanade.tachiyomi.data.cache.AnimeBackgroundCache
import eu.kanade.tachiyomi.data.cache.AnimeCoverCache
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import tachiyomi.domain.entries.anime.model.Anime
import java.io.File

class AnimeImageKeyTest {
    private val covers = mockk<AnimeCoverCache>()
    private val backgrounds = mockk<AnimeBackgroundCache>()
    private val options = mockk<Options>()
    private val anime = Anime.create().copy(
        id = 42L,
        thumbnailUrl = "https://example.com/large.jpg",
        backgroundUrl = "https://example.com/large.jpg",
        coverLastModified = 7L,
        backgroundLastModified = 7L,
    )

    @BeforeEach
    fun setup() {
        mockkStatic("eu.kanade.tachiyomi.data.coil.UtilsKt")
        every { options.useBackground } returns false
        every { covers.getCustomCoverFile(42L) } returns mockk<File> { every { exists() } returns false }
        every { backgrounds.getCustomBackgroundFile(42L) } returns mockk<File> { every { exists() } returns false }
    }

    @AfterEach
    fun cleanup() = unmockkStatic("eu.kanade.tachiyomi.data.coil.UtilsKt")

    @Test
    fun `poster and background have separate keys even for identical URLs and timestamps`() {
        val keyer = AnimeKeyer(covers, backgrounds)
        val poster = keyer.key(anime, options)
        every { options.useBackground } returns true
        assertNotEquals(poster, keyer.key(anime, options))
    }

    @Test
    fun `custom poster and background cannot collide`() {
        every { covers.getCustomCoverFile(42L).exists() } returns true
        every { backgrounds.getCustomBackgroundFile(42L).exists() } returns true
        val keyer = AnimeKeyer(covers, backgrounds)
        val poster = keyer.key(anime, options)
        every { options.useBackground } returns true
        assertNotEquals(poster, keyer.key(anime, options))
    }

    @Test
    fun `different source variants have different keys`() {
        val keyer = AnimeKeyer(covers, backgrounds)
        assertNotEquals(
            keyer.key(anime, options),
            keyer.key(anime.copy(thumbnailUrl = "https://example.com/extraLarge.jpg"), options),
        )
    }

    @Test
    fun `custom cover key ignores remote URL and changes with modification time`() {
        every { covers.getCustomCoverFile(42L).exists() } returns true
        val keyer = AnimeKeyer(covers, backgrounds)
        assertEquals(keyer.key(anime, options), keyer.key(anime.copy(thumbnailUrl = "other.jpg"), options))
        assertNotEquals(keyer.key(anime, options), keyer.key(anime.copy(coverLastModified = 8L), options))
    }
}
