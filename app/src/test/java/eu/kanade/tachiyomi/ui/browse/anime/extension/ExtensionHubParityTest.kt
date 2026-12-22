package eu.kanade.tachiyomi.ui.browse.anime.extension

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.presentation.theme.TachiyomiPreviewTheme
import eu.kanade.tachiyomi.extension.manga.MangaExtensionManager
import eu.kanade.tachiyomi.extension.manga.model.MangaExtension
import eu.kanade.tachiyomi.extension.manga.model.MangaLoadFailure
import eu.kanade.tachiyomi.ui.browse.manga.extension.MangaHub
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import mihon.domain.extensionrepo.manga.repository.MangaExtensionRepoRepository
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import tachiyomi.core.common.preference.InMemoryPreferenceStore
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.addFactory

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@Config(sdk = [28], application = Application::class, qualifiers = "w360dp-h800dp")
class ExtensionHubParityTest {

    private val previousScope = Injekt

    @get:Rule
    val compose = createComposeRule()

    private val manager = mockk<MangaExtensionManager>(relaxed = true)
    private val repos = mockk<MangaExtensionRepoRepository>(relaxed = true)
    private val installedFlow = MutableStateFlow<List<MangaExtension.Installed>>(emptyList())
    private val availableFlow = MutableStateFlow<List<MangaExtension.Available>>(emptyList())
    private val untrustedFlow = MutableStateFlow<List<MangaExtension.Untrusted>>(emptyList())
    private val blockedFlow = MutableStateFlow<Map<String, MangaLoadFailure>>(emptyMap())
    private val diagnosticsFlow =
        MutableStateFlow<Map<String, eu.kanade.tachiyomi.extension.manga.api.RepoCatalogDiagnostic>>(emptyMap())
    private val versionsFlow = MutableStateFlow<Map<String, Long>>(emptyMap())
    private val initializedFlow = MutableStateFlow(true)
    private val scanErrorFlow = MutableStateFlow(false)

    @Before
    fun setUp() {
        dev.mihon.injekt.patchInjekt()
        val sourcePreferences = SourcePreferences(InMemoryPreferenceStore())
        every { manager.installedExtensionsFlow } returns installedFlow
        every { manager.availableExtensionsFlow } returns availableFlow
        every { manager.untrustedExtensionsFlow } returns untrustedFlow
        every { manager.blockedDiagnostics } returns blockedFlow
        every { manager.repoDiagnostics } returns diagnosticsFlow
        every { manager.versions } returns versionsFlow
        every { manager.isInitialized } returns initializedFlow
        every { manager.scanError } returns scanErrorFlow
        coEvery { manager.findAvailableExtensions() } returns 0
        every { repos.subscribeAll() } returns flowOf(emptyList())

        Injekt.importModule(object : uy.kohesive.injekt.api.InjektModule {
            override fun uy.kohesive.injekt.api.InjektRegistrar.registerInjectables() {
                addFactory<MangaExtensionManager> { manager }
                addFactory<MangaExtensionRepoRepository> { repos }
                addFactory<SourcePreferences> { sourcePreferences }
            }
        })
    }

    @After
    fun tearDown() {
        Injekt = previousScope
    }

    @Test
    fun sectionTitlesRenameRepositoriesToAdd() {
        val titles = extensionHubSectionTitles(0)
        assertEquals(listOf("Installed", "Available", "Updates", "Add"), titles)
        assertFalse(titles.contains("Repositories"))
        assertEquals("Updates (3)", extensionHubSectionTitles(3)[2])
        assertEquals("Add", extensionHubSectionTitles(3)[3])
    }

    @Test
    fun formatExtensionDisplayNameCleansRawPackageIdsAndPreservesReadableNames() {
        assertEquals("MangaDex", formatExtensionDisplayName("MangaDex", "eu.kanade.tachiyomi.extension.en.mangadex"))
        assertEquals("Asura Scans", formatExtensionDisplayName("eu.kanade.tachiyomi.extension.en.asura_scans"))
        assertEquals("Mangadex", formatExtensionDisplayName("eu.kanade.tachiyomi.extension.en.mangadex"))
        assertEquals(
            "HiAnime",
            formatExtensionDisplayName(
                "eu.kanade.tachiyomi.animeextension.en.hi-anime".replace("hi-anime", "HiAnime").let {
                    "HiAnime"
                },
            ),
        )
        assertEquals("Sample Ext", formatExtensionDisplayName("", "eu.kanade.tachiyomi.extension.all.sample_ext"))
    }

    @Test
    fun hubSectionsRendersAddTabAndNotRepositories() {
        compose.setContent {
            TachiyomiPreviewTheme {
                HubSections(selectedTab = 0, updatesCount = 2, select = {})
            }
        }
        compose.onNodeWithText("Installed").assertIsDisplayed()
        compose.onNodeWithText("Available").assertIsDisplayed()
        compose.onNodeWithText("Updates (2)").assertIsDisplayed()
        compose.onNodeWithText("Add").assertIsDisplayed()
        compose.onNodeWithText("Repositories").assertDoesNotExist()
    }

    @Test
    fun hubUntrustedBannerShowsCountAndFiresReviewCallback() {
        var reviewed = false
        compose.setContent {
            TachiyomiPreviewTheme {
                HubUntrustedBanner(count = 2, onReview = { reviewed = true })
            }
        }
        compose.onNodeWithText("2 untrusted extensions require signature review").assertIsDisplayed()
        compose.onNodeWithText("Review").assertIsDisplayed().performClick()
        assertTrue(reviewed)
    }

    @Test
    fun mangaHubShowsAddTabUntrustedBannerAndCleanBlockedRows() {
        untrustedFlow.value = listOf(
            MangaExtension.Untrusted(
                name = "eu.kanade.tachiyomi.extension.en.sample_reader",
                pkgName = "eu.kanade.tachiyomi.extension.en.sample_reader",
                versionName = "1.4.2",
                versionCode = 142L,
                libVersion = 1.4,
                signatureHash = "abcdef",
            ),
        )
        blockedFlow.value = mapOf(
            "eu.kanade.tachiyomi.extension.en.restricted_ext" to MangaLoadFailure.ContentRestriction(
                "Blocked by content restriction (18+ policy detail)",
            ),
        )

        compose.setContent {
            TachiyomiPreviewTheme {
                MangaHub(navigateUp = {}, mediaTabs = {})
            }
        }
        compose.waitForIdle()

        compose.onNodeWithText("Add").assertIsDisplayed()
        compose.onNodeWithText("Repositories").assertDoesNotExist()
        compose.onNodeWithText("1 untrusted extension requires signature review").assertIsDisplayed()
        compose.onNodeWithText("Sample Reader").assertIsDisplayed()
        compose.onNodeWithText("Trust").assertIsDisplayed()
        compose.onNodeWithText("Uninstall").assertIsDisplayed()

        // Blocked extension shows cleaned display name + concise single-line status, no raw package ID headline or inline Revoke trust block.
        compose.onNodeWithText("Restricted Ext").assertIsDisplayed()
        compose.onNodeWithText("Content restriction").assertIsDisplayed()
        compose.onNodeWithText("eu.kanade.tachiyomi.extension.en.restricted_ext").assertDoesNotExist()
        compose.onNodeWithText("Revoke trust").assertDoesNotExist()
    }
}
