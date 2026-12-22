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

package eu.kanade.presentation.more

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.core.model.rememberScreenModel
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.presentation.category.components.ChangeCategoryDialog
import eu.kanade.presentation.entries.manga.DuplicateMangaDialog
import eu.kanade.presentation.history.HistoryDeleteAllDialog
import eu.kanade.presentation.history.HistoryDeleteDialog
import eu.kanade.presentation.history.manga.MangaHistoryScreen
import eu.kanade.presentation.more.stats.components.StatsMediaSwitcher
import eu.kanade.presentation.theme.CinematicSearchField
import eu.kanade.presentation.theme.CinematicTheme
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.cinematicMotionEnabled
import eu.kanade.tachiyomi.ui.browse.manga.migration.search.MigrateMangaDialog
import eu.kanade.tachiyomi.ui.browse.manga.migration.search.MigrateMangaDialogScreenModel
import eu.kanade.tachiyomi.ui.category.CategoriesTab
import eu.kanade.tachiyomi.ui.entries.manga.MangaScreen
import eu.kanade.tachiyomi.ui.history.manga.MangaHistoryScreenModel
import eu.kanade.tachiyomi.ui.reader.ReaderActivity
import kotlinx.coroutines.flow.collectLatest
import mihon.core.designsystem.utils.recommendedContentMaxWidth
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.domain.items.chapter.model.Chapter
import tachiyomi.i18n.MR

/**
 * Unified Cinematic Noir History screen combining Anime Watch History and Manga Reading History
 * under a shared Anime | Manga [StatsMediaSwitcher].
 */
class UnifiedHistoryScreen(
    private val initialIsManga: Boolean = false,
) : Screen {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        var selectedIsManga by rememberSaveable { mutableStateOf(initialIsManga) }
        var animeSearchOpen by rememberSaveable { mutableStateOf(false) }
        var mangaSearchOpen by rememberSaveable { mutableStateOf(false) }
        var animeHasHistory by remember { mutableStateOf(false) }
        var reloadTrigger by remember { mutableIntStateOf(0) }
        var exportTrigger by remember { mutableIntStateOf(0) }
        var clearAnimeTrigger by remember { mutableIntStateOf(0) }
        var clearMangaTrigger by remember { mutableIntStateOf(0) }

        UnifiedHistoryScaffold(
            selectedIsManga = selectedIsManga,
            onSelectMedia = { selectedIsManga = it },
            onBack = navigator::pop,
            searchOpen = if (selectedIsManga) mangaSearchOpen else animeSearchOpen,
            onToggleSearch = {
                if (selectedIsManga) mangaSearchOpen = !mangaSearchOpen else animeSearchOpen = !animeSearchOpen
            },
            onReloadAnime = { reloadTrigger++ },
            onExportAnime = { exportTrigger++ },
            onClearAll = {
                if (selectedIsManga) clearMangaTrigger++ else clearAnimeTrigger++
            },
            animeActionsEnabled = animeHasHistory,
            animeContent = {
                WatchHistoryScreen.HistoryContent(
                    embedded = true,
                    externalSearchOpen = animeSearchOpen,
                    reloadTrigger = reloadTrigger,
                    exportTrigger = exportTrigger,
                    clearAllTrigger = clearAnimeTrigger,
                    onHasAnyHistoryChange = { animeHasHistory = it },
                )
            },
            mangaContent = {
                val mangaModel = rememberScreenModel { MangaHistoryScreenModel() }
                EmbeddedMangaHistoryContent(
                    screenModel = mangaModel,
                    searchOpen = mangaSearchOpen,
                    clearAllTrigger = clearMangaTrigger,
                )
            },
        )
    }
}

@Composable
internal fun UnifiedHistoryScaffold(
    selectedIsManga: Boolean,
    onSelectMedia: (Boolean) -> Unit,
    onBack: () -> Unit,
    searchOpen: Boolean,
    onToggleSearch: () -> Unit,
    onReloadAnime: () -> Unit,
    onExportAnime: () -> Unit,
    onClearAll: () -> Unit,
    animeActionsEnabled: Boolean,
    animeContent: @Composable () -> Unit,
    mangaContent: @Composable () -> Unit,
) {
    val colors = CinematicTheme.colors
    val motionEnabled = cinematicMotionEnabled()
    val maxWidth = recommendedContentMaxWidth()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
            ),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(if (maxWidth != Dp.Unspecified) Modifier.widthIn(max = maxWidth) else Modifier),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.sizeIn(
                        minWidth = CinematicTokens.ControlTouchTarget,
                        minHeight = CinematicTokens.ControlTouchTarget,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "Back",
                        tint = CinematicTokens.TextPrimary,
                    )
                }
                Text(
                    text = "History",
                    style = CinematicTokens.ScreenHeadingStyle,
                    color = CinematicTokens.TextPrimary,
                    modifier = Modifier.weight(1f).padding(start = 4.dp),
                )
                if (!selectedIsManga) {
                    IconButton(onClick = onReloadAnime) {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = "Reload watch history",
                            tint = CinematicTokens.TextSecondary,
                        )
                    }
                    IconButton(onClick = onExportAnime, enabled = animeActionsEnabled) {
                        Icon(
                            imageVector = Icons.Outlined.Download,
                            contentDescription = "Export watch history",
                            tint = if (animeActionsEnabled) CinematicTokens.TextSecondary else colors.divider,
                        )
                    }
                    IconButton(onClick = onClearAll, enabled = animeActionsEnabled) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = "Clear watch history",
                            tint = if (animeActionsEnabled) CinematicTokens.TextSecondary else colors.divider,
                        )
                    }
                } else {
                    IconButton(onClick = onClearAll) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteSweep,
                            contentDescription = "Clear reading history",
                            tint = CinematicTokens.TextSecondary,
                        )
                    }
                }
                IconButton(onClick = onToggleSearch) {
                    Icon(
                        imageVector = if (searchOpen) Icons.Outlined.Close else Icons.Outlined.Search,
                        contentDescription = if (selectedIsManga) "Search reading history" else "Search watch history",
                        tint = CinematicTokens.TextSecondary,
                    )
                }
            }

            StatsMediaSwitcher(
                selectedIsManga = selectedIsManga,
                onSelect = onSelectMedia,
                modifier = Modifier.padding(
                    start = CinematicTokens.OuterMarginPhone,
                    end = CinematicTokens.OuterMarginPhone,
                    top = 8.dp,
                    bottom = 14.dp,
                ),
            )

            HorizontalDivider(color = colors.divider)

            AnimatedContent(
                targetState = selectedIsManga,
                transitionSpec = {
                    if (motionEnabled) {
                        fadeIn(
                            tween(CinematicTokens.DurationTabMs, easing = CinematicTokens.EasingDecelerate),
                        ) togetherWith
                            fadeOut(
                                tween(CinematicTokens.DurationSelectionMs, easing = CinematicTokens.EasingAccelerate),
                            )
                    } else {
                        EnterTransition.None togetherWith ExitTransition.None
                    }
                },
                label = "unifiedHistoryMediaContent",
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) { isManga ->
                if (isManga) {
                    mangaContent()
                } else {
                    animeContent()
                }
            }
        }
    }
}

@Composable
private fun EmbeddedMangaHistoryContent(
    screenModel: MangaHistoryScreenModel,
    searchOpen: Boolean,
    clearAllTrigger: Int,
) {
    val context = LocalContext.current
    val navigator = LocalNavigator.currentOrThrow
    val state by screenModel.state.collectAsState()
    val searchQuery by screenModel.query.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val colors = CinematicTheme.colors

    LaunchedEffect(searchOpen) {
        if (!searchOpen && !searchQuery.isNullOrEmpty()) {
            screenModel.search(null)
        }
    }
    LaunchedEffect(clearAllTrigger) {
        if (clearAllTrigger > 0) {
            screenModel.setDialog(MangaHistoryScreenModel.Dialog.DeleteAll)
        }
    }

    suspend fun openChapter(chapter: Chapter?) {
        if (chapter != null) {
            context.startActivity(ReaderActivity.newIntent(context, chapter.mangaId, chapter.id))
        } else {
            snackbarHostState.showSnackbar(context.stringResource(MR.strings.no_next_chapter))
        }
    }

    LaunchedEffect(Unit) {
        screenModel.events.collectLatest { event ->
            when (event) {
                MangaHistoryScreenModel.Event.InternalError ->
                    snackbarHostState.showSnackbar(context.stringResource(MR.strings.internal_error))
                MangaHistoryScreenModel.Event.HistoryCleared ->
                    snackbarHostState.showSnackbar(context.stringResource(MR.strings.clear_history_completed))
                is MangaHistoryScreenModel.Event.OpenChapter -> openChapter(event.chapter)
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(colors.canvas)) {
        AnimatedVisibility(visible = searchOpen) {
            Column {
                CinematicSearchField(
                    query = searchQuery.orEmpty(),
                    onQueryChange = { screenModel.search(it.ifEmpty { null }) },
                    label = "Search reading history",
                    placeholder = "Titles and chapters",
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                )
                HorizontalDivider(color = colors.divider)
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            MangaHistoryScreen(
                state = state,
                searchQuery = searchQuery,
                snackbarHostState = snackbarHostState,
                onClickCover = { navigator.push(MangaScreen(it)) },
                onClickResume = screenModel::getNextChapterForManga,
                onDialogChange = screenModel::setDialog,
                onClickFavorite = screenModel::addFavorite,
                onClearSearch = { screenModel.search(null) },
                contentPadding = PaddingValues(bottom = 24.dp),
            )
        }
    }

    val onDismissRequest = { screenModel.setDialog(null) }
    when (val dialog = state.dialog) {
        is MangaHistoryScreenModel.Dialog.Delete -> {
            HistoryDeleteDialog(
                onDismissRequest = onDismissRequest,
                onDelete = { all ->
                    if (all) {
                        screenModel.removeAllFromHistory(dialog.history.mangaId)
                    } else {
                        screenModel.removeFromHistory(dialog.history)
                    }
                },
                isManga = true,
            )
        }
        is MangaHistoryScreenModel.Dialog.DeleteAll -> {
            HistoryDeleteAllDialog(
                onDismissRequest = onDismissRequest,
                onDelete = screenModel::removeAllHistory,
                isManga = true,
            )
        }
        is MangaHistoryScreenModel.Dialog.DuplicateManga -> {
            DuplicateMangaDialog(
                onDismissRequest = onDismissRequest,
                onConfirm = { screenModel.addFavorite(dialog.manga) },
                onOpenManga = { navigator.push(MangaScreen(dialog.duplicate.id)) },
                onMigrate = { screenModel.showMigrateDialog(dialog.manga, dialog.duplicate) },
            )
        }
        is MangaHistoryScreenModel.Dialog.ChangeCategory -> {
            ChangeCategoryDialog(
                initialSelection = dialog.initialSelection,
                onDismissRequest = onDismissRequest,
                onEditCategories = {
                    navigator.push(CategoriesTab)
                    CategoriesTab.showMangaCategory()
                },
                onConfirm = { include, _ ->
                    screenModel.moveMangaToCategoriesAndAddToLibrary(dialog.manga, include)
                },
            )
        }
        is MangaHistoryScreenModel.Dialog.Migrate -> {
            MigrateMangaDialog(
                oldManga = dialog.oldManga,
                newManga = dialog.newManga,
                screenModel = MigrateMangaDialogScreenModel(),
                onDismissRequest = onDismissRequest,
                onClickTitle = { navigator.push(MangaScreen(dialog.oldManga.id)) },
                onPopScreen = { navigator.replace(MangaScreen(dialog.newManga.id)) },
            )
        }
        null -> {}
    }
}
