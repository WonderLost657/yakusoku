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

import eu.kanade.tachiyomi.animesource.model.AnimeFilter
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import java.util.Calendar

object AnimeSearchFilters {

    open class QueryPartFilter(
        displayName: String,
        val vals: List<Pair<String, String>>,
    ) : AnimeFilter.Select<String>(
        displayName,
        vals.map { it.first }.toTypedArray(),
    ) {
        fun toQueryPart(): String = vals[state].second
    }

    open class CheckBoxFilterList(
        name: String,
        val vals: List<Pair<String, String>>,
    ) : AnimeFilter.Group<AnimeFilter.CheckBox>(
        name,
        vals.map { CheckBoxVal(it.first) },
    ) {
        fun toQueryPart(): List<String> = state
            .filter { it.state }
            .mapNotNull { checkbox ->
                vals.find { it.first == checkbox.name }?.second
            }
    }

    private class CheckBoxVal(name: String, state: Boolean = false) : AnimeFilter.CheckBox(name, state)

    class SortFilter : QueryPartFilter("Sort order", SORTS)
    class GenreFilter : CheckBoxFilterList("Genre", GENRES)
    class SeasonFilter : CheckBoxFilterList("Season", SEASONS)
    class YearFilter : CheckBoxFilterList("Year", YEARS)
    class TypeFilter : CheckBoxFilterList("Type", TYPES)
    class StatusFilter : CheckBoxFilterList("Status", STATUSES)
    class LanguageFilter : CheckBoxFilterList("Language", LANGUAGES)
    class RatingFilter : CheckBoxFilterList("Rating", RATINGS)

    val SORTS = listOf(
        Pair("Default", "default"),
        Pair("Recently Updated", "recently-updated"),
        Pair("Recently Added", "recently-added"),
        Pair("Release Date", "release-date"),
        Pair("Trending", "trending"),
        Pair("Name A-Z", "name-az"),
        Pair("Score", "score"),
        Pair("MAL Score", "mal-score"),
        Pair("Most Viewed", "most-viewed"),
        Pair("Number of episodes", "number_of_episodes"),
    )

    val GENRES = listOf(
        Pair("Action", "1"),
        Pair("Adventure", "2"),
        Pair("Cars", "538"),
        Pair("Comedy", "8"),
        Pair("Dementia", "453"),
        Pair("Demons", "119"),
        Pair("Drama", "62"),
        Pair("Ecchi", "214"),
        Pair("Fantasy", "3"),
        Pair("Game", "180"),
        Pair("Harem", "215"),
        Pair("Historical", "70"),
        Pair("Horror", "222"),
        Pair("Isekai", "74"),
        Pair("Josei", "404"),
        Pair("Kids", "46"),
        Pair("Magic", "203"),
        Pair("Martial Arts", "114"),
        Pair("Mecha", "123"),
        Pair("Military", "125"),
        Pair("Music", "242"),
        Pair("Mystery", "57"),
        Pair("Parody", "162"),
        Pair("Police", "136"),
        Pair("Psychological", "73"),
        Pair("Romance", "28"),
        Pair("Samurai", "163"),
        Pair("School", "14"),
        Pair("Sci-Fi", "12"),
        Pair("Seinen", "50"),
        Pair("Shoujo", "252"),
        Pair("Shoujo Ai", "235"),
        Pair("Shounen", "15"),
        Pair("Shounen Ai", "233"),
        Pair("Slice of Life", "35"),
        Pair("Space", "124"),
        Pair("Sports", "29"),
        Pair("Super Power", "16"),
        Pair("Supernatural", "9"),
        Pair("Thriller", "54"),
        Pair("unknown", "32"),
        Pair("Vampire", "58"),
    )

    val SEASONS = listOf(
        Pair("Fall", "fall"),
        Pair("Summer", "summer"),
        Pair("Spring", "spring"),
        Pair("Winter", "winter"),
    )

    val YEARS = buildList {
        val currentYear = Calendar.getInstance().get(Calendar.YEAR)
        addAll((currentYear + 1 downTo 1980).map { Pair(it.toString(), it.toString()) })
    }

    val TYPES = listOf(
        Pair("Movie", "Movie"),
        Pair("TV", "TV"),
        Pair("OVA", "OVA"),
        Pair("ONA", "ONA"),
        Pair("Special", "Special"),
        Pair("Music", "Music"),
    )

    val STATUSES = listOf(
        Pair("Finished Airing", "finished-airing"),
        Pair("Currently Airing", "currently-airing"),
        Pair("Not Yet Aired", "not-yet-aired"),
    )

    val LANGUAGES = listOf(
        Pair("Sub", "sub"),
        Pair("Dub", "dub"),
    )

    val RATINGS = listOf(
        Pair("PG - Children", "PG"),
        Pair("PG 13 - Teens 13 and Older", "PG-13"),
        Pair("G - All Ages", "G"),
        Pair("R - 17+, Violence & Profanity", "R"),
        Pair("R+ - Profanity & Mild Nudity", "R+"),
        Pair("Rx - Hentai", "Rx"),
    )

    fun getFilterList(): AnimeFilterList = AnimeFilterList(
        SortFilter(),
        TypeFilter(),
        StatusFilter(),
        RatingFilter(),
        LanguageFilter(),
        SeasonFilter(),
        YearFilter(),
        GenreFilter(),
    )
}
