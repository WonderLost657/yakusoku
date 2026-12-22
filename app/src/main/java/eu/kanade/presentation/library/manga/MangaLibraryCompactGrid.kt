package eu.kanade.presentation.library.manga

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import eu.kanade.presentation.library.components.CinematicLibraryGridItem
import eu.kanade.presentation.library.components.LazyLibraryGrid
import eu.kanade.presentation.library.components.computeLibraryProgressFraction
import eu.kanade.presentation.library.components.globalSearchItem
import eu.kanade.tachiyomi.ui.library.manga.MangaLibraryItem
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.entries.manga.model.MangaCover
import tachiyomi.domain.library.manga.LibraryManga

@Composable
internal fun MangaLibraryCompactGrid(
    items: List<MangaLibraryItem>,
    showTitle: Boolean,
    columns: Int,
    contentPadding: PaddingValues,
    selection: List<LibraryManga>,
    onClick: (LibraryManga) -> Unit,
    onLongClick: (LibraryManga) -> Unit,
    onClickContinueReading: ((LibraryManga) -> Unit)?,
    onResumeReading: ((LibraryManga) -> Unit)? = onClickContinueReading,
    onMarkMangaRead: ((Manga, Boolean) -> Unit)? = null,
    onChangeCategory: ((Manga) -> Unit)? = null,
    onRemoveFromLibrary: ((Manga) -> Unit)? = null,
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
            key = { it.libraryManga.id },
            contentType = { "manga_library_compact_grid_item" },
        ) { libraryItem ->
            val progress = libraryItem.libraryManga
            val manga = progress.manga
            val readCount = (progress.totalChapters - progress.unreadCount).coerceAtLeast(0L)
            val progressFraction = computeLibraryProgressFraction(readCount, progress.totalChapters)
            val subtitle = remember(progress.readCount, progress.totalChapters, libraryItem.sourceLanguage) {
                formatMangaLibrarySubtitle(libraryItem)
            }
            val coverData =
                remember(manga.id, manga.source, manga.favorite, manga.thumbnailUrl, manga.coverLastModified) {
                    MangaCover(
                        mangaId = manga.id,
                        sourceId = manga.source,
                        isMangaFavorite = manga.favorite,
                        url = manga.thumbnailUrl,
                        lastModified = manga.coverLastModified,
                    )
                }
            CinematicLibraryGridItem(
                isSelected = progress.id in selectedIds,
                title = manga.title.takeIf { showTitle },
                subtitle = subtitle,
                progressFraction = progressFraction,
                coverData = coverData,
                onLongClick = { onLongClick(progress) },
                onClick = { onClick(progress) },
                coverAction = {
                    MangaLibraryQuickActionMenu(
                        libraryManga = progress,
                        modifier = Modifier.align(Alignment.TopEnd),
                        onResumeReading = onResumeReading,
                        onMarkMangaRead = onMarkMangaRead,
                        onChangeCategory = onChangeCategory,
                        onRemoveFromLibrary = onRemoveFromLibrary,
                    )
                },
            )
        }
    }
}
