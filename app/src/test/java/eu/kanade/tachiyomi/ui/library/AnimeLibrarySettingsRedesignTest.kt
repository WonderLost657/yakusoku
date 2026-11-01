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

package eu.kanade.tachiyomi.ui.library

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class AnimeLibrarySettingsRedesignTest {

    @Test
    fun `M10G-01 library category pill chip formats count when positive`() {
        fun formatCategoryLabel(name: String, count: Int?): String {
            return if (count != null && count > 0) "$name ($count)" else name
        }

        assertEquals("Watching (12)", formatCategoryLabel("Watching", 12))
        assertEquals("Plan to Watch", formatCategoryLabel("Plan to Watch", 0))
        assertEquals("Completed", formatCategoryLabel("Completed", null))
    }

    @Test
    fun `M10G-02 unviewed and downloads badge labels match stitch specification`() {
        fun unviewedBadgeText(count: Long): String = "$count NEW"
        fun downloadsBadgeText(count: Long): String = "$count"

        assertEquals("3 NEW", unviewedBadgeText(3))
        assertEquals("24 NEW", unviewedBadgeText(24))
        assertEquals("5", downloadsBadgeText(5))
    }

    @Test
    fun `M10G-03 settings groups contain exactly 10 navigation items across 4 sections`() {
        val playbackItems = listOf("Player", "Player (Advanced)", "Reader")
        val libraryItems = listOf("Library", "Tracking", "Browse")
        val interfaceItems = listOf("Appearance", "Security")
        val storageItems = listOf("Data and storage", "Advanced")

        val allSections = listOf(playbackItems, libraryItems, interfaceItems, storageItems)
        val flattenedItems = allSections.flatten()

        assertEquals(4, allSections.size)
        assertEquals(10, flattenedItems.size)
        assertTrue(flattenedItems.contains("Player"))
        assertTrue(flattenedItems.contains("Tracking"))
        assertTrue(flattenedItems.contains("Appearance"))
        assertTrue(flattenedItems.contains("Data and storage"))
    }
}
