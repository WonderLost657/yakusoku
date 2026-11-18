package eu.kanade.presentation.entries.anime

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.Navigator
import eu.kanade.domain.base.BasePreferences
import eu.kanade.domain.feedback.FeedbackRepository
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.data.cache.AnimeBackgroundCache
import eu.kanade.tachiyomi.data.cache.AnimeCoverCache
import eu.kanade.tachiyomi.data.download.anime.AnimeDownloadCache
import eu.kanade.tachiyomi.data.download.anime.AnimeDownloadManager
import eu.kanade.tachiyomi.ui.entries.anime.AnimeScreenModel
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import tachiyomi.core.common.preference.InMemoryPreferenceStore
import tachiyomi.domain.download.service.DownloadPreferences
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.library.model.LibraryDisplayMode
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.domain.source.anime.service.AnimeSourceManager
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.addSingleton

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@Config(sdk = [28], application = Application::class, qualifiers = "w360dp-h800dp")
class AnimeDetailsTabRegressionTest {

    @get:Rule
    val compose = createComposeRule()

    @Before
    fun setUp() {
        val context = RuntimeEnvironment.getApplication()
        val store = InMemoryPreferenceStore()
        Injekt.addSingleton<BasePreferences>(BasePreferences(context, store))
        Injekt.addSingleton<LibraryPreferences>(LibraryPreferences(store))
        Injekt.addSingleton<SourcePreferences>(SourcePreferences(store))
        Injekt.addSingleton<DownloadPreferences>(DownloadPreferences(store))
        Injekt.addSingleton<FeedbackRepository>(FeedbackRepository(store))
        Injekt.addSingleton<AnimeSourceManager>(mockk(relaxed = true))
        Injekt.addSingleton<AnimeBackgroundCache>(mockk(relaxed = true))
        Injekt.addSingleton<AnimeCoverCache>(mockk(relaxed = true))
        Injekt.addSingleton<AnimeDownloadManager>(mockk(relaxed = true))
        Injekt.addSingleton<AnimeDownloadCache>(mockk(relaxed = true))
    }

    private fun createDummyState(
        selectedTab: Int = 0,
        selectedSourceId: Long? = null,
        availableExtensionSources: List<AnimeSource> = emptyList(),
        episodes: List<eu.kanade.tachiyomi.ui.entries.anime.EpisodeList.Item> = emptyList(),
        hasLoggedInTrackers: Boolean = false,
        episodesError: String? = null,
    ): AnimeScreenModel.State.Success {
        val anime = Anime.create().copy(
            id = 100L,
            title = "Tokyo Ghoul",
            description = "Ken Kaneki becomes a half-ghoul after a chance encounter.",
        )
        val dummySource = mockk<AnimeSource>(relaxed = true).apply {
            every { id } returns 1L
            every { name } returns "Stub Source"
            every { lang } returns "en"
        }
        return AnimeScreenModel.State.Success(
            anime = anime,
            source = dummySource,
            isFromSource = false,
            episodes = episodes,
            seasons = emptyList(),
            selectedTab = selectedTab,
            selectedSourceId = selectedSourceId,
            availableExtensionSources = availableExtensionSources,
            hasLoggedInTrackers = hasLoggedInTrackers,
            episodesError = episodesError,
        )
    }

    private fun renderScreen(
        state: AnimeScreenModel.State.Success,
        isTablet: Boolean = false,
        onSelectTab: (Int) -> Unit = {},
        onSelectSource: (Long?) -> Unit = {},
    ) {
        compose.setContent {
            MaterialTheme {
                val mockNavigator = remember { mockk<Navigator>(relaxed = true) }
                CompositionLocalProvider(LocalNavigator provides mockNavigator) {
                    AnimeScreen(
                        state = state,
                        snackbarHostState = remember { SnackbarHostState() },
                        isTabletUi = isTablet,
                        episodeSwipeStartAction = LibraryPreferences.EpisodeSwipeAction.Disabled,
                        episodeSwipeEndAction = LibraryPreferences.EpisodeSwipeAction.Disabled,
                        showNextEpisodeAirTime = false,
                        alwaysUseExternalPlayer = false,
                        navigateUp = {},
                        onEpisodeClicked = { _, _ -> },
                        onAddToLibraryClicked = {},
                        onTrackingClicked = null,
                        onTagSearch = {},
                        onFilterButtonClicked = {},
                        onRefresh = {},
                        onContinueWatching = {},
                        onSearch = { _, _ -> },
                        onCoverClicked = {},
                        onShareClicked = null,
                        onEditCategoryClicked = null,
                        onEditFetchIntervalClicked = null,
                        onMigrateClicked = null,
                        changeAnimeSkipIntro = null,
                        onMultiBookmarkClicked = { _, _ -> },
                        onMultiFillermarkClicked = { _, _ -> },
                        onMultiMarkAsSeenClicked = { _, _ -> },
                        onMarkPreviousAsSeenClicked = {},
                        onEpisodeSwipe = { _, _ -> },
                        onEpisodeSelected = { _, _, _, _ -> },
                        onAllEpisodeSelected = {},
                        onInvertSelection = {},
                        onSeasonClicked = {},
                        onContinueWatchingClicked = null,
                        onRelatedAnimeClicked = {},
                        onRelatedAnimeLongClicked = {},
                        relatedAnimeDisplayMode = LibraryDisplayMode.default,
                        onSelectTab = onSelectTab,
                        onSelectSource = onSelectSource,
                    )
                }
            }
        }
    }

    @Test
    fun animeScreenSmallImplVisiblyRendersOverviewAndEpisodesTabs() {
        val state = createDummyState(selectedTab = 0)
        renderScreen(state, isTablet = false)

        compose.onNodeWithText("Overview").assertIsDisplayed()
        compose.onNodeWithText("Episodes").assertIsDisplayed()
    }

    @Test
    fun animeScreenLargeImplVisiblyRendersOverviewAndEpisodesTabs() {
        val state = createDummyState(selectedTab = 0)
        renderScreen(state, isTablet = true)

        compose.onNodeWithText("Overview").assertIsDisplayed()
        compose.onNodeWithText("Episodes").assertIsDisplayed()
    }

    @Test
    fun bothTabsAreAvailableWithZeroInstalledExtensions() {
        val state = createDummyState(availableExtensionSources = emptyList())
        renderScreen(state, isTablet = false)

        compose.onNodeWithText("Overview").assertIsDisplayed()
        compose.onNodeWithText("Episodes").assertIsDisplayed()
    }

    @Test
    fun bothTabsRemainAvailableBeforeSourceSelection() {
        val state = createDummyState(selectedSourceId = null)
        renderScreen(state, isTablet = false)

        compose.onNodeWithText("Overview").assertIsDisplayed()
        compose.onNodeWithText("Episodes").assertIsDisplayed()
    }

    @Test
    fun bothTabsRemainAvailableWithZeroFetchedEpisodes() {
        val state = createDummyState(episodes = emptyList())
        renderScreen(state, isTablet = false)

        compose.onNodeWithText("Overview").assertIsDisplayed()
        compose.onNodeWithText("Episodes").assertIsDisplayed()
    }

    @Test
    fun bothTabsRemainAvailableWhenAniListTrackingIsSignedOut() {
        val state = createDummyState(hasLoggedInTrackers = false)
        renderScreen(state, isTablet = false)

        compose.onNodeWithText("Overview").assertIsDisplayed()
        compose.onNodeWithText("Episodes").assertIsDisplayed()
    }

    @Test
    fun selectingEpisodesExposesTheExtensionSelectorOrNoExtensionsEmptyState() {
        val stateFlow = MutableStateFlow(createDummyState(selectedTab = 0, selectedSourceId = null))
        compose.setContent {
            MaterialTheme {
                val state by stateFlow.collectAsState()
                val mockNavigator = remember { mockk<Navigator>(relaxed = true) }
                CompositionLocalProvider(LocalNavigator provides mockNavigator) {
                    AnimeScreen(
                        state = state,
                        snackbarHostState = remember { SnackbarHostState() },
                        isTabletUi = false,
                        episodeSwipeStartAction = LibraryPreferences.EpisodeSwipeAction.Disabled,
                        episodeSwipeEndAction = LibraryPreferences.EpisodeSwipeAction.Disabled,
                        showNextEpisodeAirTime = false,
                        alwaysUseExternalPlayer = false,
                        navigateUp = {},
                        onEpisodeClicked = { _, _ -> },
                        onAddToLibraryClicked = {},
                        onTrackingClicked = null,
                        onTagSearch = {},
                        onFilterButtonClicked = {},
                        onRefresh = {},
                        onContinueWatching = {},
                        onSearch = { _, _ -> },
                        onCoverClicked = {},
                        onShareClicked = null,
                        onEditCategoryClicked = null,
                        onEditFetchIntervalClicked = null,
                        onMigrateClicked = null,
                        changeAnimeSkipIntro = null,
                        onMultiBookmarkClicked = { _, _ -> },
                        onMultiFillermarkClicked = { _, _ -> },
                        onMultiMarkAsSeenClicked = { _, _ -> },
                        onMarkPreviousAsSeenClicked = {},
                        onEpisodeSwipe = { _, _ -> },
                        onEpisodeSelected = { _, _, _, _ -> },
                        onAllEpisodeSelected = {},
                        onInvertSelection = {},
                        onSeasonClicked = {},
                        onContinueWatchingClicked = null,
                        onRelatedAnimeClicked = {},
                        onRelatedAnimeLongClicked = {},
                        relatedAnimeDisplayMode = LibraryDisplayMode.default,
                        onSelectTab = { stateFlow.value = stateFlow.value.copy(selectedTab = it) },
                    )
                }
            }
        }

        compose.onNodeWithTag("anime_details_tab_episodes").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(1, stateFlow.value.selectedTab)
        compose.onNodeWithText("STREAMING PROVIDER SOURCE").assertIsDisplayed()
    }

    @Test
    fun selectingOverviewExposesTheProductionMetadataContent() {
        val state = createDummyState(selectedTab = 0)
        renderScreen(state, isTablet = false)

        compose.onNodeWithText("Ken Kaneki becomes a half-ghoul after a chance encounter.").assertIsDisplayed()
    }

    @Test
    fun tabSwitchingPreservesExistingAnimeIdentity() {
        val stateFlow = MutableStateFlow(createDummyState(selectedTab = 0))
        compose.setContent {
            MaterialTheme {
                val state by stateFlow.collectAsState()
                val mockNavigator = remember { mockk<Navigator>(relaxed = true) }
                CompositionLocalProvider(LocalNavigator provides mockNavigator) {
                    AnimeScreen(
                        state = state,
                        snackbarHostState = remember { SnackbarHostState() },
                        isTabletUi = false,
                        episodeSwipeStartAction = LibraryPreferences.EpisodeSwipeAction.Disabled,
                        episodeSwipeEndAction = LibraryPreferences.EpisodeSwipeAction.Disabled,
                        showNextEpisodeAirTime = false,
                        alwaysUseExternalPlayer = false,
                        navigateUp = {},
                        onEpisodeClicked = { _, _ -> },
                        onAddToLibraryClicked = {},
                        onTrackingClicked = null,
                        onTagSearch = {},
                        onFilterButtonClicked = {},
                        onRefresh = {},
                        onContinueWatching = {},
                        onSearch = { _, _ -> },
                        onCoverClicked = {},
                        onShareClicked = null,
                        onEditCategoryClicked = null,
                        onEditFetchIntervalClicked = null,
                        onMigrateClicked = null,
                        changeAnimeSkipIntro = null,
                        onMultiBookmarkClicked = { _, _ -> },
                        onMultiFillermarkClicked = { _, _ -> },
                        onMultiMarkAsSeenClicked = { _, _ -> },
                        onMarkPreviousAsSeenClicked = {},
                        onEpisodeSwipe = { _, _ -> },
                        onEpisodeSelected = { _, _, _, _ -> },
                        onAllEpisodeSelected = {},
                        onInvertSelection = {},
                        onSeasonClicked = {},
                        onContinueWatchingClicked = null,
                        onRelatedAnimeClicked = {},
                        onRelatedAnimeLongClicked = {},
                        relatedAnimeDisplayMode = LibraryDisplayMode.default,
                        onSelectTab = { stateFlow.value = stateFlow.value.copy(selectedTab = it) },
                    )
                }
            }
        }

        compose.onAllNodesWithText("Tokyo Ghoul").onFirst().assertExists()
        stateFlow.value = stateFlow.value.copy(selectedTab = 1)
        compose.waitForIdle()
        compose.onAllNodesWithText("Tokyo Ghoul").onFirst().assertExists()
        stateFlow.value = stateFlow.value.copy(selectedTab = 0)
        compose.waitForIdle()
        compose.onAllNodesWithText("Tokyo Ghoul").onFirst().assertExists()
    }

    @Test
    fun switchingSourcesDoesNotAffectTabVisibility() {
        val stateFlow = MutableStateFlow(createDummyState(selectedTab = 1, selectedSourceId = null))
        compose.setContent {
            MaterialTheme {
                val state by stateFlow.collectAsState()
                val mockNavigator = remember { mockk<Navigator>(relaxed = true) }
                CompositionLocalProvider(LocalNavigator provides mockNavigator) {
                    AnimeScreen(
                        state = state,
                        snackbarHostState = remember { SnackbarHostState() },
                        isTabletUi = false,
                        episodeSwipeStartAction = LibraryPreferences.EpisodeSwipeAction.Disabled,
                        episodeSwipeEndAction = LibraryPreferences.EpisodeSwipeAction.Disabled,
                        showNextEpisodeAirTime = false,
                        alwaysUseExternalPlayer = false,
                        navigateUp = {},
                        onEpisodeClicked = { _, _ -> },
                        onAddToLibraryClicked = {},
                        onTrackingClicked = null,
                        onTagSearch = {},
                        onFilterButtonClicked = {},
                        onRefresh = {},
                        onContinueWatching = {},
                        onSearch = { _, _ -> },
                        onCoverClicked = {},
                        onShareClicked = null,
                        onEditCategoryClicked = null,
                        onEditFetchIntervalClicked = null,
                        onMigrateClicked = null,
                        changeAnimeSkipIntro = null,
                        onMultiBookmarkClicked = { _, _ -> },
                        onMultiFillermarkClicked = { _, _ -> },
                        onMultiMarkAsSeenClicked = { _, _ -> },
                        onMarkPreviousAsSeenClicked = {},
                        onEpisodeSwipe = { _, _ -> },
                        onEpisodeSelected = { _, _, _, _ -> },
                        onAllEpisodeSelected = {},
                        onInvertSelection = {},
                        onSeasonClicked = {},
                        onContinueWatchingClicked = null,
                        onRelatedAnimeClicked = {},
                        onRelatedAnimeLongClicked = {},
                        relatedAnimeDisplayMode = LibraryDisplayMode.default,
                        onSelectSource = { stateFlow.value = stateFlow.value.copy(selectedSourceId = it) },
                    )
                }
            }
        }

        compose.onNodeWithText("Overview").assertIsDisplayed()
        compose.onNodeWithText("Episodes").assertIsDisplayed()
        stateFlow.value = stateFlow.value.copy(selectedSourceId = 123L)
        compose.onNodeWithText("Overview").assertIsDisplayed()
        compose.onNodeWithText("Episodes").assertIsDisplayed()
    }
}
