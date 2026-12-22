package eu.kanade.tachiyomi.data.contentsense

import android.app.Application
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import dataanime.Animehistory
import dataanime.Animes
import dataanime.Episodes
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import tachiyomi.data.AnimeUpdateStrategyColumnAdapter
import tachiyomi.data.DateColumnAdapter
import tachiyomi.data.FetchTypeColumnAdapter
import tachiyomi.data.MemoColumnAdapter
import tachiyomi.data.StringListColumnAdapter
import tachiyomi.data.contentsense.ContentSenseRepositoryImpl
import tachiyomi.data.handlers.anime.AndroidAnimeDatabaseHandler
import tachiyomi.domain.contentsense.model.AnimeContentProfile
import tachiyomi.domain.contentsense.model.CanonicalAnimeIdentity
import tachiyomi.domain.contentsense.model.ContentLevel
import tachiyomi.domain.contentsense.model.EpisodeContentProfile
import tachiyomi.domain.contentsense.model.HierarchicalAnimeContent
import tachiyomi.domain.contentsense.model.MetadataOriginKind
import tachiyomi.domain.contentsense.service.BehaviourContentAttachmentService
import tachiyomi.domain.contentsense.service.RawStructuredTag
import tachiyomi.domain.contentsense.service.SemanticFeatureExtractor
import tachiyomi.domain.ytie.model.AnimeBehaviouralFeatures
import tachiyomi.domain.ytie.model.EpisodeTimeline
import tachiyomi.domain.ytie.model.EvidenceQuality
import tachiyomi.domain.ytie.model.WatchedInterval
import tachiyomi.mi.data.AnimeDatabase
import java.io.File
import kotlin.system.measureNanoTime

/**
 * Measures actual ContentSense extraction, SQLite persistence, attachment,
 * similarity query, and storage growth performance across 200 anime profiles.
 */
@ConscryptMode(ConscryptMode.Mode.OFF)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class ContentSenseBenchmarkTest {

    private lateinit var tempDbFile: File
    private lateinit var driver: AndroidSqliteDriver
    private lateinit var csRepo: ContentSenseRepositoryImpl

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        tempDbFile = File(context.cacheDir, "cs_bench_${System.nanoTime()}.db")
        driver = AndroidSqliteDriver(
            schema = AnimeDatabase.Schema,
            context = context,
            name = tempDbFile.absolutePath,
            factory = FrameworkSQLiteOpenHelperFactory(),
        )
        val db = AnimeDatabase(
            driver = driver,
            animehistoryAdapter = Animehistory.Adapter(last_seenAdapter = DateColumnAdapter),
            animesAdapter = Animes.Adapter(
                genreAdapter = StringListColumnAdapter,
                update_strategyAdapter = AnimeUpdateStrategyColumnAdapter,
                fetch_typeAdapter = FetchTypeColumnAdapter,
                memoAdapter = MemoColumnAdapter,
            ),
            episodesAdapter = Episodes.Adapter(memoAdapter = MemoColumnAdapter),
        )
        csRepo = ContentSenseRepositoryImpl(AndroidAnimeDatabaseHandler(db, driver))
    }

    @After
    fun tearDown() {
        driver.close()
        tempDbFile.delete()
    }

    @Test
    fun `benchmark 200 anime semantic extraction, hierarchical persistence, similarity, and attachment`() =
        runBlocking {
            val extractor = SemanticFeatureExtractor { 1_700_000_000_000L }
            val attachmentService = BehaviourContentAttachmentService(nowUtcMs = { 1_700_000_000_000L })
            val sampleText =
                "In a royal palace torn by court intrigue, a genius strategist orchestrates a long-term plan and " +
                    "negotiates treaties."

            val contents = ArrayList<HierarchicalAnimeContent>(200)
            val extractNs = measureNanoTime {
                repeat(200) { i ->
                    val animeKey = "anilist:${1000 + i}"
                    val genres = if (i % 2 == 0) listOf("Drama", "Psychological") else listOf("Fantasy", "Action")
                    val tags = if (i % 2 == 0) {
                        listOf(RawStructuredTag("Politics", 85), RawStructuredTag("Mind Games", 80))
                    } else {
                        listOf(RawStructuredTag("Kingdom Building", 82), RawStructuredTag("Sword and Sorcery", 75))
                    }
                    val obs = extractor.extractFromStructuredGenres(genres, "bench") +
                        extractor.extractFromStructuredTags(tags, "bench") +
                        extractor.extractFromText(sampleText, "bench", ContentLevel.ANIME)
                    val vec = extractor.buildSparseVector(obs)
                    val epKey = "ep:$animeKey:1"
                    contents.add(
                        HierarchicalAnimeContent(
                            anime = AnimeContentProfile(
                                canonicalAnimeKey = animeKey,
                                identity = CanonicalAnimeIdentity(canonicalAnimeKey = animeKey, anilistId = 1000 + i),
                                preferredTitle = "Bench Title $i",
                                genres = genres,
                                features = obs,
                                sparseFeatureVector = vec,
                                lastRefreshedUtcMs = 1_700_000_000_000L,
                            ),
                            episodes = listOf(
                                EpisodeContentProfile(
                                    episodeKey = epKey,
                                    canonicalAnimeKey = animeKey,
                                    episodeNumber = 1.0,
                                    title = "Ep 1",
                                    features = extractor.extractFromText(
                                        "Treaty negotiation and clever tactics.",
                                        "bench",
                                        ContentLevel.EPISODE,
                                    ),
                                    originKind = MetadataOriginKind.DETERMINISTIC_EXTRACTED,
                                    confidence = 0.75f,
                                ),
                            ),
                        ),
                    )
                }
            }

            val initialSize = tempDbFile.length()
            val persistNs = measureNanoTime {
                for (c in contents) {
                    csRepo.saveHierarchicalContent(c)
                }
            }

            val readAllNs = measureNanoTime {
                val all = csRepo.getAllAnimeProfiles()
                assertEquals(200, all.size)
                val target = all.first()
                val topMatches = all.drop(1).map { it.canonicalAnimeKey to target.cosineSimilarity(it) }
                    .sortedByDescending { it.second }
                    .take(10)
                assertEquals(10, topMatches.size)
            }

            val attachNs = measureNanoTime {
                for (c in contents) {
                    val animeKey = c.anime.canonicalAnimeKey
                    val res = attachmentService.attachForAnime(
                        content = c,
                        animeFeatures = AnimeBehaviouralFeatures(
                            canonicalAnimeKey = animeKey,
                            playbackSessionCount = 2,
                            evidenceQuality = EvidenceQuality.CONFIRMED_RECORDED,
                        ),
                        timelines = listOf(
                            EpisodeTimeline(
                                canonicalAnimeKey = animeKey,
                                localAnimeId = null,
                                episodeKey = c.episodes.first().episodeKey,
                                localEpisodeId = null,
                                editionKey = "ed:sub",
                                sourceId = 17L,
                                episodeDurationMs = 1_440_000L,
                                intervals = listOf(WatchedInterval(0L, 600_000L, 1, 600_000L, "ed:sub")),
                            ),
                        ),
                    )
                    csRepo.replaceBehaviourAttachmentsForAnime(animeKey, res.attachments)
                }
            }

            val stats = csRepo.getCoverageStats()
            val dbGrowthBytes = (tempDbFile.length() - initialSize).coerceAtLeast(0L)
            val extractMs = extractNs / 1_000_000.0
            val persistMs = persistNs / 1_000_000.0
            val simMs = readAllNs / 1_000_000.0
            val attachMs = attachNs / 1_000_000.0

            println(
                "CS_BENCHMARK_METRICS: extract200=${"%.2f".format(extractMs)}ms " +
                    "persist200=${"%.2f".format(persistMs)}ms " +
                    "similarity200=${"%.2f".format(simMs)}ms " +
                    "attach200=${"%.2f".format(attachMs)}ms " +
                    "attachments=${stats.attachmentCount} dbGrowthBytes=$dbGrowthBytes",
            )

            assertEquals(200L, stats.animeProfileCount)
            assertEquals(200L, stats.episodeCount)
            assertTrue(stats.attachmentCount > 0L)
            assertTrue(extractMs < 5_000.0)
            assertTrue(simMs < 5_000.0)
        }
}
