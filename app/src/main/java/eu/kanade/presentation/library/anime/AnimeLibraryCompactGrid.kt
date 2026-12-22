package eu.kanade.presentation.library.anime

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import eu.kanade.presentation.library.components.CinematicLibraryGridItem
import eu.kanade.presentation.library.components.LazyLibraryGrid
import eu.kanade.presentation.library.components.computeLibraryProgressFraction
import eu.kanade.presentation.library.components.globalSearchItem
import eu.kanade.tachiyomi.ui.library.anime.AnimeLibraryItem
import tachiyomi.domain.entries.anime.model.AnimeCover
import tachiyomi.domain.library.anime.LibraryAnime

@Composable
fun AnimeLibraryCompactGrid(
    items: List<AnimeLibraryItem>,
    showTitle: Boolean,
    columns: Int,
    contentPadding: PaddingValues,
    selection: List<LibraryAnime>,
    onClick: (LibraryAnime) -> Unit,
    onLongClick: (LibraryAnime) -> Unit,
    onClickContinueWatching: ((LibraryAnime) -> Unit)?,
    searchQuery: String?,
    onGlobalSearchClicked: () -> Unit,
) {
    val selectedIds = remember(selection) {
        selection.mapTo(HashSet(selection.size)) { it.id }
    }
    LazyLibraryGrid(
        modifier = Modifier.fillMaxSize(),
        columns = columns,
        contentPadding = contentPadding,
    ) {
        globalSearchItem(searchQuery, onGlobalSearchClicked)

        items(
            items = items,
            key = { it.libraryAnime.id },
            contentType = { "anime_library_compact_grid_item" },
        ) { libraryItem ->
            val anime = libraryItem.libraryAnime.anime
            val progress = libraryItem.libraryAnime
            val progressFraction = computeLibraryProgressFraction(progress.seenCount, progress.totalCount)
            val subtitle = remember(progress.seenCount, progress.totalCount, libraryItem.sourceLanguage) {
                buildList {
                    if (progress.totalCount > 0L) {
                        add("${progress.seenCount} / ${progress.totalCount}")
                    }
                    if (libraryItem.sourceLanguage.isNotBlank()) {
                        add(libraryItem.sourceLanguage)
                    }
                }.joinToString(", ").ifBlank { null }
            }
            val coverData =
                remember(anime.id, anime.source, anime.favorite, anime.thumbnailUrl, anime.coverLastModified) {
                    AnimeCover(
                        animeId = anime.id,
                        sourceId = anime.source,
                        isAnimeFavorite = anime.favorite,
                        url = anime.thumbnailUrl,
                        lastModified = anime.coverLastModified,
                    )
                }
            CinematicLibraryGridItem(
                isSelected = libraryItem.libraryAnime.id in selectedIds,
                title = anime.title.takeIf { showTitle },
                subtitle = subtitle,
                progressFraction = progressFraction,
                coverData = coverData,
                onLongClick = { onLongClick(libraryItem.libraryAnime) },
                onClick = { onClick(libraryItem.libraryAnime) },
            )
        }
    }
}
