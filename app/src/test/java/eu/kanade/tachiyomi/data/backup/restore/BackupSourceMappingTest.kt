package eu.kanade.tachiyomi.data.backup.restore

import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.tachiyomi.data.backup.models.BackupAnimeSource
import eu.kanade.tachiyomi.data.backup.models.BackupPreference
import eu.kanade.tachiyomi.data.backup.models.BackupSource
import eu.kanade.tachiyomi.data.backup.models.StringSetPreferenceValue
import eu.kanade.tachiyomi.data.backup.restore.restorers.PreferenceRestorer
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.InMemoryPreferenceStore

class BackupSourceMappingTest {
    @Test fun `backup cannot approve executable code or repository keys`() = runBlocking {
        val store = InMemoryPreferenceStore()
        val prefs = SourcePreferences(store)
        val restorer = PreferenceRestorer(mockk(), mockk(), mockk(), store)
        val keys = listOf(prefs.mangaApprovals().key(), prefs.approvedMangaRepos().key(), "hidden_catalogues")
        restorer.restorePreferences(keys.map { BackupPreference(it, StringSetPreferenceValue(setOf("7"))) }, store)
        assertEquals(emptySet<String>(), prefs.mangaApprovals().get())
        assertEquals(emptySet<String>(), prefs.approvedMangaRepos().get())
        assertEquals(setOf("7"), prefs.disabledMangaSources().get())
    }

    @Test fun `same source id in anime and manga keeps independent error labels`() {
        val restorer = BackupRestorer(
            context = mockk(), notifier = mockk(), isSync = false,
            animeCategoriesRestorer = mockk(), mangaCategoriesRestorer = mockk(),
            preferenceRestorer = mockk(), animeExtensionStoreRestorer = mockk(),
            mangaExtensionRepoRestorer = mockk(), customButtonRestorer = mockk(),
            animeRestorer = mockk(), mangaRestorer = mockk(), extensionsRestorer = mockk(),
        )
        restorer.storeSourceMappings(
            listOf(BackupAnimeSource("Anime provider", 7)),
            listOf(BackupSource("Manga provider", 7)),
        )
        assertEquals("Anime provider", restorer.animeSourceMapping[7])
        assertEquals("Manga provider", restorer.mangaSourceMapping[7])
    }
}
