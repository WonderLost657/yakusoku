package eu.kanade.presentation.more.settings.screen

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Autorenew
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Label
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SwipeLeft
import androidx.compose.material.icons.outlined.SwipeRight
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Update
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.fastMap
import androidx.core.content.ContextCompat
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.Navigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.domain.schedule.service.AiringNotificationPreferences
import eu.kanade.presentation.category.visualName
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.more.settings.Preference
import eu.kanade.presentation.more.settings.screen.account.SettingsGroup
import eu.kanade.presentation.more.settings.screen.account.SettingsRowDivider
import eu.kanade.presentation.more.settings.widget.TriStateListDialog
import eu.kanade.presentation.theme.CinematicTheme
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.KineticDialog
import eu.kanade.presentation.theme.cinematicCardAction
import eu.kanade.presentation.theme.cinematicRadioColors
import eu.kanade.presentation.theme.cinematicSwitchColors
import eu.kanade.presentation.util.LocalBackPress
import eu.kanade.tachiyomi.data.library.anime.AnimeLibraryUpdateJob
import eu.kanade.tachiyomi.data.library.manga.MangaLibraryUpdateJob
import eu.kanade.tachiyomi.data.notification.airing.EpisodeAiringNotificationJob
import eu.kanade.tachiyomi.ui.category.CategoriesTab
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.coroutines.launch
import mihon.core.designsystem.utils.recommendedContentMaxWidth
import tachiyomi.domain.category.anime.interactor.GetAnimeCategories
import tachiyomi.domain.category.manga.interactor.GetMangaCategories
import tachiyomi.domain.category.manga.interactor.ResetMangaCategoryFlags
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.domain.library.service.LibraryPreferences.Companion.DEVICE_CHARGING
import tachiyomi.domain.library.service.LibraryPreferences.Companion.DEVICE_NETWORK_NOT_METERED
import tachiyomi.domain.library.service.LibraryPreferences.Companion.DEVICE_ONLY_ON_WIFI
import tachiyomi.domain.library.service.LibraryPreferences.Companion.ENTRY_HAS_UNVIEWED
import tachiyomi.domain.library.service.LibraryPreferences.Companion.ENTRY_NON_COMPLETED
import tachiyomi.domain.library.service.LibraryPreferences.Companion.ENTRY_NON_VIEWED
import tachiyomi.domain.library.service.LibraryPreferences.Companion.ENTRY_OUTSIDE_RELEASE_PERIOD
import tachiyomi.domain.library.service.LibraryPreferences.Companion.MARK_DUPLICATE_CHAPTER_READ_EXISTING
import tachiyomi.domain.library.service.LibraryPreferences.Companion.MARK_DUPLICATE_CHAPTER_READ_NEW
import tachiyomi.domain.library.service.LibraryPreferences.Companion.MARK_DUPLICATE_EPISODE_SEEN_EXISTING
import tachiyomi.domain.library.service.LibraryPreferences.Companion.MARK_DUPLICATE_EPISODE_SEEN_NEW
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

internal fun countUserCategories(categories: List<Category>): Int =
    categories.count { !it.isSystemCategory }

internal fun formatUpdateCadenceLabel(intervalHours: Int): String = when (intervalHours) {
    0 -> "Manual"
    1 -> "Every hour"
    6 -> "Every 6 hours"
    168 -> "Weekly"
    else -> "Every ${intervalHours}h"
}

internal fun formatUpdateCadenceOverviewText(intervalHours: Int): String =
    "Updates: ${formatUpdateCadenceLabel(intervalHours)}"

internal fun formatMultiSelectSummary(
    selected: Set<String>,
    entries: List<Pair<String, String>>,
    emptyLabel: String = "None",
    allLabel: String = "All",
): String {
    val matchedLabels = entries.mapNotNull { (key, label) ->
        if (key in selected) label else null
    }
    return when {
        matchedLabels.isEmpty() -> emptyLabel
        matchedLabels.size == entries.size -> allLabel
        matchedLabels.size == 1 -> matchedLabels.first()
        else -> "${matchedLabels.size} selected"
    }
}

private enum class LibraryDialog {
    DEFAULT_ANIME_CATEGORY,
    DEFAULT_MANGA_CATEGORY,
    AUTO_UPDATE_INTERVAL,
    DEVICE_RESTRICTIONS,
    ANIME_UPDATE_CATEGORIES,
    MANGA_UPDATE_CATEGORIES,
    SMART_UPDATE,
    EPISODE_SWIPE_START,
    EPISODE_SWIPE_END,
    DUPLICATE_EPISODES,
    CHAPTER_SWIPE_START,
    CHAPTER_SWIPE_END,
    DUPLICATE_CHAPTERS,
}

object SettingsLibraryScreen : SearchableSettings {

    @Composable
    @ReadOnlyComposable
    override fun getTitleRes() = MR.strings.pref_category_library

    @Composable
    override fun Content() {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val handleBack = LocalBackPress.current
        val navigator = LocalNavigator.currentOrThrow
        val onBackPressed: (() -> Unit)? = handleBack ?: navigator.takeIf { it.canPop }?.let {
            {
                it.pop()
                Unit
            }
        }

        val getMangaCategories = remember { Injekt.get<GetMangaCategories>() }
        val allMangaCategories by getMangaCategories.subscribe().collectAsState(initial = emptyList())
        val getAnimeCategories = remember { Injekt.get<GetAnimeCategories>() }
        val allAnimeCategories by getAnimeCategories.subscribe().collectAsState(initial = emptyList())
        val libraryPreferences = remember { Injekt.get<LibraryPreferences>() }
        val airingPreferences = remember { Injekt.get<AiringNotificationPreferences>() }

        val userAnimeCategoriesCount = remember(allAnimeCategories) { countUserCategories(allAnimeCategories) }
        val userMangaCategoriesCount = remember(allMangaCategories) { countUserCategories(allMangaCategories) }

        val defaultAnimeCategoryPref = remember(libraryPreferences) { libraryPreferences.defaultAnimeCategory() }
        val defaultMangaCategoryPref = remember(libraryPreferences) { libraryPreferences.defaultMangaCategory() }
        val categorizedDisplayPref = remember(libraryPreferences) { libraryPreferences.categorizedDisplaySettings() }
        val hideHiddenCategoriesPref =
            remember(libraryPreferences) { libraryPreferences.hideHiddenCategoriesSettings() }
        val airingNotificationsPref = remember(airingPreferences) { airingPreferences.airingNotificationsEnabled() }
        val autoUpdateIntervalPref = remember(libraryPreferences) { libraryPreferences.autoUpdateInterval() }
        val deviceRestrictionsPref = remember(libraryPreferences) { libraryPreferences.autoUpdateDeviceRestrictions() }
        val animeUpdateCategoriesPref = remember(libraryPreferences) { libraryPreferences.animeUpdateCategories() }
        val animeUpdateExcludePref = remember(libraryPreferences) { libraryPreferences.animeUpdateCategoriesExclude() }
        val mangaUpdateCategoriesPref = remember(libraryPreferences) { libraryPreferences.mangaUpdateCategories() }
        val mangaUpdateExcludePref = remember(libraryPreferences) { libraryPreferences.mangaUpdateCategoriesExclude() }
        val itemRestrictionsPref = remember(libraryPreferences) { libraryPreferences.autoUpdateItemRestrictions() }
        val autoUpdateMetadataPref = remember(libraryPreferences) { libraryPreferences.autoUpdateMetadata() }
        val showUpdatesBadgePref = remember(libraryPreferences) { libraryPreferences.newShowUpdatesCount() }
        val updateSeasonOnRefreshPref = remember(libraryPreferences) { libraryPreferences.updateSeasonOnRefresh() }
        val updateSeasonOnLibraryPref =
            remember(libraryPreferences) { libraryPreferences.updateSeasonOnLibraryUpdate() }
        val swipeEpisodeStartPref = remember(libraryPreferences) { libraryPreferences.swipeEpisodeStartAction() }
        val swipeEpisodeEndPref = remember(libraryPreferences) { libraryPreferences.swipeEpisodeEndAction() }
        val duplicateEpisodesPref = remember(libraryPreferences) { libraryPreferences.markDuplicateSeenEpisodeAsSeen() }
        val swipeChapterStartPref = remember(libraryPreferences) { libraryPreferences.swipeChapterStartAction() }
        val swipeChapterEndPref = remember(libraryPreferences) { libraryPreferences.swipeChapterEndAction() }
        val duplicateChaptersPref = remember(libraryPreferences) { libraryPreferences.markDuplicateReadChapterAsRead() }

        val defaultAnimeCategory by defaultAnimeCategoryPref.collectAsState()
        val defaultMangaCategory by defaultMangaCategoryPref.collectAsState()
        val categorizedDisplay by categorizedDisplayPref.collectAsState()
        val hideHiddenCategories by hideHiddenCategoriesPref.collectAsState()
        val airingNotifications by airingNotificationsPref.collectAsState()
        val autoUpdateInterval by autoUpdateIntervalPref.collectAsState()
        val deviceRestrictions by deviceRestrictionsPref.collectAsState()
        val includedAnime by animeUpdateCategoriesPref.collectAsState()
        val excludedAnime by animeUpdateExcludePref.collectAsState()
        val includedManga by mangaUpdateCategoriesPref.collectAsState()
        val excludedManga by mangaUpdateExcludePref.collectAsState()
        val itemRestrictions by itemRestrictionsPref.collectAsState()
        val autoUpdateMetadata by autoUpdateMetadataPref.collectAsState()
        val showUpdatesBadge by showUpdatesBadgePref.collectAsState()
        val updateSeasonOnRefresh by updateSeasonOnRefreshPref.collectAsState()
        val updateSeasonOnLibrary by updateSeasonOnLibraryPref.collectAsState()
        val swipeEpisodeStart by swipeEpisodeStartPref.collectAsState()
        val swipeEpisodeEnd by swipeEpisodeEndPref.collectAsState()
        val duplicateEpisodes by duplicateEpisodesPref.collectAsState()
        val swipeChapterStart by swipeChapterStartPref.collectAsState()
        val swipeChapterEnd by swipeChapterEndPref.collectAsState()
        val duplicateChapters by duplicateChaptersPref.collectAsState()

        val defaultCategorySummary = stringResource(MR.strings.default_category_summary)
        val animeCategoryEntries = listOf(defaultAnimeCategoryPref.defaultValue() to defaultCategorySummary) +
            allAnimeCategories.fastMap { it.id.toInt() to it.visualName }
        val mangaCategoryEntries = listOf(defaultMangaCategoryPref.defaultValue() to defaultCategorySummary) +
            allMangaCategories.fastMap { it.id.toInt() to it.visualName }

        val updateIntervalEntries = listOf(
            0 to stringResource(MR.strings.update_never),
            1 to "Every hour",
            6 to stringResource(MR.strings.update_6hour),
            12 to stringResource(MR.strings.update_12hour),
            24 to stringResource(MR.strings.update_24hour),
            48 to stringResource(MR.strings.update_48hour),
            72 to stringResource(MR.strings.update_72hour),
            168 to stringResource(MR.strings.update_weekly),
        )
        val deviceRestrictionEntries = listOf(
            DEVICE_ONLY_ON_WIFI to stringResource(MR.strings.connected_to_wifi),
            DEVICE_NETWORK_NOT_METERED to stringResource(MR.strings.network_not_metered),
            DEVICE_CHARGING to stringResource(MR.strings.charging),
        )
        val smartUpdateEntries = listOf(
            ENTRY_HAS_UNVIEWED to stringResource(AYMR.strings.pref_update_only_completely_read),
            ENTRY_NON_VIEWED to stringResource(MR.strings.pref_update_only_started),
            ENTRY_NON_COMPLETED to stringResource(MR.strings.pref_update_only_non_completed),
            ENTRY_OUTSIDE_RELEASE_PERIOD to stringResource(MR.strings.pref_update_only_in_release_period),
        )
        val episodeSwipeEntries = listOf(
            LibraryPreferences.EpisodeSwipeAction.Disabled to stringResource(MR.strings.disabled),
            LibraryPreferences.EpisodeSwipeAction.ToggleBookmark to stringResource(
                AYMR.strings.action_bookmark_episode,
            ),
            LibraryPreferences.EpisodeSwipeAction.ToggleFillermark to
                stringResource(AYMR.strings.action_fillermark_episode),
            LibraryPreferences.EpisodeSwipeAction.ToggleSeen to stringResource(AYMR.strings.action_mark_as_seen),
        )
        val chapterSwipeEntries = listOf(
            LibraryPreferences.ChapterSwipeAction.Disabled to stringResource(MR.strings.disabled),
            LibraryPreferences.ChapterSwipeAction.ToggleBookmark to stringResource(MR.strings.action_bookmark),
            LibraryPreferences.ChapterSwipeAction.ToggleRead to stringResource(MR.strings.action_mark_as_read),
        )
        val duplicateEpisodeEntries = listOf(
            MARK_DUPLICATE_EPISODE_SEEN_EXISTING to
                stringResource(AYMR.strings.pref_mark_duplicate_seen_episode_seen_existing),
            MARK_DUPLICATE_EPISODE_SEEN_NEW to
                stringResource(AYMR.strings.pref_mark_duplicate_seen_episode_seen_new),
        )
        val duplicateChapterEntries = listOf(
            MARK_DUPLICATE_CHAPTER_READ_EXISTING to
                stringResource(MR.strings.pref_mark_duplicate_read_chapter_read_existing),
            MARK_DUPLICATE_CHAPTER_READ_NEW to
                stringResource(MR.strings.pref_mark_duplicate_read_chapter_read_new),
        )

        var activeDialog by rememberSaveable { mutableStateOf<LibraryDialog?>(null) }

        when (activeDialog) {
            LibraryDialog.DEFAULT_ANIME_CATEGORY -> {
                LibraryRadioDialog(
                    title = stringResource(AYMR.strings.default_anime_category),
                    icon = Icons.Outlined.Label,
                    entries = animeCategoryEntries,
                    selected = defaultAnimeCategory,
                    onSelect = {
                        defaultAnimeCategoryPref.set(it)
                        activeDialog = null
                    },
                    onDismiss = { activeDialog = null },
                )
            }
            LibraryDialog.DEFAULT_MANGA_CATEGORY -> {
                LibraryRadioDialog(
                    title = stringResource(AYMR.strings.default_manga_category),
                    icon = Icons.Outlined.BookmarkBorder,
                    entries = mangaCategoryEntries,
                    selected = defaultMangaCategory,
                    onSelect = {
                        defaultMangaCategoryPref.set(it)
                        activeDialog = null
                    },
                    onDismiss = { activeDialog = null },
                )
            }
            LibraryDialog.AUTO_UPDATE_INTERVAL -> {
                LibraryRadioDialog(
                    title = stringResource(MR.strings.pref_library_update_interval),
                    icon = Icons.Outlined.Update,
                    entries = updateIntervalEntries,
                    selected = autoUpdateInterval,
                    onSelect = {
                        autoUpdateIntervalPref.set(it)
                        MangaLibraryUpdateJob.setupTask(context, it, forceUpdate = true)
                        AnimeLibraryUpdateJob.setupTask(context, it, forceUpdate = true)
                        activeDialog = null
                    },
                    onDismiss = { activeDialog = null },
                )
            }
            LibraryDialog.DEVICE_RESTRICTIONS -> {
                LibraryMultiSelectDialog(
                    title = stringResource(MR.strings.pref_library_update_restriction),
                    icon = Icons.Outlined.Wifi,
                    entries = deviceRestrictionEntries,
                    initialSelected = deviceRestrictions,
                    onConfirm = { newSelected ->
                        deviceRestrictionsPref.set(newSelected)
                        // Post to event looper so scheduled jobs read the updated preference value.
                        ContextCompat.getMainExecutor(context).execute {
                            MangaLibraryUpdateJob.setupTask(context, forceUpdate = true)
                            AnimeLibraryUpdateJob.setupTask(context, forceUpdate = true)
                        }
                        activeDialog = null
                    },
                    onDismiss = { activeDialog = null },
                )
            }
            LibraryDialog.ANIME_UPDATE_CATEGORIES -> {
                TriStateListDialog(
                    title = stringResource(AYMR.strings.anime_categories),
                    message = stringResource(AYMR.strings.pref_anime_library_update_categories_details),
                    items = allAnimeCategories,
                    initialChecked = includedAnime.mapNotNull { id ->
                        allAnimeCategories.find { it.id.toString() == id }
                    },
                    initialInversed = excludedAnime.mapNotNull { id ->
                        allAnimeCategories.find { it.id.toString() == id }
                    },
                    itemLabel = { it.visualName },
                    onDismissRequest = { activeDialog = null },
                    onValueChanged = { newIncluded, newExcluded ->
                        animeUpdateCategoriesPref.set(newIncluded.map { it.id.toString() }.toSet())
                        animeUpdateExcludePref.set(newExcluded.map { it.id.toString() }.toSet())
                        activeDialog = null
                    },
                )
            }
            LibraryDialog.MANGA_UPDATE_CATEGORIES -> {
                TriStateListDialog(
                    title = stringResource(AYMR.strings.manga_categories),
                    message = stringResource(AYMR.strings.pref_manga_library_update_categories_details),
                    items = allMangaCategories,
                    initialChecked = includedManga.mapNotNull { id ->
                        allMangaCategories.find { it.id.toString() == id }
                    },
                    initialInversed = excludedManga.mapNotNull { id ->
                        allMangaCategories.find { it.id.toString() == id }
                    },
                    itemLabel = { it.visualName },
                    onDismissRequest = { activeDialog = null },
                    onValueChanged = { newIncluded, newExcluded ->
                        mangaUpdateCategoriesPref.set(newIncluded.map { it.id.toString() }.toSet())
                        mangaUpdateExcludePref.set(newExcluded.map { it.id.toString() }.toSet())
                        activeDialog = null
                    },
                )
            }
            LibraryDialog.SMART_UPDATE -> {
                LibraryMultiSelectDialog(
                    title = stringResource(MR.strings.pref_library_update_smart_update),
                    icon = Icons.Outlined.AutoAwesome,
                    entries = smartUpdateEntries,
                    initialSelected = itemRestrictions,
                    onConfirm = { newSelected ->
                        itemRestrictionsPref.set(newSelected)
                        activeDialog = null
                    },
                    onDismiss = { activeDialog = null },
                )
            }
            LibraryDialog.EPISODE_SWIPE_START -> {
                LibraryRadioDialog(
                    title = stringResource(AYMR.strings.pref_episode_swipe_start),
                    icon = Icons.Outlined.SwipeRight,
                    entries = episodeSwipeEntries,
                    selected = swipeEpisodeStart,
                    onSelect = {
                        swipeEpisodeStartPref.set(it)
                        activeDialog = null
                    },
                    onDismiss = { activeDialog = null },
                )
            }
            LibraryDialog.EPISODE_SWIPE_END -> {
                LibraryRadioDialog(
                    title = stringResource(AYMR.strings.pref_episode_swipe_end),
                    icon = Icons.Outlined.SwipeLeft,
                    entries = episodeSwipeEntries,
                    selected = swipeEpisodeEnd,
                    onSelect = {
                        swipeEpisodeEndPref.set(it)
                        activeDialog = null
                    },
                    onDismiss = { activeDialog = null },
                )
            }
            LibraryDialog.DUPLICATE_EPISODES -> {
                LibraryMultiSelectDialog(
                    title = stringResource(AYMR.strings.pref_mark_duplicate_seen_episode_seen),
                    icon = Icons.Outlined.DoneAll,
                    entries = duplicateEpisodeEntries,
                    initialSelected = duplicateEpisodes,
                    onConfirm = { newSelected ->
                        duplicateEpisodesPref.set(newSelected)
                        activeDialog = null
                    },
                    onDismiss = { activeDialog = null },
                )
            }
            LibraryDialog.CHAPTER_SWIPE_START -> {
                LibraryRadioDialog(
                    title = stringResource(MR.strings.pref_chapter_swipe_start),
                    icon = Icons.Outlined.SwipeRight,
                    entries = chapterSwipeEntries,
                    selected = swipeChapterStart,
                    onSelect = {
                        swipeChapterStartPref.set(it)
                        activeDialog = null
                    },
                    onDismiss = { activeDialog = null },
                )
            }
            LibraryDialog.CHAPTER_SWIPE_END -> {
                LibraryRadioDialog(
                    title = stringResource(MR.strings.pref_chapter_swipe_end),
                    icon = Icons.Outlined.SwipeLeft,
                    entries = chapterSwipeEntries,
                    selected = swipeChapterEnd,
                    onSelect = {
                        swipeChapterEndPref.set(it)
                        activeDialog = null
                    },
                    onDismiss = { activeDialog = null },
                )
            }
            LibraryDialog.DUPLICATE_CHAPTERS -> {
                LibraryMultiSelectDialog(
                    title = stringResource(MR.strings.pref_mark_duplicate_read_chapter_read),
                    icon = Icons.Outlined.DoneAll,
                    entries = duplicateChapterEntries,
                    initialSelected = duplicateChapters,
                    onConfirm = { newSelected ->
                        duplicateChaptersPref.set(newSelected)
                        activeDialog = null
                    },
                    onDismiss = { activeDialog = null },
                )
            }
            null -> Unit
        }

        val openAnimeCategories = {
            navigator.push(CategoriesTab)
        }
        val openMangaCategories = {
            navigator.push(CategoriesTab)
            CategoriesTab.showMangaCategory()
        }

        val maxWidth = recommendedContentMaxWidth()

        Scaffold(
            containerColor = CinematicTheme.colors.canvas,
            topBar = { scrollBehavior ->
                AppBar(
                    title = stringResource(MR.strings.pref_category_library),
                    navigateUp = onBackPressed,
                    scrollBehavior = scrollBehavior,
                )
            },
        ) { contentPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(CinematicTheme.colors.canvas),
                contentAlignment = Alignment.TopCenter,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (maxWidth != Dp.Unspecified) Modifier.widthIn(max = maxWidth) else Modifier)
                        .padding(contentPadding)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = CinematicTokens.OuterMarginPhone, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    LibraryOverviewCard(
                        animeCategoryCount = userAnimeCategoriesCount,
                        mangaCategoryCount = userMangaCategoriesCount,
                        autoUpdateInterval = autoUpdateInterval,
                        onOpenAnimeCategories = openAnimeCategories,
                        onOpenMangaCategories = openMangaCategories,
                    )

                    LibrarySectionLabel("Categories & Display")
                    SettingsGroup {
                        LibraryNavRow(
                            title = stringResource(AYMR.strings.action_edit_anime_categories),
                            icon = Icons.Outlined.VideoLibrary,
                            badgeText = userAnimeCategoriesCount.toString(),
                            onClick = openAnimeCategories,
                        )
                        SettingsRowDivider()
                        LibraryValueRow(
                            title = stringResource(AYMR.strings.default_anime_category),
                            icon = Icons.Outlined.Label,
                            valueText = animeCategoryEntries.firstOrNull { it.first == defaultAnimeCategory }?.second
                                ?: defaultCategorySummary,
                            onClick = { activeDialog = LibraryDialog.DEFAULT_ANIME_CATEGORY },
                        )
                        SettingsRowDivider()
                        LibraryNavRow(
                            title = stringResource(AYMR.strings.action_edit_manga_categories),
                            icon = Icons.Outlined.Book,
                            badgeText = userMangaCategoriesCount.toString(),
                            onClick = openMangaCategories,
                        )
                        SettingsRowDivider()
                        LibraryValueRow(
                            title = stringResource(AYMR.strings.default_manga_category),
                            icon = Icons.Outlined.BookmarkBorder,
                            valueText = mangaCategoryEntries.firstOrNull { it.first == defaultMangaCategory }?.second
                                ?: defaultCategorySummary,
                            onClick = { activeDialog = LibraryDialog.DEFAULT_MANGA_CATEGORY },
                        )
                        SettingsRowDivider()
                        LibrarySwitchRow(
                            title = stringResource(MR.strings.categorized_display_settings),
                            icon = Icons.Outlined.GridView,
                            checked = categorizedDisplay,
                            onCheckedChange = { enabled ->
                                categorizedDisplayPref.set(enabled)
                                if (!enabled) {
                                    scope.launch {
                                        Injekt.get<ResetMangaCategoryFlags>().await()
                                    }
                                }
                            },
                        )
                        SettingsRowDivider()
                        LibrarySwitchRow(
                            title = stringResource(AYMR.strings.pref_category_hide_hidden),
                            icon = Icons.Outlined.VisibilityOff,
                            checked = hideHiddenCategories,
                            onCheckedChange = { hideHiddenCategoriesPref.set(it) },
                        )
                    }

                    LibrarySectionLabel("Global Updates")
                    SettingsGroup {
                        LibrarySwitchRow(
                            title = stringResource(AYMR.strings.pref_airing_notifications),
                            subtitle = stringResource(AYMR.strings.pref_airing_notifications_summary),
                            icon = Icons.Outlined.NotificationsActive,
                            checked = airingNotifications,
                            onCheckedChange = { enabled ->
                                airingNotificationsPref.set(enabled)
                                EpisodeAiringNotificationJob.setupTask(context, enabled)
                            },
                        )
                        SettingsRowDivider()
                        LibraryValueRow(
                            title = stringResource(MR.strings.pref_library_update_interval),
                            icon = Icons.Outlined.Update,
                            valueText = formatUpdateCadenceLabel(autoUpdateInterval),
                            onClick = { activeDialog = LibraryDialog.AUTO_UPDATE_INTERVAL },
                        )
                        SettingsRowDivider()
                        LibraryValueRow(
                            title = stringResource(MR.strings.pref_library_update_restriction),
                            subtitle = stringResource(MR.strings.restrictions),
                            icon = Icons.Outlined.Wifi,
                            valueText = formatMultiSelectSummary(deviceRestrictions, deviceRestrictionEntries),
                            enabled = autoUpdateInterval > 0,
                            onClick = { activeDialog = LibraryDialog.DEVICE_RESTRICTIONS },
                        )
                        SettingsRowDivider()
                        LibraryNavRow(
                            title = stringResource(AYMR.strings.anime_categories),
                            subtitle = getCategoriesLabel(
                                allCategories = allAnimeCategories,
                                included = includedAnime,
                                excluded = excludedAnime,
                            ),
                            subtitleMaxLines = 2,
                            icon = Icons.Outlined.VideoLibrary,
                            onClick = { activeDialog = LibraryDialog.ANIME_UPDATE_CATEGORIES },
                        )
                        SettingsRowDivider()
                        LibraryNavRow(
                            title = stringResource(AYMR.strings.manga_categories),
                            subtitle = getCategoriesLabel(
                                allCategories = allMangaCategories,
                                included = includedManga,
                                excluded = excludedManga,
                            ),
                            subtitleMaxLines = 2,
                            icon = Icons.Outlined.Book,
                            onClick = { activeDialog = LibraryDialog.MANGA_UPDATE_CATEGORIES },
                        )
                        SettingsRowDivider()
                        LibraryValueRow(
                            title = stringResource(MR.strings.pref_library_update_smart_update),
                            icon = Icons.Outlined.AutoAwesome,
                            valueText = formatMultiSelectSummary(itemRestrictions, smartUpdateEntries),
                            onClick = { activeDialog = LibraryDialog.SMART_UPDATE },
                        )
                        SettingsRowDivider()
                        LibrarySwitchRow(
                            title = stringResource(MR.strings.pref_library_update_refresh_metadata),
                            subtitle = stringResource(MR.strings.pref_library_update_refresh_metadata_summary),
                            icon = Icons.Outlined.Sync,
                            checked = autoUpdateMetadata,
                            onCheckedChange = { autoUpdateMetadataPref.set(it) },
                        )
                        SettingsRowDivider()
                        LibrarySwitchRow(
                            title = stringResource(AYMR.strings.pref_library_update_show_tab_badge),
                            icon = Icons.Outlined.Notifications,
                            checked = showUpdatesBadge,
                            onCheckedChange = { showUpdatesBadgePref.set(it) },
                        )
                    }

                    LibrarySectionLabel("Anime & Episodes")
                    SettingsGroup {
                        LibrarySwitchRow(
                            title = stringResource(AYMR.strings.pref_update_seasons_refresh),
                            icon = Icons.Outlined.Refresh,
                            checked = updateSeasonOnRefresh,
                            onCheckedChange = { updateSeasonOnRefreshPref.set(it) },
                        )
                        SettingsRowDivider()
                        LibrarySwitchRow(
                            title = stringResource(AYMR.strings.pref_update_seasons_update),
                            icon = Icons.Outlined.Autorenew,
                            checked = updateSeasonOnLibrary,
                            onCheckedChange = { updateSeasonOnLibraryPref.set(it) },
                        )
                        SettingsRowDivider()
                        LibraryValueRow(
                            title = stringResource(AYMR.strings.pref_episode_swipe_start),
                            icon = Icons.Outlined.SwipeRight,
                            valueText = episodeSwipeEntries.firstOrNull {
                                it.first == swipeEpisodeStart
                            }?.second.orEmpty(),
                            onClick = { activeDialog = LibraryDialog.EPISODE_SWIPE_START },
                        )
                        SettingsRowDivider()
                        LibraryValueRow(
                            title = stringResource(AYMR.strings.pref_episode_swipe_end),
                            icon = Icons.Outlined.SwipeLeft,
                            valueText = episodeSwipeEntries.firstOrNull {
                                it.first == swipeEpisodeEnd
                            }?.second.orEmpty(),
                            onClick = { activeDialog = LibraryDialog.EPISODE_SWIPE_END },
                        )
                        SettingsRowDivider()
                        LibraryValueRow(
                            title = stringResource(AYMR.strings.pref_mark_duplicate_seen_episode_seen),
                            icon = Icons.Outlined.DoneAll,
                            valueText = formatMultiSelectSummary(duplicateEpisodes, duplicateEpisodeEntries),
                            onClick = { activeDialog = LibraryDialog.DUPLICATE_EPISODES },
                        )
                    }

                    LibrarySectionLabel("Manga & Chapters")
                    SettingsGroup {
                        LibraryValueRow(
                            title = stringResource(MR.strings.pref_chapter_swipe_start),
                            icon = Icons.Outlined.SwipeRight,
                            valueText = chapterSwipeEntries.firstOrNull {
                                it.first == swipeChapterStart
                            }?.second.orEmpty(),
                            onClick = { activeDialog = LibraryDialog.CHAPTER_SWIPE_START },
                        )
                        SettingsRowDivider()
                        LibraryValueRow(
                            title = stringResource(MR.strings.pref_chapter_swipe_end),
                            icon = Icons.Outlined.SwipeLeft,
                            valueText = chapterSwipeEntries.firstOrNull {
                                it.first == swipeChapterEnd
                            }?.second.orEmpty(),
                            onClick = { activeDialog = LibraryDialog.CHAPTER_SWIPE_END },
                        )
                        SettingsRowDivider()
                        LibraryValueRow(
                            title = stringResource(MR.strings.pref_mark_duplicate_read_chapter_read),
                            icon = Icons.Outlined.DoneAll,
                            valueText = formatMultiSelectSummary(duplicateChapters, duplicateChapterEntries),
                            onClick = { activeDialog = LibraryDialog.DUPLICATE_CHAPTERS },
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                }
            }
        }
    }

    @Composable
    override fun getPreferences(): List<Preference> {
        val getCategories = remember { Injekt.get<GetMangaCategories>() }
        val allCategories by getCategories.subscribe().collectAsState(initial = emptyList())
        val getAnimeCategories = remember { Injekt.get<GetAnimeCategories>() }
        val allAnimeCategories by getAnimeCategories.subscribe().collectAsState(initial = emptyList())
        val libraryPreferences = remember { Injekt.get<LibraryPreferences>() }

        return listOf(
            getCategoriesGroup(
                LocalNavigator.currentOrThrow,
                allCategories,
                allAnimeCategories,
                libraryPreferences,
            ),
            getGlobalUpdateGroup(allCategories, allAnimeCategories, libraryPreferences),
            getSeasonBehaviorGroup(libraryPreferences),
            getAnimeBehaviorGroup(libraryPreferences),
            getBehaviorGroup(libraryPreferences),
        )
    }

    @Composable
    private fun getCategoriesGroup(
        navigator: Navigator,
        allCategories: List<Category>,
        allAnimeCategories: List<Category>,
        libraryPreferences: LibraryPreferences,
    ): Preference.PreferenceGroup {
        val scope = rememberCoroutineScope()
        val userCategoriesCount = countUserCategories(allCategories)
        val userAnimeCategoriesCount = countUserCategories(allAnimeCategories)

        // For default category
        val mangaIds = listOf(libraryPreferences.defaultMangaCategory().defaultValue()) +
            allCategories.fastMap { it.id.toInt() }
        val animeIds = listOf(libraryPreferences.defaultAnimeCategory().defaultValue()) +
            allAnimeCategories.fastMap { it.id.toInt() }

        val mangaLabels = listOf(stringResource(MR.strings.default_category_summary)) +
            allCategories.fastMap { it.visualName }
        val animeLabels = listOf(stringResource(MR.strings.default_category_summary)) +
            allAnimeCategories.fastMap { it.visualName }

        return Preference.PreferenceGroup(
            title = stringResource(AYMR.strings.general_categories),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(AYMR.strings.action_edit_anime_categories),
                    subtitle = pluralStringResource(
                        MR.plurals.num_categories,
                        count = userAnimeCategoriesCount,
                        userAnimeCategoriesCount,
                    ),
                    onClick = { navigator.push(CategoriesTab) },
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = libraryPreferences.defaultAnimeCategory(),
                    entries = animeIds.zip(animeLabels).toMap().toImmutableMap(),
                    title = stringResource(AYMR.strings.default_anime_category),
                ),
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(AYMR.strings.action_edit_manga_categories),
                    subtitle = pluralStringResource(
                        MR.plurals.num_categories,
                        count = userCategoriesCount,
                        userCategoriesCount,
                    ),
                    onClick = {
                        navigator.push(CategoriesTab)
                        CategoriesTab.showMangaCategory()
                    },
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = libraryPreferences.defaultMangaCategory(),
                    entries = mangaIds.zip(mangaLabels).toMap().toImmutableMap(),
                    title = stringResource(AYMR.strings.default_manga_category),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = libraryPreferences.categorizedDisplaySettings(),
                    title = stringResource(MR.strings.categorized_display_settings),
                    onValueChanged = {
                        if (!it) {
                            scope.launch {
                                Injekt.get<ResetMangaCategoryFlags>().await()
                            }
                        }
                        true
                    },
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = libraryPreferences.hideHiddenCategoriesSettings(),
                    title = stringResource(AYMR.strings.pref_category_hide_hidden),
                ),
            ),
        )
    }

    @Composable
    private fun getGlobalUpdateGroup(
        allMangaCategories: List<Category>,
        allAnimeCategories: List<Category>,
        libraryPreferences: LibraryPreferences,
    ): Preference.PreferenceGroup {
        val context = LocalContext.current

        val autoUpdateIntervalPref = libraryPreferences.autoUpdateInterval()
        val autoUpdateInterval by autoUpdateIntervalPref.collectAsState()

        val animeAutoUpdateCategoriesPref = libraryPreferences.animeUpdateCategories()
        val animeAutoUpdateCategoriesExcludePref =
            libraryPreferences.animeUpdateCategoriesExclude()

        val includedAnime by animeAutoUpdateCategoriesPref.collectAsState()
        val excludedAnime by animeAutoUpdateCategoriesExcludePref.collectAsState()
        var showAnimeCategoriesDialog by rememberSaveable { mutableStateOf(false) }
        if (showAnimeCategoriesDialog) {
            TriStateListDialog(
                title = stringResource(AYMR.strings.anime_categories),
                message = stringResource(AYMR.strings.pref_anime_library_update_categories_details),
                items = allAnimeCategories,
                initialChecked = includedAnime.mapNotNull { id -> allAnimeCategories.find { it.id.toString() == id } },
                initialInversed = excludedAnime.mapNotNull { id -> allAnimeCategories.find { it.id.toString() == id } },
                itemLabel = { it.visualName },
                onDismissRequest = { showAnimeCategoriesDialog = false },
                onValueChanged = { newIncluded, newExcluded ->
                    animeAutoUpdateCategoriesPref.set(newIncluded.map { it.id.toString() }.toSet())
                    animeAutoUpdateCategoriesExcludePref.set(
                        newExcluded.map { it.id.toString() }
                            .toSet(),
                    )
                    showAnimeCategoriesDialog = false
                },
            )
        }

        val autoUpdateCategoriesPref = libraryPreferences.mangaUpdateCategories()
        val autoUpdateCategoriesExcludePref =
            libraryPreferences.mangaUpdateCategoriesExclude()

        val includedManga by autoUpdateCategoriesPref.collectAsState()
        val excludedManga by autoUpdateCategoriesExcludePref.collectAsState()
        var showMangaCategoriesDialog by rememberSaveable { mutableStateOf(false) }
        if (showMangaCategoriesDialog) {
            TriStateListDialog(
                title = stringResource(AYMR.strings.manga_categories),
                message = stringResource(AYMR.strings.pref_manga_library_update_categories_details),
                items = allMangaCategories,
                initialChecked = includedManga.mapNotNull { id -> allMangaCategories.find { it.id.toString() == id } },
                initialInversed = excludedManga.mapNotNull { id -> allMangaCategories.find { it.id.toString() == id } },
                itemLabel = { it.visualName },
                onDismissRequest = { showMangaCategoriesDialog = false },
                onValueChanged = { newIncluded, newExcluded ->
                    autoUpdateCategoriesPref.set(newIncluded.map { it.id.toString() }.toSet())
                    autoUpdateCategoriesExcludePref.set(
                        newExcluded.map { it.id.toString() }
                            .toSet(),
                    )
                    showMangaCategoriesDialog = false
                },
            )
        }

        val airingPreferences = remember { Injekt.get<AiringNotificationPreferences>() }

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.pref_category_library_update),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.SwitchPreference(
                    preference = airingPreferences.airingNotificationsEnabled(),
                    title = stringResource(AYMR.strings.pref_airing_notifications),
                    subtitle = stringResource(AYMR.strings.pref_airing_notifications_summary),
                    onValueChanged = { enabled ->
                        EpisodeAiringNotificationJob.setupTask(context, enabled)
                        true
                    },
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = autoUpdateIntervalPref,
                    entries = persistentMapOf(
                        0 to stringResource(MR.strings.update_never),
                        1 to "Every hour",
                        6 to stringResource(MR.strings.update_6hour),
                        12 to stringResource(MR.strings.update_12hour),
                        24 to stringResource(MR.strings.update_24hour),
                        48 to stringResource(MR.strings.update_48hour),
                        72 to stringResource(MR.strings.update_72hour),
                        168 to stringResource(MR.strings.update_weekly),
                    ),
                    title = stringResource(MR.strings.pref_library_update_interval),
                    onValueChanged = {
                        MangaLibraryUpdateJob.setupTask(context, it, forceUpdate = true)
                        AnimeLibraryUpdateJob.setupTask(context, it, forceUpdate = true)
                        true
                    },
                ),
                Preference.PreferenceItem.MultiSelectListPreference(
                    preference = libraryPreferences.autoUpdateDeviceRestrictions(),
                    entries = persistentMapOf(
                        DEVICE_ONLY_ON_WIFI to stringResource(MR.strings.connected_to_wifi),
                        DEVICE_NETWORK_NOT_METERED to stringResource(MR.strings.network_not_metered),
                        DEVICE_CHARGING to stringResource(MR.strings.charging),
                    ),
                    title = stringResource(MR.strings.pref_library_update_restriction),
                    subtitle = stringResource(MR.strings.restrictions),
                    enabled = autoUpdateInterval > 0,
                    onValueChanged = {
                        // Post to event looper to allow the preference to be updated.
                        ContextCompat.getMainExecutor(context).execute {
                            MangaLibraryUpdateJob.setupTask(context, forceUpdate = true)
                            AnimeLibraryUpdateJob.setupTask(context, forceUpdate = true)
                        }
                        true
                    },
                ),
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(AYMR.strings.anime_categories),
                    subtitle = getCategoriesLabel(
                        allCategories = allAnimeCategories,
                        included = includedAnime,
                        excluded = excludedAnime,
                    ),
                    onClick = { showAnimeCategoriesDialog = true },
                ),
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(AYMR.strings.manga_categories),
                    subtitle = getCategoriesLabel(
                        allCategories = allMangaCategories,
                        included = includedManga,
                        excluded = excludedManga,
                    ),
                    onClick = { showMangaCategoriesDialog = true },
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = libraryPreferences.autoUpdateMetadata(),
                    title = stringResource(MR.strings.pref_library_update_refresh_metadata),
                    subtitle = stringResource(MR.strings.pref_library_update_refresh_metadata_summary),
                ),
                Preference.PreferenceItem.MultiSelectListPreference(
                    preference = libraryPreferences.autoUpdateItemRestrictions(),
                    entries = persistentMapOf(
                        ENTRY_HAS_UNVIEWED to stringResource(AYMR.strings.pref_update_only_completely_read),
                        ENTRY_NON_VIEWED to stringResource(MR.strings.pref_update_only_started),
                        ENTRY_NON_COMPLETED to stringResource(MR.strings.pref_update_only_non_completed),
                        ENTRY_OUTSIDE_RELEASE_PERIOD to stringResource(MR.strings.pref_update_only_in_release_period),
                    ),
                    title = stringResource(MR.strings.pref_library_update_smart_update),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = libraryPreferences.newShowUpdatesCount(),
                    title = stringResource(AYMR.strings.pref_library_update_show_tab_badge),
                ),
            ),
        )
    }

    @Composable
    private fun getSeasonBehaviorGroup(
        libraryPreferences: LibraryPreferences,
    ): Preference.PreferenceGroup {
        return Preference.PreferenceGroup(
            title = stringResource(AYMR.strings.pref_library_season),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.SwitchPreference(
                    preference = libraryPreferences.updateSeasonOnRefresh(),
                    title = stringResource(AYMR.strings.pref_update_seasons_refresh),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = libraryPreferences.updateSeasonOnLibraryUpdate(),
                    title = stringResource(AYMR.strings.pref_update_seasons_update),
                ),
            ),
        )
    }

    @Composable
    private fun getBehaviorGroup(
        libraryPreferences: LibraryPreferences,
    ): Preference.PreferenceGroup {
        return Preference.PreferenceGroup(
            title = stringResource(AYMR.strings.pref_behavior),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.ListPreference(
                    preference = libraryPreferences.swipeChapterStartAction(),
                    entries = persistentMapOf(
                        LibraryPreferences.ChapterSwipeAction.Disabled to
                            stringResource(MR.strings.disabled),
                        LibraryPreferences.ChapterSwipeAction.ToggleBookmark to
                            stringResource(MR.strings.action_bookmark),
                        LibraryPreferences.ChapterSwipeAction.ToggleRead to
                            stringResource(MR.strings.action_mark_as_read),
                    ),
                    title = stringResource(MR.strings.pref_chapter_swipe_start),
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = libraryPreferences.swipeChapterEndAction(),
                    entries = persistentMapOf(
                        LibraryPreferences.ChapterSwipeAction.Disabled to
                            stringResource(MR.strings.disabled),
                        LibraryPreferences.ChapterSwipeAction.ToggleBookmark to
                            stringResource(MR.strings.action_bookmark),
                        LibraryPreferences.ChapterSwipeAction.ToggleRead to
                            stringResource(MR.strings.action_mark_as_read),
                    ),
                    title = stringResource(MR.strings.pref_chapter_swipe_end),
                ),
                Preference.PreferenceItem.MultiSelectListPreference(
                    preference = libraryPreferences.markDuplicateReadChapterAsRead(),
                    entries = persistentMapOf(
                        MARK_DUPLICATE_CHAPTER_READ_EXISTING to
                            stringResource(MR.strings.pref_mark_duplicate_read_chapter_read_existing),
                        MARK_DUPLICATE_CHAPTER_READ_NEW to
                            stringResource(MR.strings.pref_mark_duplicate_read_chapter_read_new),
                    ),
                    title = stringResource(MR.strings.pref_mark_duplicate_read_chapter_read),
                ),
            ),
        )
    }

    @Composable
    private fun getAnimeBehaviorGroup(
        libraryPreferences: LibraryPreferences,
    ): Preference.PreferenceGroup {
        return Preference.PreferenceGroup(
            title = stringResource(AYMR.strings.pref_behavior_episode),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.ListPreference(
                    preference = libraryPreferences.swipeEpisodeStartAction(),
                    entries = persistentMapOf(
                        LibraryPreferences.EpisodeSwipeAction.Disabled to
                            stringResource(MR.strings.disabled),
                        LibraryPreferences.EpisodeSwipeAction.ToggleBookmark to
                            stringResource(AYMR.strings.action_bookmark_episode),
                        LibraryPreferences.EpisodeSwipeAction.ToggleFillermark to
                            stringResource(AYMR.strings.action_fillermark_episode),
                        LibraryPreferences.EpisodeSwipeAction.ToggleSeen to
                            stringResource(AYMR.strings.action_mark_as_seen),
                    ),
                    title = stringResource(AYMR.strings.pref_episode_swipe_start),
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = libraryPreferences.swipeEpisodeEndAction(),
                    entries = persistentMapOf(
                        LibraryPreferences.EpisodeSwipeAction.Disabled to
                            stringResource(MR.strings.disabled),
                        LibraryPreferences.EpisodeSwipeAction.ToggleBookmark to
                            stringResource(AYMR.strings.action_bookmark_episode),
                        LibraryPreferences.EpisodeSwipeAction.ToggleFillermark to
                            stringResource(AYMR.strings.action_fillermark_episode),
                        LibraryPreferences.EpisodeSwipeAction.ToggleSeen to
                            stringResource(AYMR.strings.action_mark_as_seen),
                    ),
                    title = stringResource(AYMR.strings.pref_episode_swipe_end),
                ),
                Preference.PreferenceItem.MultiSelectListPreference(
                    preference = libraryPreferences.markDuplicateSeenEpisodeAsSeen(),
                    entries = persistentMapOf(
                        MARK_DUPLICATE_EPISODE_SEEN_EXISTING to
                            stringResource(AYMR.strings.pref_mark_duplicate_seen_episode_seen_existing),
                        MARK_DUPLICATE_EPISODE_SEEN_NEW to
                            stringResource(AYMR.strings.pref_mark_duplicate_seen_episode_seen_new),
                    ),
                    title = stringResource(AYMR.strings.pref_mark_duplicate_seen_episode_seen),
                ),
            ),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LibraryOverviewCard(
    animeCategoryCount: Int,
    mangaCategoryCount: Int,
    autoUpdateInterval: Int,
    onOpenAnimeCategories: () -> Unit,
    onOpenMangaCategories: () -> Unit,
) {
    val colors = CinematicTheme.colors
    val autoUpdatesActive = autoUpdateInterval > 0
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = CinematicTokens.ShapeGroupedSurface,
        color = colors.surface,
        border = BorderStroke(1.dp, colors.divider),
        shadowElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                LibraryStatusPill(
                    text = "Anime: $animeCategoryCount",
                    highlighted = false,
                )
                LibraryStatusPill(
                    text = "Manga: $mangaCategoryCount",
                    highlighted = false,
                )
                LibraryStatusPill(
                    text = formatUpdateCadenceOverviewText(autoUpdateInterval),
                    highlighted = autoUpdatesActive,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                LibraryQuickActionChip(
                    label = "Anime categories",
                    icon = Icons.Outlined.VideoLibrary,
                    onClick = onOpenAnimeCategories,
                    modifier = Modifier.weight(1f),
                )
                LibraryQuickActionChip(
                    label = "Manga categories",
                    icon = Icons.Outlined.Book,
                    onClick = onOpenMangaCategories,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun LibraryStatusPill(
    text: String,
    highlighted: Boolean,
) {
    val colors = CinematicTheme.colors
    Surface(
        shape = CinematicTokens.ShapePill,
        color = if (highlighted) {
            colors.accent.copy(alpha = if (colors.isDark) 0.16f else 0.12f)
        } else {
            colors.elevatedSurface
        },
        border = BorderStroke(
            1.dp,
            if (highlighted) colors.accent.copy(alpha = 0.45f) else colors.divider,
        ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (highlighted) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(colors.accent),
                )
            }
            Text(
                text = text,
                style = CinematicTokens.LabelMediumStyle.copy(
                    color = if (highlighted) colors.accentText else colors.textPrimary,
                    fontWeight = FontWeight.Medium,
                ),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun LibraryQuickActionChip(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = CinematicTheme.colors
    Surface(
        modifier = modifier
            .heightIn(min = 42.dp)
            .cinematicCardAction(label = label, onClick = onClick),
        shape = CinematicTokens.ShapeMedium,
        color = colors.elevatedSurface,
        border = BorderStroke(1.dp, colors.divider),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(17.dp),
                tint = colors.accentText,
            )
            Text(
                text = label,
                style = CinematicTokens.LabelMediumStyle.copy(
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun LibrarySectionLabel(title: String) {
    Text(
        text = title,
        style = CinematicTokens.LabelMediumStyle.copy(
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
        ),
        color = CinematicTheme.colors.accentText,
        modifier = Modifier
            .padding(top = 6.dp)
            .semantics { heading() },
    )
}

@Composable
private fun LibraryNavRow(
    title: String,
    icon: ImageVector,
    onClick: () -> Unit,
    subtitle: String? = null,
    subtitleMaxLines: Int = 1,
    badgeText: String? = null,
) {
    val colors = CinematicTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .cinematicCardAction(label = title, onClick = onClick)
            .heightIn(min = 60.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(21.dp),
            tint = colors.textSecondary,
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = CinematicTokens.BodyLargeStyle.copy(
                    fontWeight = FontWeight.Medium,
                    color = colors.textPrimary,
                ),
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = CinematicTokens.BodySmallStyle.copy(color = colors.textSecondary),
                    maxLines = subtitleMaxLines,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (badgeText != null) {
            LibraryValuePill(text = badgeText)
        }
        Icon(
            imageVector = Icons.Outlined.ChevronRight,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = colors.textSecondary,
        )
    }
}

@Composable
private fun LibraryValueRow(
    title: String,
    icon: ImageVector,
    valueText: String,
    onClick: () -> Unit,
    subtitle: String? = null,
    enabled: Boolean = true,
) {
    val colors = CinematicTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (enabled) {
                    Modifier.cinematicCardAction(label = "$title: $valueText", onClick = onClick)
                } else {
                    Modifier.semantics { disabled() }
                },
            )
            .alpha(if (enabled) 1f else 0.5f)
            .heightIn(min = 60.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(21.dp),
            tint = colors.textSecondary,
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = CinematicTokens.BodyLargeStyle.copy(
                    fontWeight = FontWeight.Medium,
                    color = colors.textPrimary,
                ),
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = CinematicTokens.BodySmallStyle.copy(color = colors.textSecondary),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        LibraryValuePill(
            text = valueText,
            modifier = Modifier.widthIn(max = 148.dp),
        )
    }
}

@Composable
private fun LibrarySwitchRow(
    title: String,
    icon: ImageVector,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    subtitle: String? = null,
) {
    val colors = CinematicTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .heightIn(min = 60.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(21.dp),
            tint = colors.textSecondary,
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = CinematicTokens.BodyLargeStyle.copy(
                    fontWeight = FontWeight.Medium,
                    color = colors.textPrimary,
                ),
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = CinematicTokens.BodySmallStyle.copy(color = colors.textSecondary),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors = cinematicSwitchColors(),
        )
    }
}

@Composable
private fun LibraryValuePill(
    text: String,
    modifier: Modifier = Modifier,
) {
    val colors = CinematicTheme.colors
    Surface(
        modifier = modifier,
        shape = CinematicTokens.ShapePill,
        color = colors.elevatedSurface,
        border = BorderStroke(1.dp, colors.divider),
    ) {
        Text(
            text = text,
            style = CinematicTokens.LabelMediumStyle.copy(
                color = colors.textPrimary,
                fontWeight = FontWeight.SemiBold,
            ),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun <T> LibraryRadioDialog(
    title: String,
    icon: ImageVector,
    entries: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = CinematicTheme.colors
    KineticDialog(
        onDismissRequest = onDismiss,
        title = title,
        icon = icon,
        confirmText = null,
        onConfirm = null,
        dismissText = stringResource(MR.strings.action_cancel),
        onDismiss = onDismiss,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 360.dp)
                .verticalScroll(rememberScrollState())
                .selectableGroup(),
        ) {
            entries.forEach { (value, label) ->
                val isSelected = value == selected
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(CinematicTokens.ShapeSmall)
                        .selectable(
                            selected = isSelected,
                            role = Role.RadioButton,
                            onClick = { onSelect(value) },
                        )
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    RadioButton(
                        selected = isSelected,
                        onClick = null,
                        colors = cinematicRadioColors(),
                    )
                    Text(
                        text = label,
                        style = CinematicTokens.BodyLargeStyle.copy(
                            color = colors.textPrimary,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun LibraryMultiSelectDialog(
    title: String,
    icon: ImageVector,
    entries: List<Pair<String, String>>,
    initialSelected: Set<String>,
    onConfirm: (Set<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = CinematicTheme.colors
    var selected by remember(initialSelected) { mutableStateOf(initialSelected) }

    KineticDialog(
        onDismissRequest = onDismiss,
        title = title,
        icon = icon,
        confirmText = stringResource(MR.strings.action_ok),
        onConfirm = { onConfirm(selected) },
        dismissText = stringResource(MR.strings.action_cancel),
        onDismiss = onDismiss,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 360.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            entries.forEach { (key, label) ->
                val isChecked = key in selected
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(CinematicTokens.ShapeSmall)
                        .toggleable(
                            value = isChecked,
                            role = Role.Checkbox,
                            onValueChange = { checked ->
                                selected = if (checked) selected + key else selected - key
                            },
                        )
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Checkbox(
                        checked = isChecked,
                        onCheckedChange = null,
                        colors = CheckboxDefaults.colors(
                            checkedColor = colors.accent,
                            uncheckedColor = colors.textSecondary,
                            checkmarkColor = colors.onAccent,
                            disabledCheckedColor = colors.accent.copy(alpha = 0.5f),
                            disabledUncheckedColor = colors.textSecondary.copy(alpha = 0.5f),
                        ),
                    )
                    Text(
                        text = label,
                        style = CinematicTokens.BodyLargeStyle.copy(
                            color = colors.textPrimary,
                            fontWeight = if (isChecked) FontWeight.SemiBold else FontWeight.Normal,
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
