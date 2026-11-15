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
import eu.kanade.domain.extension.anime.interactor.TrustAnimeExtension
import eu.kanade.domain.source.service.SourcePreferences
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.Preference
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.addSingleton

class AnimeExtensionManagerTest {

    private val context: Context = mockk(relaxed = true)
    private val sourcePreferences: SourcePreferences = mockk(relaxed = true)
    private val trustAnimeExtension: TrustAnimeExtension = mockk(relaxed = true)

    @BeforeEach
    fun setUp() {
        val enabledLanguagesPref: Preference<Set<String>> = mockk(relaxed = true)
        every { enabledLanguagesPref.isSet() } returns true
        every { enabledLanguagesPref.get() } returns setOf("all", "en")
        every { sourcePreferences.enabledLanguages() } returns enabledLanguagesPref

        Injekt.addSingleton(sourcePreferences)
        Injekt.addSingleton(trustAnimeExtension)
    }

    @Test
    fun `extension manager initializes as retired with empty extension flows`() {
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
    fun `findAvailableExtensions completes and leaves available extensions empty`() = runTest {
        val manager = AnimeExtensionManager(
            context = context,
            preferences = sourcePreferences,
            trustExtension = trustAnimeExtension,
        )

        manager.findAvailableExtensions()
        assertTrue(manager.availableExtensionsFlow.value.isEmpty(), "Available extensions must remain empty")
    }

    @Test
    fun `extension package and icon lookups return null for retired extensions`() {
        val manager = AnimeExtensionManager(
            context = context,
            preferences = sourcePreferences,
            trustExtension = trustAnimeExtension,
        )

        assertNull(manager.getExtensionPackage(12345L), "getExtensionPackage must return null")
        assertNull(manager.getAppIconForSource(12345L), "getAppIconForSource must return null")
    }
}
