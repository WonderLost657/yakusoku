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
import eu.kanade.tachiyomi.data.download.anime.AnimeDownloadManager
import eu.kanade.tachiyomi.extension.anime.AnimeExtensionManager
import eu.kanade.tachiyomi.extension.anime.model.AnimeExtension
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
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

        assertTrue(
            manager.isInitialized.value,
            "Source manager must be initialized immediately without waiting for extensions",
        )

        val localSource = manager.get(LocalAnimeSource.ID)
        assertNotNull(localSource, "LocalAnimeSource must be registered")
        assertTrue(localSource is LocalAnimeSource)

        val allSources = manager.getAll()
        assertEquals(1, allSources.size, "Only built-in Local anime source should be registered initially")
        assertTrue(allSources.any { it.id == LocalAnimeSource.ID })
    }

    @Test
    fun `legacy AnimeKai ID produces stub with unavailable name gracefully`() {
        val legacyAnimeKaiId = 1571236147208399860L
        val manager = AndroidAnimeSourceManager(
            context = context,
            extensionManager = extensionManager,
            sourceRepository = stubSourceRepository,
        )

        assertNull(manager.get(legacyAnimeKaiId), "AnimeKai source is retired and not in get()")

        val stub = manager.getOrStub(legacyAnimeKaiId)
        assertNotNull(stub, "getOrStub must return a stub source for legacy AnimeKai")
        assertTrue(stub is StubAnimeSource)
        assertEquals(legacyAnimeKaiId, stub.id)
        assertEquals("AnimeKai (Unavailable)", stub.name)
    }

    @Test
    fun `unknown source produces stub without crashing`() {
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

    @Test
    fun `built in and first extension registrations win duplicate source IDs`() = runBlocking {
        val sourceId = 987654321L
        val firstSource = mockk<AnimeSource>()
        every { firstSource.id } returns sourceId
        every { firstSource.name } returns "First"
        every { firstSource.lang } returns "en"

        val duplicateSource = mockk<AnimeSource>()
        every { duplicateSource.id } returns sourceId
        every { duplicateSource.name } returns "Duplicate"
        every { duplicateSource.lang } returns "en"

        val installed = MutableStateFlow(
            listOf(
                installedExtension("a.first", firstSource),
                installedExtension("b.duplicate", duplicateSource),
                installedExtension(
                    "c.builtin-collision",
                    mockk<AnimeSource>().also {
                        every { it.id } returns LocalAnimeSource.ID
                    },
                ),
            ),
        )
        every { extensionManager.installedExtensionsFlow } returns installed

        val manager = AndroidAnimeSourceManager(
            context = context,
            extensionManager = extensionManager,
            sourceRepository = stubSourceRepository,
        )

        withTimeout(5_000) {
            while (manager.get(sourceId) == null) delay(10)
        }

        assertSame(firstSource, manager.get(sourceId))
        assertTrue(manager.get(LocalAnimeSource.ID) is LocalAnimeSource)
        assertEquals(1, manager.getAll().count { it.id == sourceId })
    }

    private fun installedExtension(pkgName: String, source: AnimeSource) = AnimeExtension.Installed(
        name = pkgName,
        pkgName = pkgName,
        versionName = "1.0",
        versionCode = 1L,
        libVersion = 16.0,
        lang = "en",
        isNsfw = false,
        isTorrent = false,
        pkgFactory = null,
        sources = listOf(source),
        icon = null,
        isShared = true,
    )
}
