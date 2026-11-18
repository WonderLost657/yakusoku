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
import io.mockk.every
import io.mockk.mockk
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

    @get:Rule
    val compose = createComposeRule()

    private lateinit var store: PreferenceStore
    private lateinit var basePreferences: BasePreferences
    private lateinit var trackPreferences: TrackPreferences
    private lateinit var trackerManager: TrackerManager

    @Before
    fun setUp() {
        val context = RuntimeEnvironment.getApplication()
        store = InMemoryPreferenceStore()
        basePreferences = BasePreferences(context, store)
        trackPreferences = TrackPreferences(store)

        trackerManager = mockk(relaxed = true)

        // Mock valid resource IDs to prevent painterResource(0) crashes
        every { trackerManager.aniList.getLogo() } returns eu.kanade.tachiyomi.R.drawable.yakusoku_home_mark
        every { trackerManager.myAnimeList.getLogo() } returns eu.kanade.tachiyomi.R.drawable.yakusoku_home_mark
        every { trackerManager.kitsu.getLogo() } returns eu.kanade.tachiyomi.R.drawable.yakusoku_home_mark
        every { trackerManager.shikimori.getLogo() } returns eu.kanade.tachiyomi.R.drawable.yakusoku_home_mark

        every { trackerManager.aniList.id } returns TrackerManager.ANILIST
        every { trackerManager.myAnimeList.id } returns 1L
        every { trackerManager.kitsu.id } returns TrackerManager.KITSU
        every { trackerManager.shikimori.id } returns 4L

        Injekt.importModule(object : uy.kohesive.injekt.api.InjektModule {
            override fun uy.kohesive.injekt.api.InjektRegistrar.registerInjectables() {
                addFactory<PreferenceStore> { store }
                addFactory<BasePreferences> { basePreferences }
                addFactory<TrackPreferences> { trackPreferences }
                addFactory<TrackerManager> { trackerManager }
            }
        })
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

        compose.onNodeWithText("Welcome to Yakusoku").assertIsDisplayed()
        compose.onNodeWithText("Get Started").assertIsDisplayed()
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

        compose.onNodeWithText("Get Started").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("Connect Tracking").assertIsDisplayed()
        compose.onNodeWithText("Continue without tracking").assertIsDisplayed()
    }

    @Test
    fun continueWithoutTrackingPersistsDisabledAndCompletesOnboarding() {
        compose.setContent {
            MaterialTheme {
                androidx.compose.runtime.key(System.nanoTime()) {
                    Navigator(YakusokuOnboardingScreen())
                }
            }
        }
        compose.waitForIdle()

        compose.onNodeWithText("Get Started").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("Continue without tracking").performClick()
        compose.waitForIdle()

        assertEquals(TrackerManager.TRACKER_ID_DISABLED, trackPreferences.activeTrackerId().get())
        assertTrue(basePreferences.shownOnboardingFlow().get())
        assertEquals(0, store.getInt("onboarding_current_step", 0).get())
    }
}
