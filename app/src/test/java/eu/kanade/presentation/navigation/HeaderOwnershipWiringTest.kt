package eu.kanade.presentation.navigation

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

/** Architectural guard complements rendered component/navigation tests: tabs cannot stack a brand bar. */
class HeaderOwnershipWiringTest {
    private fun source(path: String): String {
        val root = if (File("src/main/java").isDirectory) File("src/main/java") else File("app/src/main/java")
        return File(root, "eu/kanade/$path.kt").readText()
    }

    @Test fun `only Home owns HomeHeader and You hub owns settings among main destinations`() {
        listOf(
            "library/anime/AnimeLibraryTab",
            "search/SearchTab",
            "discovery/DiscoveryTab",
            "schedule/ScheduleTab",
        ).forEach {
            val tab = source("tachiyomi/ui/$it")
            assertFalse(tab.contains("SettingsScreen("), it)
            assertFalse(tab.contains("StitchTopBar("), it)
            assertFalse(tab.contains("HomeHeader("), it)
        }
        val homeTab = source("tachiyomi/ui/home/HomeTab")
        assertTrue(homeTab.contains("HomeHeader("))
        assertTrue(homeTab.contains("SearchTab("))
        val more = source("presentation/more/MoreScreen")
        assertFalse(Regex("\\bSettingsScreen\\(").containsMatchIn(more))
        assertTrue(more.contains("SettingsSearchScreen("))
        assertTrue(more.contains("UnifiedHistoryScreen("))
    }

    @Test fun `Library has one toolbar and delegates system insets to Material`() {
        val tab = source("tachiyomi/ui/library/anime/AnimeLibraryTab")
        assertEquals(1, Regex("LibraryToolbar\\(").findAll(tab).count())
        assertFalse(tab.contains("statusBarsPadding"))
        assertTrue(tab.contains("stringResource(MR.strings.label_library)"))
        assertTrue(tab.contains("onSearchQueryChange = screenModel::search"))
        assertTrue(tab.contains("onClickFilter = screenModel::showSettingsDialog"))
        assertTrue(tab.contains("openLibraryDiscovery(tabNavigator)"))
    }
}
