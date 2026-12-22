package eu.kanade.presentation.more.updater

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import eu.kanade.presentation.theme.TachiyomiPreviewTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class YakusokuUpdateScreenTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun rendersHeroNotesCtaAndCallbacksWithoutForbiddenPhrase() {
        var primaryClicks = 0
        var browserClicks = 0
        var laterClicks = 0
        var skipClicks = 0

        compose.setContent {
            TachiyomiPreviewTheme {
                YakusokuUpdateScreen(
                    currentVersion = "0.18.2.1",
                    targetVersion = "v1.0.0",
                    publishedAt = "2026-12-22T10:00:00Z",
                    changelogInfo = """
                        ## Highlights
                        - Faster updater checks
                    """.trimIndent(),
                    hasApk = true,
                    onPrimaryAction = { primaryClicks++ },
                    onOpenInBrowser = { browserClicks++ },
                    onLater = { laterClicks++ },
                    onSkipVersion = { skipClicks++ },
                )
            }
        }

        compose.onNodeWithText("Update Available").assertIsDisplayed()
        compose.onNodeWithText("v0.18.2.1 \u2192 v1.0.0").assertIsDisplayed()
        compose.onNodeWithText("Released ", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Faster updater checks", substring = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Cinematic Noir", substring = true, ignoreCase = true).assertDoesNotExist()

        compose.onNodeWithText("Download & Install").assertIsDisplayed().performClick()
        compose.onNodeWithText("View on GitHub").assertIsDisplayed().performClick()
        compose.onNodeWithText("Later").assertIsDisplayed().performClick()
        compose.onNodeWithText("Skip this version").assertIsDisplayed().performClick()

        assertEquals(1, primaryClicks)
        assertEquals(1, browserClicks)
        assertEquals(1, laterClicks)
        assertEquals(1, skipClicks)
    }

    @Test
    fun showsOpenOnGithubWhenNoApkAssetAttached() {
        compose.setContent {
            TachiyomiPreviewTheme {
                YakusokuUpdateScreen(
                    currentVersion = "0.18.2.1",
                    targetVersion = "v1.0.0",
                    changelogInfo = "",
                    hasApk = false,
                    onPrimaryAction = {},
                    onOpenInBrowser = {},
                    onLater = {},
                    onSkipVersion = {},
                )
            }
        }

        compose.onNodeWithText("Open on GitHub").assertIsDisplayed()
        compose.onNodeWithText("No release notes provided for this version.").assertIsDisplayed()
    }

    @Test
    fun showsLiveDownloadProgressAndCancelAction() {
        var canceled = false

        compose.setContent {
            TachiyomiPreviewTheme {
                YakusokuUpdateScreen(
                    currentVersion = "0.18.2.1",
                    targetVersion = "v1.0.0",
                    changelogInfo = "- Improved playback",
                    hasApk = true,
                    downloadState = YakusokuUpdateProgress(
                        isDownloading = true,
                        progress = 42,
                        isIndeterminate = false,
                    ),
                    onPrimaryAction = {},
                    onCancelDownload = { canceled = true },
                    onOpenInBrowser = {},
                    onLater = {},
                    onSkipVersion = {},
                )
            }
        }

        compose.onNodeWithText("Downloading... 42%").assertIsDisplayed()
        compose.onNodeWithText("Download & Install").assertDoesNotExist()
        assertEquals("v0.18.2.1 \u2192 v1.0.0", formatVersionTransition("0.18.2.1", "v1.0.0"))
        compose.onNodeWithContentDescription("Cancel download").performClick()
        assertTrue(canceled)
    }

    @Test
    fun updateBannerDisplaysTargetVersionAndFiresClick() {
        var clicked = false
        compose.setContent {
            TachiyomiPreviewTheme {
                YakusokuUpdateBanner(
                    versionName = "v1.2.3",
                    onClick = { clicked = true },
                )
            }
        }

        compose.onNodeWithText("Update available").assertIsDisplayed()
        compose.onNodeWithText("v1.2.3 is ready to review").assertIsDisplayed().performClick()
        assertTrue(clicked)
    }

    @Test
    fun updatePreviewGatedStrictlyOutsideReleaseBuild() {
        assertTrue(eu.kanade.presentation.more.settings.screen.about.AboutScreen.isUpdatePreviewAvailable("debug"))
        assertTrue(eu.kanade.presentation.more.settings.screen.about.AboutScreen.isUpdatePreviewAvailable("preview"))
        org.junit.Assert.assertFalse(
            eu.kanade.presentation.more.settings.screen.about.AboutScreen.isUpdatePreviewAvailable("release"),
        )
    }

    @Test
    fun previewModeShowsBannerWithoutForbiddenPhrase() {
        compose.setContent {
            TachiyomiPreviewTheme {
                YakusokuUpdateScreen(
                    currentVersion = "0.18.2.1",
                    targetVersion = "v1.0.0",
                    publishedAt = "2026-12-22T10:00:00Z",
                    changelogInfo = "## Highlights\n- Safe preview",
                    hasApk = true,
                    previewMode = true,
                    onPrimaryAction = {},
                    onOpenInBrowser = {},
                    onLater = {},
                    onSkipVersion = {},
                )
            }
        }

        compose.onNodeWithText("Preview mode").assertIsDisplayed()
        compose.onNodeWithText("Simulated release preview", substring = true).assertIsDisplayed()
        compose.onNodeWithText("v0.18.2.1 \u2192 v1.0.0").assertIsDisplayed()
        compose.onNodeWithText("Cinematic Noir", substring = true, ignoreCase = true).assertDoesNotExist()
    }
}
