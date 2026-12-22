package eu.kanade.tachiyomi.ui.discovery.manga

import android.app.Application
import android.os.Looper
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import eu.kanade.domain.base.BasePreferences
import eu.kanade.domain.feedback.FeedbackRepository
import eu.kanade.domain.feedback.FeedbackTarget
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.tachiyomi.data.reading.ReadingStore
import eu.kanade.tachiyomi.data.ytie.YtiePreferences
import eu.kanade.tachiyomi.metadata.anilist.AnilistMedia
import eu.kanade.tachiyomi.network.HttpException
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.source.model.SMangaUpdate
import eu.kanade.tachiyomi.ui.discovery.ExploreEditorialFeed
import eu.kanade.tachiyomi.ui.home.MangaHomeScreenModel
import eu.kanade.tachiyomi.ui.home.MangaMatches
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import tachiyomi.core.common.preference.InMemoryPreferenceStore
import tachiyomi.domain.entries.manga.interactor.GetLibraryManga
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.items.chapter.model.NoChaptersException
import tachiyomi.domain.tastefusion.model.ExplicitTastePreferences
import tachiyomi.domain.tastefusion.model.TasteFusionProfile
import tachiyomi.domain.tastefusion.service.MediaTaste

@ConscryptMode(ConscryptMode.Mode.OFF)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], qualifiers = "w411dp-h960dp-xxhdpi", application = Application::class)
class Stage6MangaRecommendationsAndChaptersTest {

    @get:Rule
    val compose = createComposeRule()

    private fun media(id: Int, title: String, genres: List<String> = listOf("Action")) = AnilistMedia(
        id = id,
        idMal = id,
        preferredTitle = title,
        romajiTitle = title,
        englishTitle = title,
        nativeTitle = null,
        synonyms = emptyList(),
        description = "Synopsis for $title",
        status = SManga.ONGOING,
        episodes = null,
        seasonYear = 2024,
        coverImageUrl = null,
        bannerImageUrl = null,
        genres = genres,
        format = "MANGA",
        averageScore = 88,
    )

    @Test
    fun `consent OFF keeps MangaExploreModel unpersonalized and skips ReadingStore projection`() {
        val prefStore = InMemoryPreferenceStore()
        val ytiePrefs = YtiePreferences(prefStore).also { it.reading().set(false) }
        val basePrefs = BasePreferences(ApplicationProvider.getApplicationContext(), prefStore)
        val sourcePrefs = SourcePreferences(prefStore)
        val readingStore = mockk<ReadingStore>(relaxed = true) {
            every { prefs } returns ytiePrefs
            every { revision } returns MutableStateFlow(0L)
            every { hasCurrentOwner() } returns true
            every { animeProfiles() } returns flowOf(mockk(relaxed = true))
        }
        val getLibrary = mockk<GetLibraryManga> {
            every { subscribe() } returns flowOf(emptyList())
        }
        val spotlight = media(1, "Spotlight Work", listOf("Fantasy"))
        val pick = media(2, "Curated Fallback", listOf("Action"))
        val repo = mockk<MangaCatalogRepository>()
        coEvery { repo.getExploreFeed(any(), any(), any()) } returns MangaExploreFeed(
            trending = listOf(spotlight, pick),
        )

        val model = MangaExploreModel(
            repository = repo,
            readingStoreProvider = { readingStore },
            basePreferencesProvider = { basePrefs },
            getLibraryMangaProvider = { getLibrary },
            sourcePreferencesProvider = { sourcePrefs },
        )

        compose.runOnIdle {
            model.select(CatalogueFilter("", MangaRegionFilter.ALL, MangaExploreCategory.FOR_YOU, null))
        }
        compose.waitUntil(5_000L) {
            shadowOf(Looper.getMainLooper()).idle()
            !model.loading && model.feed.trending.isNotEmpty()
        }

        assertFalse(model.isPersonalized)
        assertTrue(model.tasteMatches.isEmpty())
        coVerify(exactly = 0) { readingStore.project(any()) }

        val fallback = buildMangaFallbackRecommendations(
            pool = model.feed.allDistinct,
            excludeIds = setOf(spotlight.id),
            limit = 6,
        )
        assertEquals(listOf("Curated Fallback"), fallback.map { it.title })
        assertTrue(fallback.all { it.explanation == null })
    }

    @Test
    fun `consent ON ranks AniList candidates via YTIE and marks personalized`() {
        val prefStore = InMemoryPreferenceStore()
        val ytiePrefs = YtiePreferences(prefStore).also { it.reading().set(true) }
        val basePrefs = BasePreferences(ApplicationProvider.getApplicationContext(), prefStore)
        val sourcePrefs = SourcePreferences(prefStore)
        val likedProfile = TasteFusionProfile(
            profileId = "manga",
            explicitPreferences = ExplicitTastePreferences(preferredFeatureIds = setOf("genre.action")),
        )
        val readingStore = mockk<ReadingStore>(relaxed = true) {
            every { prefs } returns ytiePrefs
            every { revision } returns MutableStateFlow(1L)
            every { hasCurrentOwner() } returns true
            every { animeProfiles() } returns flowOf(null)
            coEvery { project(any()) } returns MediaTaste(likedProfile)
        }
        val getLibrary = mockk<GetLibraryManga> {
            every { subscribe() } returns flowOf(emptyList())
        }
        val actionWork = media(10, "Action Hit", listOf("Action"))
        val romanceWork = media(11, "Romance Pick", listOf("Romance"))
        val repo = mockk<MangaCatalogRepository>()
        coEvery { repo.getExploreFeed(any(), any(), any()) } returns MangaExploreFeed(
            trending = listOf(romanceWork, actionWork),
        )

        val model = MangaExploreModel(
            repository = repo,
            readingStoreProvider = { readingStore },
            basePreferencesProvider = { basePrefs },
            getLibraryMangaProvider = { getLibrary },
            sourcePreferencesProvider = { sourcePrefs },
        )

        compose.runOnIdle {
            model.select(CatalogueFilter("", MangaRegionFilter.ALL, MangaExploreCategory.FOR_YOU, null))
        }
        compose.waitUntil(5_000L) {
            shadowOf(Looper.getMainLooper()).idle()
            model.isPersonalized && model.tasteMatches.isNotEmpty()
        }

        assertTrue(model.isPersonalized)
        assertEquals("Action Hit", model.tasteMatches.first().title)
        assertEquals("Action", model.tasteMatches.first().explanation)
    }

    @Test
    @Suppress("ktlint:standard:max-line-length")
    fun `ExploreEditorialFeed shows Recommended for you when not personalized and Matches your taste when personalized`() {
        val spotlight = media(1, "Hero Manga").toMangaHomeItem()
        val pick = media(2, "Pick Manga").toMangaHomeItem(explanation = "Because you liked Action")
        var personalized by mutableStateOf(false)

        compose.setContent {
            ExploreEditorialFeed(
                spotlight = spotlight,
                items = listOf(spotlight, pick),
                isPersonalized = personalized,
                tasteMatchesOverride = listOf(if (personalized) pick else pick.copy(explanation = null)),
                onItemClick = {},
                onGenreClick = {},
            )
        }

        compose.onNodeWithText("Recommended for you").assertIsDisplayed()
        assertTrue(compose.onAllNodesWithText("Because you liked Action").fetchSemanticsNodes().isEmpty())

        compose.runOnIdle { personalized = true }
        compose.onNodeWithText("Matches your taste").assertIsDisplayed()
        compose.onNodeWithText("Because you liked Action").assertIsDisplayed()
    }

    @Test
    fun `MangaMatches renders Recommended for you in incognito and strips reasons`() {
        val stateFlow = MutableStateFlow(MangaHomeScreenModel.State(hasLoadedLocalData = true, incognitoMode = true))
        val homeModel = mockk<MangaHomeScreenModel>(relaxed = true) {
            every { state } returns stateFlow
        }
        val item = media(5, "Incognito Pick").toMangaHomeItem(explanation = "Secret Reason")

        compose.setContent {
            MangaMatches(
                model = homeModel,
                items = listOf(item),
                isPersonalized = true,
                showReasons = true,
                onItemClick = {},
            )
        }

        compose.onNodeWithText("Recommended for you").assertIsDisplayed()
        compose.onNodeWithText("Incognito Pick").assertIsDisplayed()
        assertTrue(compose.onAllNodesWithText("Secret Reason").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun `loadAndSyncCatalogueChapters recovers from stale persisted URL and propagates cancellation`() = runBlocking {
        val work = media(77, "Solo Leveling")
        val stale = SManga.create().apply {
            url = "/series/old-slug"
            title = "Solo Leveling"
            initialized = true
        }
        val fresh = SManga.create().apply {
            url = "/series/new-slug"
            title = "Solo Leveling"
            initialized = true
        }
        val chapter = SChapter.create().apply {
            url = "/ch/1"
            name = "Chapter 1"
            chapter_number = 1f
        }
        val source = mockk<CatalogueSource> {
            every { id } returns 99L
            every { name } returns "Asura Scans"
        }
        coEvery {
            source.getMangaUpdate(
                match { it.url == "/series/old-slug" },
                emptyList(),
                false,
                true,
            )
        } throws HttpException(404)
        coEvery {
            source.getMangaUpdate(
                match { it.url == "/series/new-slug" },
                emptyList(),
                false,
                true,
            )
        } returns SMangaUpdate(fresh, listOf(chapter))

        val savedUrls = mutableListOf<String>()
        val synced = mutableListOf<String>()
        val result = loadAndSyncCatalogueChapters(
            media = work,
            source = source,
            remoteManga = stale,
            usedPersistedBoundUrl = true,
            networkToLocal = { candidate ->
                candidate.copy(id = if (candidate.url == "/series/new-slug") 20L else 10L)
            },
            updateMemo = { _, _ -> },
            syncChapters = { raw, _, _ -> synced.addAll(raw.map { it.url }) },
            persistProviderUrl = { _, url -> savedUrls.add(url) },
            recoverStaleMatch = { fresh },
        )

        assertTrue(result is CatalogueChaptersLoadResult.Loaded)
        val loaded = result as CatalogueChaptersLoadResult.Loaded
        assertTrue(loaded.recoveredFromStaleUrl)
        assertEquals("/series/new-slug", loaded.resolvedRemoteManga.url)
        assertEquals(listOf("/ch/1"), synced)
        assertTrue(savedUrls.contains("/series/new-slug"))

        // CancellationException must never be swallowed.
        val cancelSource = mockk<CatalogueSource> {
            every { id } returns 100L
            every { name } returns "CancelSrc"
        }
        coEvery {
            cancelSource.getMangaUpdate(
                any(),
                emptyList(),
                false,
                true,
            )
        } throws CancellationException("tab closed")
        val cancelled = try {
            loadAndSyncCatalogueChapters(
                media = work,
                source = cancelSource,
                remoteManga = fresh,
                usedPersistedBoundUrl = false,
                networkToLocal = { it.copy(id = 30L) },
                updateMemo = { _, _ -> },
                syncChapters = { _, _, _ -> },
                persistProviderUrl = { _, _ -> },
                recoverStaleMatch = { null },
            )
            false
        } catch (_: CancellationException) {
            true
        }
        assertTrue(cancelled)
    }

    @Test
    fun `loadAndSyncCatalogueChapters distinguishes Cloudflare block and NoChaptersException`() = runBlocking {
        val work = media(88, "Omniscient Reader")
        val remote = SManga.create().apply {
            url = "/orv"
            title = "Omniscient Reader"
            initialized = true
        }
        val source = mockk<CatalogueSource> {
            every { id } returns 55L
            every { name } returns "Flame Scans"
        }

        coEvery { source.getMangaUpdate(any(), emptyList(), false, true) } throws HttpException(403)
        val blocked = loadAndSyncCatalogueChapters(
            media = work,
            source = source,
            remoteManga = remote,
            usedPersistedBoundUrl = false,
            networkToLocal = { it.copy(id = 1L) },
            updateMemo = { _, _ -> },
            syncChapters = { _, _, _ -> },
            persistProviderUrl = { _, _ -> },
            recoverStaleMatch = { null },
        ) as CatalogueChaptersLoadResult.Failed
        assertTrue(blocked.message.contains("blocked", ignoreCase = true))
        assertFalse(blocked.message.contains("WebView", ignoreCase = true))

        coEvery { source.getMangaUpdate(any(), emptyList(), false, true) } returns SMangaUpdate(remote, emptyList())
        val empty = loadAndSyncCatalogueChapters(
            media = work,
            source = source,
            remoteManga = remote,
            usedPersistedBoundUrl = false,
            networkToLocal = { it.copy(id = 1L) },
            updateMemo = { _, _ -> },
            syncChapters = { _, _, _ -> throw NoChaptersException() },
            persistProviderUrl = { _, _ -> },
            recoverStaleMatch = { null },
        ) as CatalogueChaptersLoadResult.Failed
        assertEquals("No chapters found on Flame Scans.", empty.message)
    }

    @Test
    fun `UnifiedCatalogueDetailsContent error state offers Retry and Switch source without Open in WebView`() {
        val work = media(99, "Berserk")
        val repo = FeedbackRepository(InMemoryPreferenceStore())
        val target = FeedbackTarget.manga(work)!!
        val synthetic = Manga.create().copy(id = -99L, title = "Berserk")
        var retried = false
        var switchedSource = false

        compose.setContent {
            val host = remember { SnackbarHostState() }
            UnifiedCatalogueDetailsContent(
                media = work,
                displayManga = synthetic,
                sourceName = "Asura Scans",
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
                chaptersError = "Asura Scans blocked the request. Switch source or retry.",
                sourceStatusMessage = null,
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
                onRetryChapters = { retried = true },
                onSwitchSource = { switchedSource = true },
                onChapterClicked = {},
                onRelationClicked = {},
                feedback = { eu.kanade.presentation.feedback.AnimeFeedbackButtons(target, repository = repo) },
                sourcePickerSlot = {},
            )
        }

        compose.onNodeWithText("Retry").assertIsDisplayed().performClick()
        compose.onNodeWithText("Switch source").assertIsDisplayed().performClick()
        assertTrue(compose.onAllNodesWithText("Open in WebView", ignoreCase = true).fetchSemanticsNodes().isEmpty())
        assertTrue(retried)
        assertTrue(switchedSource)
    }
}
