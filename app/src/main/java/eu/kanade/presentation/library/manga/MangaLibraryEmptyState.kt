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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import eu.kanade.presentation.theme.CinematicEmptyState
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.ui.library.manga.MangaLibraryItem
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
 * Formats library card metadata without fabricating total series counts or completion percentages.
 * Distinguishes caught up on currently known chapters from completed publications.
 */
internal fun formatMangaLibrarySubtitle(
    item: MangaLibraryItem,
    includeBookmarks: Boolean = false,
): String? {
    val libraryManga = item.libraryManga
    val parts = buildList {
        if (item.showUnreadBadge) {
            when {
                libraryManga.unreadCount > 0L -> add("${libraryManga.unreadCount} unread")
                libraryManga.totalChapters > 0L -> {
                    val status = libraryManga.manga.status.toInt()
                    val caughtUpLabel = if (status == SManga.COMPLETED || status == SManga.PUBLISHING_FINISHED) {
                        "Completed"
                    } else {
                        "Caught up"
                    }
                    add(caughtUpLabel)
                }
            }
        }
        if (includeBookmarks && libraryManga.bookmarkCount > 0L) {
            add("${libraryManga.bookmarkCount} bookmarked")
        }
        if (item.isLocal) {
            add("Local")
        } else if (item.sourceLanguage.isNotBlank()) {
            add(item.sourceLanguage.uppercase())
        }
    }
    return parts.joinToString(" · ").ifBlank { null }
}
