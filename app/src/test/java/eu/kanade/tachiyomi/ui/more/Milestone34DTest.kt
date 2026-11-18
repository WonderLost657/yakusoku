package eu.kanade.tachiyomi.ui.more

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import eu.kanade.domain.auth.service.AuthPreferences
import eu.kanade.domain.base.BasePreferences
import eu.kanade.domain.track.service.TrackPreferences
import eu.kanade.presentation.components.YakusokuAccountInvitationDialog
import eu.kanade.presentation.more.onboarding.ExtensionInstallationStep
import eu.kanade.presentation.more.onboarding.ExtensionStoreSetupStep
import eu.kanade.presentation.more.onboarding.TrackerSelectionStep
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.extension.anime.AnimeExtensionManager
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import mihon.domain.extension.anime.interactor.AddAnimeExtensionStore
import mihon.domain.extension.anime.interactor.GetAnimeExtensionStores
import mihon.domain.extension.anime.interactor.RemoveAnimeExtensionStore
import mihon.domain.extension.anime.interactor.UpdateAnimeExtensionStores
import org.junit.Assert.assertEquals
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
class Milestone34DTest {

    @get:Rule
    val compose = createComposeRule()

    private lateinit var store: PreferenceStore
    private lateinit var basePreferences: BasePreferences
    private lateinit var trackPreferences: TrackPreferences
    private lateinit var authPreferences: AuthPreferences
    private lateinit var trackerManager: TrackerManager
    private lateinit var getAnimeExtensionStores: GetAnimeExtensionStores
    private lateinit var addAnimeExtensionStore: AddAnimeExtensionStore
    private lateinit var removeAnimeExtensionStore: RemoveAnimeExtensionStore
    private lateinit var updateAnimeExtensionStores: UpdateAnimeExtensionStores
    private lateinit var animeExtensionManager: AnimeExtensionManager

    @Before
    fun setUp() {
        val context = RuntimeEnvironment.getApplication()
        store = InMemoryPreferenceStore()
        basePreferences = BasePreferences(context, store)
        trackPreferences = TrackPreferences(store)
        authPreferences = AuthPreferences(store)
        trackerManager = mockk(relaxed = true)
        getAnimeExtensionStores = mockk(relaxed = true)
        addAnimeExtensionStore = mockk(relaxed = true)
        removeAnimeExtensionStore = mockk(relaxed = true)
        updateAnimeExtensionStores = mockk(relaxed = true)
        animeExtensionManager = mockk(relaxed = true)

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

        Injekt.importModule(object : uy.kohesive.injekt.api.InjektModule {
            override fun uy.kohesive.injekt.api.InjektRegistrar.registerInjectables() {
                addFactory<PreferenceStore> { store }
                addFactory<BasePreferences> { basePreferences }
                addFactory<TrackPreferences> { trackPreferences }
                addFactory<AuthPreferences> { authPreferences }
                addFactory<TrackerManager> { trackerManager }
                addFactory<GetAnimeExtensionStores> { getAnimeExtensionStores }
                addFactory<AddAnimeExtensionStore> { addAnimeExtensionStore }
                addFactory<RemoveAnimeExtensionStore> { removeAnimeExtensionStore }
                addFactory<UpdateAnimeExtensionStores> { updateAnimeExtensionStores }
                addFactory<AnimeExtensionManager> { animeExtensionManager }
            }
        })
    }

    @Test
    fun trackerSelectionContinueButtonIsAlwaysEnabled() {
        var nextCalled = false

        compose.setContent {
            MaterialTheme {
                TrackerSelectionStep(onNext = { nextCalled = true })
            }
        }
        compose.waitForIdle()

        compose.onNodeWithText("Continue").assertIsDisplayed()
        compose.onNodeWithText("Continue").performClick()
        compose.waitForIdle()

        assertTrue(nextCalled)
        assertEquals(TrackerManager.TRACKER_ID_DISABLED, trackPreferences.activeTrackerId().get())
    }

    @Test
    fun storeSetupRendersSingleContinueButtonAndNoSkipButton() {
        var nextCalled = false

        compose.setContent {
            MaterialTheme {
                ExtensionStoreSetupStep(onNext = { nextCalled = true })
            }
        }
        compose.waitForIdle()

        compose.onNodeWithText("Continue").assertIsDisplayed()
        compose.onNodeWithText("Skip for now").assertDoesNotExist()
        compose.onNodeWithText("Continue").performClick()
        compose.waitForIdle()

        assertTrue(nextCalled)
    }

    @Test
    fun extensionInstallationRendersSingleContinueButtonAndNoSkipButton() {
        var nextCalled = false

        compose.setContent {
            MaterialTheme {
                ExtensionInstallationStep(onNext = { nextCalled = true }, onGoToStoreSetup = {})
            }
        }
        compose.waitForIdle()

        compose.onNodeWithText("Continue").assertIsDisplayed()
        compose.onNodeWithText("Skip for now").assertDoesNotExist()
        compose.onNodeWithText("Continue").performClick()
        compose.waitForIdle()

        assertTrue(nextCalled)
    }

    @Test
    fun accountInvitationDialogRendersAndDismisses() {
        var dismissed = false

        compose.setContent {
            MaterialTheme {
                YakusokuAccountInvitationDialog(
                    onSignIn = {},
                    onDismiss = { dismissed = true }
                )
            }
        }
        compose.waitForIdle()

        compose.onNodeWithText("Take your anime journey anywhere").assertIsDisplayed()
        compose.onNodeWithText("Sign in").assertIsDisplayed()
        compose.onNodeWithText("Not now").performClick()
        compose.waitForIdle()

        assertTrue(dismissed)
    }
}
