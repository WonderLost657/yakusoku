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

package eu.kanade.presentation.library.manga

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import eu.kanade.presentation.theme.CinematicEmptyState
import eu.kanade.presentation.theme.CinematicIconButton
import eu.kanade.tachiyomi.ui.library.manga.MangaLibraryItem
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.library.manga.LibraryManga
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource

@Composable
fun MangaLibraryEmptyState(
    onExplore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        CinematicEmptyState(
            title = stringResource(MR.strings.information_empty_library),
            subtitle = "Add manga from local folders or enabled sources to track chapters and reading progress.",
            icon = Icons.AutoMirrored.Outlined.MenuBook,
            actionText = "Explore sources",
            onActionClick = onExplore,
        )
    }
}

/**
 * Formats Manga library metadata in the same `read / total` style as Anime library cards.
 */
internal fun formatMangaLibrarySubtitle(
    item: MangaLibraryItem,
    includeBookmarks: Boolean = false,
    compactProgress: Boolean = false,
): String? {
    val libraryManga = item.libraryManga
    val totalCount = libraryManga.totalChapters
    val readCount = (totalCount - libraryManga.unreadCount).coerceAtLeast(0L)
    val parts = buildList {
        if (totalCount > 0L) {
            add(if (compactProgress) "$readCount/$totalCount" else "$readCount / $totalCount")
        }
        if (includeBookmarks && libraryManga.bookmarkCount > 0L) {
            add("${libraryManga.bookmarkCount} bookmarked")
        }
        if (item.sourceLanguage.isNotBlank()) {
            add(item.sourceLanguage)
        }
    }
    val separator = if (compactProgress) " · " else ", "
    return parts.joinToString(separator).ifBlank { null }
}

@Composable
internal fun MangaLibraryQuickActionMenu(
    libraryManga: LibraryManga,
    modifier: Modifier = Modifier,
    onResumeReading: ((LibraryManga) -> Unit)? = null,
    onMarkMangaRead: ((Manga, Boolean) -> Unit)? = null,
    onChangeCategory: ((Manga) -> Unit)? = null,
    onRemoveFromLibrary: ((Manga) -> Unit)? = null,
) {
    val canResume = onResumeReading != null && libraryManga.unreadCount > 0L
    val canMarkRead = onMarkMangaRead != null && libraryManga.totalChapters > 0L && libraryManga.unreadCount > 0L
    val canMarkUnread = onMarkMangaRead != null && libraryManga.totalChapters > 0L && libraryManga.readCount > 0L
    val hasAction = canResume || canMarkRead || canMarkUnread || onChangeCategory != null || onRemoveFromLibrary != null
    if (!hasAction) return

    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        CinematicIconButton(
            icon = Icons.Default.MoreVert,
            contentDescription = "Manga actions",
            onClick = { expanded = true },
            shape = CircleShape,
            containerColor = Color.Black.copy(alpha = 0.65f),
            tint = Color.White,
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            if (canResume) {
                DropdownMenuItem(
                    text = { Text("Resume reading") },
                    onClick = {
                        expanded = false
                        onResumeReading?.invoke(libraryManga)
                    },
                )
            }
            if (canMarkRead) {
                DropdownMenuItem(
                    text = { Text("Mark as read") },
                    onClick = {
                        expanded = false
                        onMarkMangaRead?.invoke(libraryManga.manga, true)
                    },
                )
            }
            if (canMarkUnread) {
                DropdownMenuItem(
                    text = { Text("Mark as unread") },
                    onClick = {
                        expanded = false
                        onMarkMangaRead?.invoke(libraryManga.manga, false)
                    },
                )
            }
            if (onChangeCategory != null) {
                DropdownMenuItem(
                    text = { Text("Categories") },
                    onClick = {
                        expanded = false
                        onChangeCategory(libraryManga.manga)
                    },
                )
            }
            if (onRemoveFromLibrary != null) {
                DropdownMenuItem(
                    text = { Text("Remove from library") },
                    onClick = {
                        expanded = false
                        onRemoveFromLibrary(libraryManga.manga)
                    },
                )
            }
        }
    }
}
