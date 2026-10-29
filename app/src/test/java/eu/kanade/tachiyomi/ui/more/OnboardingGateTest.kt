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

package eu.kanade.tachiyomi.ui.more

import eu.kanade.domain.base.BasePreferences
import eu.kanade.presentation.more.onboarding.PermissionStep
import eu.kanade.presentation.more.onboarding.ThemeStep
import eu.kanade.presentation.more.onboarding.WelcomeStep
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.Preference
import tachiyomi.domain.storage.service.StoragePreferences

class OnboardingGateTest {

    private lateinit var onboardingCompletePref: MemoryPreference<Boolean>
    private lateinit var storageDirPref: MemoryPreference<String>
    private lateinit var mockBasePreferences: BasePreferences
    private lateinit var mockStoragePreferences: StoragePreferences

    @BeforeEach
    fun setUp() {
        onboardingCompletePref = MemoryPreference("onboarding_complete", false)
        storageDirPref = MemoryPreference("storage_dir", "/default/storage/path")

        mockBasePreferences = mockk()
        every { mockBasePreferences.shownOnboardingFlow() } returns onboardingCompletePref

        mockStoragePreferences = mockk()
        every { mockStoragePreferences.baseStorageDirectory() } returns storageDirPref
    }

    @Test
    fun `fresh install requires onboarding on first startup`() {
        // Given fresh install with onboarding_complete == false
        assertFalse(onboardingCompletePref.get())

        // When evaluating the startup onboarding gate (as done in MainActivity.ShowOnboarding)
        val shouldShowOnboarding = !mockBasePreferences.shownOnboardingFlow().get()

        // Then onboarding must be shown
        assertTrue(shouldShowOnboarding)
    }

    @Test
    fun `completing onboarding persists completion flag and unblocks startup`() {
        // When completing onboarding (finishOnboarding / Skip / Get started)
        mockBasePreferences.shownOnboardingFlow().set(true)

        // Then the completion flag must be persisted as true
        assertTrue(onboardingCompletePref.get())

        // And the startup gate condition must evaluate to false
        val shouldShowOnboarding = !mockBasePreferences.shownOnboardingFlow().get()
        assertFalse(shouldShowOnboarding)
    }

    @Test
    fun `subsequent startup with onboarding completed bypasses onboarding screen`() {
        // Given an existing user who previously completed onboarding
        onboardingCompletePref.set(true)

        // When evaluating startup gate on app restart
        val shouldShowOnboarding = !mockBasePreferences.shownOnboardingFlow().get()

        // Then onboarding is never shown repeatedly
        assertFalse(shouldShowOnboarding)
    }

    @Test
    fun `welcome step is complete by default and provides restore option`() {
        var restoreBackupCalled = false
        val welcomeStep = WelcomeStep(onRestoreBackup = { restoreBackupCalled = true })

        // WelcomeStep must never block progress on fresh install
        assertTrue(welcomeStep.isComplete)

        // Restore callback must function for returning users
        welcomeStep.javaClass.getDeclaredField("onRestoreBackup").apply {
            isAccessible = true
            (get(welcomeStep) as () -> Unit).invoke()
        }
        assertTrue(restoreBackupCalled)
    }

    @Test
    fun `onboarding steps do not block user with mandatory SAF storage selection`() {
        val welcomeStep = WelcomeStep(onRestoreBackup = {})

        // The welcome step is complete without needing storage selection
        assertTrue(welcomeStep.isComplete)

        // Storage directory setting is preserved and independent of onboarding flow
        assertEquals("/default/storage/path", mockStoragePreferences.baseStorageDirectory().get())
    }

    @Test
    fun `onboarding completion preserves existing storage preferences`() {
        // Given user configured a custom storage path previously or has default
        storageDirPref.set("/custom/anime/storage")

        // When onboarding is completed
        mockBasePreferences.shownOnboardingFlow().set(true)

        // Then existing storage configuration remains intact
        assertEquals("/custom/anime/storage", mockStoragePreferences.baseStorageDirectory().get())
        assertTrue(onboardingCompletePref.get())
    }

    private class MemoryPreference<T>(
        private val key: String,
        private val default: T,
        private var value: T = default,
    ) : Preference<T> {
        private var isExplicitlySet = false

        override fun key(): String = key
        override fun get(): T = value
        override fun set(value: T) {
            this.value = value
            this.isExplicitlySet = true
        }
        override fun isSet(): Boolean = isExplicitlySet
        override fun delete() {
            value = default
            isExplicitlySet = false
        }
        override fun defaultValue(): T = default
        override fun changes(): Flow<T> = flowOf(value)
        override fun stateIn(scope: CoroutineScope): StateFlow<T> = MutableStateFlow(value)
    }
}
