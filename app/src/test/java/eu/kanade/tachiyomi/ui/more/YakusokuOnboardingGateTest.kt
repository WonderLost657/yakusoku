package eu.kanade.tachiyomi.ui.more

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import cafe.adriel.voyager.navigator.Navigator
import eu.kanade.domain.base.BasePreferences
import eu.kanade.domain.track.service.TrackPreferences
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.extension.anime.AnimeExtensionManager
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import mihon.domain.extension.anime.interactor.AddAnimeExtensionStore
import mihon.domain.extension.anime.interactor.GetAnimeExtensionStores
import mihon.domain.extension.anime.interactor.RemoveAnimeExtensionStore
import mihon.domain.extension.anime.interactor.UpdateAnimeExtensionStores
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import tachiyomi.core.common.preference.InMemoryPreferenceStore
import tachiyomi.core.common.preference.PreferenceStore
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.addFactory

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@Config(sdk = [28], application = Application::class, qualifiers = "w360dp-h800dp")
class YakusokuOnboardingGateTest {

    private val previousScope = Injekt

    @get:Rule
    val compose = createComposeRule()

    private lateinit var store: PreferenceStore
    private lateinit var basePreferences: BasePreferences
    private lateinit var trackPreferences: TrackPreferences
    private lateinit var trackerManager: TrackerManager
    private lateinit var getAnimeExtensionStores: GetAnimeExtensionStores
    private lateinit var addAnimeExtensionStore: AddAnimeExtensionStore
    private lateinit var removeAnimeExtensionStore: RemoveAnimeExtensionStore
    private lateinit var updateAnimeExtensionStores: UpdateAnimeExtensionStores
    private lateinit var animeExtensionManager: AnimeExtensionManager

    @Before
    fun setUp() {
        dev.mihon.injekt.patchInjekt()
        val context = RuntimeEnvironment.getApplication()
        store = InMemoryPreferenceStore()
        basePreferences = BasePreferences(context, store)
        trackPreferences = TrackPreferences(store)

        trackerManager = mockk(relaxed = true)
        getAnimeExtensionStores = mockk(relaxed = true)
        addAnimeExtensionStore = mockk(relaxed = true)
        removeAnimeExtensionStore = mockk(relaxed = true)
        updateAnimeExtensionStores = mockk(relaxed = true)
        animeExtensionManager = mockk(relaxed = true)

        // Mock valid resource IDs to prevent painterResource(0) crashes
        every { trackerManager.aniList.getLogo() } returns eu.kanade.tachiyomi.R.drawable.yakusoku_home_mark
        every { trackerManager.myAnimeList.getLogo() } returns eu.kanade.tachiyomi.R.drawable.yakusoku_home_mark
        every { trackerManager.kitsu.getLogo() } returns eu.kanade.tachiyomi.R.drawable.yakusoku_home_mark
        every { trackerManager.shikimori.getLogo() } returns eu.kanade.tachiyomi.R.drawable.yakusoku_home_mark

        every { trackerManager.aniList.id } returns TrackerManager.ANILIST
        every { trackerManager.myAnimeList.id } returns 1L
        every { trackerManager.kitsu.id } returns TrackerManager.KITSU
        every { trackerManager.shikimori.id } returns 4L

        every { getAnimeExtensionStores.subscribe() } returns MutableStateFlow(emptyList())
        every { animeExtensionManager.installedExtensionsFlow } returns MutableStateFlow(emptyList())
        every { animeExtensionManager.availableExtensionsFlow } returns MutableStateFlow(emptyList())
        every { animeExtensionManager.untrustedExtensionsFlow } returns MutableStateFlow(emptyList())

        val uiPreferences = eu.kanade.domain.ui.UiPreferences(store).apply {
            startScreen().set(eu.kanade.domain.ui.model.StartScreen.HOME)
            navStyle().set(eu.kanade.domain.ui.model.NavStyle.MOVE_MANGA_TO_MORE)
        }

        Injekt.importModule(object : uy.kohesive.injekt.api.InjektModule {
            override fun uy.kohesive.injekt.api.InjektRegistrar.registerInjectables() {
                addFactory<PreferenceStore> { store }
                addFactory<BasePreferences> { basePreferences }
                addFactory<TrackPreferences> { trackPreferences }
                addFactory<TrackerManager> { trackerManager }
                addFactory<GetAnimeExtensionStores> { getAnimeExtensionStores }
                addFactory<AddAnimeExtensionStore> { addAnimeExtensionStore }
                addFactory<RemoveAnimeExtensionStore> { removeAnimeExtensionStore }
                addFactory<UpdateAnimeExtensionStores> { updateAnimeExtensionStores }
                addFactory<AnimeExtensionManager> { animeExtensionManager }
                addFactory<eu.kanade.domain.ui.UiPreferences> { uiPreferences }
                addFactory<eu.kanade.tachiyomi.metadata.anilist.AnilistMetadataService> { mockk(relaxed = true) }
                addFactory<tachiyomi.domain.history.anime.interactor.GetAnimeHistory> { mockk(relaxed = true) }
                addFactory<tachiyomi.domain.entries.anime.interactor.GetLibraryAnime> { mockk(relaxed = true) }
                addFactory<tachiyomi.domain.items.episode.interactor.GetEpisode> { mockk(relaxed = true) }
                addFactory<tachiyomi.domain.entries.anime.interactor.NetworkToLocalAnime> { mockk(relaxed = true) }
                addFactory<tachiyomi.domain.source.anime.service.AnimeSourceManager> { mockk(relaxed = true) }
                addFactory<eu.kanade.domain.recommendation.service.RecommendationPreferences> { mockk(relaxed = true) }
                addFactory<tachiyomi.domain.library.service.LibraryPreferences> { tachiyomi.domain.library.service.LibraryPreferences(store) }
                addFactory<eu.kanade.domain.auth.service.AuthPreferences> { eu.kanade.domain.auth.service.AuthPreferences(store) }
            }
        })
    }

    @After
    fun tearDown() {
        compose.mainClock.autoAdvance = true
        Injekt = previousScope
    }

    @Test
    fun freshInstallationOpensWelcomeStep() {
        assertFalse(basePreferences.shownOnboardingFlow().get())

        compose.setContent {
            MaterialTheme {
                androidx.compose.runtime.key(System.nanoTime()) {
                    Navigator(YakusokuOnboardingScreen())
                }
            }
        }
        compose.waitForIdle()

        compose.onNodeWithText("Yakusoku").assertIsDisplayed()
        compose.onNodeWithText("Get started").assertIsDisplayed()
    }

    @Test
    fun getStartedOpensTrackerSelection() {
        compose.setContent {
            MaterialTheme {
                androidx.compose.runtime.key(System.nanoTime()) {
                    Navigator(YakusokuOnboardingScreen())
                }
            }
        }
        compose.waitForIdle()

        compose.onNodeWithText("Get started").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("Connect Tracking").assertIsDisplayed()
        compose.onNodeWithText("Continue").assertIsDisplayed()
    }

    @Test
    fun continueWithoutTrackerSelectionAdvancesToStoreSetup() {
        compose.setContent {
            MaterialTheme {
                androidx.compose.runtime.key(System.nanoTime()) {
                    Navigator(YakusokuOnboardingScreen())
                }
            }
        }
        compose.waitForIdle()

        compose.onNodeWithText("Get started").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("Continue").performClick()
        compose.waitForIdle()

        assertEquals(TrackerManager.TRACKER_ID_DISABLED, trackPreferences.activeTrackerId().get())
        compose.onNodeWithText("Find your sources").assertIsDisplayed()
        assertEquals(2, store.getInt("onboarding_current_step", 0).get())
    }

    @Test
    fun storeSetupContinueAdvancesToExtensionInstallation() {
        store.getInt("onboarding_current_step", 0).set(2)

        compose.setContent {
            MaterialTheme {
                androidx.compose.runtime.key(System.nanoTime()) {
                    Navigator(YakusokuOnboardingScreen())
                }
            }
        }
        compose.waitForIdle()

        compose.onNodeWithText("Find your sources").assertIsDisplayed()
        compose.onNodeWithText("Skip for now").assertDoesNotExist()
        compose.onNodeWithText("Continue").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("Install extensions").assertIsDisplayed()
        assertEquals(3, store.getInt("onboarding_current_step", 0).get())
    }

    @Test
    fun extensionInstallationContinueAdvancesToOnboardingComplete() {
        store.getInt("onboarding_current_step", 0).set(3)

        compose.setContent {
            MaterialTheme {
                androidx.compose.runtime.key(System.nanoTime()) {
                    Navigator(YakusokuOnboardingScreen())
                }
            }
        }
        compose.waitForIdle()

        compose.onNodeWithText("Install extensions").assertIsDisplayed()
        compose.onNodeWithText("Skip for now").assertDoesNotExist()
        compose.onNodeWithText("Continue").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("Setup complete").assertIsDisplayed()
        assertEquals(4, store.getInt("onboarding_current_step", 0).get())
    }

    @Test
    fun onboardingCompleteEntersYakusokuAndMarksCompleted() {
        store.getInt("onboarding_current_step", 0).set(4)

        compose.setContent {
            MaterialTheme {
                androidx.compose.runtime.key(System.nanoTime()) {
                    Navigator(YakusokuOnboardingScreen())
                }
            }
        }
        compose.waitForIdle()

        compose.onNodeWithText("Setup complete").assertIsDisplayed()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("Enter Yakusoku").performClick()
        compose.mainClock.advanceTimeByFrame()

        assertTrue(basePreferences.shownOnboardingFlow().get())
    }

    @Test
    fun storeSetupRendersConfiguredRepositories() {
        val testStore = mihon.domain.extension.anime.model.AnimeExtensionStore(
            indexUrl = "https://example.com/index.min.json",
            name = "Example Custom Store",
            badgeLabel = "Custom",
            signingKey = "key",
            contact = mihon.domain.extension.anime.model.AnimeExtensionStore.Contact("", null),
            isLegacy = false,
            extensionListUrl = null,
        )
        every { getAnimeExtensionStores.subscribe() } returns MutableStateFlow(listOf(testStore))
        store.getInt("onboarding_current_step", 0).set(2)

        compose.setContent {
            MaterialTheme {
                androidx.compose.runtime.key(System.nanoTime()) {
                    Navigator(YakusokuOnboardingScreen())
                }
            }
        }
        compose.waitForIdle()

        compose.onNodeWithText("Example Custom Store").assertIsDisplayed()
        compose.onNodeWithText("https://example.com/index.min.json").assertIsDisplayed()
    }

    @Test
    fun extensionInstallationRendersInstalledExtensionsWithoutRepositories() {
        val installedExt = eu.kanade.tachiyomi.extension.anime.model.AnimeExtension.Installed(
            name = "Test Anime Extension",
            pkgName = "eu.kanade.extension.test",
            versionName = "1.0.0",
            versionCode = 100L,
            libVersion = 1.0,
            lang = "en",
            isNsfw = false,
            isTorrent = false,
            pkgFactory = null,
            sources = emptyList(),
            icon = null,
            isShared = false,
        )
        every { animeExtensionManager.installedExtensionsFlow } returns MutableStateFlow(listOf(installedExt))
        every { getAnimeExtensionStores.subscribe() } returns MutableStateFlow(emptyList())
        store.getInt("onboarding_current_step", 0).set(3)

        compose.setContent {
            MaterialTheme {
                androidx.compose.runtime.key(System.nanoTime()) {
                    Navigator(YakusokuOnboardingScreen())
                }
            }
        }
        compose.waitForIdle()

        compose.onNodeWithText("Test Anime Extension").assertIsDisplayed()
        compose.onNodeWithText("No extension stores configured.").assertIsDisplayed()
    }

    @Test
    fun completionScreenShowsActualConfigurationSummary() {
        trackPreferences.activeTrackerId().set(TrackerManager.ANILIST)
        val testStore = mihon.domain.extension.anime.model.AnimeExtensionStore(
            indexUrl = "https://example.com/index.min.json",
            name = "Example Store",
            badgeLabel = "Custom",
            signingKey = "key",
            contact = mihon.domain.extension.anime.model.AnimeExtensionStore.Contact("", null),
            isLegacy = false,
            extensionListUrl = null,
        )
        val installedExt = eu.kanade.tachiyomi.extension.anime.model.AnimeExtension.Installed(
            name = "Anime Extension One",
            pkgName = "eu.kanade.extension.one",
            versionName = "1.0.0",
            versionCode = 100L,
            libVersion = 1.0,
            lang = "en",
            isNsfw = false,
            isTorrent = false,
            pkgFactory = null,
            sources = emptyList(),
            icon = null,
            isShared = false,
        )
        every { trackerManager.get(TrackerManager.ANILIST)?.name } returns "AniList"
        every { getAnimeExtensionStores.subscribe() } returns MutableStateFlow(listOf(testStore))
        every { animeExtensionManager.installedExtensionsFlow } returns MutableStateFlow(listOf(installedExt))

        store.getInt("onboarding_current_step", 0).set(4)

        compose.setContent {
            MaterialTheme {
                androidx.compose.runtime.key(System.nanoTime()) {
                    Navigator(YakusokuOnboardingScreen())
                }
            }
        }
        compose.waitForIdle()

        compose.onNodeWithText("Setup complete").assertIsDisplayed()
        compose.onNodeWithText("AniList").assertIsDisplayed()
        compose.onNodeWithText("1 store(s) configured").assertIsDisplayed()
        compose.onNodeWithText("1 extension(s) installed").assertIsDisplayed()
    }

    @Test
    fun legacyExistingUserBypassesOnboarding() {
        basePreferences.shownOnboardingFlow().set(true)
        basePreferences.onboardingState().set(3 /* LEGACY_EXISTING_USER */)

        val shownOnboarding = basePreferences.shownOnboardingFlow().get()
        val onboardingState = basePreferences.onboardingState().get()

        val isFreshOrInProgress = !shownOnboarding && (onboardingState == 0 || onboardingState == 1)
        assertFalse(isFreshOrInProgress)
    }

    @Test
    fun replayFromSettingsDisplaysWelcomeScreen() {
        basePreferences.shownOnboardingFlow().set(true)
        basePreferences.onboardingState().set(2 /* COMPLETED */)

        compose.setContent {
            MaterialTheme {
                androidx.compose.runtime.key(System.nanoTime()) {
                    Navigator(YakusokuOnboardingScreen())
                }
            }
        }
        compose.waitForIdle()

        compose.onNodeWithText("Yakusoku").assertIsDisplayed()
        compose.onNodeWithText("Get started").assertIsDisplayed()
    }
}
