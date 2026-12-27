package eu.kanade.tachiyomi.data.tasterank

import android.app.Application
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import dataanime.Animehistory
import dataanime.Animes
import dataanime.Episodes
import eu.kanade.domain.feedback.FeedbackRepository
import eu.kanade.domain.recommendation.service.RecommendationPreferences
import eu.kanade.tachiyomi.data.behavioursense.BehaviourSensePipeline
import eu.kanade.tachiyomi.data.tastefusion.TasteFusionPipeline
import eu.kanade.tachiyomi.data.ytie.YtieBehaviouralEngine
import eu.kanade.tachiyomi.data.ytie.YtiePreferences
import eu.kanade.tachiyomi.ui.home.HomeMediaItem
import eu.kanade.tachiyomi.ui.home.LocalAnimeRecommendationEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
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
import tachiyomi.data.behavioursense.BehaviourSenseRepositoryImpl
import tachiyomi.data.contentsense.ContentSenseRepositoryImpl
import tachiyomi.data.entries.anime.AnimeRepositoryImpl
import tachiyomi.data.handlers.anime.AndroidAnimeDatabaseHandler
import tachiyomi.data.items.episode.EpisodeRepositoryImpl
import tachiyomi.data.tastefusion.TasteFusionRepositoryImpl
import tachiyomi.data.ytie.YtieEventRepositoryImpl
import tachiyomi.domain.contentsense.model.AnimeContentProfile
import tachiyomi.domain.contentsense.model.CanonicalAnimeIdentity
import tachiyomi.domain.contentsense.model.ContentFeatureObservation
import tachiyomi.domain.contentsense.model.ContentLevel
import tachiyomi.domain.contentsense.model.ExtractionMethod
import tachiyomi.domain.contentsense.model.HierarchicalAnimeContent
import tachiyomi.domain.contentsense.model.MetadataOriginKind
import tachiyomi.domain.contentsense.model.MetadataProvenance
import tachiyomi.domain.contentsense.model.TaxonomyDimension
import tachiyomi.domain.tastefusion.model.ExplicitPreferencePolarity
import tachiyomi.domain.tastefusion.model.ExplicitTastePreferences
import tachiyomi.domain.tasterank.ml.DeepResidualMlpRankerModel
import tachiyomi.domain.tasterank.ml.LinearRankerModel
import tachiyomi.domain.tasterank.ml.ModelArtifactValidator
import tachiyomi.domain.tasterank.ml.SerializedModelArtifact
import tachiyomi.domain.tasterank.ml.TasteRankFeatureSchemaV1
import tachiyomi.domain.tasterank.model.CandidateLanguageMetadata
import tachiyomi.domain.tasterank.model.RecommendationContext
import tachiyomi.domain.tasterank.model.TasteRankCandidateInput
import tachiyomi.domain.tasterank.model.TasteRankEngineMode
import tachiyomi.domain.tasterank.model.TasteRankRequest
import tachiyomi.domain.tasterank.service.CandidateContentNormalizer
import tachiyomi.domain.tasterank.service.MultiChannelCandidateRetriever
import tachiyomi.domain.tasterank.service.RawCandidateMetadata
import tachiyomi.domain.tasterank.service.TasteRankEngine
import tachiyomi.domain.tasterank.service.TasteRankReranker
import tachiyomi.domain.tasterank.service.TasteRankStatisticalScorer
import tachiyomi.domain.ytie.model.EventOrigin
import tachiyomi.domain.ytie.model.PlaybackSessionRecord
import tachiyomi.domain.ytie.model.WatchedInterval
import tachiyomi.domain.ytie.model.YtieEventEnvelope
import tachiyomi.domain.ytie.model.YtieEventPayload
import tachiyomi.domain.ytie.model.YtieEventType
import tachiyomi.domain.ytie.model.YtieScreenContext
import tachiyomi.domain.ytie.service.YtieFeatureExtractor
import tachiyomi.mi.data.AnimeDatabase
import java.io.File
import java.util.TimeZone
import java.util.concurrent.atomic.AtomicLong
import kotlin.system.measureNanoTime

@ConscryptMode(ConscryptMode.Mode.OFF)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class TasteRankIntegrationAndBenchmarkTest {

    private lateinit var tempDbFile: File
    private lateinit var driver: AndroidSqliteDriver
    private lateinit var handler: AndroidAnimeDatabaseHandler
    private lateinit var ytieRepo: YtieEventRepositoryImpl
    private lateinit var csRepo: ContentSenseRepositoryImpl
    private lateinit var bsRepo: BehaviourSenseRepositoryImpl
    private lateinit var tfRepo: TasteFusionRepositoryImpl
    private lateinit var ytiePrefs: YtiePreferences
    private lateinit var recPrefs: RecommendationPreferences
    private lateinit var feedbackRepo: FeedbackRepository
    private lateinit var ytieEngine: YtieBehaviouralEngine
    private lateinit var bsPipeline: BehaviourSensePipeline
    private lateinit var tfPipeline: TasteFusionPipeline
    private lateinit var cache: TasteRankRecommendationCache
    private lateinit var coordinator: TasteRankCoordinator
    private val fakeUtc = AtomicLong(1_765_000_000_000L)
    private val fakeMono = AtomicLong(10_000L)

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        tempDbFile = File(context.cacheDir, "tasterank_test_${System.nanoTime()}.db")
        driver = AndroidSqliteDriver(
            schema = AnimeDatabase.Schema,
            context = context,
            name = tempDbFile.absolutePath,
            factory = FrameworkSQLiteOpenHelperFactory(),
        )
        val database = AnimeDatabase(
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
        ytieRepo = YtieEventRepositoryImpl(handler, YtieFeatureExtractor { fakeUtc.get() })
        csRepo = ContentSenseRepositoryImpl(handler)
        bsRepo = BehaviourSenseRepositoryImpl(handler)
        tfRepo = TasteFusionRepositoryImpl(handler)

        val prefStore = InMemoryPreferenceStore()
        ytiePrefs = YtiePreferences(prefStore)
        recPrefs = RecommendationPreferences(prefStore)
        feedbackRepo = FeedbackRepository(prefStore)
        cache = TasteRankRecommendationCache(nowUtcMs = { fakeUtc.get() })

        ytieEngine = YtieBehaviouralEngine(
            repository = ytieRepo,
            preferences = ytiePrefs,
            ioDispatcher = Dispatchers.IO,
            nowUtcMs = { fakeUtc.get() },
            elapsedMonoMs = { fakeMono.get() },
            timeZoneProvider = { TimeZone.getTimeZone("UTC") },
            onDataCleared = { cache.invalidateAll() },
            onAnimeDataDeleted = { key -> cache.invalidateForAnime(key) },
        )
        val animeRepo = AnimeRepositoryImpl(handler)
        val episodeRepo = EpisodeRepositoryImpl(handler)

        bsPipeline = BehaviourSensePipeline(
            ytieRepository = ytieRepo,
            contentSenseRepository = csRepo,
            behaviourSenseRepository = bsRepo,
            animeRepository = animeRepo,
            episodeRepository = episodeRepo,
            ytiePreferences = ytiePrefs,
            ytieEngine = ytieEngine,
            feedbackRepository = feedbackRepo,
            nowUtcMs = { fakeUtc.get() },
        )
        tfPipeline = TasteFusionPipeline(
            ytieRepository = ytieRepo,
            contentSenseRepository = csRepo,
            behaviourSenseRepository = bsRepo,
            tasteFusionRepository = tfRepo,
            animeRepository = animeRepo,
            ytiePreferences = ytiePrefs,
            feedbackRepository = feedbackRepo,
            recommendationPreferences = recPrefs,
            ytieEngine = ytieEngine,
            nowUtcMs = { fakeUtc.get() },
            onProfileUpdated = { cache.invalidateAll() },
        )
        coordinator = TasteRankCoordinator(
            tasteFusionRepository = tfRepo,
            contentSenseRepository = csRepo,
            recommendationPreferences = recPrefs,
            ytiePreferences = ytiePrefs,
            feedbackRepository = feedbackRepo,
            cache = cache,
            computeDispatcher = Dispatchers.Default,
            nowUtcMs = { fakeUtc.get() },
        )
    }

    @After
    fun tearDown() {
        driver.close()
        tempDbFile.delete()
    }

    @Test
    fun endToEndPipeline_personalizesRecommendations_respectsInvalidationAndRollback() = runBlocking {
        // Seed watched anime with Political Intrigue + Psychological features
        seedWatchedAnime(101, "Political Saga", listOf("theme.political_intrigue", "genre.drama"))
        seedWatchedAnime(102, "Mind Strategy", listOf("theme.political_intrigue", "theme.psychological_competition"))
        bsPipeline.runIncrementalUpdate()
        val tfReport = tfPipeline.runIncrementalUpdate()
        assertTrue(tfReport.updated)

        // Seed ContentSense profile for candidates
        saveCsProfile(201, "Kingdom Tactics", listOf("theme.political_intrigue", "genre.drama"))
        saveCsProfile(202, "Generic Action", listOf("genre.action", "genre.sports"))

        val candidates = listOf(
            homeItem("202", "Generic Action", listOf("Action", "Sports"), score = "92%"),
            homeItem("201", "Kingdom Tactics", listOf("Drama"), score = "78%"),
        )

        val out1 = coordinator.computeRecommendations(
            candidates = candidates,
            library = emptyList(),
            history = emptyList(),
            localAnimeById = emptyMap(),
            limit = 5,
        )
        assertEquals(TasteRankEngineMode.TASTERANK_STATISTICAL, out1.engineMode)
        assertTrue(out1.result.isPersonalized)
        assertEquals("201", out1.result.items.first().id)
        assertFalse(out1.result.items.first().explanation.isNullOrBlank())
        assertEquals(tfReport.profileRevision, out1.profileRevision)

        // Verify attribution event recording works with algorithmVersion & profileRevision
        val reqId = ytieEngine.recordRecommendationListGenerated(
            isPersonalized = out1.result.isPersonalized,
            itemCount = out1.result.items.size,
            originScreen = YtieScreenContext.HOME,
            algorithmVersion = out1.algorithmVersion,
            profileRevision = out1.profileRevision,
            recommendationContext = out1.context.name,
        )
        ytieEngine.recordRecommendationImpression(
            requestId = reqId,
            item = out1.result.items.first(),
            positionIndex = 0,
            algorithmVersion = out1.algorithmVersion,
            profileRevision = out1.profileRevision,
            recommendationContext = out1.context.name,
            isPersonalized = out1.result.isPersonalized,
        )
        ytieEngine.flush()
        val recEvents = ytieRepo.getEventsByType(YtieEventType.RECOMMENDATION_IMPRESSION)
        assertEquals(1, recEvents.size)
        val payload = recEvents.first().payload as YtieEventPayload.Recommendation
        assertEquals(out1.algorithmVersion, payload.algorithmVersion)
        assertEquals(out1.profileRevision, payload.profileRevision)
        assertEquals(true, payload.isPersonalized)

        // Explicit exclusion invalidates cache & excludes matching item
        tfPipeline.setExplicitFeaturePolarity("theme.political_intrigue", ExplicitPreferencePolarity.HARD_EXCLUDED)
        val outAfterExcl = coordinator.computeRecommendations(
            candidates = candidates,
            library = emptyList(),
            history = emptyList(),
            localAnimeById = emptyMap(),
            limit = 5,
        )
        assertEquals(listOf("202"), outAfterExcl.result.items.map { it.id })

        // Instant rollback to ORIGINAL_LEGACY works cleanly
        recPrefs.tasteRankEngineMode().set(TasteRankEngineMode.ORIGINAL_LEGACY)
        val outLegacy = coordinator.computeRecommendations(
            candidates = candidates,
            library = emptyList(),
            history = emptyList(),
            localAnimeById = emptyMap(),
            limit = 5,
        )
        assertEquals(TasteRankEngineMode.ORIGINAL_LEGACY, outLegacy.engineMode)
        assertEquals("legacy-local-v1", outLegacy.algorithmVersion)

        // SHADOW_EVALUATION mode computes shadow overlap
        recPrefs.tasteRankEngineMode().set(TasteRankEngineMode.SHADOW_EVALUATION)
        val outShadow = coordinator.computeRecommendations(
            candidates = candidates,
            library = emptyList(),
            history = emptyList(),
            localAnimeById = emptyMap(),
            limit = 5,
        )
        assertNotNull(outShadow.shadowTopKOverlap)

        // Corrupt/unvalidated ML artifact safely falls back to statistical
        recPrefs.tasteRankEngineMode().set(TasteRankEngineMode.TASTERANK_LEARNED)
        coordinator.setOptionalModelArtifact(
            SerializedModelArtifact(
                modelKind = "LINEAR",
                modelId = "unvalidated",
                schemaVersion = TasteRankFeatureSchemaV1.FEATURE_SCHEMA_VERSION,
                schemaHash = TasteRankFeatureSchemaV1.SCHEMA_HASH,
                inputDim = TasteRankFeatureSchemaV1.FEATURE_DIM,
                weights = List(TasteRankFeatureSchemaV1.FEATURE_DIM) { 0f },
                biases = listOf(0f),
                checksumSha256 = "invalid",
                isValidatedForProduction = false,
            ),
        )
        val outMlFallback = coordinator.computeRecommendations(
            candidates = candidates,
            library = emptyList(),
            history = emptyList(),
            localAnimeById = emptyMap(),
            limit = 5,
        )
        assertEquals(listOf("202"), outMlFallback.result.items.map { it.id })

        // Data deletion clears TasteFusion & invalidates cache
        ytieEngine.clearAllData()
        val outCleared = coordinator.computeRecommendations(
            candidates = candidates,
            library = emptyList(),
            history = emptyList(),
            localAnimeById = emptyMap(),
            limit = 5,
        )
        assertFalse(outCleared.usedFallback)
        assertFalse(outCleared.result.isPersonalized)
    }

    @Test
    fun phase1f_endToEndSequences_rewatch_technicalError_dislike_correction_metadataBackfill_and_deletion() =
        runBlocking {
            // 1. Technical playback failure does NOT create unjustified negative preference
            seedTechnicalFailureAnime(601, "Stream Glitched", listOf("genre.mystery", "theme.investigation"))
            bsPipeline.runIncrementalUpdate()
            tfPipeline.runIncrementalUpdate()
            val afterTechFailProfile = tfRepo.getProfile()
            // Mystery should NOT become STRONG_NEGATIVE from a playback error
            val mysteryPref = afterTechFailProfile?.featurePreferences?.get("genre.mystery")
            assertTrue(mysteryPref == null || mysteryPref.affinity >= -0.05f)

            // 2. Deliberate episode rewatch + newly available metadata -> profile update -> changed recommendations
            seedWatchedAnime(
                602,
                "Rewatch Tactics",
                listOf("theme.political_intrigue", "genre.drama"),
                rewatchCount = 2,
            )
            // Initially sparse candidate metadata; then enriched ContentSense profile arrives
            saveCsProfile(603, "Enriched Strategy", listOf("genre.drama"))
            bsPipeline.runIncrementalUpdate()
            tfPipeline.runIncrementalUpdate()

            fakeUtc.addAndGet(5_000L)
            saveCsProfile(603, "Enriched Strategy", listOf("theme.political_intrigue", "genre.drama"))
            // Simulate metadata refresh on watched anime too & reprocess
            saveCsProfile(
                602,
                "Rewatch Tactics",
                listOf("theme.political_intrigue", "genre.drama", "theme.strategic_conflict"),
            )
            bsPipeline.runIncrementalUpdate()
            val tfUpdated = tfPipeline.runIncrementalUpdate()
            assertTrue(tfUpdated.updated)

            val cand603 = homeItem("603", "Enriched Strategy", listOf("Drama"), score = "80%")
            val cand604 = homeItem("604", "Generic Slice", listOf("Slice of Life"), score = "92%")
            saveCsProfile(604, "Generic Slice", listOf("genre.slice_of_life"))

            val outPersonalized = coordinator.computeRecommendations(
                candidates = listOf(cand604, cand603),
                library = emptyList(),
                history = emptyList(),
                localAnimeById = emptyMap(),
                limit = 5,
            )
            assertEquals("603", outPersonalized.result.items.first().id)

            // 3. Preference correction -> profile revision increments & ranking updates
            val prevRevision = outPersonalized.profileRevision
            tfPipeline.rejectInferredFeature("theme.political_intrigue", canonicalAnimeKey = "anilist:602")
            val afterReject = tfRepo.getProfile()!!
            assertTrue(afterReject.profileRevision > prevRevision)

            // 4. Explicit dislike suppresses item cleanly
            val fbTarget = eu.kanade.domain.feedback.FeedbackTarget.anime(cand603)!!
            feedbackRepo.toggle(fbTarget, eu.kanade.domain.feedback.Reaction.DISLIKE)
            val outAfterDislike = coordinator.computeRecommendations(
                candidates = listOf(cand604, cand603),
                library = emptyList(),
                history = emptyList(),
                localAnimeById = emptyMap(),
                feedback = feedbackRepo.state.value.document.records.values,
                limit = 5,
            )
            assertEquals(listOf("604"), outAfterDislike.result.items.map { it.id })

            // 5. Single-anime deletion removes dependent evidence, invalidates stale profile until rebuild, and rebuild
            // drops deleted anime
            ytieEngine.deleteAnimeData("anilist:602", 602L)
            assertNull(tfRepo.getProcessingState())
            // Stale profile is not trusted before TasteFusion rebuild
            val outMidDeletion = coordinator.computeRecommendations(
                candidates = listOf(cand604),
                library = emptyList(),
                history = emptyList(),
                localAnimeById = emptyMap(),
                limit = 5,
            )
            assertFalse(outMidDeletion.result.isPersonalized)

            // Rebuild remaining data
            bsPipeline.runIncrementalUpdate()
            tfPipeline.runIncrementalUpdate()
            assertFalse(tfRepo.getProfile()?.animePreferences?.containsKey("anilist:602") == true)

            // 6. ContentSense coverage & ML readiness audit (0 genuine labels -> deferred)
            val csStats = csRepo.getCoverageStats()
            assertTrue(csStats.animeProfileCount >= 3)
            assertEquals(0L, csStats.storyArcCount)
            assertEquals(0L, csStats.sceneCount)
            val trainerAudit = tachiyomi.domain.tasterank.ml.TasteRankOfflineTrainer().auditLabels(emptyList())
            assertEquals(0, trainerAudit.genuineUsableCount)
            assertFalse(trainerAudit.sufficientForLinear)
            assertFalse(trainerAudit.sufficientForMlp)
        }

    @Test
    fun phase1f_repeatedWarmupBenchmarks() = runBlocking {
        seedWatchedAnime(
            701,
            "Bench Seed 1",
            listOf("theme.political_intrigue", "genre.drama", "theme.strategic_conflict"),
        )
        seedWatchedAnime(702, "Bench Seed 2", listOf("genre.mystery", "theme.investigation"))
        bsPipeline.runIncrementalUpdate()
        tfPipeline.runIncrementalUpdate()
        val profile = tfRepo.getProfile()!!

        val normalizer = CandidateContentNormalizer()
        val retriever = MultiChannelCandidateRetriever()
        val scorer = TasteRankStatisticalScorer()
        val reranker = TasteRankReranker()
        val trEngine = TasteRankEngine(retriever, scorer, reranker)
        val linearModel = LinearRankerModel(
            modelId = "bench-linear-1f",
            weights = FloatArray(TasteRankFeatureSchemaV1.FEATURE_DIM) { 0.01f },
            bias = 0f,
        )

        fun percentile(sortedMs: List<Double>, p: Double): Double {
            if (sortedMs.isEmpty()) return 0.0
            val idx = kotlin.math.ceil(p * sortedMs.size).toInt().coerceIn(1, sortedMs.size) - 1
            return sortedMs[idx]
        }

        val genresCycle = listOf(
            listOf("Drama", "Mystery"),
            listOf("Action", "Fantasy"),
            listOf("Sci-Fi", "Psychological"),
            listOf("Comedy", "Slice of Life"),
        )
        for (n in listOf(1_000, 5_000, 10_000, 25_000)) {
            val rawItems = ArrayList<HomeMediaItem>(n)
            val preNormalized = ArrayList<TasteRankCandidateInput>(n)
            val featNs = measureNanoTime {
                for (i in 0 until n) {
                    val g = genresCycle[i % genresCycle.size]
                    val item = homeItem(
                        id = "${20_000 + i}",
                        title = "Perf Anime $i",
                        genres = g,
                        score = "${70 + (i % 28)}%",
                    )
                    rawItems.add(item)
                    preNormalized.add(
                        TasteRankCandidateInput(
                            content = normalizer.normalize(
                                RawCandidateMetadata(
                                    candidateId = item.id,
                                    canonicalAnimeKey = "anilist:${20_000 + i}",
                                    title = item.title,
                                    anilistId = 20_000 + i,
                                    format = "TV",
                                    year = 2015 + (i % 12),
                                    genres = g,
                                    communityScoreNormalized = (70 + (i % 28)) / 100f,
                                    languageMetadata = CandidateLanguageMetadata(),
                                ),
                            ),
                        ),
                    )
                }
            }
            val req = TasteRankRequest(limit = 20, maxRetrievedPoolSize = 600)
            // Warmup
            repeat(2) { trEngine.rank(preNormalized, profile, req) }
            val rankTimesMs = (0 until 7).map {
                measureNanoTime {
                    val res = trEngine.rank(preNormalized, profile, req)
                    assertEquals(20, res.ranked.size)
                } /
                    1_000_000.0
            }.sorted()

            val retrieved = retriever.retrieve(preNormalized, profile, req).candidates
            // Warmup ML
            repeat(2) {
                for (cand in retrieved) {
                    val bd = scorer.score(cand, profile, req, emptyMap(), emptySet())
                    linearModel.predictResidual(TasteRankFeatureSchemaV1.extract(cand, bd, profile, req))
                }
            }
            val mlTimesMs = (0 until 7).map {
                measureNanoTime {
                    for (cand in retrieved) {
                        val bd = scorer.score(cand, profile, req, emptyMap(), emptySet())
                        linearModel.predictResidual(TasteRankFeatureSchemaV1.extract(cand, bd, profile, req))
                    }
                } /
                    1_000_000.0
            }.sorted()

            var coordColdMedian = 0.0
            var coordWarmMedian = 0.0
            if (n == 1_000) {
                val coldRuns = (0 until 5).map {
                    coordinator.invalidateCache()
                    measureNanoTime {
                        coordinator.computeRecommendations(rawItems, emptyList(), emptyList(), emptyMap(), limit = 15)
                    } /
                        1_000_000.0
                }.sorted()
                val warmRuns = (0 until 7).map {
                    measureNanoTime {
                        coordinator.computeRecommendations(rawItems, emptyList(), emptyList(), emptyMap(), limit = 15)
                    } /
                        1_000_000.0
                }.sorted()
                coordColdMedian = percentile(coldRuns, 0.5)
                coordWarmMedian = percentile(warmRuns, 0.5)
            }

            println(
                "PHASE1F_BENCH: n=$n featMs=${"%.2f".format(featNs / 1_000_000.0)} " +
                    "rankMedMs=${"%.2f".format(percentile(rankTimesMs, 0.5))} " +
                    "rankP95Ms=${"%.2f".format(percentile(rankTimesMs, 0.95))} " +
                    "ml600MedMs=${"%.2f".format(percentile(mlTimesMs, 0.5))} " +
                    "coordColdMedMs=${"%.2f".format(coordColdMedian)} coordWarmMedMs=${"%.2f".format(coordWarmMedian)}",
            )
            assertTrue(percentile(rankTimesMs, 0.95) < 2_000.0)
        }
    }

    @Test
    fun reporter_attributes_persisted_recommendation_outcomes() = runBlocking {
        val t0 = fakeUtc.get()
        val requestId = "req-report-1"
        ytieRepo.recordEvents(
            listOf(
                YtieEventEnvelope(
                    eventType = YtieEventType.RECOMMENDATION_LIST_GENERATED,
                    occurredAtUtcMs = t0,
                    timezoneOffsetMinutes = 0,
                    timezoneId = "UTC",
                    elapsedRealtimeMs = t0,
                    appSessionId = "session-report",
                    originScreen = YtieScreenContext.HOME.name,
                    payload = YtieEventPayload.Recommendation(
                        action = "list_generated",
                        recommendationRequestId = requestId,
                        itemCount = 2,
                        isPersonalized = true,
                        algorithmVersion = "tasterank-statistical-v1",
                        profileRevision = 4L,
                        recommendationContext = "HOME",
                    ),
                ),
                recommendationEvent("anilist:701", YtieEventType.RECOMMENDATION_IMPRESSION, requestId, 0, t0),
                recommendationEvent("anilist:702", YtieEventType.RECOMMENDATION_IMPRESSION, requestId, 1, t0),
                recommendationEvent("anilist:701", YtieEventType.RECOMMENDATION_SELECTED, requestId, 0, t0 + 1_000L),
                playbackEvent("anilist:701", YtieEventType.PLAYBACK_STARTED, t0 + 2_000L),
                playbackEvent("anilist:701", YtieEventType.EPISODE_COMPLETED, t0 + 3_000L),
            ),
        )

        val report = RecommendationQualityReporter(ytieRepo, nowUtcMs = { fakeUtc.get() }).report()
        val snapshot = report.snapshots.single()

        assertEquals(2, snapshot.impressions)
        assertEquals(1, snapshot.selections)
        assertEquals(0.5f, snapshot.selectionRate!!, 0.0001f)
        assertEquals(0.5f, snapshot.personalizedSelectionRate!!, 0.0001f)
        assertEquals(1f, snapshot.attributionCoverage!!, 0.0001f)
        assertEquals(1f, snapshot.selectedPlaybackRate!!, 0.0001f)
        assertEquals(1f, snapshot.selectedCompletionRate!!, 0.0001f)
        // The unselected exposure is not a negative: only observed actions count.
        assertEquals(0, snapshot.dismissals)
        assertEquals(2, snapshot.uniqueItems)
        assertTrue(snapshot.notes.any { "below interpretable threshold" in it })
        assertFalse(snapshot.personalizationLiftInterpretable)
        assertNull(snapshot.personalizationLift)
    }

    @Test
    fun benchmark_catalogSizes_1k_5k_10k_25k() = runBlocking {
        seedWatchedAnime(
            501,
            "Seed Politics",
            listOf("theme.political_intrigue", "genre.drama", "theme.strategic_conflict"),
        )
        seedWatchedAnime(502, "Seed Mystery", listOf("genre.mystery", "theme.investigation"))
        bsPipeline.runIncrementalUpdate()
        tfPipeline.runIncrementalUpdate()
        val profile = tfRepo.getProfile()!!

        val normalizer = CandidateContentNormalizer()
        val retriever = MultiChannelCandidateRetriever()
        val scorer = TasteRankStatisticalScorer()
        val reranker = TasteRankReranker()
        val trEngine = TasteRankEngine(retriever, scorer, reranker)
        val linearModel = LinearRankerModel(
            modelId = "bench-linear",
            weights = FloatArray(TasteRankFeatureSchemaV1.FEATURE_DIM) { 0.01f },
            bias = 0f,
        )

        val sizes = listOf(1_000, 5_000, 10_000, 25_000)
        for (n in sizes) {
            val rawItems = ArrayList<HomeMediaItem>(n)
            val preNormalized = ArrayList<TasteRankCandidateInput>(n)
            val genresCycle = listOf(
                listOf("Drama", "Mystery"),
                listOf("Action", "Fantasy"),
                listOf("Sci-Fi", "Psychological"),
                listOf("Comedy", "Slice of Life"),
            )
            val featureBuildNs = measureNanoTime {
                for (i in 0 until n) {
                    val g = genresCycle[i % genresCycle.size]
                    val item = homeItem(
                        id = "${10_000 + i}",
                        title = "Bench Anime $i",
                        genres = g,
                        score = "${70 + (i % 28)}%",
                    )
                    rawItems.add(item)
                    preNormalized.add(
                        TasteRankCandidateInput(
                            content = normalizer.normalize(
                                RawCandidateMetadata(
                                    candidateId = item.id,
                                    canonicalAnimeKey = "anilist:${10_000 + i}",
                                    title = item.title,
                                    anilistId = 10_000 + i,
                                    format = "TV",
                                    year = 2015 + (i % 12),
                                    genres = g,
                                    communityScoreNormalized = (70 + (i % 28)) / 100f,
                                    languageMetadata = CandidateLanguageMetadata(),
                                ),
                            ),
                        ),
                    )
                }
            }

            val req = TasteRankRequest(limit = 20, maxRetrievedPoolSize = 600)
            val endToEndNs = measureNanoTime {
                val res = trEngine.rank(preNormalized, profile, req)
                assertEquals(20, res.ranked.size)
            }

            // Also measure learned inference on 600 retrieved candidates
            val retrieved = retriever.retrieve(preNormalized, profile, req).candidates
            val mlNs = measureNanoTime {
                for (cand in retrieved) {
                    val bd = scorer.score(cand, profile, req, emptyMap(), emptySet())
                    val f = TasteRankFeatureSchemaV1.extract(cand, bd, profile, req)
                    linearModel.predictResidual(f)
                }
            }

            // Coordinator warm-cache vs cold-start check on 1k
            var coordColdMs = 0.0
            var coordCachedMs = 0.0
            if (n == 1_000) {
                coordColdMs = measureNanoTime {
                    coordinator.computeRecommendations(rawItems, emptyList(), emptyList(), emptyMap(), limit = 15)
                } /
                    1_000_000.0
                coordCachedMs = measureNanoTime {
                    coordinator.computeRecommendations(rawItems, emptyList(), emptyList(), emptyMap(), limit = 15)
                } /
                    1_000_000.0
                assertTrue(coordCachedMs < coordColdMs)
            }

            println(
                "TASTERANK_BENCHMARK: catalog=$n featureBuildMs=${"%.2f".format(featureBuildNs / 1_000_000.0)} " +
                    "rankEndToEndMs=${"%.2f".format(endToEndNs / 1_000_000.0)} " +
                    "ml600Ms=${"%.2f".format(mlNs / 1_000_000.0)} " +
                    "coordCold1kMs=${"%.2f".format(coordColdMs)} coordCached1kMs=${"%.2f".format(coordCachedMs)}",
            )
            assertTrue(endToEndNs / 1_000_000.0 < 2_000.0)
        }
    }

    @Test
    fun modelStore_saveLoadCorruptRecoveryAndClear() {
        val dir = File(tempDbFile.parentFile, "model_store_${System.nanoTime()}")
        val store = TasteRankModelStore(dir)
        assertNull(store.load())

        val artifact = makeValidDeepMlpArtifact(genuineLabels = ModelArtifactValidator.MIN_GENUINE_SAMPLES_DEEP_MLP)
        // Unvalidated artifact must be rejected on save
        assertFalse(store.save(artifact.copy(isValidatedForProduction = false)))
        assertNull(store.load())

        // Valid artifact saves atomically and loads back
        assertTrue(store.save(artifact))
        val loaded = store.load()
        assertNotNull(loaded)
        assertEquals(DeepResidualMlpRankerModel.MODEL_KIND, loaded!!.modelKind)
        assertEquals(artifact.checksumSha256, loaded.checksumSha256)

        // Corrupt/tampered file is deleted on load and returns null
        val file = File(dir, "${TasteRankModelStore.MODEL_DIR_NAME}/${TasteRankModelStore.MODEL_FILE_NAME}")
        assertTrue(file.exists())
        file.writeText("{corrupt json")
        assertNull(store.load())
        assertFalse(file.exists())

        // Clear removes persisted model
        assertTrue(store.save(artifact))
        assertTrue(file.exists())
        store.clear()
        assertFalse(file.exists())
        assertNull(store.load())
        dir.deleteRecursively()
    }

    @Test
    fun deepMlp_respectsHardExclusionsLanguagePoliciesAndBoundedResidual() = runBlocking {
        seedWatchedAnime(801, "Seed Drama", listOf("genre.drama"))
        bsPipeline.runIncrementalUpdate()
        tfPipeline.runIncrementalUpdate()
        val profile = tfRepo.getProfile()!!.copy(
            explicitPreferences = ExplicitTastePreferences(hardExcludedFeatureIds = setOf("genre.horror")),
        )
        val artifact = makeValidDeepMlpArtifact(
            genuineLabels = ModelArtifactValidator.MIN_GENUINE_SAMPLES_DEEP_MLP,
            bias = 5f, // Forces tanh output near +1.0 so residual clamping is tested
        )
        val normalizer = CandidateContentNormalizer()
        val trEngine = TasteRankEngine()

        fun cand(
            id: String,
            genres: List<String>,
            lang: CandidateLanguageMetadata = CandidateLanguageMetadata(),
        ) = TasteRankCandidateInput(
            content = normalizer.normalize(
                RawCandidateMetadata(
                    candidateId = id,
                    canonicalAnimeKey = "anilist:$id",
                    title = "Title $id",
                    anilistId = id.toInt(),
                    format = "TV",
                    year = 2025,
                    genres = genres,
                    communityScoreNormalized = 0.70f,
                    languageMetadata = lang,
                ),
            ),
        )

        val eligibleDub = cand(
            "901",
            listOf("Drama"),
            CandidateLanguageMetadata(confirmedDubAvailable = true, confirmedSubAvailable = true),
        )
        val excludedHorror = cand(
            "902",
            listOf("Horror"),
            CandidateLanguageMetadata(confirmedDubAvailable = true, confirmedSubAvailable = true),
        )
        val confirmedMismatch = cand(
            "903",
            listOf("Drama"),
            CandidateLanguageMetadata(confirmedDubAvailable = false, confirmedSubAvailable = true),
        )

        val result = trEngine.rank(
            candidates = listOf(eligibleDub, excludedHorror, confirmedMismatch),
            profile = profile,
            request = TasteRankRequest(
                languageMode = tachiyomi.domain.tasterank.model.LanguageCompatibilityMode.STRICT_DUB_ONLY,
                unknownLanguagePolicy = tachiyomi.domain.tasterank.model.UnknownLanguagePolicy
                    .ALLOW_UNKNOWN_EXCLUDE_CONFIRMED_MISMATCH,
            ),
            engineMode = TasteRankEngineMode.TASTERANK_LEARNED,
            modelArtifact = artifact,
            requireProductionMlGate = true,
        )
        assertTrue(result.mlModelActive)
        assertEquals(listOf("901"), result.ranked.map { it.candidate.content.candidateId })
        val bd = result.ranked.single().breakdown
        assertTrue(
            bd.learnedResidual in -TasteRankEngine.DEEP_MLP_RESIDUAL_WEIGHT..TasteRankEngine.DEEP_MLP_RESIDUAL_WEIGHT,
        )
        assertTrue(bd.learnedResidual > TasteRankEngine.ML_RESIDUAL_WEIGHT)
    }

    @Test
    fun benchmark_deepMlp_500CandidatesUnder150ms() = runBlocking {
        seedWatchedAnime(811, "Bench Drama", listOf("genre.drama", "theme.political_intrigue"))
        bsPipeline.runIncrementalUpdate()
        tfPipeline.runIncrementalUpdate()
        val profile = tfRepo.getProfile()!!
        val model = makeValidDeepMlpModel()
        val normalizer = CandidateContentNormalizer()
        val scorer = TasteRankStatisticalScorer()
        val req = TasteRankRequest(limit = 20)

        val candidates = (0 until 500).map { i ->
            TasteRankCandidateInput(
                content = normalizer.normalize(
                    RawCandidateMetadata(
                        candidateId = "$i",
                        canonicalAnimeKey = "anilist:${30_000 + i}",
                        title = "DeepBench $i",
                        anilistId = 30_000 + i,
                        format = "TV",
                        year = 2020 + (i % 6),
                        genres = listOf("Drama", "Mystery"),
                        communityScoreNormalized = 0.75f,
                        languageMetadata = CandidateLanguageMetadata(),
                    ),
                ),
            )
        }
        val features = candidates.map { cand ->
            val bd = scorer.score(cand, profile, req, emptyMap(), emptySet())
            TasteRankFeatureSchemaV1.extract(cand, bd, profile, req)
        }
        // Warmup
        repeat(2) {
            for (f in features) model.predictResidual(f)
        }
        val elapsedMs = measureNanoTime {
            for (f in features) {
                val r = model.predictResidual(f)
                assertTrue(r in -1f..1f)
            }
        } /
            1_000_000.0
        println("DEEP_MLP_BENCH_500: ${"%.2f".format(elapsedMs)} ms (params=${model.parameterCount})")
        assertTrue("Expected <150ms for 500 candidates, got ${elapsedMs}ms", elapsedMs < 150.0)
    }

    private fun makeValidDeepMlpModel(bias: Float = 0.0f): DeepResidualMlpRankerModel {
        val dim = TasteRankFeatureSchemaV1.FEATURE_DIM
        val dims = DeepResidualMlpRankerModel.DEFAULT_HIDDEN_DIMS
        val d1 = dims[0]
        val d2 = dims[1]
        val d3 = dims[2]
        return DeepResidualMlpRankerModel(
            modelId = "test-deep-mlp-v1",
            inputDim = dim,
            hiddenDims = dims,
            w1 = FloatArray(dim * d1) { 0.005f },
            b1 = FloatArray(d1),
            g1 = FloatArray(d1) { 1f },
            w2 = FloatArray(d1 * d2) { 0.005f },
            b2 = FloatArray(d2),
            g2 = FloatArray(d2) { 1f },
            w3 = FloatArray(d2 * d3) { 0.005f },
            b3 = FloatArray(d3),
            g3 = FloatArray(d3) { 1f },
            w4 = FloatArray(d3) { 0.02f },
            b4 = bias,
            wSkip = FloatArray(dim) { 0.005f },
        )
    }

    private fun makeValidDeepMlpArtifact(
        genuineLabels: Int,
        bias: Float = 0.0f,
    ): SerializedModelArtifact {
        val model = makeValidDeepMlpModel(bias)
        val wList = DeepResidualMlpRankerModel.packWeights(model)
        val bList = DeepResidualMlpRankerModel.packBiases(model)
        return SerializedModelArtifact(
            modelKind = DeepResidualMlpRankerModel.MODEL_KIND,
            modelId = model.modelId,
            schemaVersion = model.schemaVersion,
            schemaHash = model.schemaHash,
            inputDim = model.inputDim,
            hiddenDim = model.hiddenDims.first(),
            hiddenDims = model.hiddenDims,
            weights = wList,
            biases = bList,
            checksumSha256 = SerializedModelArtifact.computeChecksum(
                modelKind = DeepResidualMlpRankerModel.MODEL_KIND,
                modelId = model.modelId,
                schemaVersion = model.schemaVersion,
                schemaHash = model.schemaHash,
                inputDim = model.inputDim,
                hiddenDim = model.hiddenDims.first(),
                weights = wList,
                biases = bList,
                hiddenDims = model.hiddenDims,
            ),
            genuineLabelCount = genuineLabels,
            holdoutNdcgGain = 0.04f,
            holdoutPairwiseGain = 0.05f,
            isValidatedForProduction = true,
            trainedAtUtcMs = fakeUtc.get(),
        )
    }

    private fun recommendationEvent(
        key: String,
        type: YtieEventType,
        requestId: String,
        positionIndex: Int,
        occurredAtUtcMs: Long,
    ) = YtieEventEnvelope(
        eventType = type,
        occurredAtUtcMs = occurredAtUtcMs,
        timezoneOffsetMinutes = 0,
        timezoneId = "UTC",
        elapsedRealtimeMs = occurredAtUtcMs,
        appSessionId = "session-report",
        canonicalAnimeKey = key,
        originScreen = YtieScreenContext.HOME.name,
        payload = YtieEventPayload.Recommendation(
            action = if (type == YtieEventType.RECOMMENDATION_IMPRESSION) "displayed" else "selected",
            recommendationRequestId = requestId,
            positionIndex = positionIndex,
            algorithmVersion = "tasterank-statistical-v1",
            profileRevision = 4L,
            recommendationContext = "HOME",
            candidateId = key.substringAfter(':'),
        ),
    )

    private fun playbackEvent(
        key: String,
        type: YtieEventType,
        occurredAtUtcMs: Long,
    ) = YtieEventEnvelope(
        eventType = type,
        occurredAtUtcMs = occurredAtUtcMs,
        timezoneOffsetMinutes = 0,
        timezoneId = "UTC",
        elapsedRealtimeMs = occurredAtUtcMs,
        appSessionId = "session-report",
        canonicalAnimeKey = key,
        originScreen = YtieScreenContext.PLAYER.name,
        payload = YtieEventPayload.Playback(
            stage = if (type == YtieEventType.PLAYBACK_STARTED) "started" else "completed",
        ),
    )

    private fun homeItem(id: String, title: String, genres: List<String>, score: String) = HomeMediaItem(
        id = id,
        title = title,
        coverUrl = null,
        bannerUrl = null,
        description = "An intriguing anime about strategy and drama.",
        score = score,
        format = "TV",
        year = "2025",
        status = "Completed",
        genres = genres,
        anilistId = id.toIntOrNull(),
    )

    private suspend fun saveCsProfile(anilistId: Int, title: String, featureIds: List<String>) {
        val key = "anilist:$anilistId"
        val ts = fakeUtc.get()
        csRepo.saveHierarchicalContent(
            HierarchicalAnimeContent(
                anime = AnimeContentProfile(
                    canonicalAnimeKey = key,
                    identity = CanonicalAnimeIdentity(key, anilistId),
                    preferredTitle = title,
                    genres = listOf("Drama"),
                    features = featureIds.map { fid ->
                        val dim =
                            if (fid.startsWith("theme.")) TaxonomyDimension.NARRATIVE_THEME else TaxonomyDimension.GENRE
                        ContentFeatureObservation(
                            featureId = fid,
                            dimension = dim,
                            relevance = 0.88f,
                            confidence = 0.90f,
                            provenance = MetadataProvenance(
                                sourceId = "test",
                                originKind = MetadataOriginKind.PROVIDER_STRUCTURED,
                                extractionMethod = ExtractionMethod.STRUCTURED_TAG_MAP,
                                lastRefreshedUtcMs = ts,
                                applicableLevel = ContentLevel.ANIME,
                            ),
                        )
                    },
                    lastRefreshedUtcMs = ts,
                ),
            ),
        )
    }

    private suspend fun seedWatchedAnime(
        anilistId: Int,
        title: String,
        featureIds: List<String>,
        rewatchCount: Int = 1,
    ) {
        saveCsProfile(anilistId, title, featureIds)
        val key = "anilist:$anilistId"
        val ts = fakeUtc.get()
        ytieRepo.recordEvents(
            listOf(
                YtieEventEnvelope(
                    eventId = "tr-ev-$anilistId-$ts",
                    eventType = YtieEventType.DETAILS_VISIT_END,
                    occurredAtUtcMs = ts,
                    timezoneOffsetMinutes = 0,
                    timezoneId = "UTC",
                    elapsedRealtimeMs = 100L,
                    appSessionId = "tr-sess-$anilistId",
                    canonicalAnimeKey = key,
                    localAnimeId = anilistId.toLong(),
                    anilistId = anilistId,
                    originScreen = YtieScreenContext.ANIME_DETAILS.name,
                    origin = EventOrigin.USER,
                    payload = YtieEventPayload.DetailsVisit(
                        "visit_end",
                        "home",
                        dwellActiveMs = 18_000L,
                        convertedToPlayback = true,
                    ),
                ),
            ),
        )
        repeat(rewatchCount.coerceAtLeast(1)) { idx ->
            val offset = idx * 3_600_000L
            ytieRepo.savePlaybackSessionAndUpdateTimeline(
                PlaybackSessionRecord(
                    playbackSessionId = "tr-pb-$anilistId-$ts-$idx",
                    appSessionId = "tr-sess-$anilistId-$idx",
                    canonicalAnimeKey = key,
                    localAnimeId = anilistId.toLong(),
                    anilistId = anilistId,
                    episodeKey = "ep:$anilistId:1",
                    localEpisodeId = (anilistId * 10 + 1).toLong(),
                    sourceId = 1L,
                    editionKey = "ed:sub",
                    startedAtUtcMs = ts + offset,
                    endedAtUtcMs = ts + offset + 1_400_000L,
                    startedMonotonicMs = 1_000L + offset,
                    endedMonotonicMs = 1_401_000L + offset,
                    initialPositionMs = 0L,
                    finalPositionMs = 1_400_000L,
                    episodeDurationMs = 1_440_000L,
                    activeWatchMs = 1_400_000L,
                    mediaConsumedMs = 1_400_000L,
                    pausedMs = 0L,
                    bufferingMs = 0L,
                    pipMs = 0L,
                    wallClockMs = 1_400_000L,
                    completionState = "COMPLETED",
                    selectedLanguage = "JapaneseSub",
                    selectedQuality = "1080p",
                    intervals = listOf(WatchedInterval(0L, 1_400_000L, 1, 1_400_000L, "ed:sub")),
                ),
            )
        }
    }

    private suspend fun seedTechnicalFailureAnime(
        anilistId: Int,
        title: String,
        featureIds: List<String>,
    ) {
        saveCsProfile(anilistId, title, featureIds)
        val key = "anilist:$anilistId"
        val ts = fakeUtc.get()
        ytieRepo.savePlaybackSessionAndUpdateTimeline(
            PlaybackSessionRecord(
                playbackSessionId = "tr-fail-$anilistId-$ts",
                appSessionId = "tr-sess-fail-$anilistId",
                canonicalAnimeKey = key,
                localAnimeId = anilistId.toLong(),
                anilistId = anilistId,
                episodeKey = "ep:$anilistId:1",
                localEpisodeId = (anilistId * 10 + 1).toLong(),
                sourceId = 1L,
                editionKey = "ed:sub",
                startedAtUtcMs = ts,
                endedAtUtcMs = ts + 25_000L,
                startedMonotonicMs = 1_000L,
                endedMonotonicMs = 26_000L,
                initialPositionMs = 0L,
                finalPositionMs = 10_000L,
                episodeDurationMs = 1_440_000L,
                activeWatchMs = 10_000L,
                mediaConsumedMs = 10_000L,
                pausedMs = 0L,
                bufferingMs = 15_000L,
                pipMs = 0L,
                wallClockMs = 25_000L,
                completionState = "INTERRUPTED",
                interruptionReason = "STREAM_NETWORK_TIMEOUT",
                errorCategory = tachiyomi.domain.ytie.model.TechnicalErrorCategory.NETWORK_TIMEOUT,
                selectedLanguage = "JapaneseSub",
                selectedQuality = "1080p",
                bufferCount = 4,
                intervals = listOf(WatchedInterval(0L, 10_000L, 1, 10_000L, "ed:sub")),
            ),
        )
    }
}
