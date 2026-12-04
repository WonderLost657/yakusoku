package eu.kanade.tachiyomi.extension.anime.util

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class AnimeExtensionLoaderTest {

    @Test
    fun `only supported extension API versions are accepted`() {
        assertTrue(AnimeExtensionLoader.supportsLibraryVersion(14.0))
        assertTrue(AnimeExtensionLoader.supportsLibraryVersion(16.0))
        assertFalse(AnimeExtensionLoader.supportsLibraryVersion(15.0))
        assertTrue(AnimeExtensionLoader.supportsLibraryVersion(17.0))
        assertFalse(AnimeExtensionLoader.supportsLibraryVersion(18.0))
    }
}
