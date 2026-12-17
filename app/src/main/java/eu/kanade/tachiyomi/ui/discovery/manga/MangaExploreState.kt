package eu.kanade.tachiyomi.ui.discovery.manga


enum class MangaExploreCategory(
    val displayName: String,
    val apiSort: List<String>,
    val apiStatus: String? = null,
) {
    FOR_YOU("Overview", listOf("TRENDING_DESC", "POPULARITY_DESC")),
    TRENDING("Trending", listOf("TRENDING_DESC", "POPULARITY_DESC")),
    POPULAR("Popular", listOf("POPULARITY_DESC")),
    TOP_RATED("Top Rated", listOf("SCORE_DESC", "POPULARITY_DESC")),
    PUBLISHING("Publishing", listOf("TRENDING_DESC", "POPULARITY_DESC"), apiStatus = "RELEASING"),
    UPCOMING("Upcoming", listOf("POPULARITY_DESC"), apiStatus = "NOT_YET_RELEASED"),
    GENRES("Genres", listOf("POPULARITY_DESC")),
}

enum class MangaRegionFilter(
    val displayName: String,
    val countryCode: String?,
) {
    ALL("All", null),
    MANGA("Manga", "JP"),
    MANHWA("Manhwa", "KR"),
    MANHUA("Manhua", "CN"),
}

internal val mangaGenres = listOf(
    "Action", "Adventure", "Comedy", "Drama", "Fantasy", "Horror", "Mahou Shoujo", "Mecha",
    "Music", "Mystery", "Psychological", "Romance", "Sci-Fi", "Slice of Life", "Sports",
    "Supernatural", "Thriller",
)
