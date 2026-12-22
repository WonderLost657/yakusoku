package eu.kanade.tachiyomi.ui.home

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BottomNavVisibilityTest {
    @Test fun visibilityUpdatesWithoutAnyTabletCollector() = runTest {
        HomeScreen.showBottomNav(false)
        assertFalse(HomeScreen.bottomNavVisible.value)
        HomeScreen.showBottomNav(true)
        assertTrue(HomeScreen.bottomNavVisible.value)
    }
}
