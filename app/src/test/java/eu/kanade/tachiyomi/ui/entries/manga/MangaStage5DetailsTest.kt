package eu.kanade.tachiyomi.ui.entries.manga

import android.app.Application
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.Navigator
import eu.kanade.domain.base.BasePreferences
import eu.kanade.domain.feedback.FeedbackRepository
import eu.kanade.domain.feedback.FeedbackTarget
import eu.kanade.domain.feedback.Reaction
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.presentation.entries.manga.MangaScreen
import eu.kanade.presentation.entries.manga.components.MangaSourcePicker
import eu.kanade.presentation.entries.manga.components.sanitizeSynopsis
import eu.kanade.presentation.feedback.AnimeFeedbackButtons
import eu.kanade.tachiyomi.metadata.anilist.AnilistMedia
import eu.kanade.tachiyomi.source.MangaSource
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.ui.discovery.manga.UnifiedCatalogueDetailsContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import tachiyomi.core.common.preference.InMemoryPreferenceStore
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.items.chapter.model.Chapter
import tachiyomi.domain.library.service.LibraryPreferences
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.InjektModule
import uy.kohesive.injekt.api.InjektRegistrar
import uy.kohesive.injekt.api.addSingletonFactory
import uy.kohesive.injekt.api.get
import java.io.File

@ConscryptMode(ConscryptMode.Mode.OFF)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], qualifiers = "w411dp-h960dp-xxhdpi", application = Application::class)
class MangaStage5DetailsTest {

    @get:Rule
    val compose = createComposeRule()

    private val sampleMedia = AnilistMedia(
        id = 30002,
        idMal = 2,
        preferredTitle = "Berserk",
        romajiTitle = "Berserk",
        englishTitle = "Berserk",
        nativeTitle = "ベルセルク",
        synonyms = emptyList(),
        description =
        "Guts fights fate.<br><br><i>Brutal &amp; unforgettable</i> &#39;dark fantasy&#39; &lt;classic&gt;.",
        status = SManga.ONGOING,
        episodes = null,
        seasonYear = 1989,
        coverImageUrl = null,
        bannerImageUrl = null,
        genres = listOf("Action", "Dark Fantasy"),
        format = "MANGA",
        averageScore = 93,
    )

    private val sampleSource = object : MangaSource {
        override val id: Long = 42L
        override val name: String = "MangaDex"
        override val lang: String = "en"
        override suspend fun getMangaDetails(manga: SManga): SManga = manga
        override suspend fun getChapterList(manga: SManga): List<
            eu.kanade.tachiyomi.source.model
                .SChapter,
            > = emptyList()
        override suspend fun getPageList(chapter: eu.kanade.tachiyomi.source.model.SChapter): List<
            eu.kanade.tachiyomi
                .source.model.Page,
            > = emptyList()
    }

    @Test
    fun sanitizeSynopsisStripsHtmlAndDecodesEntities() {
        val raw =
            "<p>Line one<br><br><i>Italic</i> &amp; <b>Bold</b> &quot;quote&quot; &#39;apos&#39; &lt;tag&gt; " +
                "&amp;lt;safe&amp;gt;</p>"
        val clean = sanitizeSynopsis(raw)
        assertFalse(clean.contains("<br", ignoreCase = true))
        assertFalse(clean.contains("<i>"))
        assertFalse(clean.contains("<b>"))
        assertFalse(clean.contains("<p>"))
        assertTrue(clean.contains("Line one\n\nItalic & Bold \"quote\" 'apos' <tag> &lt;safe&gt;"))
        assertEquals("", sanitizeSynopsis(null))
        assertEquals("", sanitizeSynopsis("   "))
    }

    @Test
    fun mangaScreenHasUnifiedHeaderThreeSlotRowSingleCtaAndNoFab() {
        val src = File("src/main/java").takeIf { it.isDirectory } ?: File("app/src/main/java")
        val screenSrc = src.resolve("eu/kanade/presentation/entries/manga/MangaScreen.kt").readText()
        assertFalse(screenSrc.contains("ExtendedFloatingActionButton"))

        val store = InMemoryPreferenceStore()
        Injekt.importModule(
            object : InjektModule {
                override fun InjektRegistrar.registerInjectables() {
                    if (runCatching { Injekt.get<BasePreferences>() }.isFailure) {
                        addSingletonFactory { BasePreferences(ApplicationProvider.getApplicationContext(), store) }
                    }
                    if (runCatching { Injekt.get<SourcePreferences>() }.isFailure) {
                        addSingletonFactory { SourcePreferences(store) }
                    }
                    if (runCatching { Injekt.get<UiPreferences>() }.isFailure) {
                        addSingletonFactory { UiPreferences(store) }
                    }
                }
            },
        )
        val repo = FeedbackRepository(store)
        val manga = Manga.create().copy(
            id = 7L,
            source = 42L,
            url = "/title/berserk",
            title = "Berserk",
            description = sampleMedia.description,
            genre = sampleMedia.genres,
            status = SManga.ONGOING.toLong(),
        )
        val ch1 = Chapter.create().copy(id = 1L, mangaId = 7L, chapterNumber = 1.0, name = "Chapter 1")
        val state = MangaScreenModel.State.Success(
            manga = manga,
            source = sampleSource,
            isFromSource = false,
            chapters = listOf(
                ChapterList.Item(
                    chapter = ch1,
                    downloadState = eu.kanade.tachiyomi.data.download.manga.model.MangaDownload.State.NOT_DOWNLOADED,
                    downloadProgress = 0,
                ),
            ),
            availableScanlators = emptySet(),
            excludedScanlators = emptySet(),
            availableExtensionSources = listOf(sampleSource),
            selectedSourceId = 42L,
        )
        val target = FeedbackTarget.manga(manga, sampleMedia.id)!!

        compose.setContent {
            Navigator(
                object : Screen {
                    override val key = "stage5-manga-screen-test"

                    @Composable
                    override fun Content() {
                        val host = remember { SnackbarHostState() }
                        MangaScreen(
                            state = state,
                            snackbarHostState = host,
                            nextUpdate = null,
                            isTabletUi = false,
                            chapterSwipeStartAction = LibraryPreferences.ChapterSwipeAction.Disabled,
                            chapterSwipeEndAction = LibraryPreferences.ChapterSwipeAction.Disabled,
                            navigateUp = {},
                            onChapterClicked = {},
                            onAddToLibraryClicked = {},
                            onTrackingClicked = {},
                            onTagSearch = {},
                            onFilterButtonClicked = {},
                            onRefresh = {},
                            onContinueReading = {},
                            onSearch = { _, _ -> },
                            onCoverClicked = {},
                            onShareClicked = {},
                            onEditCategoryClicked = null,
                            onEditFetchIntervalClicked = null,
                            onMigrateClicked = null,
                            onMultiBookmarkClicked = { _, _ -> },
                            onMultiMarkAsReadClicked = { _, _ -> },
                            onMarkPreviousAsReadClicked = {},
                            onMultiDeleteClicked = {},
                            onChapterSwipe = { _, _ -> },
                            onChapterSelected = { _, _, _, _ -> },
                            onAllChapterSelected = {},
                            onInvertSelection = {},
                            anilistMedia = sampleMedia,
                            feedback = { AnimeFeedbackButtons(target, repository = repo) },
                        )
                    }
                },
            )
        }

        compose.onAllNodesWithText("Berserk").onLast().assertIsDisplayed()
        compose.onNodeWithText("1989, MANGA, 93%").assertIsDisplayed()
        compose.onNodeWithText("More").assertIsDisplayed()
        compose.onNodeWithText("Start Chapter 1").assertIsDisplayed()
        compose.onNodeWithText("Add to library").assertIsDisplayed()
        compose.onNodeWithText("Tracking").assertIsDisplayed()
        compose.onNodeWithContentDescription("Like manga").assertIsDisplayed()
        compose.onNodeWithContentDescription("Dislike manga").assertIsDisplayed()
        compose.onNodeWithText("Switch").assertIsDisplayed()
        compose.onNodeWithText("Chapters").assertIsDisplayed()

        // Toggle Like via the reused AnimeFeedbackButtons composable.
        compose.onNodeWithContentDescription("Like manga").performClick()
        assertEquals(Reaction.LIKE, repo.state.value.document.records[target.key]?.reaction)

        compose.onNodeWithContentDescription("More options").performClick()
        assertTrue(compose.onAllNodesWithText("WebView", ignoreCase = true).fetchSemanticsNodes().isEmpty())
        assertTrue(compose.onAllNodesWithText("Open in WebView", ignoreCase = true).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun catalogueDetailsRendersUnifiedLayoutUnmatchedState() {
        val repo = FeedbackRepository(InMemoryPreferenceStore())
        val target = FeedbackTarget.manga(sampleMedia)!!
        val synthetic = Manga.create().copy(
            id = -30002L,
            title = sampleMedia.preferredTitle,
            description = sampleMedia.description,
            genre = sampleMedia.genres,
        )

        compose.setContent {
            val host = remember { SnackbarHostState() }
            UnifiedCatalogueDetailsContent(
                media = sampleMedia,
                displayManga = synthetic,
                sourceName = "AniList",
                isFavorite = false,
                trackingCount = 0,
                isTabletUi = false,
                snackbarHostState = host,
                chapters = emptyList(),
                totalChapterCount = 0,
                nextUnreadChapter = null,
                hasAnyReadProgress = false,
                isSourceResolving = false,
                isChaptersLoading = false,
                chaptersError = null,
                sourceStatusMessage = "Select a reading source above to load chapters.",
                hasEligibleSources = true,
                hasFilterActive = false,
                onNavigateUp = {},
                onCoverClick = {},
                onSearch = { _, _ -> },
                onTagSearch = {},
                onCopyTagToClipboard = {},
                onShareClicked = {},
                onRefresh = {},
                onToggleSort = {},
                onToggleFilter = {},
                onPrimaryAction = {},
                onAddToLibraryClicked = {},
                onTrackingClicked = {},
                onOpenExtensionHub = {},
                onRetryChapters = {},
                onChapterClicked = {},
                onRelationClicked = {},
                feedback = { AnimeFeedbackButtons(target, repository = repo) },
                sourcePickerSlot = {
                    MangaSourcePicker(
                        selectedSourceId = null,
                        availableSources = listOf(sampleSource),
                        onSourceSelected = {},
                        fallbackSourceName = "None selected",
                        mangaTitle = sampleMedia.preferredTitle,
                    )
                },
            )
        }

        compose.onAllNodesWithText("Berserk").onLast().assertIsDisplayed()
        compose.onNodeWithText("1989, MANGA, 93%").assertIsDisplayed()
        compose.onNodeWithText("Select reading source").assertIsDisplayed()
        compose.onNodeWithText("Add to library").assertIsDisplayed()
        compose.onNodeWithText("Tracking").assertIsDisplayed()
        compose.onNodeWithContentDescription("Like manga").assertIsDisplayed()
        compose.onNodeWithContentDescription("Dislike manga").assertIsDisplayed()
        compose.onNodeWithText("Switch").assertIsDisplayed()
        compose.onNodeWithText("Chapters").assertIsDisplayed()
    }
}
