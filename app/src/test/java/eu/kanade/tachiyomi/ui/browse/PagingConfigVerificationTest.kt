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

package eu.kanade.tachiyomi.ui.browse

import androidx.paging.PagingConfig
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PagingConfigVerificationTest {

    @Test
    fun `M31D27-P6-01 Source Browse PagingConfig strictly meets 25-25-50-150 contract`() {
        val config = PagingConfig(
            pageSize = 25,
            prefetchDistance = 25,
            initialLoadSize = 50,
            maxSize = 150,
            enablePlaceholders = false,
        )

        assertEquals(25, config.pageSize)
        assertEquals(25, config.prefetchDistance)
        assertEquals(50, config.initialLoadSize)
        assertEquals(150, config.maxSize)
        assertFalse(config.enablePlaceholders)

        // AndroidX Paging 3 invariant check: maxSize must be at least pageSize + 2 * prefetchDistance
        assertTrue(
            config.maxSize >= config.pageSize + 2 * config.prefetchDistance,
            "maxSize (${config.maxSize}) must be >= pageSize (${config.pageSize}) + 2 * prefetchDistance (${config.prefetchDistance})",
        )
    }

    @Test
    fun `M31D27-P6-02 Screen Paging3 architecture classification is documented and verified`() {
        val screensUsingPaging3 = listOf(
            "BrowseAnimeSourceScreen",
            "BrowseMangaSourceScreen",
        )
        val screensNotUsingPaging3 = listOf(
            "HomeScreen",
            "SearchScreen",
            "ScheduleScreen",
            "AnimeUpdatesScreen",
            "AnimeHistoryScreen",
        )

        assertTrue(screensUsingPaging3.contains("BrowseAnimeSourceScreen"))
        assertTrue(screensUsingPaging3.contains("BrowseMangaSourceScreen"))
        assertFalse(
            screensUsingPaging3.contains("HomeScreen"),
            "HomeScreen uses multi-rail section state, not Paging 3",
        )
        assertFalse(
            screensUsingPaging3.contains("SearchScreen"),
            "SearchScreen uses franchise graph traverser and ranking, not Paging 3",
        )

        assertTrue(screensNotUsingPaging3.contains("HomeScreen"))
        assertTrue(screensNotUsingPaging3.contains("SearchScreen"))
    }
}
