/*
 * Copyright 2026 Yakusoku Contributors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package eu.kanade.tachiyomi.source.anime

import android.content.Context
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.builtin.animekai.AnimeKaiSource
import eu.kanade.tachiyomi.data.download.anime.AnimeDownloadManager
import eu.kanade.tachiyomi.extension.anime.AnimeExtensionManager
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.emptyFlow
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import tachiyomi.domain.source.anime.model.StubAnimeSource
import tachiyomi.domain.source.anime.repository.AnimeStubSourceRepository
import tachiyomi.source.local.entries.anime.LocalAnimeFetchTypeManager
import tachiyomi.source.local.entries.anime.LocalAnimeSource
import tachiyomi.source.local.image.anime.LocalAnimeBackgroundManager
import tachiyomi.source.local.image.anime.LocalAnimeCoverManager
import tachiyomi.source.local.image.anime.LocalEpisodeThumbnailManager
import tachiyomi.source.local.io.anime.LocalAnimeSourceFileSystem
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.addSingleton

class AndroidAnimeSourceManagerTest {

    private val context: Context = mockk(relaxed = true)
    private val extensionManager: AnimeExtensionManager = mockk(relaxed = true)
    private val stubSourceRepository: AnimeStubSourceRepository = mockk(relaxed = true)

    private val fileSystem: LocalAnimeSourceFileSystem = mockk(relaxed = true)
    private val coverManager: LocalAnimeCoverManager = mockk(relaxed = true)
    private val backgroundManager: LocalAnimeBackgroundManager = mockk(relaxed = true)
    private val thumbnailManager: LocalEpisodeThumbnailManager = mockk(relaxed = true)
    private val fetchTypeManager: LocalAnimeFetchTypeManager = mockk(relaxed = true)
    private val downloadManager: AnimeDownloadManager = mockk(relaxed = true)

    @BeforeEach
    fun setUp() {
        every { stubSourceRepository.subscribeAllAnime() } returns emptyFlow()

        Injekt.addSingleton<LocalAnimeSourceFileSystem>(fileSystem)
        Injekt.addSingleton<LocalAnimeCoverManager>(coverManager)
        Injekt.addSingleton<LocalAnimeBackgroundManager>(backgroundManager)
        Injekt.addSingleton<LocalEpisodeThumbnailManager>(thumbnailManager)
        Injekt.addSingleton<LocalAnimeFetchTypeManager>(fetchTypeManager)
        Injekt.addSingleton<AnimeDownloadManager>(downloadManager)
    }

    @Test
    fun `built-in sources are registered and initialized immediately`() {
        val manager = AndroidAnimeSourceManager(
            context = context,
            extensionManager = extensionManager,
            sourceRepository = stubSourceRepository,
        )

        assertTrue(manager.isInitialized.value, "Source manager must be initialized immediately without waiting for extensions")

        val localSource = manager.get(LocalAnimeSource.ID)
        assertNotNull(localSource, "LocalAnimeSource must be registered")
        assertTrue(localSource is LocalAnimeSource)

        val animeKaiSource = manager.get(AnimeKaiSource.ID)
        assertNotNull(animeKaiSource, "AnimeKaiSource must be registered")
        assertTrue(animeKaiSource is AnimeKaiSource)

        val allSources = manager.getAll()
        assertEquals(2, allSources.size, "Only built-in Local and AnimeKai sources should be registered")
        assertTrue(allSources.any { it.id == LocalAnimeSource.ID })
        assertTrue(allSources.any { it.id == AnimeKaiSource.ID })
    }

    @Test
    fun `unknown source produces stub without loading third party extensions`() {
        val unknownId = 123456789L
        coEvery { stubSourceRepository.getStubAnimeSource(unknownId) } returns null
        val manager = AndroidAnimeSourceManager(
            context = context,
            extensionManager = extensionManager,
            sourceRepository = stubSourceRepository,
        )

        assertNull(manager.get(unknownId), "Unknown source should return null from get()")

        val stub = manager.getOrStub(unknownId)
        assertNotNull(stub, "getOrStub must return a stub source for unknown source IDs")
        assertTrue(stub is StubAnimeSource)
        assertEquals(unknownId, stub.id)
    }
}
