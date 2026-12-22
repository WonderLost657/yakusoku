package eu.kanade.tachiyomi.ui.discovery.manga

import android.app.Application
import android.content.Context
import android.os.Looper
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.printToString
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.Navigator
import eu.kanade.domain.base.BasePreferences
import eu.kanade.domain.feedback.FeedbackRepository
import eu.kanade.domain.feedback.FeedbackTarget
import eu.kanade.domain.feedback.Reaction
import eu.kanade.domain.recommendation.service.RecommendationPreferences
import eu.kanade.domain.source.manga.interactor.GetMangaIncognitoState
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.presentation.more.PersonalizationSettingsScreen
import eu.kanade.presentation.more.ReadingPreferences
import eu.kanade.tachiyomi.data.profile.LocalProfileStore
import eu.kanade.tachiyomi.data.reading.ReadingStore
import eu.kanade.tachiyomi.data.tasterank.TasteRankCoordinator
import eu.kanade.tachiyomi.data.tasterank.TasteRankRecommendationCache
import eu.kanade.tachiyomi.data.ytie.YtiePreferences
import eu.kanade.tachiyomi.metadata.anilist.AnilistMedia
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.ui.home.HomeMediaItem
import eu.kanade.tachiyomi.ui.home.LocalAnimeRecommendationEngine
import eu.kanade.tachiyomi.ui.home.MangaHomeScreenModel
import eu.kanade.tachiyomi.ui.home.MangaMatches
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import tachiyomi.core.common.preference.InMemoryPreferenceStore
import tachiyomi.data.AnimeUpdateStrategyColumnAdapter
import tachiyomi.data.DateColumnAdapter
import tachiyomi.data.FetchTypeColumnAdapter
import tachiyomi.data.MemoColumnAdapter
import tachiyomi.data.StringListColumnAdapter
import tachiyomi.data.handlers.anime.AndroidAnimeDatabaseHandler
import tachiyomi.data.tastefusion.TasteFusionRepositoryImpl
import tachiyomi.domain.behavioursense.model.ReadingKind
import tachiyomi.domain.behavioursense.model.ReadingObservation
import tachiyomi.domain.behavioursense.model.readingKey
import tachiyomi.domain.entries.manga.interactor.GetLibraryManga
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.tastefusion.model.ExplicitTastePreferences
import tachiyomi.domain.tastefusion.service.TasteScope
import tachiyomi.domain.tasterank.model.RecommendationContext
import tachiyomi.domain.tasterank.service.ReadingCatalogCandidate
import tachiyomi.domain.tasterank.service.TasteRankEngine
import tachiyomi.domain.tasterank.service.rankReadingCatalog
import tachiyomi.mi.data.AnimeDatabase
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.addSingleton
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h960dp-xxhdpi", application = Application::class)
class YtieMangaEndToEndTest {

    @get:Rule val compose = createComposeRule()

    @get:Rule val folder = TemporaryFolder()

    private val previousScope = Injekt
    private lateinit var driver: AndroidSqliteDriver
    private lateinit var db: AndroidAnimeDatabaseHandler
    private lateinit var prefStore: InMemoryPreferenceStore
    private lateinit var ytiePreferences: YtiePreferences
    private lateinit var recommendationPreferences: RecommendationPreferences
    private lateinit var sourcePreferences: SourcePreferences
    private lateinit var basePreferences: BasePreferences
    private lateinit var rankCache: TasteRankRecommendationCache
    private lateinit var tasteFusionRepo: TasteFusionRepositoryImpl
    private lateinit var feedbackRepository: FeedbackRepository
    private lateinit var readingStore: ReadingStore
    private lateinit var getLibraryManga: GetLibraryManga

    @Before
    fun setUp() {
        dev.mihon.injekt.patchInjekt()
        Dispatchers.resetMain()
        val context = ApplicationProvider.getApplicationContext<Application>()
        context.getSharedPreferences("local_profiles", Context.MODE_PRIVATE).edit().clear().commit()
        val profileStore = LocalProfileStore(context)
        prefStore = InMemoryPreferenceStore()
        ytiePreferences = YtiePreferences(prefStore)
        recommendationPreferences = RecommendationPreferences(prefStore)
        sourcePreferences = SourcePreferences(prefStore)
        basePreferences = BasePreferences(context, prefStore)
        rankCache = TasteRankRecommendationCache()

        driver = AndroidSqliteDriver(
            AnimeDatabase.Schema,
            context,
            File(folder.root, "ytie_manga_e2e_${System.nanoTime()}.db").absolutePath,
            factory = FrameworkSQLiteOpenHelperFactory(),
        )
        db = AndroidAnimeDatabaseHandler(
            AnimeDatabase(
                driver,
                animehistoryAdapter = dataanime.Animehistory.Adapter(last_seenAdapter = DateColumnAdapter),
                animesAdapter = dataanime.Animes.Adapter(
                    genreAdapter = StringListColumnAdapter,
                    update_strategyAdapter = AnimeUpdateStrategyColumnAdapter,
                    fetch_typeAdapter = FetchTypeColumnAdapter,
                    memoAdapter = MemoColumnAdapter,
                ),
                episodesAdapter = dataanime.Episodes.Adapter(memoAdapter = MemoColumnAdapter),
            ),
            driver,
        )
        tasteFusionRepo = TasteFusionRepositoryImpl(db)
        val incognito = mockk<GetMangaIncognitoState>(relaxed = true) {
            every { await(any()) } returns false
        }
        feedbackRepository = FeedbackRepository(
            preferences = prefStore,
            onFeedbackToggled = { target, _, _ ->
                if (::readingStore.isInitialized) readingStore.onFeedbackChanged(target)
            },
        )
        readingStore = ReadingStore(
            db = db,
            owner = profileStore,
            prefs = ytiePreferences,
            base = basePreferences,
            cache = rankCache,
            anime = tasteFusionRepo,
            incognito = incognito,
            feedbackRepositoryProvider = { feedbackRepository },
        )
        getLibraryManga = mockk {
            every { subscribe() } returns flowOf(emptyList())
        }
        Injekt.addSingleton(readingStore)
        Injekt.addSingleton(ytiePreferences)
        Injekt.addSingleton(recommendationPreferences)
        Injekt.addSingleton(sourcePreferences)
        Injekt.addSingleton(feedbackRepository)
    }

    @After
    fun tearDown() {
        driver.close()
        Dispatchers.resetMain()
        Injekt = previousScope
    }

    private fun mangaMedia(
        id: Int,
        title: String,
        genres: List<String>,
        averageScore: Int = 82,
    ) = AnilistMedia(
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
        averageScore = averageScore,
    )

    private fun exploreModelWith(feed: MangaExploreFeed): MangaExploreModel {
        val repo = mockk<MangaCatalogRepository>()
        coEvery { repo.getExploreFeed(any(), any(), any()) } returns feed
        return MangaExploreModel(
            repository = repo,
            readingStoreProvider = { readingStore },
            basePreferencesProvider = { basePreferences },
            getLibraryMangaProvider = { getLibraryManga },
            sourcePreferencesProvider = { sourcePreferences },
        )
    }

    private fun awaitExploreLoaded(model: MangaExploreModel) {
        compose.runOnIdle {
            model.select(CatalogueFilter("", MangaRegionFilter.ALL, MangaExploreCategory.FOR_YOU, null))
        }
        compose.waitUntil(timeoutMillis = 15_000L) {
            shadowOf(Looper.getMainLooper()).idle()
            !model.loading && model.feed.allDistinct.isNotEmpty()
        }
    }

    private fun recordEngaged(manga: Manga, session: String, features: List<String>, time: Long) {
        readingStore.record {
            ReadingObservation(
                work = manga.readingKey(),
                source = manga.source,
                session = session,
                kind = ReadingKind.ENGAGED,
                time = time,
                chapter = 1L,
                features = features,
            )
        }
    }

    @Test
    fun `scenario 1 - local-only personalization defaults ON and toggling reading OFF isolates manga`(): Unit =
        runBlocking {
            assertTrue(ytiePreferences.enabled().get())
            assertTrue(ytiePreferences.reading().get())
            assertTrue(ytiePreferences.transfer().get())
            assertTrue(recommendationPreferences.showPersonalizedReasons().get())

            readingStore.setRecording(false)
            readingStore.setTransfer(false)
            assertFalse(ytiePreferences.reading().get())
            assertFalse(ytiePreferences.transfer().get())

            val manga = Manga.create().copy(
                id = 10L,
                source = 100L,
                url = "/m10",
                title = "Silent Manga",
                genre = listOf("Fantasy"),
            )
            readingStore.recordWork(manga, ReadingKind.DETAILS)
            recordEngaged(manga, "s1", listOf("genre.fantasy"), System.currentTimeMillis())
            recordEngaged(manga, "s2", listOf("genre.fantasy"), System.currentTimeMillis() + 1_000L)
            assertEquals(0, readingStore.events(-1).size)

            val feed = MangaExploreFeed(
                trending = listOf(
                    mangaMedia(1, "Spotlight Work", listOf("Drama")),
                    mangaMedia(2, "Fallback Pick", listOf("Fantasy")),
                ),
            )
            val model = exploreModelWith(feed)
            awaitExploreLoaded(model)

            assertFalse(model.isPersonalized)
            assertTrue(model.tasteMatches.isEmpty())

            val fallback = buildMangaFallbackRecommendations(feed.allDistinct, excludeIds = setOf(1))
            val homeState = MutableStateFlow(MangaHomeScreenModel.State(hasLoadedLocalData = true))
            val homeModel = mockk<MangaHomeScreenModel>(relaxed = true) { every { state } returns homeState }

            compose.setContent {
                MaterialTheme {
                    Navigator(object : Screen {
                        override val key = "scenario1"

                        @androidx.compose.runtime.Composable
                        override fun Content() {
                            androidx.compose.foundation.layout.Column {
                                MangaMatches(
                                    model = homeModel,
                                    items = fallback,
                                    isPersonalized = model.isPersonalized,
                                    showReasons = true,
                                    onItemClick = {},
                                )
                                ReadingPreferences(
                                    sourcePreferences = sourcePreferences,
                                    mangaExtensionManager = null,
                                    store = readingStore,
                                    recommendationPreferences = recommendationPreferences,
                                    feedbackRepository = feedbackRepository,
                                )
                            }
                        }
                    })
                }
            }
            compose.onNodeWithText("Recommended for you").assertIsDisplayed()
            assertTrue(fallback.all { it.explanation == null })
            compose.onNodeWithText("Manga Taste").assertIsDisplayed()
            compose.onNodeWithText("Off").assertIsDisplayed()
            compose.onNodeWithText("Learn from reading history").assertIsOff()
            compose.onNodeWithText("Use anime taste for manga").assertIsNotEnabled()
            compose.onNodeWithText("Show personalized reasons").assertIsOn()
            compose.onNodeWithText("Reading observations").assertDoesNotExist()
            compose.onNode(hasScrollAction()).performScrollToNode(hasText("Stored on this device only"))
            compose.onNodeWithText("Stored on this device only").assertIsDisplayed()
        }

    @Test
    fun `scenario 2 - enabling reading personalization via UI immediately switches Explore and Home`(): Unit =
        runBlocking {
            tasteFusionRepo.saveExplicitPreferences(
                ExplicitTastePreferences(preferredFeatureIds = setOf("genre.action")),
            )
            readingStore.setRecording(false)
            readingStore.setTransfer(true)
            assertFalse(readingStore.prefs.reading().get())

            val actionPick = mangaMedia(20, "Action Surge", listOf("Action"))
            val dramaPick = mangaMedia(21, "Quiet Drama", listOf("Drama"))
            val model = exploreModelWith(MangaExploreFeed(trending = listOf(dramaPick, actionPick)))
            awaitExploreLoaded(model)
            assertFalse(model.isPersonalized)

            val homeState = MutableStateFlow(MangaHomeScreenModel.State(hasLoadedLocalData = true))
            val homeModel = mockk<MangaHomeScreenModel>(relaxed = true) { every { state } returns homeState }

            compose.setContent {
                MaterialTheme {
                    Navigator(object : Screen {
                        override val key = "scenario2"

                        @androidx.compose.runtime.Composable
                        override fun Content() {
                            androidx.compose.foundation.layout.Column {
                                MangaMatches(
                                    model = homeModel,
                                    items = if (model.isPersonalized && model.tasteMatches.isNotEmpty()) {
                                        model.tasteMatches
                                    } else {
                                        buildMangaFallbackRecommendations(model.feed.allDistinct)
                                    },
                                    isPersonalized = model.isPersonalized,
                                    showReasons = true,
                                    onItemClick = {},
                                )
                                ReadingPreferences(
                                    sourcePreferences = sourcePreferences,
                                    mangaExtensionManager = null,
                                    store = readingStore,
                                    recommendationPreferences = recommendationPreferences,
                                    feedbackRepository = feedbackRepository,
                                )
                            }
                        }
                    })
                }
            }

            compose.onNodeWithText("Recommended for you").assertIsDisplayed()
            compose.onNodeWithText("Use anime taste for manga").assertIsNotEnabled()

            compose.onNodeWithText("Learn from reading history").performClick()
            compose.waitUntil(timeoutMillis = 15_000L) {
                shadowOf(Looper.getMainLooper()).idle()
                readingStore.prefs.reading().get() && model.isPersonalized && model.tasteMatches.isNotEmpty()
            }

            assertTrue(readingStore.prefs.reading().get())
            compose.onNodeWithText("Active").assertIsDisplayed()
            compose.onNodeWithText("Use anime taste for manga").assertIsEnabled()
            compose.onNodeWithText("Picked for your taste").assertIsDisplayed()
            assertEquals("Action Surge", model.tasteMatches.first().title)
            assertNotNull(model.tasteMatches.first().explanation)
        }

    @Test
    fun `scenario 3 - manga like and dislike drive TasteRank without affecting anime ranking`(): Unit = runBlocking {
        readingStore.setRecording(true)
        readingStore.setTransfer(false)

        val likedManga = mangaMedia(100, "Liked Fantasy Epic", listOf("Fantasy", "Action"))
        val dislikedManga = mangaMedia(200, "Disliked Slow Life", listOf("Slice of Life"))
        val fantasyCandidate = mangaMedia(101, "Dragon Quest Tale", listOf("Fantasy", "Action"), averageScore = 76)
        val sliceCandidate = mangaMedia(201, "Tea Time Diary", listOf("Slice of Life"), averageScore = 90)

        val animePool = listOf(
            HomeMediaItem(
                id = "anilist_501",
                title = "Anime Fantasy",
                coverUrl = null,
                bannerUrl = null,
                description = null,
                score = "82%",
                format = "TV",
                year = "2024",
                status = "RELEASING",
                genres = listOf("Fantasy", "Action"),
                anilistId = 501,
            ),
            HomeMediaItem(
                id = "anilist_502",
                title = "Anime Slice",
                coverUrl = null,
                bannerUrl = null,
                description = null,
                score = "88%",
                format = "TV",
                year = "2024",
                status = "RELEASING",
                genres = listOf("Slice of Life"),
                anilistId = 502,
            ),
        )
        val legacyEngine = LocalAnimeRecommendationEngine()
        val animeCoordinator = TasteRankCoordinator(
            legacyEngine = legacyEngine,
            recommendationPreferences = recommendationPreferences,
            ytiePreferences = ytiePreferences,
            sourcePreferences = sourcePreferences,
            cache = rankCache,
            readingStore = { readingStore },
        )

        val animeLegacyBefore = legacyEngine.computeRecommendations(
            candidates = animePool,
            library = emptyList(),
            history = emptyList(),
            localAnimeById = emptyMap(),
            fallbackPool = animePool,
            feedback = emptyList(),
        ).items.map { it.id }

        val animeCoordBefore = animeCoordinator.computeRecommendations(
            candidates = animePool,
            library = emptyList(),
            history = emptyList(),
            localAnimeById = emptyMap(),
            fallbackPool = animePool,
            context = RecommendationContext.PERSONALIZED_DISCOVERY,
            feedback = emptyList(),
            forceRefresh = true,
        ).result.items.map { it.id }

        val model = exploreModelWith(
            MangaExploreFeed(trending = listOf(sliceCandidate, dislikedManga, fantasyCandidate)),
        )
        awaitExploreLoaded(model)

        // Apply real manga LIKE and DISLIKE via FeedbackRepository.
        feedbackRepository.toggle(FeedbackTarget.manga(likedManga)!!, Reaction.LIKE)
        feedbackRepository.toggle(FeedbackTarget.manga(dislikedManga)!!, Reaction.DISLIKE)

        compose.waitUntil(timeoutMillis = 15_000L) {
            shadowOf(Looper.getMainLooper()).idle()
            model.isPersonalized && model.tasteMatches.firstOrNull()?.title == "Dragon Quest Tale"
        }

        val ids = model.tasteMatches.map { it.anilistId }
        assertFalse("Disliked manga must be excluded", 200 in ids)
        assertEquals("Dragon Quest Tale", model.tasteMatches.first().title)

        val profile = readingStore.project().profile
        val directResult = TasteRankEngine().rankReadingCatalog(
            candidates = listOf(
                ReadingCatalogCandidate(
                    "anilist_manga:101",
                    101,
                    "Dragon Quest Tale",
                    listOf("Fantasy", "Action"),
                    averageScore = 76,
                ),
                ReadingCatalogCandidate(
                    "anilist_manga:200",
                    200,
                    "Disliked Slow Life",
                    listOf("Slice of Life"),
                    averageScore = 95,
                ),
                ReadingCatalogCandidate(
                    "anilist_manga:201",
                    201,
                    "Tea Time Diary",
                    listOf("Slice of Life"),
                    averageScore = 90,
                ),
            ),
            profile = profile,
        )
        assertFalse(directResult.ranked.any { it.candidate.content.anilistId == 200 })
        val fantasyRow = directResult.ranked.first { it.candidate.content.anilistId == 101 }
        val sliceRow = directResult.ranked.first { it.candidate.content.anilistId == 201 }
        assertTrue(fantasyRow.breakdown.finalScore > sliceRow.breakdown.finalScore)
        assertTrue(sliceRow.breakdown.explicitEffect < 0f)
        assertTrue(sliceRow.breakdown.explicitEffectsApplied.any { it.contains("Disliked") })

        // Anime ranking must remain completely unaffected by manga feedback.
        val allFeedback = feedbackRepository.state.value.document.records.values
        val animeLegacyAfter = legacyEngine.computeRecommendations(
            candidates = animePool,
            library = emptyList(),
            history = emptyList(),
            localAnimeById = emptyMap(),
            fallbackPool = animePool,
            feedback = allFeedback,
        ).items.map { it.id }
        val animeCoordAfter = animeCoordinator.computeRecommendations(
            candidates = animePool,
            library = emptyList(),
            history = emptyList(),
            localAnimeById = emptyMap(),
            fallbackPool = animePool,
            context = RecommendationContext.PERSONALIZED_DISCOVERY,
            feedback = allFeedback,
            forceRefresh = true,
        ).result.items.map { it.id }
        assertEquals(animeLegacyBefore, animeLegacyAfter)
        assertEquals(animeCoordBefore, animeCoordAfter)
    }

    @Test
    fun `scenario 4 - genuine reading observations update ranking order, reasons, and diagnostics`(): Unit =
        runBlocking {
            readingStore.setRecording(true)
            readingStore.setTransfer(false)

            val readWorks = listOf(
                Manga.create().copy(
                    id = 55L,
                    source = 200L,
                    url = "/scifi-1",
                    title = "Cyber Odyssey",
                    genre = listOf("Sci-Fi"),
                ),
                Manga.create().copy(
                    id = 56L,
                    source = 200L,
                    url = "/scifi-2",
                    title = "Starfall Zero",
                    genre = listOf("Sci-Fi"),
                ),
                Manga.create().copy(
                    id = 57L,
                    source = 200L,
                    url = "/scifi-3",
                    title = "Neon Frontier",
                    genre = listOf("Sci-Fi"),
                ),
            )
            val scifiCandidate = mangaMedia(301, "Orbital Drift", listOf("Sci-Fi"), averageScore = 75)
            val romanceCandidate = mangaMedia(302, "Spring Letters", listOf("Romance"), averageScore = 92)
            val model = exploreModelWith(MangaExploreFeed(trending = listOf(romanceCandidate, scifiCandidate)))
            awaitExploreLoaded(model)
            assertFalse(model.isPersonalized)

            val now = System.currentTimeMillis()
            readWorks.forEachIndexed { idx, work ->
                recordEngaged(work, "sess-${idx * 2 + 1}", listOf("genre.sci_fi"), now - (idx * 2 + 2) * 1_000L)
                recordEngaged(work, "sess-${idx * 2 + 2}", listOf("genre.sci_fi"), now - (idx * 2 + 1) * 1_000L)
            }
            compose.waitUntil(timeoutMillis = 15_000L) {
                runBlocking { readingStore.events(-1).size == 6 }
            }

            compose.waitUntil(timeoutMillis = 15_000L) {
                shadowOf(Looper.getMainLooper()).idle()
                model.isPersonalized && model.tasteMatches.firstOrNull()?.title == "Orbital Drift"
            }

            assertEquals(6, readingStore.events(-1).size)
            assertEquals("Orbital Drift", model.tasteMatches.first().title)
            assertTrue(
                model.tasteMatches.first().explanation.equals("Science Fiction", ignoreCase = true),
            )

            compose.setContent {
                MaterialTheme {
                    Navigator(PersonalizationSettingsScreen) {
                        ReadingPreferences(
                            sourcePreferences = sourcePreferences,
                            mangaExtensionManager = null,
                            store = readingStore,
                            recommendationPreferences = recommendationPreferences,
                            feedbackRepository = feedbackRepository,
                        )
                    }
                }
            }
            // Diagnostics card starts collapsed by default.
            compose.onNodeWithText("Reading observations").assertDoesNotExist()
            compose.onNodeWithText("Details & Diagnostics").performClick()
            try {
                compose.waitUntil(timeoutMillis = 15_000L) {
                    shadowOf(Looper.getMainLooper()).idle()
                    compose.onAllNodesWithText("6").fetchSemanticsNodes().isNotEmpty()
                }
            } catch (e: Throwable) {
                val tree = compose.onRoot(useUnmergedTree = true).printToString(maxDepth = Int.MAX_VALUE)
                throw AssertionError(
                    "DEBUG recording=${readingStore.prefs.reading().get()} " +
                        "transfer=${readingStore.prefs.transfer().get()} " +
                        "events=${runBlocking { readingStore.events(-1).size }}\n$tree",
                    e,
                )
            }
            compose.onNodeWithText("Reading observations").assertIsDisplayed()
            compose.onNodeWithText("6").assertIsDisplayed()
            compose.onNodeWithText("Top genres & tags: Science Fiction", substring = true).assertIsDisplayed()
        }

    @Test
    fun `scenario 5 - cross-media transfer toggle locally blends or isolates anime taste`(): Unit = runBlocking {
        readingStore.setRecording(true)
        readingStore.setTransfer(false)
        // Anime explicit preference only — zero manga history or feedback.
        tasteFusionRepo.saveExplicitPreferences(
            ExplicitTastePreferences(preferredFeatureIds = setOf("genre.mystery")),
        )
        assertEquals(0, readingStore.events(-1).size)

        val mysteryPick = mangaMedia(401, "Locked Room Files", listOf("Mystery"), averageScore = 76)
        val comedyPick = mangaMedia(402, "Daily Gags", listOf("Comedy"), averageScore = 90)
        val model = exploreModelWith(MangaExploreFeed(trending = listOf(comedyPick, mysteryPick)))
        awaitExploreLoaded(model)
        assertFalse("With transfer OFF and zero manga history, manga ranking must stay isolated", model.isPersonalized)

        compose.setContent {
            MaterialTheme {
                Navigator(PersonalizationSettingsScreen) {
                    ReadingPreferences(
                        sourcePreferences = sourcePreferences,
                        mangaExtensionManager = null,
                        store = readingStore,
                        recommendationPreferences = recommendationPreferences,
                        feedbackRepository = feedbackRepository,
                    )
                }
            }
        }

        // Toggle transfer ON via UI -> anime Mystery taste immediately ranks Locked Room Files first.
        compose.onNodeWithText("Use anime taste for manga").performClick()
        compose.waitUntil(timeoutMillis = 15_000L) {
            shadowOf(Looper.getMainLooper()).idle()
            readingStore.prefs.transfer().get() &&
                model.isPersonalized &&
                model.tasteMatches.firstOrNull()?.title == "Locked Room Files"
        }
        assertEquals("Locked Room Files", model.tasteMatches.first().title)

        // Toggle transfer OFF via UI -> manga ranking immediately isolates again.
        compose.onNodeWithText("Use anime taste for manga").performClick()
        compose.waitUntil(timeoutMillis = 15_000L) {
            shadowOf(Looper.getMainLooper()).idle()
            !readingStore.prefs.transfer().get() && !model.isPersonalized
        }
        assertTrue(model.tasteMatches.isEmpty())
    }

    @Test
    fun `scenario 6 - reset manga taste data clears manga signals without touching anime`(): Unit = runBlocking {
        readingStore.setRecording(true)
        readingStore.setTransfer(false)
        ytiePreferences.enabled().set(true)
        tasteFusionRepo.saveExplicitPreferences(
            ExplicitTastePreferences(preferredFeatureIds = setOf("genre.drama")),
        )
        val animeTarget = FeedbackTarget(
            animeKey = "anilist:901",
            anilistId = 901,
            features = mapOf("genres" to listOf("drama")),
        )
        feedbackRepository.toggle(animeTarget, Reaction.LIKE)

        val mangaWork = Manga.create().copy(
            id = 77L,
            source = 300L,
            url = "/m77",
            title = "Horror Night",
            genre = listOf("Horror"),
        )
        recordEngaged(mangaWork, "h1", listOf("genre.horror"), System.currentTimeMillis() - 1_000L)
        recordEngaged(mangaWork, "h2", listOf("genre.horror"), System.currentTimeMillis())
        readingStore.choose(TasteScope.MANGA, "genre.horror", "PREFERRED")
        compose.waitUntil(timeoutMillis = 15_000L) {
            runBlocking { readingStore.events(-1).size == 2 }
        }
        assertEquals(2, readingStore.events(-1).size)
        assertTrue(readingStore.choices()[TasteScope.MANGA]?.containsKey("genre.horror") == true)

        compose.setContent {
            MaterialTheme {
                Navigator(PersonalizationSettingsScreen) {
                    ReadingPreferences(
                        sourcePreferences = sourcePreferences,
                        mangaExtensionManager = null,
                        store = readingStore,
                        recommendationPreferences = recommendationPreferences,
                        feedbackRepository = feedbackRepository,
                    )
                }
            }
        }

        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Reset manga taste data"))
        compose.onNodeWithText("Reset manga taste data").performClick()
        compose.onNodeWithText("Reset manga taste data?").assertIsDisplayed()
        compose.onNodeWithText("Anime taste data", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Reset").performClick()

        compose.waitUntil(timeoutMillis = 15_000L) {
            runBlocking { readingStore.events(-1).isEmpty() && readingStore.choices().isEmpty() }
        }

        // Anime consent, explicit preferences, and feedback remain intact.
        assertTrue(ytiePreferences.enabled().get())
        assertTrue(tasteFusionRepo.getExplicitPreferences().preferredFeatureIds.contains("genre.drama"))
        assertEquals(Reaction.LIKE, feedbackRepository.state.value.document.records[animeTarget.key]?.reaction)
    }
}
