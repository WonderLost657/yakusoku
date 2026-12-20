package eu.kanade.tachiyomi.ui.more

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.Navigator
import eu.kanade.domain.base.BasePreferences
import eu.kanade.presentation.more.settings.screen.account.SettingsAccountScreen
import eu.kanade.tachiyomi.data.reading.ReadingStore
import eu.kanade.tachiyomi.data.ytie.YtiePreferences
import eu.kanade.tachiyomi.ui.home.HomeScreen
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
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
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.domain.tastefusion.model.ExplicitPreferencePolarity
import tachiyomi.domain.tastefusion.service.TasteScope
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
    private lateinit var ytiePreferences: YtiePreferences
    private lateinit var readingStore: ReadingStore

    @Before
    fun setUp() {
        dev.mihon.injekt.patchInjekt()
        val context = RuntimeEnvironment.getApplication()
        store = InMemoryPreferenceStore()
        basePreferences = BasePreferences(context, store)
        ytiePreferences = YtiePreferences(store)

        readingStore = mockk(relaxed = true)
        coEvery { readingStore.choices() } returns emptyMap()
        coEvery { readingStore.choose(any(), any(), any()) } returns Unit
        every { readingStore.setRecording(any()) } answers {
            ytiePreferences.reading().set(firstArg())
        }

        val uiPreferences = eu.kanade.domain.ui.UiPreferences(store).apply {
            startScreen().set(eu.kanade.domain.ui.model.StartScreen.HOME)
            navStyle().set(eu.kanade.domain.ui.model.NavStyle.MOVE_MANGA_TO_MORE)
        }

        Injekt.importModule(object : uy.kohesive.injekt.api.InjektModule {
            override fun uy.kohesive.injekt.api.InjektRegistrar.registerInjectables() {
                addFactory<PreferenceStore> { store }
                addFactory<BasePreferences> { basePreferences }
                addFactory<ReadingStore> { readingStore }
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
    fun prepareIntroductionFreshInstallInitializesConsentState() {
        prepareIntroduction(store, originalProfile = true)

        assertEquals(1, basePreferences.onboardingState().get())
        assertFalse(basePreferences.shownOnboardingFlow().get())
        assertFalse(basePreferences.accountInvitationSeen().get())
        assertTrue(ytiePreferences.enabled().isSet())
        assertFalse(ytiePreferences.enabled().get())
        assertFalse(ytiePreferences.reading().get())
    }

    @Test
    fun prepareIntroductionLegacyUpgradePreservesRecordingAndSkipsOnboarding() {
        store.getInt(Preference.appStateKey("last_version_code"), 0).set(100)
        ytiePreferences.enabled().set(true)

        prepareIntroduction(store, originalProfile = true)

        assertEquals(3, basePreferences.onboardingState().get())
        assertTrue(basePreferences.shownOnboardingFlow().get())
        assertTrue(basePreferences.accountInvitationSeen().get())
        assertTrue(ytiePreferences.enabled().get())
    }

    @Test
    fun prepareIntroductionNonOriginalProfileSkipsOnboarding() {
        prepareIntroduction(store, originalProfile = false)

        assertEquals(3, basePreferences.onboardingState().get())
        assertTrue(basePreferences.shownOnboardingFlow().get())
        assertTrue(basePreferences.accountInvitationSeen().get())
        assertFalse(ytiePreferences.enabled().get())
    }

    @Test
    fun prepareIntroductionIsIdempotentWhenAlreadyInProgress() {
        basePreferences.onboardingState().set(1)
        ytiePreferences.enabled().set(true)

        prepareIntroduction(store, originalProfile = true)

        assertEquals(1, basePreferences.onboardingState().get())
        assertFalse(basePreferences.shownOnboardingFlow().get())
        assertTrue(ytiePreferences.enabled().get())
    }

    @Test
    fun saveInterestsPersistsOnlyNewValidGenres() = runTest {
        coEvery { readingStore.choices() } returns mapOf(
            TasteScope.MANGA to mapOf("genre.action" to ExplicitPreferencePolarity.PREFERRED.name),
        )

        saveInterests(setOf("genre.action", "genre.fantasy", "genre.unknown"), readingStore)

        coVerify(exactly = 0) { readingStore.choose(TasteScope.MANGA, "genre.action", any()) }
        coVerify(exactly = 0) { readingStore.choose(TasteScope.MANGA, "genre.unknown", any()) }
        coVerify(exactly = 1) {
            readingStore.choose(TasteScope.MANGA, "genre.fantasy", ExplicitPreferencePolarity.PREFERRED.name)
        }
    }

    @Test
    fun fullWalkthroughSavesInterestsIndependentSwitchesAndGuestCompletion() {
        prepareIntroduction(store, originalProfile = true)
        lateinit var navigator: Navigator

        compose.setContent {
            MaterialTheme {
                Navigator(listOf<Screen>(StubRootScreen, YakusokuOnboardingScreen())) { nav ->
                    navigator = nav
                    nav.lastItem.Content()
                }
            }
        }
        compose.waitForIdle()

        // Step 1: Welcome
        compose.onNodeWithText("Step 1 of 4").assertIsDisplayed()
        compose.onNodeWithText("Welcome to Yakusoku").assertIsDisplayed()
        compose.onNodeWithText("Get started").performClick()
        compose.waitForIdle()

        // Step 2: Manga interests
        compose.onNodeWithText("Step 2 of 4").assertIsDisplayed()
        assertEquals(1, store.getInt(Preference.appStateKey("intro_page"), 0).get())
        compose.onNodeWithText("Action").performClick()
        compose.onNodeWithText("Fantasy").performClick()
        compose.waitForIdle()
        assertEquals(
            setOf("genre.action", "genre.fantasy"),
            store.getStringSet(Preference.appStateKey("intro_interests"), emptySet()).get(),
        )
        compose.onNodeWithText("Continue").performClick()
        compose.waitForIdle()

        // Step 3: Privacy & independent recording switches
        compose.onNodeWithText("Step 3 of 4").assertIsDisplayed()
        compose.onNodeWithText("Learn from anime I watch").assertIsOff()
        compose.onNodeWithText("Learn from manga I read").assertIsOff()

        compose.onNodeWithText("Learn from manga I read").performClick()
        compose.waitForIdle()
        assertFalse(ytiePreferences.enabled().get())
        assertTrue(ytiePreferences.reading().get())
        verify(exactly = 1) { readingStore.setRecording(true) }

        compose.onNodeWithText("How your data is used").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Close").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("Continue").performClick()
        compose.waitForIdle()

        // Step 4: Account / Guest completion
        compose.onNodeWithText("Step 4 of 4").assertIsDisplayed()
        compose.onNodeWithText("Continue as guest").performClick()
        compose.waitForIdle()

        coVerify(exactly = 1) {
            readingStore.choose(TasteScope.MANGA, "genre.action", ExplicitPreferencePolarity.PREFERRED.name)
        }
        coVerify(exactly = 1) {
            readingStore.choose(TasteScope.MANGA, "genre.fantasy", ExplicitPreferencePolarity.PREFERRED.name)
        }
        assertTrue(basePreferences.shownOnboardingFlow().get())
        assertEquals(2, basePreferences.onboardingState().get())
        assertTrue(basePreferences.accountInvitationSeen().get())
        assertFalse(store.getInt(Preference.appStateKey("intro_page"), 0).isSet())
        assertFalse(store.getStringSet(Preference.appStateKey("intro_interests"), emptySet()).isSet())
        assertEquals(StubRootScreen, navigator.lastItem)
    }

    @Test
    fun restartResumesSavedPageAndInterests() {
        store.getInt(Preference.appStateKey("intro_page"), 0).set(1)
        store.getStringSet(Preference.appStateKey("intro_interests"), emptySet()).set(setOf("genre.comedy"))

        compose.setContent {
            MaterialTheme {
                Navigator(YakusokuOnboardingScreen())
            }
        }
        compose.waitForIdle()

        compose.onNodeWithText("Step 2 of 4").assertIsDisplayed()
        compose.onNodeWithText("Comedy").assertIsOn()
        compose.onNodeWithText("Action").assertIsOff()
    }

    @Test
    fun skipInterestsClearsDraftAndCompletesWithoutSavingChoices() {
        store.getInt(Preference.appStateKey("intro_page"), 0).set(1)
        store.getStringSet(Preference.appStateKey("intro_interests"), emptySet()).set(setOf("genre.action"))
        lateinit var navigator: Navigator

        compose.setContent {
            MaterialTheme {
                Navigator(listOf<Screen>(StubRootScreen, YakusokuOnboardingScreen())) { nav ->
                    navigator = nav
                    nav.lastItem.Content()
                }
            }
        }
        compose.waitForIdle()

        compose.onNodeWithText("Skip for now").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("Step 3 of 4").assertIsDisplayed()
        assertFalse(store.getStringSet(Preference.appStateKey("intro_interests"), emptySet()).isSet())

        compose.onNodeWithText("Continue").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Continue as guest").performClick()
        compose.waitForIdle()

        coVerify(exactly = 0) { readingStore.choose(any(), any(), any()) }
        assertTrue(basePreferences.shownOnboardingFlow().get())
        assertTrue(basePreferences.accountInvitationSeen().get())
        assertEquals(StubRootScreen, navigator.lastItem)
    }

    @Test
    fun saveFailureShowsErrorAndKeepsOnboardingOpen() {
        coEvery { readingStore.choices() } throws IllegalStateException("offline")
        store.getInt(Preference.appStateKey("intro_page"), 0).set(3)
        store.getStringSet(Preference.appStateKey("intro_interests"), emptySet()).set(setOf("genre.action"))

        compose.setContent {
            MaterialTheme {
                Navigator(YakusokuOnboardingScreen())
            }
        }
        compose.waitForIdle()

        compose.onNodeWithText("Continue as guest").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("Could not save your preferences. Try again or go back to skip.").assertIsDisplayed()
        assertFalse(basePreferences.shownOnboardingFlow().get())
    }

    @Test
    fun signInPushesAccountScreenOnRootAndSetsInvitationSeen() {
        store.getInt(Preference.appStateKey("intro_page"), 0).set(3)
        lateinit var navigator: Navigator

        compose.setContent {
            MaterialTheme {
                Navigator(listOf<Screen>(StubRootScreen, YakusokuOnboardingScreen())) { nav ->
                    navigator = nav
                    // Only render the onboarding screen; avoid rendering SettingsAccountScreen dependencies
                    if (nav.lastItem is YakusokuOnboardingScreen) {
                        nav.lastItem.Content()
                    }
                }
            }
        }
        compose.waitForIdle()

        compose.onNodeWithText("Sign in").performClick()
        compose.waitForIdle()

        assertTrue(basePreferences.shownOnboardingFlow().get())
        assertEquals(2, basePreferences.onboardingState().get())
        assertTrue(basePreferences.accountInvitationSeen().get())
        assertEquals(SettingsAccountScreen, navigator.lastItem)
        assertEquals(StubRootScreen, navigator.items.first())
    }

    @Test
    fun helpModeTraversesAllPagesWithoutMutatingPreferencesAndPopsOnClose() {
        store.getInt(Preference.appStateKey("intro_page"), 0).set(2)
        store.getStringSet(Preference.appStateKey("intro_interests"), emptySet()).set(setOf("genre.action"))
        lateinit var navigator: Navigator

        compose.setContent {
            MaterialTheme {
                Navigator(listOf<Screen>(StubRootScreen, YakusokuOnboardingScreen(help = true))) { nav ->
                    navigator = nav
                    nav.lastItem.Content()
                }
            }
        }
        compose.waitForIdle()

        compose.onNodeWithText("Step 1 of 4").assertIsDisplayed()
        compose.onNodeWithText("Get started").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("Step 2 of 4").assertIsDisplayed()
        compose.onNodeWithText("Action").assertDoesNotExist()
        compose.onNodeWithText("Skip for now").assertDoesNotExist()
        compose.onNodeWithText("Continue").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("Step 3 of 4").assertIsDisplayed()
        compose.onNodeWithText("Learn from anime I watch").assertDoesNotExist()
        compose.onNodeWithText("How your data is used").assertIsDisplayed()
        compose.onNodeWithText("Continue").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("Step 4 of 4").assertIsDisplayed()
        compose.onNodeWithText("Close").performClick()
        compose.waitForIdle()

        assertEquals(StubRootScreen, navigator.lastItem)
        assertEquals(2, store.getInt(Preference.appStateKey("intro_page"), 0).get())
        assertEquals(
            setOf("genre.action"),
            store.getStringSet(Preference.appStateKey("intro_interests"), emptySet()).get(),
        )
        assertFalse(basePreferences.shownOnboardingFlow().get())
        coVerify(exactly = 0) { readingStore.choose(any(), any(), any()) }
        verify(exactly = 0) { readingStore.setRecording(any()) }
    }

    private object StubRootScreen : Screen {
        @androidx.compose.runtime.Composable
        override fun Content() = Unit
    }
}
