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

package eu.kanade.tachiyomi.extension.anime

import android.content.Context
import android.content.IntentFilter
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import eu.kanade.domain.extension.anime.interactor.TrustAnimeExtension
import eu.kanade.domain.source.service.SourcePreferences
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkConstructor
import io.mockk.mockkStatic
import io.mockk.unmockkConstructor
import io.mockk.unmockkStatic
import kotlinx.coroutines.test.runTest
import mihon.domain.extension.anime.repository.AnimeExtensionStoreRepository
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.Preference
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.addSingleton
import java.io.File

class AnimeExtensionManagerTest {

    private val context: Context = mockk(relaxed = true)
    private val packageManager: PackageManager = mockk(relaxed = true)
    private val sourcePreferences: SourcePreferences = mockk(relaxed = true)
    private val trustAnimeExtension: TrustAnimeExtension = mockk(relaxed = true)
    private val storeRepository: AnimeExtensionStoreRepository = mockk {
        coEvery { fetchExtensions() } returns emptyList()
    }

    @BeforeEach
    fun setUp() {
        mockkConstructor(IntentFilter::class)
        every { anyConstructed<IntentFilter>().addAction(any()) } returns Unit
        every { anyConstructed<IntentFilter>().addDataScheme(any()) } returns Unit
        mockkStatic(ContextCompat::class)
        every {
            ContextCompat.registerReceiver(any(), any(), any(), any())
        } returns null

        val enabledLanguagesPref: Preference<Set<String>> = mockk(relaxed = true)
        every { enabledLanguagesPref.isSet() } returns true
        every { enabledLanguagesPref.get() } returns setOf("all", "en")
        every { sourcePreferences.enabledLanguages() } returns enabledLanguagesPref
        every { context.filesDir } returns File("build/test-anime-extensions")
        every { context.packageManager } returns packageManager
        every { packageManager.getInstalledPackages(any<Int>()) } returns emptyList()
        every {
            packageManager.getInstalledPackages(any<PackageManager.PackageInfoFlags>())
        } returns emptyList()

        Injekt.addSingleton(sourcePreferences)
        Injekt.addSingleton(trustAnimeExtension)
        Injekt.addSingleton(storeRepository)
    }

    @AfterEach
    fun tearDown() {
        unmockkConstructor(IntentFilter::class)
        unmockkStatic(ContextCompat::class)
    }

    @Test
    fun `extension manager initializes with no installed extensions`() {
        val manager = AnimeExtensionManager(
            context = context,
            preferences = sourcePreferences,
            trustExtension = trustAnimeExtension,
        )

        assertTrue(manager.isInitialized.value, "Extension manager must be initialized")
        assertTrue(manager.installedExtensionsFlow.value.isEmpty(), "Installed extensions must be empty")
        assertTrue(manager.availableExtensionsFlow.value.isEmpty(), "Available extensions must be empty")
        assertTrue(manager.untrustedExtensionsFlow.value.isEmpty(), "Untrusted extensions must be empty")
    }

    @Test
    fun `findAvailableExtensions publishes an empty catalog when repositories return no extensions`() = runTest {
        val manager = AnimeExtensionManager(
            context = context,
            preferences = sourcePreferences,
            trustExtension = trustAnimeExtension,
        )

        manager.findAvailableExtensions()
        assertTrue(manager.availableExtensionsFlow.value.isEmpty(), "Available extensions must remain empty")
    }

    @Test
    fun `extension package and icon lookups return null for unknown sources`() {
        val manager = AnimeExtensionManager(
            context = context,
            preferences = sourcePreferences,
            trustExtension = trustAnimeExtension,
        )

        assertNull(manager.getExtensionPackage(12345L), "getExtensionPackage must return null")
        assertNull(manager.getAppIconForSource(12345L), "getAppIconForSource must return null")
    }
}
