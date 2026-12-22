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

package eu.kanade.tachiyomi.ui.browse.anime.extension

import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.extension.anime.AnimeExtensionManager
import eu.kanade.tachiyomi.extension.anime.model.AnimeExtension
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import mihon.domain.extension.anime.interactor.AddAnimeExtensionStore
import mihon.domain.extension.anime.interactor.GetAnimeExtensionStores
import mihon.domain.extension.anime.interactor.RemoveAnimeExtensionStore
import mihon.domain.extension.anime.interactor.UpdateAnimeExtensionStores
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.Preference

@OptIn(ExperimentalCoroutinesApi::class)
class ExtensionHubScreenModelTest {

    private val testDispatcher = StandardTestDispatcher()

    private val mockExtensionManager = mockk<AnimeExtensionManager>(relaxed = true)
    private val mockGetAnimeExtensionStores = mockk<GetAnimeExtensionStores>()
    private val mockAddAnimeExtensionStore = mockk<AddAnimeExtensionStore>(relaxed = true)
    private val mockRemoveAnimeExtensionStore = mockk<RemoveAnimeExtensionStore>(relaxed = true)
    private val mockUpdateAnimeExtensionStores = mockk<UpdateAnimeExtensionStores>(relaxed = true)
    private val mockSourcePreferences = mockk<SourcePreferences>(relaxed = true)

    private val installedFlow = MutableStateFlow<List<AnimeExtension.Installed>>(emptyList())
    private val untrustedFlow = MutableStateFlow<List<AnimeExtension.Untrusted>>(emptyList())
    private val availableFlow = MutableStateFlow<List<AnimeExtension.Available>>(emptyList())
    private val disabledSourcesPreference = mockk<Preference<Set<String>>>(relaxed = true)
    private val disabledSourcesState = MutableStateFlow<Set<String>>(emptySet())

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(testDispatcher)

        every { mockExtensionManager.installedExtensionsFlow } returns installedFlow
        every { mockExtensionManager.untrustedExtensionsFlow } returns untrustedFlow
        every { mockExtensionManager.availableExtensionsFlow } returns availableFlow
        every { mockGetAnimeExtensionStores.subscribe() } returns flowOf(emptyList())

        every { disabledSourcesPreference.get() } answers { disabledSourcesState.value }
        every { disabledSourcesPreference.changes() } returns disabledSourcesState
        every { disabledSourcesPreference.set(any()) } answers {
            disabledSourcesState.value = firstArg()
        }
        every { mockSourcePreferences.disabledAnimeSources() } returns disabledSourcesPreference
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createModel(): ExtensionHubScreenModel {
        return ExtensionHubScreenModel(
            extensionManager = mockExtensionManager,
            getAnimeExtensionStores = mockGetAnimeExtensionStores,
            addAnimeExtensionStore = mockAddAnimeExtensionStore,
            removeAnimeExtensionStore = mockRemoveAnimeExtensionStore,
            updateAnimeExtensionStores = mockUpdateAnimeExtensionStores,
            sourcePreferences = mockSourcePreferences,
        )
    }

    @Test
    fun `initial state observes empty installed extensions and empty repositories`() = runTest(testDispatcher) {
        val model = createModel()
        advanceUntilIdle()

        val state = model.state.value
        assertEquals(0, state.selectedTab)
        assertTrue(state.installedExtensions.isEmpty())
        assertTrue(state.untrustedExtensions.isEmpty())
        assertTrue(state.repositories.isEmpty())
        assertFalse(state.isLoading)
        assertNull(state.errorMessage)
    }

    @Test
    fun `installed extensions flow updates model state`() = runTest(testDispatcher) {
        val mockSource = mockk<AnimeSource>(relaxed = true)
        every { mockSource.id } returns 101L
        every { mockSource.name } returns "Test Source 1"

        val installedExt = AnimeExtension.Installed(
            name = "Test Extension",
            pkgName = "com.test.extension",
            versionName = "1.0.0",
            versionCode = 1,
            libVersion = 0.17,
            lang = "en",
            isNsfw = false,
            isTorrent = false,
            pkgFactory = null,
            sources = listOf(mockSource),
            icon = null,
            hasUpdate = false,
            isObsolete = false,
            isShared = false,
            store = null,
        )

        val model = createModel()
        advanceUntilIdle()

        installedFlow.value = listOf(installedExt)
        advanceUntilIdle()

        val state = model.state.value
        assertEquals(1, state.installedExtensions.size)
        assertEquals("Test Extension", state.installedExtensions.first().name)
        assertEquals("com.test.extension", state.installedExtensions.first().pkgName)
    }

    @Test
    fun `untrusted extensions flow updates model state`() = runTest(testDispatcher) {
        val untrustedExt = AnimeExtension.Untrusted(
            name = "Untrusted Extension",
            pkgName = "com.untrusted.extension",
            versionName = "1.0.0",
            versionCode = 1,
            libVersion = 0.17,
            signatureHash = "abc123hash",
            lang = "en",
        )

        val model = createModel()
        advanceUntilIdle()

        untrustedFlow.value = listOf(untrustedExt)
        advanceUntilIdle()

        val state = model.state.value
        assertEquals(1, state.untrustedExtensions.size)
        assertEquals("Untrusted Extension", state.untrustedExtensions.first().name)
        assertEquals("abc123hash", state.untrustedExtensions.first().signatureHash)
    }

    @Test
    fun `toggleExtension disables all sources of the installed extension in source preferences`() = runTest(
        testDispatcher,
    ) {
        val mockSource1 = mockk<AnimeSource>(relaxed = true)
        every { mockSource1.id } returns 201L
        val mockSource2 = mockk<AnimeSource>(relaxed = true)
        every { mockSource2.id } returns 202L

        val installedExt = AnimeExtension.Installed(
            name = "Multi-Source Extension",
            pkgName = "com.multi.extension",
            versionName = "1.0.0",
            versionCode = 1,
            libVersion = 0.17,
            lang = "en",
            isNsfw = false,
            isTorrent = false,
            pkgFactory = null,
            sources = listOf(mockSource1, mockSource2),
            icon = null,
            hasUpdate = false,
            isObsolete = false,
            isShared = false,
            store = null,
        )

        val model = createModel()
        advanceUntilIdle()

        // Initially enabled (empty set in disabledAnimeSources)
        model.toggleExtension(installedExt, enable = false)
        advanceUntilIdle()

        assertTrue(disabledSourcesState.value.contains("201"))
        assertTrue(disabledSourcesState.value.contains("202"))

        // Re-enable extension
        model.toggleExtension(installedExt, enable = true)
        advanceUntilIdle()

        assertFalse(disabledSourcesState.value.contains("201"))
        assertFalse(disabledSourcesState.value.contains("202"))
    }

    @Test
    fun `toggleSource disables single source ID in source preferences`() = runTest(testDispatcher) {
        val model = createModel()
        advanceUntilIdle()

        model.toggleSource(301L, enable = false)
        advanceUntilIdle()

        assertTrue(disabledSourcesState.value.contains("301"))

        model.toggleSource(301L, enable = true)
        advanceUntilIdle()

        assertFalse(disabledSourcesState.value.contains("301"))
    }

    @Test
    fun `addRepository validates https URL and invokes interactor`() = runTest(testDispatcher) {
        coEvery { mockAddAnimeExtensionStore(any()) } returns Result.success(Unit)

        val model = createModel()
        advanceUntilIdle()

        model.addRepository("http://insecure.example.com/repo")
        advanceUntilIdle()
        assertEquals("Repository URL must use HTTPS.", model.state.value.errorMessage)

        model.addRepository("https://valid.example.com/index.min.json")
        advanceUntilIdle()

        coVerify(exactly = 1) { mockAddAnimeExtensionStore("https://valid.example.com/index.min.json") }
        assertEquals("Repository added successfully.", model.state.value.successMessage)
    }

    @Test
    fun `trustExtension calls extensionManager trust`() = runTest(testDispatcher) {
        val untrustedExt = AnimeExtension.Untrusted(
            name = "Untrusted Ext",
            pkgName = "com.untrusted.ext",
            versionName = "1.0.0",
            versionCode = 1,
            libVersion = 0.17,
            signatureHash = "hash123",
            lang = "en",
        )

        val model = createModel()
        advanceUntilIdle()

        model.trustExtension(untrustedExt)
        advanceUntilIdle()

        coVerify(exactly = 1) { mockExtensionManager.trust(untrustedExt) }
        assertEquals("Extension trusted: Untrusted Ext", model.state.value.successMessage)
    }

    @Test
    fun `uninstallExtension calls extensionManager uninstallExtension`() = runTest(testDispatcher) {
        val installedExt = AnimeExtension.Installed(
            name = "Extension To Uninstall",
            pkgName = "com.uninstall.ext",
            versionName = "1.0.0",
            versionCode = 1,
            libVersion = 0.17,
            lang = "en",
            isNsfw = false,
            isTorrent = false,
            pkgFactory = null,
            sources = emptyList(),
            icon = null,
            hasUpdate = false,
            isObsolete = false,
            isShared = false,
            store = null,
        )

        val model = createModel()
        advanceUntilIdle()

        model.uninstallExtension(installedExt)
        advanceUntilIdle()

        verify(exactly = 1) { mockExtensionManager.uninstallExtension(installedExt) }
        assertEquals("Uninstall request started for Extension To Uninstall.", model.state.value.successMessage)
    }

    @Test
    fun `tab selection updates selectedTab in state`() = runTest(testDispatcher) {
        val model = createModel()
        advanceUntilIdle()

        assertEquals(0, model.state.value.selectedTab)

        model.selectTab(2)
        assertEquals(2, model.state.value.selectedTab)
    }

    @Test
    fun `dismissMessages clears error and success messages`() = runTest(testDispatcher) {
        val model = createModel()
        advanceUntilIdle()

        model.addRepository("http://insecure.url")
        advanceUntilIdle()
        assertEquals("Repository URL must use HTTPS.", model.state.value.errorMessage)

        model.dismissMessages()
        assertNull(model.state.value.errorMessage)
        assertNull(model.state.value.successMessage)
    }
}
