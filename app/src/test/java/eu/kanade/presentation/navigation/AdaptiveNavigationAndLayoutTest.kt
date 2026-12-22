package eu.kanade.presentation.navigation

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.Navigator
import cafe.adriel.voyager.navigator.currentOrThrow
import cafe.adriel.voyager.navigator.tab.TabNavigator
import cafe.adriel.voyager.navigator.tab.TabOptions
import eu.kanade.presentation.theme.CinematicTabContent
import eu.kanade.presentation.theme.LocalCinematicReducedMotion
import eu.kanade.presentation.theme.TachiyomiPreviewTheme
import eu.kanade.presentation.util.Tab
import eu.kanade.tachiyomi.ui.home.HomeScreen
import mihon.core.designsystem.utils.recommendedContentMaxWidth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import tachiyomi.presentation.core.components.material.NavigationRail
import java.io.File

@ConscryptMode(ConscryptMode.Mode.OFF)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class, qualifiers = "w400dp-h800dp")
class AdaptiveNavigationAndLayoutTest {
    @get:Rule val compose = createComposeRule()

    private open class FakeTab(
        private val index: UShort,
        private val title: String,
    ) : Tab {
        override val key: String = "fake_$title"
        override val options: TabOptions
            @Composable get() {
                val icon = rememberVectorPainter(Icons.Outlined.Home)
                return remember(icon) { TabOptions(index, title, icon) }
            }

        @Composable
        override fun Content() {
            var count by rememberSaveable { mutableIntStateOf(0) }
            val scrollState = rememberLazyListState()
            Column {
                Button(onClick = { count++ }) { Text("$title count $count") }
                LazyColumn(Modifier.height(200.dp).testTag("${title}_list"), state = scrollState) {
                    items(40, key = { it }) { Text("$title row $it", Modifier.height(48.dp)) }
                }
            }
        }
    }

    private class FakeHomeTab : FakeTab(0u, "Home")
    private class FakeExploreTab : FakeTab(1u, "Explore")
    private class FakeLibraryTab : FakeTab(2u, "Library")
    private class FakeScheduleTab : FakeTab(3u, "Schedule")
    private class FakeYouTab : FakeTab(4u, "You")

    private object Root : Screen {
        @Composable override fun Content() {}
    }

    @Test
    fun bottomNavigationExposesTouchTargetsAndSelectionSemantics() {
        val tabs = listOf(
            FakeHomeTab(),
            FakeExploreTab(),
            FakeLibraryTab(),
            FakeScheduleTab(),
            FakeYouTab(),
        )
        compose.setContent {
            TachiyomiPreviewTheme(isDark = true) {
                CompositionLocalProvider(LocalCinematicReducedMotion provides true) {
                    var current by remember { mutableStateOf<cafe.adriel.voyager.navigator.tab.Tab>(tabs.first()) }
                    HomeScreen.YakusokuNavigationBar(
                        tabs = tabs,
                        currentTab = current,
                        onSelectTab = { current = it },
                    )
                }
            }
        }

        compose.onNodeWithText("Home")
            .assertIsDisplayed()
            .assertIsSelected()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Selected"))
            .assertHeightIsAtLeast(64.dp)

        compose.onNodeWithText("Library")
            .assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Not selected"))
            .assertHeightIsAtLeast(64.dp)
            .performClick()

        compose.onNodeWithText("Library")
            .assertIsSelected()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Selected"))
    }

    @Test
    fun switchingBetweenBottomNavAndRailPreservesTabAndScrollState() {
        val home = FakeHomeTab()
        val library = FakeLibraryTab()
        val tabs = listOf(home, library)
        var expandedLayout by mutableStateOf(false)

        compose.setContent {
            TachiyomiPreviewTheme(isDark = true) {
                Navigator(Root) { root ->
                    TabNavigator(home) { tabNavigator ->
                        CompositionLocalProvider(LocalNavigator provides root) {
                            Row(Modifier.fillMaxSize()) {
                                if (expandedLayout) {
                                    NavigationRail {
                                        tabs.forEach { HomeScreen.NavigationRailItem(it) }
                                    }
                                }
                                Column(Modifier.weight(1f)) {
                                    Box(Modifier.weight(1f)) {
                                        CinematicTabContent(tabNavigator)
                                    }
                                    if (!expandedLayout) {
                                        HomeScreen.YakusokuNavigationBar(
                                            tabs = tabs,
                                            currentTab = tabNavigator.current,
                                            onSelectTab = { tabNavigator.current = it },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        compose.onNodeWithText("Library").performClick()
        compose.onNodeWithText("Library count 0").performClick()
        compose.onNodeWithTag("Library_list").performScrollToIndex(18)
        compose.onNodeWithText("Library count 1").assertIsDisplayed()

        // Switch from compact bottom bar to expanded navigation rail.
        compose.runOnIdle { expandedLayout = true }
        compose.onNodeWithText("Library count 1").assertIsDisplayed()
        compose.onNodeWithText("Library row 18").assertIsDisplayed()

        // Switch back to bottom bar; tab selection and state remain intact.
        compose.runOnIdle { expandedLayout = false }
        compose.onNodeWithText("Library count 1").assertIsDisplayed()
        compose.onNodeWithText("Library row 18").assertIsDisplayed()
    }

    @Test
    fun recommendedContentMaxWidthScalesForCompactWidth() {
        var maxWidth: Dp = 0.dp
        compose.setContent {
            MaterialTheme {
                maxWidth = recommendedContentMaxWidth()
            }
        }
        compose.runOnIdle { assertEquals(Dp.Unspecified, maxWidth) }
    }

    @Test
    @Config(qualifiers = "w900dp-h600dp")
    fun recommendedContentMaxWidthScalesForExpandedWidth() {
        var maxWidth: Dp = 0.dp
        compose.setContent {
            MaterialTheme {
                maxWidth = recommendedContentMaxWidth()
            }
        }
        compose.runOnIdle { assertEquals(1200.dp, maxWidth) }
    }

    @Test
    fun floatingPillPaddingClearsBothNavPillAndMediaSelector() {
        val expectedMinimum =
            HomeScreen.FloatingNavPillBottomMargin +
                HomeScreen.FloatingNavPillHeight +
                (HomeScreen.FloatingNavPillVerticalPadding * 2) +
                HomeScreen.FloatingMediaPillGap +
                HomeScreen.FloatingMediaPillHeight
        assertEquals(expectedMinimum, HomeScreen.FloatingBottomChromePadding)
        assertTrue(HomeScreen.FloatingBottomChromePadding >= 134.dp)
        assertTrue(HomeScreen.FloatingMediaPillGap in 8.dp..10.dp)
        assertTrue(HomeScreen.FloatingNavPillBottomMargin in 10.dp..12.dp)
    }

    @Test
    @Config(qualifiers = "w400dp-h800dp")
    fun floatingBottomNavInsetsHorizontallyOnPhone() {
        val tabs = listOf(FakeHomeTab(), FakeExploreTab(), FakeLibraryTab(), FakeScheduleTab(), FakeYouTab())
        compose.setContent {
            TachiyomiPreviewTheme(isDark = true) {
                CompositionLocalProvider(LocalCinematicReducedMotion provides true) {
                    HomeScreen.YakusokuNavigationBar(
                        tabs = tabs,
                        currentTab = tabs.first(),
                        onSelectTab = {},
                    )
                }
            }
        }
        val firstBounds = compose.onNodeWithText("Home").getUnclippedBoundsInRoot()
        val lastBounds = compose.onNodeWithText("You").getUnclippedBoundsInRoot()
        assertTrue("Expected horizontal inset >= 16.dp on start", firstBounds.left >= 16.dp)
        assertTrue("Expected horizontal inset >= 16.dp on end", 400.dp - lastBounds.right >= 16.dp)
    }

    @Test
    fun updatesAndScheduleScreensShareOuterMarginAndCinematicTokens() {
        val src = File("src/main/java").takeIf { it.isDirectory } ?: File("app/src/main/java")
        val files = listOf(
            "eu/kanade/tachiyomi/ui/schedule/ScheduleTab.kt",
            "eu/kanade/tachiyomi/ui/home/MangaTabs.kt",
            "eu/kanade/presentation/updates/manga/MangaUpdatesScreen.kt",
            "eu/kanade/presentation/updates/manga/MangaUpdatesUiItem.kt",
            "eu/kanade/presentation/updates/anime/AnimeUpdatesScreen.kt",
            "eu/kanade/presentation/updates/anime/AnimeUpdatesUiItem.kt",
        )
        files.forEach { path ->
            val content = src.resolve(path).readText()
            assertTrue(
                "$path should use CinematicTokens.OuterMarginPhone",
                content.contains("CinematicTokens.OuterMarginPhone"),
            )
            assertTrue("$path should not use legacy RowHorizontalPadding", !content.contains("RowHorizontalPadding"))
        }
        assertTrue(
            src.resolve("eu/kanade/presentation/updates/anime/AnimeUpdatesScreen.kt").readText()
                .contains("LocalFloatingPillPadding"),
        )
        assertTrue(
            src.resolve("eu/kanade/presentation/updates/manga/MangaUpdatesScreen.kt").readText()
                .contains("LocalFloatingPillPadding"),
        )
        assertTrue(
            src.resolve("eu/kanade/tachiyomi/ui/schedule/ScheduleTab.kt").readText()
                .contains("LocalFloatingPillPadding"),
        )
    }
}
