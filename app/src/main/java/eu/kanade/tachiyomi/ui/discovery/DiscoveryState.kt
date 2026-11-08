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

package eu.kanade.tachiyomi.ui.discovery

import androidx.compose.runtime.Immutable
import eu.kanade.tachiyomi.ui.home.HomeMediaItem

enum class DiscoveryCategory(val displayName: String) {
    RECOMMENDED("For You"),
    TRENDING("Trending"),
    POPULAR("Popular"),
    GENRES("Genres"),
    SEASONAL("Seasonal"),
    STUDIOS("Studios"),
    FRANCHISES("Franchises"),
}

enum class AnimeSeason(val displayName: String, val apiValue: String) {
    WINTER("Winter", "WINTER"),
    SPRING("Spring", "SPRING"),
    SUMMER("Summer", "SUMMER"),
    FALL("Fall", "FALL"),
}

object DiscoveryDefaults {
    val GENRES = listOf(
        "Action",
        "Adventure",
        "Comedy",
        "Drama",
        "Fantasy",
        "Romance",
        "Sci-Fi",
        "Slice of Life",
        "Supernatural",
        "Mystery",
        "Sports",
        "Thriller",
        "Psychological",
        "Horror",
        "Mecha",
        "Music",
    )

    val STUDIOS = listOf(
        "MAPPA",
        "ufotable",
        "Madhouse",
        "Bones",
        "Kyoto Animation",
        "Wit Studio",
        "CloverWorks",
        "A-1 Pictures",
        "Trigger",
        "CoMix Wave Films",
        "Production I.G",
        "Shaft",
        "Doga Kobo",
        "J.C.Staff",
        "Sunrise",
    )
}

@Immutable
data class DiscoveryState(
    val selectedCategory: DiscoveryCategory = DiscoveryCategory.RECOMMENDED,
    val selectedGenre: String? = null,
    val selectedSeason: AnimeSeason? = null,
    val selectedYear: Int? = null,
    val selectedStudio: String? = null,
    val isLoading: Boolean = false,
    val isPaginating: Boolean = false,
    val hasNextPage: Boolean = true,
    val currentPage: Int = 1,
    val error: String? = null,
    // Content feeds
    val recommendedRail: List<HomeMediaItem> = emptyList(),
    val isPersonalized: Boolean = false,
    val spotlightHero: HomeMediaItem? = null,
    val items: List<HomeMediaItem> = emptyList(),
    val franchiseGroups: List<HomeMediaItem> = emptyList(),
    val totalCatalogCandidates: Int = 0,
)
