package eu.kanade.tachiyomi.data.library

import eu.kanade.tachiyomi.data.library.anime.AnimeLibraryUpdateJob
import eu.kanade.tachiyomi.data.library.manga.MangaLibraryUpdateJob
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import tachiyomi.core.common.preference.InMemoryPreferenceStore
import tachiyomi.domain.library.service.LibraryPreferences

class LibraryAutoUpdateDefaultsTest {

    @Test
    fun `libraryPreferences defaults enable silent hourly updates on any network for non-completed items`() {
        val preferences = LibraryPreferences(InMemoryPreferenceStore())

        assertEquals(1, preferences.autoUpdateInterval().get())
        assertTrue(preferences.autoUpdateDeviceRestrictions().get().isEmpty())
        assertEquals(
            setOf(LibraryPreferences.ENTRY_NON_COMPLETED),
            preferences.autoUpdateItemRestrictions().get(),
        )
    }

    @Test
    fun `animeLibraryUpdateJob marks only auto work as silent background`() {
        assertTrue(AnimeLibraryUpdateJob.isSilentBackgroundRun(setOf(AnimeLibraryUpdateJob.WORK_NAME_AUTO)))
        assertFalse(AnimeLibraryUpdateJob.isSilentBackgroundRun(setOf(AnimeLibraryUpdateJob.WORK_NAME_MANUAL)))
        assertFalse(AnimeLibraryUpdateJob.isSilentBackgroundRun(emptySet()))
    }

    @Test
    fun `mangaLibraryUpdateJob marks only auto work as silent background`() {
        assertTrue(MangaLibraryUpdateJob.isSilentBackgroundRun(setOf(MangaLibraryUpdateJob.WORK_NAME_AUTO)))
        assertFalse(MangaLibraryUpdateJob.isSilentBackgroundRun(setOf(MangaLibraryUpdateJob.WORK_NAME_MANUAL)))
        assertFalse(MangaLibraryUpdateJob.isSilentBackgroundRun(emptySet()))
    }
}
