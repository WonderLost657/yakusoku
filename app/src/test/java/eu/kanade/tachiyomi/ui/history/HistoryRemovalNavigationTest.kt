package eu.kanade.tachiyomi.ui.history

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import cafe.adriel.voyager.navigator.tab.TabNavigator
import eu.kanade.domain.ui.model.NavStyle
import eu.kanade.domain.ui.model.StartScreen
import eu.kanade.tachiyomi.ui.home.HomeScreen
import eu.kanade.tachiyomi.ui.home.withoutLegacyHistory
import eu.kanade.tachiyomi.ui.library.anime.AnimeLibraryTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

@ConscryptMode(ConscryptMode.Mode.OFF)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class HistoryRemovalNavigationTest {
    @get:Rule val compose = createComposeRule()

    @Test fun libraryStartDestinationAndEveryNavStyleExcludeHistory() {
        assertSame(AnimeLibraryTab, StartScreen.LIBRARY.tab)
        NavStyle.entries.forEach { style ->
            assertEquals(1, style.tabs.count { it == AnimeLibraryTab })
            assertFalse(style.tabs.contains(HistoriesTab))
            assertEquals(5, style.tabs.size)
        }
    }

    @Test fun legacyHomeTokenResolvesToSavedLibrary() {
        assertEquals(HomeScreen.Tab.AnimeLib(), HomeScreen.Tab.History.withoutLegacyHistory())
    }

    @Test fun unrelatedHomeRoutesKeepTheirIdentityAndArguments() {
        val routes = listOf(
            HomeScreen.Tab.Home,
            HomeScreen.Tab.Schedule,
            HomeScreen.Tab.Search("query"),
            HomeScreen.Tab.AnimeLib(42),
            HomeScreen.Tab.More,
        )
        routes.forEach { assertSame(it, it.withoutLegacyHistory()) }
    }

    @Test fun restoredVoyagerHistoryDestinationNormalizesToLibrary() {
        val restore = StateRestorationTester(compose)
        var current: cafe.adriel.voyager.navigator.tab.Tab? = null
        restore.setContent {
            MaterialTheme {
                TabNavigator(HistoriesTab) { navigator ->
                    RedirectLegacyHistoryTab()
                    SideEffect { current = navigator.current }
                    if (navigator.current == AnimeLibraryTab) Text("Saved anime content")
                }
            }
        }
        compose.runOnIdle { assertEquals(AnimeLibraryTab, current) }
        compose.onNodeWithText("Saved anime content").assertIsDisplayed()
        restore.emulateSavedInstanceStateRestore()
        compose.runOnIdle { assertEquals(AnimeLibraryTab, current) }
        compose.onNodeWithText("Watch history", ignoreCase = true).assertDoesNotExist()
    }

    @Test fun redirectChangesTabWithoutAddingABackStackEntry() {
        var depth = 0
        var current: cafe.adriel.voyager.navigator.tab.Tab? = null
        compose.setContent {
            cafe.adriel.voyager.navigator.Navigator(Root) { parent ->
                TabNavigator(HistoriesTab) { tabs ->
                    RedirectLegacyHistoryTab()
                    SideEffect {
                        depth = parent.items.size
                        current = tabs.current
                    }
                }
            }
        }
        compose.runOnIdle {
            assertEquals(1, depth)
            assertEquals(AnimeLibraryTab, current)
        }
    }

    @Test fun generatedLauncherShortcutsDoNotAdvertiseHistory() {
        val context = org.robolectric.RuntimeEnvironment.getApplication()
        val actions = mutableListOf<String>()
        context.resources.getXml(eu.kanade.tachiyomi.R.xml.shortcuts).use { xml ->
            while (xml.eventType != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
                if (xml.eventType == org.xmlpull.v1.XmlPullParser.START_TAG && xml.name == "intent") {
                    xml.getAttributeValue("http://schemas.android.com/apk/res/android", "action")?.let(actions::add)
                }
                xml.next()
            }
        }
        assertFalse(actions.contains(eu.kanade.tachiyomi.core.common.Constants.SHORTCUT_HISTORY))
        assertTrue(actions.contains(eu.kanade.tachiyomi.core.common.Constants.SHORTCUT_ANIMELIB))
    }
    private data object Root : cafe.adriel.voyager.core.screen.Screen {
        @androidx.compose.runtime.Composable override fun Content() = Unit
    }
}
