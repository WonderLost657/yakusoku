package eu.kanade.tachiyomi.ui.home

import android.app.Application
import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.Navigator
import eu.kanade.domain.base.BasePreferences
import eu.kanade.domain.source.manga.interactor.GetMangaIncognitoState
import eu.kanade.tachiyomi.data.profile.LocalProfileStore
import eu.kanade.tachiyomi.data.reading.ReadingStore
import eu.kanade.tachiyomi.data.tasterank.TasteRankRecommendationCache
import eu.kanade.tachiyomi.data.ytie.YtiePreferences
import eu.kanade.tachiyomi.ui.stats.ReadingOverview
import io.mockk.every
import io.mockk.mockk
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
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
import tachiyomi.domain.entries.anime.interactor.GetLibraryAnime
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.tastefusion.model.ExplicitTastePreferences
import tachiyomi.domain.tastefusion.service.TasteScope
import tachiyomi.domain.tasterank.model.TasteRankSchema
import tachiyomi.mi.data.AnimeDatabase
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.addSingleton
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class UnifiedReadingIntegrationTest {

    @get:Rule val compose = createComposeRule()
    @get:Rule val folder = TemporaryFolder()

    private val previousScope = Injekt
    private lateinit var driver: AndroidSqliteDriver
    private lateinit var db: AndroidAnimeDatabaseHandler
    private lateinit var readingStore: ReadingStore
    private lateinit var rankCache: TasteRankRecommendationCache
    private lateinit var ytiePreferences: YtiePreferences
    private lateinit var tasteFusionRepo: TasteFusionRepositoryImpl

    @Before
    fun setUp() {
        dev.mihon.injekt.patchInjekt()
        Dispatchers.resetMain()
        val context = ApplicationProvider.getApplicationContext<Application>()
        context.getSharedPreferences("local_profiles", Context.MODE_PRIVATE).edit().clear().commit()
        val profileStore = LocalProfileStore(context)
        val prefStore = InMemoryPreferenceStore()
        ytiePreferences = YtiePreferences(prefStore)
        val basePreferences = BasePreferences(context, prefStore)
        rankCache = TasteRankRecommendationCache()

        driver = AndroidSqliteDriver(
            AnimeDatabase.Schema,
            context,
            File(folder.root, "unified_m5b_${System.nanoTime()}.db").absolutePath,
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
        readingStore = ReadingStore(
            db = db,
            owner = profileStore,
            prefs = ytiePreferences,
            base = basePreferences,
            cache = rankCache,
            anime = tasteFusionRepo,
            incognito = incognito,
        )
        Injekt.addSingleton(readingStore)
        Injekt.addSingleton(mockk<GetLibraryAnime>(relaxed = true))
    }

    @After
    fun tearDown() {
        driver.close()
        Dispatchers.resetMain()
        Injekt = previousScope
    }

    @Test
    fun `MangaMatches reflects cross-media transfer, disabling transfer, direct evidence, and deletion`() = runBlocking {
        tasteFusionRepo.saveExplicitPreferences(
            ExplicitTastePreferences(preferredFeatureIds = setOf("genre.action")),
        )
        ytiePreferences.transfer().set(true)

        val featured = Manga.create().copy(id = 10L, source = 200L, url = "/hero", title = "Vagabond", genre = listOf("Drama"))
        val actionCandidate = Manga.create().copy(id = 11L, source = 200L, url = "/blame", title = "Blame!", genre = listOf("Action"))
        val stateFlow = MutableStateFlow(
            MangaHomeScreenModel.State(
                hasLoadedLocalData = true,
                hasOnlineSources = true,
                popular = persistentListOf(MangaShowcaseItem(featured, "Src", 200L, false)),
                sourceCollections = persistentListOf(
                    MangaSourceCollection(
                        sourceId = 200L,
                        sourceName = "Src",
                        language = "en",
                        supportsLatest = false,
                        popularItems = persistentListOf(
                            MangaShowcaseItem(featured, "Src", 200L, false),
                            MangaShowcaseItem(actionCandidate, "Src", 200L, false),
                        ),
                        latestItems = persistentListOf(),
                    ),
                ),
            ),
        )
        val homeModel = mockk<MangaHomeScreenModel>(relaxed = true) {
            every { state } returns stateFlow
        }

        compose.setContent {
            MaterialTheme {
                Navigator(object : Screen {
                    override val key = "m5b_home_matches"
                    @androidx.compose.runtime.Composable
                    override fun Content() = MangaMatches(model = homeModel, surface = "Home")
                })
            }
        }

        compose.waitUntil(timeoutMillis = 3_000L) {
            compose.onAllNodesWithText("Blame!").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Matches your taste").assertIsDisplayed()
        compose.onNodeWithText("Blame!").assertIsDisplayed()

        // Disabling transfer invalidates cache and removes transferred-only manga match
        val epochBefore = rankCache.currentEpoch()
        val deferredInvalidation = async(start = CoroutineStart.UNDISPATCHED) {
            withTimeout(3_000L) { rankCache.transferChanges.first() }
        }
        readingStore.setTransfer(false)
        assertNotNull(deferredInvalidation.await())
        assertTrue(rankCache.currentEpoch() > epochBefore)
        compose.waitUntil(timeoutMillis = 3_000L) {
            compose.onAllNodesWithText("Blame!").fetchSemanticsNodes().isEmpty()
        }

        // Direct manga preference surfaces match even while transfer = false
        readingStore.choose(TasteScope.MANGA, "genre.action", "PREFERRED")
        compose.waitUntil(timeoutMillis = 3_000L) {
            compose.onAllNodesWithText("Blame!").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Blame!").assertIsDisplayed()

        // Deleting all reading data clears choices and removes recommendation rail immediately
        readingStore.delete(reset = true)
        compose.waitUntil(timeoutMillis = 3_000L) {
            compose.onAllNodesWithText("Blame!").fetchSemanticsNodes().isEmpty()
        }
        assertTrue(readingStore.events().isEmpty())
    }

    @Test
    fun `StatsTab manga overview renders 24h follow-ups and ignores exposure-less orphan cohorts`() = runBlocking {
        ytiePreferences.reading().set(true)
        val now = System.currentTimeMillis()
        val work = Manga.create().copy(id = 42L, source = 300L, url = "/m42", title = "Monster").readingKey()
        val obs = ReadingObservation(
            work = work,
            source = 300L,
            session = "sess-stats",
            kind = ReadingKind.IMPRESSION,
            time = now - 5_000L,
            position = 0,
            algorithm = TasteRankSchema.ALGORITHM_VERSION,
            revision = 1L,
            context = "Explore:false",
        )
        listOf(
            obs,
            obs.copy(kind = ReadingKind.SELECTION, time = now - 4_000L),
            obs.copy(kind = ReadingKind.DETAILS, time = now - 3_000L),
            obs.copy(kind = ReadingKind.LIBRARY_ADD, time = now - 2_000L),
            obs.copy(kind = ReadingKind.ENGAGED, time = now - 1_000L, chapter = 5L),
            // Orphan cohort with no IMPRESSION must not appear as 0/0 phantom card
            obs.copy(session = "orphan", kind = ReadingKind.SELECTION, context = "Orphan:true", time = now - 500L),
        ).forEach { item ->
            db.await {
                ytie_readingQueries.recordReading(
                    item.key,
                    item.time,
                    item.work,
                    kotlinx.serialization.json.Json.encodeToString(ReadingObservation.serializer(), item),
                )
            }
        }
        assertEquals(6, readingStore.events().size)

        compose.setContent {
            MaterialTheme {
                ReadingOverview()
            }
        }
        compose.waitUntil(timeoutMillis = 3_000L) {
            compose.onAllNodesWithText("1 sessions · 1 titles · 1 chapters visited").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Explore · separate").assertIsDisplayed()
        compose.onNodeWithText("1 selections from 1 impressions").assertIsDisplayed()
        compose.onNodeWithText("Within 24 hours of selection · 1 details visits · 1 library adds · 1 reading starts").assertIsDisplayed()
        assertTrue(compose.onAllNodesWithText("Orphan", substring = true).fetchSemanticsNodes().isEmpty())
    }
}
