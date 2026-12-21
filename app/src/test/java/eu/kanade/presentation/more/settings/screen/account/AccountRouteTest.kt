package eu.kanade.presentation.more.settings.screen.account

import eu.kanade.domain.ui.MediaMode
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.domain.feedback.FeedbackRepository
import eu.kanade.tachiyomi.ui.more.MoreTab
import kotlinx.coroutines.flow.flowOf
import tachiyomi.domain.entries.anime.interactor.GetLibraryAnime
import tachiyomi.domain.entries.manga.interactor.GetLibraryManga
import tachiyomi.domain.history.anime.interactor.GetAnimeHistory
import android.app.Application
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import cafe.adriel.voyager.navigator.Navigator
import eu.kanade.domain.auth.model.AuthState
import eu.kanade.domain.auth.model.AuthUser
import eu.kanade.domain.auth.service.AuthManager
import eu.kanade.tachiyomi.data.accountsync.*
import eu.kanade.tachiyomi.data.profile.LocalProfileStore
import eu.kanade.tachiyomi.di.PreferenceModule
import eu.kanade.tachiyomi.network.NetworkHelper
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import okhttp3.OkHttpClient
import org.junit.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import tachiyomi.data.handlers.anime.AnimeDatabaseHandler
import tachiyomi.data.ytie.YtieEventRepositoryImpl
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.*

@ConscryptMode(ConscryptMode.Mode.OFF)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AccountRouteTest {
    @get:Rule val compose = createComposeRule()
    private val previous = Injekt
    private val state = MutableStateFlow<AuthState>(AuthState.RestoringSession)
    private val user = AuthUser("one", "first", "")

    @Before fun setup() {
        dev.mihon.injekt.patchInjekt()
        val app = RuntimeEnvironment.getApplication()
        val profile = LocalProfileStore(app)
        Injekt.importModule(PreferenceModule(app, profile))
        Injekt.addSingleton(profile)
        Injekt.addSingleton(mockk<AuthManager> { every { this@mockk.state } returns this@AccountRouteTest.state })
        Injekt.addSingleton(mockk<NetworkHelper> { every { client } returns OkHttpClient() })
        Injekt.addSingleton(mockk<AnimeDatabaseHandler>())
        Injekt.addSingleton(YtieEventRepositoryImpl(Injekt.get()))
        Injekt.addSingleton(FeedbackRepository(Injekt.get()))
        Injekt.importModule(object : InjektModule {
            override fun InjektRegistrar.registerInjectables() = registerAccountSync(app)
        })
    }

    @After fun restore() { Injekt = previous }
    @Test fun animeProfileOpensAccount() = openFromYou(MediaMode.ANIME, "Guest")

    @Test fun mangaSyncOpensFirebaseJournal() = openFromYou(MediaMode.MANGA, "Account and Firebase sync")

    private fun openFromYou(mode: MediaMode, entry: String) {
        state.value = if (mode == MediaMode.ANIME) AuthState.Guest else AuthState.FirebaseAuthenticated(user)
        Injekt.get<UiPreferences>().mediaMode().set(mode)
        Injekt.addSingleton(mockk<GetLibraryAnime> { every { subscribe() } returns flowOf(emptyList()) })
        Injekt.addSingleton(mockk<GetAnimeHistory> { every { subscribe(any()) } returns flowOf(emptyList()) })
        Injekt.addSingleton(mockk<GetLibraryManga> { every { subscribe() } returns flowOf(emptyList()) })
        compose.setContent { Navigator(MoreTab) }
        if (mode == MediaMode.MANGA) {
            compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(entry))
        }
        compose.onNodeWithText(entry).performClick()
        compose.onNodeWithText("Account and sync").assertExists()
        if (mode == MediaMode.MANGA) {
            compose.onNodeWithText("Open this account’s local profile to use synchronization.").assertExists()
        } else {
            compose.onNodeWithText("Sign in with email").assertExists()
        }
    }

    @Test fun journalResolvesWithoutLiveFirebaseOrBackend() {
        Assert.assertNotNull(Injekt.get<AccountSyncCoordinator>())
        Assert.assertFalse(Injekt.get<FirebaseAccountSyncPolicy>().available())
    }

    @Test fun restoredAccountSurvivesOfflineSwitchAndLogout() {
        compose.setContent { Navigator(SettingsAccountScreen) }
        compose.runOnIdle { state.value = AuthState.FirebaseAuthenticated(user) }
        compose.onNodeWithText("first").assertExists()
        compose.runOnIdle { state.value = AuthState.BackendUnavailable(user) }
        compose.onNodeWithText("Retry").assertExists()
        compose.runOnIdle { state.value = AuthState.FirebaseAuthenticated(user.copy(id = "two", username = "second")) }
        compose.onNodeWithText("second").assertExists()
        compose.onNodeWithText("first").assertDoesNotExist()
        compose.runOnIdle { state.value = AuthState.Loading }
        compose.onNodeWithText("second").assertDoesNotExist()
        compose.runOnIdle { state.value = AuthState.Guest }
        compose.onNodeWithText("Sign in with email").performClick()
        compose.onNodeWithText("Email address").assertExists()
    }
}
