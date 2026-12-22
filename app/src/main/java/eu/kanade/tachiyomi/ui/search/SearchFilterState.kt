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

import androidx.compose.runtime.Immutable
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList

enum class FilterCategory(val displayName: String) {
    SORT("Sort"),
    GENRE("Genre"),
    TYPE("Type"),
    SEASON("Season"),
    YEAR("Year"),
    STATUS("Status"),
    LANGUAGE("Language"),
    RATING("Rating"),
}

data class ActiveFilterItem(
    val category: FilterCategory,
    val value: String,
    val label: String,
)

@Immutable
data class SearchFilterState(
    val sort: String = "default",
    val genres: Set<String> = emptySet(),
    val types: Set<String> = emptySet(),
    val seasons: Set<String> = emptySet(),
    val years: Set<String> = emptySet(),
    val statuses: Set<String> = emptySet(),
    val languages: Set<String> = emptySet(),
    val ratings: Set<String> = emptySet(),
) {
    val activeFilterCount: Int
        get() = (if (sort != "default" && sort.isNotBlank()) 1 else 0) +
            genres.size +
            types.size +
            seasons.size +
            years.size +
            statuses.size +
            languages.size +
            ratings.size

    val isEmpty: Boolean
        get() = activeFilterCount == 0

    fun toActiveFilterItems(): List<ActiveFilterItem> {
        val list = mutableListOf<ActiveFilterItem>()
        if (sort != "default" && sort.isNotBlank()) {
            val sortLabel = AnimeSearchFilters.SORTS.find { it.second == sort }?.first ?: sort
            list.add(ActiveFilterItem(FilterCategory.SORT, sort, sortLabel))
        }
        genres.forEach { name ->
            list.add(ActiveFilterItem(FilterCategory.GENRE, name, name))
        }
        types.forEach { name ->
            list.add(ActiveFilterItem(FilterCategory.TYPE, name, name))
        }
        seasons.forEach { name ->
            list.add(ActiveFilterItem(FilterCategory.SEASON, name, name))
        }
        years.forEach { name ->
            list.add(ActiveFilterItem(FilterCategory.YEAR, name, name))
        }
        statuses.forEach { name ->
            list.add(ActiveFilterItem(FilterCategory.STATUS, name, name))
        }
        languages.forEach { name ->
            list.add(ActiveFilterItem(FilterCategory.LANGUAGE, name, name))
        }
        ratings.forEach { name ->
            list.add(ActiveFilterItem(FilterCategory.RATING, name, name))
        }
        return list
    }

    fun toAnimeFilterList(): AnimeFilterList {
        val sortFilter = AnimeSearchFilters.SortFilter()
        val sortIndex = AnimeSearchFilters.SORTS.indexOfFirst { it.second == sort }.coerceAtLeast(0)
        sortFilter.state = sortIndex

        val genreFilter = AnimeSearchFilters.GenreFilter()
        genreFilter.state.forEach { cb ->
            if (cb.name in genres) cb.state = true
        }

        val seasonFilter = AnimeSearchFilters.SeasonFilter()
        seasonFilter.state.forEach { cb ->
            if (cb.name in seasons) cb.state = true
        }

        val yearFilter = AnimeSearchFilters.YearFilter()
        yearFilter.state.forEach { cb ->
            if (cb.name in years) cb.state = true
        }

        val typeFilter = AnimeSearchFilters.TypeFilter()
        typeFilter.state.forEach { cb ->
            if (cb.name in types) cb.state = true
        }

        val statusFilter = AnimeSearchFilters.StatusFilter()
        statusFilter.state.forEach { cb ->
            if (cb.name in statuses) cb.state = true
        }

        val languageFilter = AnimeSearchFilters.LanguageFilter()
        languageFilter.state.forEach { cb ->
            if (cb.name in languages) cb.state = true
        }

        val ratingFilter = AnimeSearchFilters.RatingFilter()
        ratingFilter.state.forEach { cb ->
            if (cb.name in ratings) cb.state = true
        }

        return AnimeFilterList(
            sortFilter,
            genreFilter,
            seasonFilter,
            yearFilter,
            typeFilter,
            statusFilter,
            languageFilter,
            ratingFilter,
        )
    }

    fun without(category: FilterCategory, value: String): SearchFilterState {
        return when (category) {
            FilterCategory.SORT -> copy(sort = "default")
            FilterCategory.GENRE -> copy(genres = genres - value)
            FilterCategory.TYPE -> copy(types = types - value)
            FilterCategory.SEASON -> copy(seasons = seasons - value)
            FilterCategory.YEAR -> copy(years = years - value)
            FilterCategory.STATUS -> copy(statuses = statuses - value)
            FilterCategory.LANGUAGE -> copy(languages = languages - value)
            FilterCategory.RATING -> copy(ratings = ratings - value)
        }
    }

    fun withToggled(category: FilterCategory, value: String): SearchFilterState {
        return when (category) {
            FilterCategory.SORT -> copy(sort = if (sort == value) "default" else value)
            FilterCategory.GENRE -> copy(genres = if (value in genres) genres - value else genres + value)
            FilterCategory.TYPE -> copy(types = if (value in types) types - value else types + value)
            FilterCategory.SEASON -> copy(seasons = if (value in seasons) seasons - value else seasons + value)
            FilterCategory.YEAR -> copy(years = if (value in years) years - value else years + value)
            FilterCategory.STATUS -> copy(statuses = if (value in statuses) statuses - value else statuses + value)
            FilterCategory.LANGUAGE -> copy(
                languages = if (value in
                    languages
                ) {
                    languages - value
                } else {
                    languages + value
                },
            )
            FilterCategory.RATING -> copy(ratings = if (value in ratings) ratings - value else ratings + value)
        }
    }
}
