package eu.kanade.presentation.entries.anime

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.Navigator
import eu.kanade.domain.base.BasePreferences
import eu.kanade.domain.feedback.FeedbackRepository
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.data.cache.AnimeBackgroundCache
import eu.kanade.tachiyomi.data.cache.AnimeCoverCache
import eu.kanade.tachiyomi.data.download.anime.AnimeDownloadCache
import eu.kanade.tachiyomi.data.download.anime.AnimeDownloadManager
import eu.kanade.tachiyomi.ui.entries.anime.AnimeScreenModel
import eu.kanade.tachiyomi.ui.entries.anime.EpisodeList
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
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
import tachiyomi.domain.items.episode.model.Episode
import tachiyomi.domain.library.model.LibraryDisplayMode
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.domain.source.anime.service.AnimeSourceManager
import tachiyomi.source.local.entries.anime.LocalAnimeSource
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
        Injekt.addSingleton<UiPreferences>(UiPreferences(store))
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
    fun animeScreenSmallImplRendersUnifiedDetailsAndSourceSelector() {
        val state = createDummyState()
        renderScreen(state, isTablet = false)

        compose.onAllNodesWithText("Tokyo Ghoul")[1].assertIsDisplayed()
        compose.onNodeWithText("Ken Kaneki becomes a half-ghoul after a chance encounter.").assertIsDisplayed()
        compose.onNodeWithText("Switch").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun animeScreenLargeImplRendersUnifiedPanelsWithSourceSelector() {
        val state = createDummyState()
        renderScreen(state, isTablet = true)

        compose.onAllNodesWithText("Tokyo Ghoul")[1].assertIsDisplayed()
        compose.onNodeWithText("Switch").assertIsDisplayed()
        compose.onNodeWithText("Choose a source to view episodes").assertIsDisplayed()
    }

    @Test
    fun sourceEmptyPromptAppearsWithZeroInstalledExtensions() {
        val state = createDummyState(availableExtensionSources = emptyList(), selectedSourceId = null)
        renderScreen(state, isTablet = false)

        compose.onNodeWithText("Choose a source to view episodes").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Manage extensions").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun localDetailsDoesNotRequireAnExtensionToViewEpisodes() {
        val source = mockk<LocalAnimeSource>(relaxed = true).apply {
            every { id } returns LocalAnimeSource.ID
            every { name } returns "Local anime source"
        }
        val fixture = Episode.create().copy(
            id = 1L,
            animeId = 100L,
            name = "Local fixture episode",
            episodeNumber = 1.0,
        )
        val state = createDummyState(episodes = listOf(EpisodeList.Item(fixture, isDownloaded = true))).let {
            it.copy(anime = it.anime.copy(source = LocalAnimeSource.ID), source = source)
        }
        renderScreen(state, isTablet = true)

        compose.onNodeWithText("Choose a source to view episodes").assertDoesNotExist()
        compose.onNodeWithText("Local fixture episode").assertIsDisplayed()
    }

    @Test
    fun sourceSwitcherVisibleWhenAniListTrackingIsSignedOut() {
        val state = createDummyState(hasLoggedInTrackers = false)
        renderScreen(state, isTablet = false)

        compose.onNodeWithText("Switch").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun switchingSourcesPreservesAnimeIdentity() {
        val stateFlow = MutableStateFlow(createDummyState(selectedSourceId = null))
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

        compose.onAllNodesWithText("Tokyo Ghoul").onFirst().assertExists()
        stateFlow.value = stateFlow.value.copy(selectedSourceId = 123L)
        compose.waitForIdle()
        compose.onAllNodesWithText("Tokyo Ghoul").onFirst().assertExists()
    }

    @Test
    fun matchingConfirmationOnlyAppearsForMatchedStatus() {
        val status = mutableStateOf(AnimeScreenModel.MatchingStatus.Matched)
        compose.setContent {
            MaterialTheme { ProviderMatchingThinkingIndicator(status.value) }
        }
        compose.onNodeWithText("Correct entry selected ✓").assertIsDisplayed()
        compose.runOnIdle { status.value = AnimeScreenModel.MatchingStatus.Idle }
        compose.onNodeWithText("Correct entry selected ✓").assertDoesNotExist()
        compose.runOnIdle { status.value = AnimeScreenModel.MatchingStatus.Failed }
        compose.onNodeWithText("Correct entry selected ✓").assertDoesNotExist()
    }
}
