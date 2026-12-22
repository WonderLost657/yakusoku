package eu.kanade.tachiyomi.ui.more

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.Navigator
import eu.kanade.domain.base.BasePreferences
import eu.kanade.presentation.more.settings.screen.account.ProfileTransferScreen
import eu.kanade.presentation.theme.TachiyomiPreviewTheme
import eu.kanade.tachiyomi.data.profile.LocalProfilePreferences
import eu.kanade.tachiyomi.data.ytie.YtiePreferences
import eu.kanade.tachiyomi.ui.browse.anime.extension.ExtensionHubScreen
import io.mockk.mockk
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
    private lateinit var profilePreferences: LocalProfilePreferences

    @Before
    fun setUp() {
        dev.mihon.injekt.patchInjekt()
        val context = RuntimeEnvironment.getApplication()
        store = InMemoryPreferenceStore()
        basePreferences = BasePreferences(context, store)
        ytiePreferences = YtiePreferences(store)
        profilePreferences = LocalProfilePreferences(store)

        val uiPreferences = eu.kanade.domain.ui.UiPreferences(store).apply {
            startScreen().set(eu.kanade.domain.ui.model.StartScreen.HOME)
            navStyle().set(eu.kanade.domain.ui.model.NavStyle.MOVE_MANGA_TO_MORE)
        }

        Injekt.importModule(object : uy.kohesive.injekt.api.InjektModule {
            override fun uy.kohesive.injekt.api.InjektRegistrar.registerInjectables() {
                addFactory<PreferenceStore> { store }
                addFactory<BasePreferences> { basePreferences }
                addFactory<LocalProfilePreferences> { profilePreferences }
                addFactory<eu.kanade.domain.ui.UiPreferences> { uiPreferences }
                addFactory<eu.kanade.tachiyomi.metadata.anilist.AnilistMetadataService> { mockk(relaxed = true) }
                addFactory<tachiyomi.domain.history.anime.interactor.GetAnimeHistory> { mockk(relaxed = true) }
                addFactory<tachiyomi.domain.entries.anime.interactor.GetLibraryAnime> { mockk(relaxed = true) }
                addFactory<tachiyomi.domain.items.episode.interactor.GetEpisode> { mockk(relaxed = true) }
                addFactory<tachiyomi.domain.entries.anime.interactor.NetworkToLocalAnime> { mockk(relaxed = true) }
                addFactory<tachiyomi.domain.source.anime.service.AnimeSourceManager> { mockk(relaxed = true) }
                addFactory<eu.kanade.domain.recommendation.service.RecommendationPreferences> { mockk(relaxed = true) }
                addFactory<tachiyomi.domain.library.service.LibraryPreferences> {
                    tachiyomi.domain.library.service.LibraryPreferences(store)
                }
            }
        })
    }

    @After
    fun tearDown() {
        compose.mainClock.autoAdvance = true
        Injekt = previousScope
    }

    @Test
    fun prepareIntroductionFreshInstallKeepsLocalPersonalizationOnByDefault() {
        prepareIntroduction(store, originalProfile = true)

        assertEquals(1, basePreferences.onboardingState().get())
        assertFalse(basePreferences.shownOnboardingFlow().get())
        assertFalse(basePreferences.accountInvitationSeen().get())
        assertTrue(ytiePreferences.enabled().get())
        assertTrue(ytiePreferences.reading().get())
        assertTrue(ytiePreferences.transfer().get())
    }

    @Test
    fun prepareIntroductionLegacyUpgradePreservesRecordingAndSkipsOnboarding() {
        store.getInt(Preference.appStateKey("last_version_code"), 0).set(100)
        ytiePreferences.enabled().set(false)

        prepareIntroduction(store, originalProfile = true)

        assertEquals(3, basePreferences.onboardingState().get())
        assertTrue(basePreferences.shownOnboardingFlow().get())
        assertTrue(basePreferences.accountInvitationSeen().get())
        assertFalse(ytiePreferences.enabled().get())
    }

    @Test
    fun prepareIntroductionNonOriginalProfileSkipsOnboarding() {
        prepareIntroduction(store, originalProfile = false)

        assertEquals(3, basePreferences.onboardingState().get())
        assertTrue(basePreferences.shownOnboardingFlow().get())
        assertTrue(basePreferences.accountInvitationSeen().get())
    }

    @Test
    fun prepareIntroductionIsIdempotentWhenAlreadyInProgress() {
        basePreferences.onboardingState().set(1)

        prepareIntroduction(store, originalProfile = true)

        assertEquals(1, basePreferences.onboardingState().get())
        assertFalse(basePreferences.shownOnboardingFlow().get())
    }

    @Test
    fun validOnboardingProfileNameRejectsBlankAndWhitespace() {
        assertFalse(isValidOnboardingProfileName(""))
        assertFalse(isValidOnboardingProfileName("   "))
        assertTrue(isValidOnboardingProfileName("Bhaswat"))
        assertTrue(isValidOnboardingProfileName("  Kira  "))
    }

    @Test
    fun fullFourStepWalkthroughEnforcesMandatoryNameOpensExtensionsAndExplainsLocalProfile() {
        prepareIntroduction(store, originalProfile = true)
        lateinit var navigator: Navigator

        compose.setContent {
            TachiyomiPreviewTheme {
                Navigator(listOf<Screen>(StubRootScreen, YakusokuOnboardingScreen())) { nav ->
                    navigator = nav
                    if (nav.lastItem is YakusokuOnboardingScreen) {
                        nav.lastItem.Content()
                    }
                }
            }
        }
        compose.waitForIdle()

        // Step 1: Intro
        compose.onNodeWithText("Step 1 of 4").assertIsDisplayed()
        compose.onNodeWithText("Welcome to Yakusoku").assertIsDisplayed()
        compose.onNodeWithText("Import existing profile (.txt)").assertIsDisplayed()
        compose.onNodeWithText("Cinematic Noir", substring = true, ignoreCase = true).assertDoesNotExist()
        compose.onNodeWithText("Get started").performClick()
        compose.waitForIdle()

        // Step 2: Mandatory Profile Name
        compose.onNodeWithText("Step 2 of 4").assertIsDisplayed()
        compose.onNodeWithText("Skip").assertDoesNotExist()
        compose.onNodeWithText(
            "Stored only on this device to label your profile and encrypted exports.",
        ).assertIsDisplayed()
        compose.onNodeWithText("Continue").assertIsNotEnabled()

        compose.onNodeWithText("Profile name").performTextInput("   ")
        compose.waitForIdle()
        compose.onNodeWithText("Continue").assertIsNotEnabled()

        compose.onNodeWithText("Profile name").performTextReplacement("Bhaswat")
        compose.waitForIdle()
        compose.onNodeWithText("Continue").assertIsEnabled().performClick()
        compose.waitForIdle()

        // Step 3: Add Extensions
        compose.onNodeWithText("Step 3 of 4").assertIsDisplayed()
        compose.onNodeWithText("Open Extension Hub").assertIsDisplayed().performClick()
        compose.waitForIdle()
        assertTrue(navigator.lastItem is ExtensionHubScreen)

        navigator.pop()
        compose.waitForIdle()
        compose.onNodeWithText("Step 3 of 4").assertIsDisplayed()
        compose.onNodeWithText("I'll add later").performClick()
        compose.waitForIdle()

        // Step 4: Local Profile & Encrypted Transfer Explainer
        compose.onNodeWithText("Step 4 of 4").assertIsDisplayed()
        compose.onNodeWithText("You → Local profile", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Finish setup").performClick()
        compose.waitForIdle()

        assertEquals("Bhaswat", profilePreferences.effectiveProfileName())
        assertTrue(basePreferences.shownOnboardingFlow().get())
        assertEquals(2, basePreferences.onboardingState().get())
        assertTrue(basePreferences.accountInvitationSeen().get())
        assertFalse(store.getInt(Preference.appStateKey("intro_page"), 0).isSet())
        assertFalse(store.getString(Preference.appStateKey("intro_profile_name"), "").isSet())
        assertEquals(StubRootScreen, navigator.lastItem)
    }

    @Test
    fun restartResumesSavedPageAndProfileNameDraft() {
        store.getInt(Preference.appStateKey("intro_page"), 0).set(1)
        store.getString(Preference.appStateKey("intro_profile_name"), "").set("Akira")

        compose.setContent {
            TachiyomiPreviewTheme {
                Navigator(YakusokuOnboardingScreen())
            }
        }
        compose.waitForIdle()

        compose.onNodeWithText("Step 2 of 4").assertIsDisplayed()
        compose.onNodeWithText("Akira").assertIsDisplayed()
        compose.onNodeWithText("Continue").assertIsEnabled()
    }

    @Test
    fun importProfileShortcutOnIntroPushesProfileTransferScreenAndCompletesGate() {
        lateinit var navigator: Navigator

        compose.setContent {
            TachiyomiPreviewTheme {
                Navigator(listOf<Screen>(StubRootScreen, YakusokuOnboardingScreen())) { nav ->
                    navigator = nav
                    if (nav.lastItem is YakusokuOnboardingScreen) {
                        nav.lastItem.Content()
                    }
                }
            }
        }
        compose.waitForIdle()

        compose.onNodeWithText("Import existing profile (.txt)").performClick()
        compose.waitForIdle()

        assertTrue(basePreferences.shownOnboardingFlow().get())
        assertEquals(2, basePreferences.onboardingState().get())
        assertTrue(basePreferences.accountInvitationSeen().get())
        assertTrue(navigator.lastItem is ProfileTransferScreen)
        assertEquals(StubRootScreen, navigator.items.first())
    }

    @Test
    fun helpModeTraversesAllFourPagesWithoutMutatingPreferencesAndPopsOnClose() {
        store.getInt(Preference.appStateKey("intro_page"), 0).set(2)
        store.getString(Preference.appStateKey("intro_profile_name"), "").set("SavedDraft")
        lateinit var navigator: Navigator

        compose.setContent {
            TachiyomiPreviewTheme {
                Navigator(listOf<Screen>(StubRootScreen, YakusokuOnboardingScreen(help = true))) { nav ->
                    navigator = nav
                    nav.lastItem.Content()
                }
            }
        }
        compose.waitForIdle()

        compose.onNodeWithText("Step 1 of 4").assertIsDisplayed()
        compose.onNodeWithText("Import existing profile (.txt)").assertDoesNotExist()
        compose.onNodeWithText("Get started").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("Step 2 of 4").assertIsDisplayed()
        compose.onNodeWithText("Continue").assertIsEnabled().performClick()
        compose.waitForIdle()

        compose.onNodeWithText("Step 3 of 4").assertIsDisplayed()
        compose.onNodeWithText("I'll add later").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("Step 4 of 4").assertIsDisplayed()
        compose.onNodeWithText("Close").performClick()
        compose.waitForIdle()

        assertEquals(StubRootScreen, navigator.lastItem)
        assertEquals(2, store.getInt(Preference.appStateKey("intro_page"), 0).get())
        assertEquals("SavedDraft", store.getString(Preference.appStateKey("intro_profile_name"), "").get())
        assertFalse(basePreferences.shownOnboardingFlow().get())
    }

    private object StubRootScreen : Screen {
        @androidx.compose.runtime.Composable
        override fun Content() = Unit
    }
}
