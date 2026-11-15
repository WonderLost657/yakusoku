package eu.kanade.tachiyomi.data.backup.restore

import eu.kanade.tachiyomi.data.backup.models.BackupAnimeSource
import eu.kanade.tachiyomi.data.backup.models.BackupSource
import io.mockk.mockk
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class BackupSourceMappingTest {
    @Test fun `same source id in anime and manga keeps independent error labels`() {
        val restorer = BackupRestorer(
            context = mockk(), notifier = mockk(), isSync = false,
            animeCategoriesRestorer = mockk(), mangaCategoriesRestorer = mockk(),
            preferenceRestorer = mockk(), animeExtensionStoreRestorer = mockk(),
            mangaExtensionRepoRestorer = mockk(), customButtonRestorer = mockk(),
            animeRestorer = mockk(), mangaRestorer = mockk(), extensionsRestorer = mockk(),
        )
        restorer.storeSourceMappings(listOf(BackupAnimeSource("Anime provider", 7)), listOf(BackupSource("Manga provider", 7)))
        assertEquals("Anime provider", restorer.animeSourceMapping[7])
        assertEquals("Manga provider", restorer.mangaSourceMapping[7])
    }
}
