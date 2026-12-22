package eu.kanade.presentation.library.manga

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.library.components.EntryListItem
import eu.kanade.presentation.library.components.GlobalSearchItem
import eu.kanade.tachiyomi.ui.library.manga.MangaLibraryItem
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.entries.manga.model.MangaCover
import tachiyomi.domain.library.manga.LibraryManga
import tachiyomi.presentation.core.components.FastScrollLazyColumn
import tachiyomi.presentation.core.util.plus

@Composable
internal fun MangaLibraryList(
    items: List<MangaLibraryItem>,
    entries: Int,
    containerHeight: Int,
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
    FastScrollLazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = contentPadding + PaddingValues(vertical = 8.dp),
    ) {
        if (!searchQuery.isNullOrEmpty()) {
            item(key = "global_search", contentType = "global_search") {
                GlobalSearchItem(
                    modifier = Modifier.fillMaxWidth(),
                    searchQuery = searchQuery,
                    onClick = onGlobalSearchClicked,
                )
            }
        }

        items(
            items = items,
            key = { it.libraryManga.id },
            contentType = { "manga_library_list_item" },
        ) { libraryItem ->
            val progress = libraryItem.libraryManga
            val manga = progress.manga
            val inSelectionMode = selection.isNotEmpty()
            val subtitle = remember(
                progress.readCount,
                progress.totalChapters,
                progress.bookmarkCount,
                libraryItem.sourceLanguage,
            ) {
                formatMangaLibrarySubtitle(libraryItem, includeBookmarks = true, compactProgress = true)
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
            EntryListItem(
                isSelected = progress.id in selectedIds,
                inSelectionMode = inSelectionMode,
                title = manga.title,
                subtitle = subtitle,
                coverData = coverData,
                badge = {},
                onLongClick = { onLongClick(progress) },
                onClick = { onClick(progress) },
                trailingAction = {
                    MangaLibraryQuickActionMenu(
                        libraryManga = progress,
                        onResumeReading = onResumeReading,
                        onMarkMangaRead = onMarkMangaRead,
                        onChangeCategory = onChangeCategory,
                        onRemoveFromLibrary = onRemoveFromLibrary,
                    )
                },
                onClickContinueViewing = if (!inSelectionMode &&
                    onClickContinueReading != null &&
                    progress.unreadCount > 0
                ) {
                    { onClickContinueReading(progress) }
                } else {
                    null
                },
                entries = entries,
                containerHeight = containerHeight,
            )
        }
    }
}
