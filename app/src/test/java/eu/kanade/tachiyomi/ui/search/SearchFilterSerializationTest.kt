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

package eu.kanade.tachiyomi.ui.search

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SearchFilterSerializationTest {

    @Test
    fun `default filter state is empty with zero count`() {
        val state = SearchFilterState()
        assertTrue(state.isEmpty)
        assertEquals(0, state.activeFilterCount)
        assertTrue(state.toActiveFilterItems().isEmpty())
    }

    @Test
    fun `single filter updates count and active items`() {
        val state = SearchFilterState(genres = setOf("Action"))
        assertFalse(state.isEmpty)
        assertEquals(1, state.activeFilterCount)

        val active = state.toActiveFilterItems()
        assertEquals(1, active.size)
        assertEquals(FilterCategory.GENRE, active[0].category)
        assertEquals("Action", active[0].label)
    }

    @Test
    fun `multi-category filters serialize correctly to AnimeFilterList`() {
        val state = SearchFilterState(
            sort = "score",
            genres = setOf("Action", "Fantasy"),
            types = setOf("TV"),
            seasons = setOf("Fall"),
            years = setOf("2025"),
            statuses = setOf("Finished Airing"),
            languages = setOf("Sub"),
            ratings = setOf("PG 13 - Teens 13 and Older"),
        )

        assertEquals(9, state.activeFilterCount)

        val filterList = state.toAnimeFilterList()
        val sortFilter = filterList.filterIsInstance<AnimeSearchFilters.SortFilter>().first()
        val genreFilter = filterList.filterIsInstance<AnimeSearchFilters.GenreFilter>().first()
        val seasonFilter = filterList.filterIsInstance<AnimeSearchFilters.SeasonFilter>().first()
        val yearFilter = filterList.filterIsInstance<AnimeSearchFilters.YearFilter>().first()
        val typeFilter = filterList.filterIsInstance<AnimeSearchFilters.TypeFilter>().first()
        val statusFilter = filterList.filterIsInstance<AnimeSearchFilters.StatusFilter>().first()
        val languageFilter = filterList.filterIsInstance<AnimeSearchFilters.LanguageFilter>().first()
        val ratingFilter = filterList.filterIsInstance<AnimeSearchFilters.RatingFilter>().first()

        assertEquals("score", sortFilter.toQueryPart())
        assertTrue(genreFilter.toQueryPart().contains("1")) // Action
        assertTrue(genreFilter.toQueryPart().contains("3")) // Fantasy
        assertEquals(listOf("TV"), typeFilter.toQueryPart())
        assertEquals(listOf("fall"), seasonFilter.toQueryPart())
        assertEquals(listOf("2025"), yearFilter.toQueryPart())
        assertEquals(listOf("finished-airing"), statusFilter.toQueryPart())
        assertEquals(listOf("sub"), languageFilter.toQueryPart())
        assertEquals(listOf("PG-13"), ratingFilter.toQueryPart())
    }

    @Test
    fun `individual filter removal behaves predictably`() {
        val initial = SearchFilterState(
            sort = "latest-updated",
            genres = setOf("Action", "Romance"),
            types = setOf("Movie"),
        )
        assertEquals(4, initial.activeFilterCount)

        val withoutRomance = initial.without(FilterCategory.GENRE, "Romance")
        assertEquals(setOf("Action"), withoutRomance.genres)
        assertEquals(3, withoutRomance.activeFilterCount)

        val withoutSort = withoutRomance.without(FilterCategory.SORT, "latest-updated")
        assertEquals("default", withoutSort.sort)
        assertEquals(2, withoutSort.activeFilterCount)

        val withoutMovie = withoutSort.without(FilterCategory.TYPE, "Movie")
        assertEquals(emptySet<String>(), withoutMovie.types)
        assertEquals(1, withoutMovie.activeFilterCount)
    }

    @Test
    fun `filter toggle inverts membership`() {
        val initial = SearchFilterState()
        val withAction = initial.withToggled(FilterCategory.GENRE, "Action")
        assertTrue("Action" in withAction.genres)

        val withoutAction = withAction.withToggled(FilterCategory.GENRE, "Action")
        assertFalse("Action" in withoutAction.genres)
    }
}
