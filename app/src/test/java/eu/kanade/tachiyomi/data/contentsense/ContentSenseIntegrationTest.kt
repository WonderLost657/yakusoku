package eu.kanade.tachiyomi.data.contentsense

import android.app.Application
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import dataanime.Animehistory
import dataanime.Animes
import dataanime.Episodes
import eu.kanade.tachiyomi.animesource.model.AnimeUpdateStrategy
import eu.kanade.tachiyomi.animesource.model.FetchType
import eu.kanade.tachiyomi.data.ytie.YtieBehaviouralEngine
import eu.kanade.tachiyomi.data.ytie.YtiePreferences
import eu.kanade.tachiyomi.metadata.anilist.AnilistMetadataService
import eu.kanade.tachiyomi.metadata.anilist.AnilistRateLimitException
import eu.kanade.tachiyomi.metadata.anizip.AniZipEpisodeService
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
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
import tachiyomi.data.contentsense.ContentSenseRepositoryImpl
import tachiyomi.data.entries.anime.AnimeRepositoryImpl
import tachiyomi.data.handlers.anime.AndroidAnimeDatabaseHandler
import tachiyomi.data.items.episode.EpisodeRepositoryImpl
import tachiyomi.data.ytie.YtieEventRepositoryImpl
import tachiyomi.domain.contentsense.model.AlignmentStrategy
import tachiyomi.domain.contentsense.model.CharacterRole
import tachiyomi.domain.contentsense.model.ContentLevel
import tachiyomi.domain.contentsense.model.EditionTimelineAlignment
import tachiyomi.domain.contentsense.model.ObservedInteractionKind
import tachiyomi.domain.contentsense.model.SceneContentAnnotation
import tachiyomi.domain.contentsense.model.SceneType
import tachiyomi.domain.contentsense.service.BehaviourContentAttachmentService
import tachiyomi.domain.contentsense.service.ContentSenseEvaluator
import tachiyomi.domain.contentsense.service.LabeledContentExample
import tachiyomi.domain.contentsense.service.RawStructuredTag
import tachiyomi.domain.contentsense.service.SemanticFeatureExtractor
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.anime.model.withAnilistId
import tachiyomi.domain.items.episode.model.Episode
import tachiyomi.domain.ytie.model.PlaybackEdition
import tachiyomi.domain.ytie.model.YtieContentRef
import tachiyomi.domain.ytie.model.YtieScreenContext
import tachiyomi.domain.ytie.service.YtieFeatureExtractor
import tachiyomi.mi.data.AnimeDatabase
import java.io.File
import java.io.IOException
import java.util.TimeZone
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

@ConscryptMode(ConscryptMode.Mode.OFF)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class ContentSenseIntegrationTest {

    private lateinit var tempDbFile: File
    private lateinit var driver: AndroidSqliteDriver
    private lateinit var database: AnimeDatabase
    private lateinit var handler: AndroidAnimeDatabaseHandler
    private lateinit var animeRepo: AnimeRepositoryImpl
    private lateinit var episodeRepo: EpisodeRepositoryImpl
    private lateinit var csRepo: ContentSenseRepositoryImpl
    private lateinit var ytieRepo: YtieEventRepositoryImpl
    private lateinit var prefs: YtiePreferences
    private lateinit var engine: YtieBehaviouralEngine
    private val fakeUtc = AtomicLong(1_700_000_000_000L)
    private val fakeMono = AtomicLong(10_000L)
    private val allowAdult = AtomicBoolean(false)
    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        tempDbFile = File(context.cacheDir, "cs_int_${System.nanoTime()}.db")
        driver = AndroidSqliteDriver(
            schema = AnimeDatabase.Schema,
            context = context,
            name = tempDbFile.absolutePath,
            factory = FrameworkSQLiteOpenHelperFactory(),
        )
        database = AnimeDatabase(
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
        handler = AndroidAnimeDatabaseHandler(database, driver)
        animeRepo = AnimeRepositoryImpl(handler)
        episodeRepo = EpisodeRepositoryImpl(handler)
        csRepo = ContentSenseRepositoryImpl(handler)
        ytieRepo = YtieEventRepositoryImpl(handler, YtieFeatureExtractor { fakeUtc.get() })
        prefs = YtiePreferences(InMemoryPreferenceStore())
        engine = YtieBehaviouralEngine(
            repository = ytieRepo,
            preferences = prefs,
            ioDispatcher = Dispatchers.IO,
            nowUtcMs = { fakeUtc.get() },
            elapsedMonoMs = { fakeMono.get() },
            timeZoneProvider = { TimeZone.getTimeZone("UTC") },
        )
    }

    @After
    fun tearDown() {
        driver.close()
        tempDbFile.delete()
    }

    @Test
    fun `migration from 139 to 141 adds all ContentSense tables while preserving existing anime and YTIE rows`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val migDbFile = File(context.cacheDir, "cs_mig_${System.nanoTime()}.db")
        try {
            val migDriver = AndroidSqliteDriver(
                schema = AnimeDatabase.Schema,
                context = context,
                name = migDbFile.absolutePath,
                factory = FrameworkSQLiteOpenHelperFactory(),
                callback = object : AndroidSqliteDriver.Callback(AnimeDatabase.Schema) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            """
                            CREATE TABLE animes(
                                _id INTEGER NOT NULL PRIMARY KEY,
                                source INTEGER NOT NULL,
                                url TEXT NOT NULL,
                                artist TEXT,
                                author TEXT,
                                description TEXT,
                                genre TEXT,
                                title TEXT NOT NULL,
                                status INTEGER NOT NULL,
                                thumbnail_url TEXT,
                                favorite INTEGER NOT NULL,
                                last_update INTEGER,
                                next_update INTEGER,
                                initialized INTEGER NOT NULL,
                                viewer INTEGER NOT NULL,
                                episode_flags INTEGER NOT NULL,
                                cover_last_modified INTEGER NOT NULL,
                                date_added INTEGER NOT NULL,
                                update_strategy INTEGER NOT NULL DEFAULT 0,
                                calculate_interval INTEGER DEFAULT 0 NOT NULL,
                                last_modified_at INTEGER NOT NULL DEFAULT 0,
                                favorite_modified_at INTEGER,
                                version INTEGER NOT NULL DEFAULT 0,
                                is_syncing INTEGER NOT NULL DEFAULT 0,
                                fetch_type INTEGER NOT NULL DEFAULT 1,
                                parent_id INTEGER,
                                season_flags INTEGER NOT NULL,
                                season_number REAL NOT NULL,
                                season_source_order INTEGER NOT NULL,
                                background_url TEXT,
                                background_last_modified INTEGER NOT NULL,
                                memo BLOB NOT NULL DEFAULT '{}'
                            )
                            """.trimIndent(),
                        )
                        db.execSQL(
                            "INSERT INTO animes(_id, source, url, title, status, favorite, initialized, viewer, " +
                                "episode_flags, cover_last_modified, date_added, season_flags, season_number, " +
                                "season_source_order, background_last_modified) VALUES (7, 1, '/a/7', 'Preserved " +
                                "Title', 2, 1, 1, 0, 0, 0, 1700000000000, 0, 1.0, 0, 0)",
                        )
                    }
                },
            )
            migDriver.executeQuery(null, "SELECT 1", { app.cash.sqldelight.db.QueryResult.Unit }, 0)
            AnimeDatabase.Schema.migrate(migDriver, 139, AnimeDatabase.Schema.version)

            val csCount = migDriver.executeQuery(
                null,
                "SELECT count(*) FROM sqlite_master WHERE type='table' AND name LIKE 'cs_%'",
                { c -> app.cash.sqldelight.db.QueryResult.Value(if (c.next().value) c.getLong(0) else 0L) },
                0,
            ).value
            assertEquals(9L, csCount)

            val title = migDriver.executeQuery(
                null,
                "SELECT title FROM animes WHERE _id = 7",
                { c -> app.cash.sqldelight.db.QueryResult.Value(if (c.next().value) c.getString(0) else null) },
                0,
            ).value
            assertEquals("Preserved Title", title)
            migDriver.close()
        } finally {
            migDbFile.delete()
        }
    }

    @Test
    fun `enrichment pipeline fetches AniList and AniZip, respects cache TTL, rate limits, and adult control`() =
        runBlocking {
            val animeId = insertAnime(
                source = 17L,
                url = "/a/logh",
                title = "Legend of Strategists",
                favorite = true,
                genres = listOf("Drama", "Sci-Fi"),
                anilistId = 1001,
            )
            insertEpisode(animeId, "/ep/1", "Episode 1", 1.0)
            insertEpisode(animeId, "/ep/2", "Episode 2", 2.0)

            val adultAnimeId = insertAnime(
                source = 17L,
                url = "/a/restricted",
                title = "Restricted Title",
                favorite = true,
                genres = listOf("Action"),
                anilistId = 1002,
            )

            val alHits = AtomicInteger(0)
            val mockHttp = mockOkHttp { req ->
                val url = req.url.toString()
                if (url.contains("graphql.anilist.co")) {
                    alHits.incrementAndGet()
                    val bodyText = okio.Buffer().also { req.body?.writeTo(it) }.readUtf8()
                    val id = if (bodyText.contains("1002")) 1002 else 1001
                    val payload = if (id == 1001) {
                        anilistJson(
                            1001,
                            "Legend of Strategists",
                            isAdult = false,
                        )
                    } else {
                        anilistJson(1002, "Restricted Title", isAdult = true)
                    }
                    200 to payload
                } else {
                    200 to aniZipJson(1001)
                }
            }

            val alService = AnilistMetadataService(mockHttp, json)
            val zipService = AniZipEpisodeService(mockHttp, json)
            val pipeline = ContentEnrichmentPipeline(
                animeRepository = animeRepo,
                episodeRepository = episodeRepo,
                contentSenseRepository = csRepo,
                ytieRepository = ytieRepo,
                ytiePreferences = prefs,
                anilistMetadataService = alService,
                aniZipEpisodeService = zipService,
                allowAdultContent = { allowAdult.get() },
                nowUtcMs = { fakeUtc.get() },
            )

            val report1 = pipeline.runPrioritizedEnrichment(maxItems = 10)
            assertEquals(2, report1.attemptedCount)
            assertEquals(2, report1.enrichedCount)
            assertEquals(0, report1.skippedCachedCount)

            val hierarchical = csRepo.getHierarchicalContent("anilist:1001")!!
            assertEquals("Legend of Strategists", hierarchical.anime.preferredTitle)
            assertTrue(hierarchical.anime.features.any { it.featureId == "theme.political_intrigue" })
            assertTrue(hierarchical.anime.features.any { it.featureId == "char.strategic_mastermind" })
            assertEquals(2, hierarchical.characters.size)
            assertEquals(CharacterRole.PROTAGONIST, hierarchical.characters.first().role)
            assertEquals(2, hierarchical.episodes.size)
            assertEquals("The Envoy", hierarchical.episodes.first().title)
            assertTrue(hierarchical.episodes.first().features.any { it.featureId == "story.tactical_problem_solving" })
            // Episode 2 had no synopsis in AniZip -> must remain unfabricated!
            assertTrue(hierarchical.episodes[1].features.isEmpty())
            assertEquals(0, hierarchical.storyArcs.size)
            assertEquals(0, hierarchical.scenes.size)

            // Adult entry is stored restricted without adult tags when allowAdultContent == false
            val adultProfile = csRepo.getAnimeProfile("anilist:1002")!!
            assertTrue(adultProfile.isAdult)
            assertTrue(adultProfile.features.isEmpty())

            // Second run within cache TTL must skip network completely
            val hitsBefore = alHits.get()
            val report2 = pipeline.runPrioritizedEnrichment(maxItems = 10)
            assertEquals(2, report2.skippedCachedCount)
            assertEquals(hitsBefore, alHits.get())

            // Advance past 7-day cache TTL and simulate rate-limit -> gracefully degrades without crash
            fakeUtc.addAndGet(8L * 86_400_000L)
            val rateLimitedService = mockk<AnilistMetadataService>()
            coEvery {
                rateLimitedService
                    .getContentSenseDetailsById(any())
            } throws AnilistRateLimitException(retryAfterSeconds = 30L)
            val rateLimitedPipeline = ContentEnrichmentPipeline(
                animeRepository = animeRepo,
                episodeRepository = episodeRepo,
                contentSenseRepository = csRepo,
                ytieRepository = ytieRepo,
                ytiePreferences = prefs,
                anilistMetadataService = rateLimitedService,
                aniZipEpisodeService = zipService,
                allowAdultContent = { false },
                nowUtcMs = { fakeUtc.get() },
            )
            val rlReport = rateLimitedPipeline.runPrioritizedEnrichment(maxItems = 5)
            assertTrue(rlReport.rateLimitHits >= 1)
            assertTrue(rlReport.degradedOfflineCount >= 1)
            // Local fallback profile still persisted cleanly
            assertNotNull(csRepo.getAnimeProfile("anilist:1001"))
        }

    @Test
    fun `behavioural deletion removes derived ContentSense attachments while keeping public content profiles`() =
        runBlocking {
            val animeId = insertAnime(
                17L,
                "/a/deltest",
                "Delete Coupling",
                true,
                listOf("Action", "Psychological"),
                anilistId = 2001,
            )
            insertEpisode(animeId, "/ep/1", "Ep 1", 1.0)
            val anime = animeRepo.getAnimeById(animeId)
            val ep = episodeRepo.getEpisodeByAnimeId(animeId).single()

            val mockHttp = mockOkHttp { req ->
                if (req.url.toString().contains("graphql.anilist.co")) {
                    200 to anilistJson(2001, "Delete Coupling", isAdult = false)
                } else {
                    200 to aniZipJson(2001)
                }
            }
            val pipeline = ContentEnrichmentPipeline(
                animeRepository = animeRepo,
                episodeRepository = episodeRepo,
                contentSenseRepository = csRepo,
                ytieRepository = ytieRepo,
                ytiePreferences = prefs,
                anilistMetadataService = AnilistMetadataService(mockHttp, json),
                aniZipEpisodeService = AniZipEpisodeService(mockHttp, json),
                nowUtcMs = { fakeUtc.get() },
            )

            // Record YTIE playback + timeline
            val pbId = engine.startPlaybackSession(anime, ep, sourceId = 17L)
            val ed = PlaybackEdition(17L, "Mega", "1080p", 1080, "Sub")
            engine.onStreamSelected(pbId, ed)
            engine.onPlaybackStarted(pbId, positionMs = 0L, durationMs = 1_440_000L)
            fakeMono.addAndGet(120_000L)
            fakeUtc.addAndGet(120_000L)
            engine.onPositionCheckpoint(pbId, positionMs = 120_000L)
            engine.endPlaybackSession(pbId, positionMs = 120_000L)
            kotlinx.coroutines.delay(100)
            engine.flush()

            // Enrich -> generates neutral behavioural evidence attachments
            pipeline.enrichAnime(anime, forceRefresh = true)
            val attachmentsBefore = csRepo.getBehaviourAttachmentsForAnime("anilist:2001")
            assertTrue(attachmentsBefore.isNotEmpty())
            assertNotNull(csRepo.getAnimeProfile("anilist:2001"))

            // Delete user behavioural data for this anime -> attachments MUST be deleted, public profile stays!
            engine.deleteAnimeData("anilist:2001", anime.id)
            val attachmentsAfter = csRepo.getBehaviourAttachmentsForAnime("anilist:2001")
            assertTrue(attachmentsAfter.isEmpty())
            assertNotNull(csRepo.getAnimeProfile("anilist:2001"))
        }

    @Test
    fun `similarity query ranks profiles sharing detailed taxonomy features above unrelated titles`() = runBlocking {
        val a1 = insertAnime(17L, "/a/1", "Empire Tactics", true, listOf("Drama", "Psychological"), 3001)
        val a2 = insertAnime(17L, "/a/2", "Royal Chess", true, listOf("Drama", "Psychological"), 3002)
        val a3 = insertAnime(17L, "/a/3", "Cozy Camp", true, listOf("Slice of Life"), 3003)

        val mockHttp = mockOkHttp { req ->
            val body = okio.Buffer().also { req.body?.writeTo(it) }.readUtf8()
            when {
                body.contains("3001") -> 200 to anilistJson(
                    3001,
                    "Empire Tactics",
                    false,
                    tags = listOf("Politics" to 90, "Anti-Hero" to 85),
                )
                body.contains("3002") -> 200 to anilistJson(
                    3002,
                    "Royal Chess",
                    false,
                    tags = listOf("Politics" to 85, "Anti-Hero" to 80),
                )
                else -> 200 to anilistJson(
                    id = 3003,
                    title = "Cozy Camp",
                    isAdult = false,
                    genres = listOf("Slice of Life"),
                    tags = listOf("Iyashikei" to 95),
                    description = "A gentle slice of life healing journey about cozy outdoor cooking.",
                )
            }
        }
        val pipeline = ContentEnrichmentPipeline(
            animeRepository = animeRepo,
            episodeRepository = episodeRepo,
            contentSenseRepository = csRepo,
            ytieRepository = ytieRepo,
            ytiePreferences = prefs,
            anilistMetadataService = AnilistMetadataService(mockHttp, json),
            aniZipEpisodeService = AniZipEpisodeService(mockHttp, json),
            nowUtcMs = { fakeUtc.get() },
        )
        pipeline.runPrioritizedEnrichment(maxItems = 10)

        val similar = pipeline.findSimilarAnime("anilist:3001", limit = 5)
        assertTrue(similar.isNotEmpty())
        assertEquals("anilist:3002", similar.first().canonicalAnimeKey)
        assertTrue(similar.first().similarity > 0.5f)
        val unrelatedSim = similar.firstOrNull { it.canonicalAnimeKey == "anilist:3003" }?.similarity ?: 0f
        assertTrue(unrelatedSim < 0.20f)
    }

    @Test
    @Suppress("ktlint:standard:max-line-length")
    fun `evaluation benchmark measures precision, recall, F1, unsupported rate, and feasibility across 12 independent anime`() {
        val trainExamples = listOf(
            LabeledContentExample(
                "tr1",
                "Crown Plan",
                "Court intrigue and political machinations drive a mastermind anti-hero.",
                listOf("Drama"),
                listOf(RawStructuredTag("Politics", 90)),
                setOf(
                    "genre.drama",
                    "theme.political_intrigue",
                    "char.strategic_mastermind",
                    "char.morally_ambiguous_protagonist",
                ),
            ),
            LabeledContentExample(
                "tr2",
                "Domain Ledger",
                "Kingdom building and economic trade route planning in a medieval kingdom.",
                listOf("Fantasy"),
                listOf(RawStructuredTag("Kingdom Building", 85)),
                setOf(
                    "genre.fantasy",
                    "theme.kingdom_building",
                    "theme.economics_trade",
                    "setting.medieval_fantasy",
                ),
            ),
            LabeledContentExample(
                "tr3",
                "Mind Arena",
                "Psychological competition and battle of wits in an elite academy.",
                listOf("Psychological"),
                listOf(RawStructuredTag("Mind Games", 88)),
                setOf(
                    "genre.psychological",
                    "theme.psychological_competition",
                    "setting.school",
                ),
            ),
            LabeledContentExample(
                "tr4",
                "Silent Lantern",
                "A heartwarming healing journey across peaceful snowy villages.",
                listOf("Slice of Life"),
                listOf(RawStructuredTag("Iyashikei", 92)),
                setOf("genre.slice_of_life", "tone.wholesome_healing"),
            ),
            LabeledContentExample(
                "tr5",
                "Chrono Case",
                "A detective solves a murder via time loop and criminal investigation.",
                listOf("Mystery"),
                listOf(RawStructuredTag("Time Loop", 86)),
                setOf(
                    "genre.mystery",
                    "theme.investigation",
                    "theme.time_manipulation",
                ),
            ),
            LabeledContentExample(
                "tr6",
                "Iron Fleet",
                "Military strategy and tactical warfare across space colonies.",
                listOf("Sci-Fi"),
                listOf(RawStructuredTag("Military", 84)),
                setOf(
                    "genre.sci_fi",
                    "theme.strategic_conflict",
                    "setting.military_organization",
                    "setting.futuristic_society",
                ),
            ),
        )

        val evalExamples = listOf(
            LabeledContentExample(
                "ev1",
                "Imperial Council",
                "Inside the royal palace, a genius strategist orchestrates a long-term plan through court intrigue. " +
                    "He is not an overpowered protagonist.",
                listOf("Drama"),
                listOf(
                    RawStructuredTag("Politics", 88),
                    RawStructuredTag("Mastermind", 82),
                ),
                setOf(
                    "genre.drama",
                    "theme.political_intrigue",
                    "char.intelligent_protagonist",
                    "char.strategic_mastermind",
                    "story.long_term_planning",
                    "setting.political_institution",
                ),
                setOf("char.overpowered_protagonist"),
            ),
            LabeledContentExample(
                "ev2",
                "Spice Caravan",
                "A merchant negotiates supply and demand and trade route deals across a medieval kingdom.",
                listOf("Adventure", "Fantasy"),
                listOf(RawStructuredTag("Economics", 85)),
                setOf(
                    "genre.adventure",
                    "genre.fantasy",
                    "theme.economics_trade",
                    "setting.medieval_fantasy",
                ),
            ),
            LabeledContentExample(
                "ev3",
                "Gamble Hall",
                "Students engage in a high-stakes battle of wits and psychological game inside an elite " +
                    "academy.",
                listOf("Psychological"),
                listOf(
                    RawStructuredTag(
                        "Mind Games",
                        90,
                    ),
                ),
                setOf("genre.psychological", "theme.psychological_competition", "setting.school"),
            ),
            LabeledContentExample(
                "ev4",
                "Meadow Tea",
                "A gentle slice of life and healing journey full of cozy camaraderie.",
                listOf("Slice of Life"),
                listOf(RawStructuredTag("Iyashikei", 90)),
                setOf("genre.slice_of_life", "tone.wholesome_healing"),
            ),
            LabeledContentExample(
                "ev5",
                "Clockwork Alibi",
                "A detective agency uncovers clues in a criminal investigation using time travel.",
                listOf("Mystery"),
                listOf(RawStructuredTag("Detective", 80)),
                setOf(
                    "genre.mystery",
                    "theme.investigation",
                    "theme.time_manipulation",
                ),
            ),
            LabeledContentExample(
                "ev6",
                "Star Armada",
                "Armed forces clash in tactical warfare around a distant future space colony.",
                listOf("Sci-Fi"),
                listOf(RawStructuredTag("Military", 85)),
                setOf(
                    "genre.sci_fi",
                    "theme.strategic_conflict",
                    "setting.military_organization",
                    "setting.futuristic_society",
                ),
            ),
        )

        val report = ContentSenseEvaluator.runComparativeFeasibilityExperiment(
            trainingExamples = trainExamples,
            evalExamples = evalExamples,
            extractor = SemanticFeatureExtractor(),
        )
        println(
            "YTIE_CS_EVAL det(P=%.3f R=%.3f F1=%.3f unsup=%.3f trap=%.3f calErr=%.3f lat=%.3fms) " +
                "tfidf(P=%.3f R=%.3f F1=%.3f lat=%.3fms) linear(P=%.3f R=%.3f F1=%.3f lat=%.3fms) decision=%s",
        )
        println(
            "EVAL_DET: P=${report.deterministicMetrics.precision} R=${report.deterministicMetrics.recall} " +
                "F1=${report.deterministicMetrics.f1} " +
                "unsup=${report.deterministicMetrics.unsupportedInferenceRate} " +
                "trap=${report.deterministicMetrics.negatedTrapAvoidanceRate} " +
                "calErr=${report.deterministicMetrics.avgConfidenceCalibrationError} " +
                "latMs=${report.deterministicMetrics.avgLatencyMs}",
        )
        println(
            "EVAL_TFIDF: P=${report.sparseTfIdfMetrics.precision} R=${report.sparseTfIdfMetrics.recall} " +
                "F1=${report.sparseTfIdfMetrics.f1} latMs=${report.sparseTfIdfMetrics.avgLatencyMs}",
        )
        println(
            "EVAL_LINEAR: P=${report.compactLinearMetrics.precision} R=${report.compactLinearMetrics.recall} " +
                "F1=${report.compactLinearMetrics.f1} latMs=${report.compactLinearMetrics.avgLatencyMs}",
        )
        assertTrue(report.deterministicMetrics.f1 >= 0.80f)
        assertEquals(1.0f, report.deterministicMetrics.negatedTrapAvoidanceRate, 0.001f)
        assertEquals("RETAIN_DETERMINISTIC_PRIMARY", report.deploymentDecision)
    }

    private suspend fun insertAnime(
        source: Long,
        url: String,
        title: String,
        favorite: Boolean,
        genres: List<String>,
        anilistId: Int,
    ): Long {
        val base = Anime.create().copy(
            source = source,
            url = url,
            title = title,
            favorite = favorite,
            genre = genres,
            dateAdded = fakeUtc.get(),
            updateStrategy = AnimeUpdateStrategy.ALWAYS_UPDATE,
            fetchType = FetchType.Episodes,
        ).withAnilistId(anilistId)
        return animeRepo.insertAnime(base)!!
    }

    private suspend fun insertEpisode(animeId: Long, url: String, name: String, number: Double) {
        episodeRepo.addAllEpisodes(
            listOf(
                Episode.create().copy(
                    animeId = animeId,
                    url = url,
                    name = name,
                    episodeNumber = number,
                    totalSeconds = 1_440_000L,
                ),
            ),
        )
    }

    private fun mockOkHttp(handlerFn: (Request) -> Pair<Int, String>): OkHttpClient {
        val client = mockk<OkHttpClient>(relaxed = true)
        every { client.newCall(any()) } answers {
            val req = firstArg<Request>()
            val (code, body) = handlerFn(req)
            val call = mockk<Call>()
            val resp = Response.Builder()
                .request(req)
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message("OK")
                .body(body.toResponseBody("application/json".toMediaType()))
                .build()
            every { call.execute() } returns resp
            every { call.enqueue(any()) } answers {
                firstArg<Callback>().onResponse(call, resp)
            }
            call
        }
        return client
    }

    private fun anilistJson(
        id: Int,
        title: String,
        isAdult: Boolean,
        genres: List<String> = listOf("Drama", "Sci-Fi"),
        tags: List<Pair<String, Int>> = listOf("Politics" to 92, "Anti-Hero" to 85),
        description: String =
            "In a royal palace torn by court intrigue, a genius strategist orchestrates a long-term plan.",
    ): String {
        val genresJson = genres.joinToString(",") { "\"$it\"" }
        val tagsJson = tags.joinToString(",") { (n, r) ->
            """{"id":1,"name":"$n","category":"Theme","rank":$r,""" +
                """"isGeneralSpoiler":false,"isMediaSpoiler":false,"isAdult":$isAdult}"""
        }
        return """
        {
          "data": {
            "Media": {
              "id": $id,
              "idMal": ${id + 10000},
              "title": {"romaji": "$title", "english": "$title", "native": "$title", "userPreferred": "$title"},
              "synonyms": [],
              "description": "$description",
              "status": "FINISHED",
              "episodes": 24,
              "duration": 24,
              "season": "SPRING",
              "seasonYear": 2024,
              "source": "LIGHT_NOVEL",
              "isAdult": $isAdult,
              "genres": [$genresJson],
              "format": "TV",
              "averageScore": 88,
              "tags": [$tagsJson],
              "studios": {"edges": [{"isMain": true,
                  "node": {"id": 1, "name": "Studio Noir", "isAnimationStudio": true}}]},
              "characters": {"edges": [
                {"role": "MAIN", "node": {"id": 501,
                  "name": {"full": "Reinhard Strategist", "native": "Reinhard", "alternative": []},
                  "description": "Protagonist and genius strategist with a brilliant mind."}},
                {"role": "SUPPORTING", "node": {"id": 502,
                  "name": {"full": "Julian Envoy", "native": "Julian", "alternative": []},
                  "description": "Capable leader and diplomat."}}
              ]},
              "relations": {"edges": []}
            }
          }
        }
        """.trimIndent()
    }

    private fun aniZipJson(anilistId: Int): String {
        return """
        {
          "mappings": {"anilist_id": $anilistId, "mal_id": ${anilistId + 10000}, "kitsu_id": 7442, "anidb_id": 9541},
          "episodes": {
            "1": {
              "episodeNumber": 1,
              "title": {"en": "The Envoy"},
              "overview": "A tense treaty negotiation using clever countermeasures and diplomatic tactics.",
              "runtime": 24
            },
            "2": {
              "episodeNumber": 2,
              "title": {"en": "Episode 2"},
              "runtime": 24
            }
          }
        }
        """.trimIndent()
    }
}
