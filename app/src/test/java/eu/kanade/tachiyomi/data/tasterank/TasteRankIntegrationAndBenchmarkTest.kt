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
import tachiyomi.domain.tasterank.ml.LinearRankerModel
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
        )
        ytieEngine.flush()
        val recEvents = ytieRepo.getEventsByType(YtieEventType.RECOMMENDATION_IMPRESSION)
        assertEquals(1, recEvents.size)
        val payload = recEvents.first().payload as YtieEventPayload.Recommendation
        assertEquals(out1.algorithmVersion, payload.algorithmVersion)
        assertEquals(out1.profileRevision, payload.profileRevision)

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
    fun benchmark_catalogSizes_1k_5k_10k_25k() = runBlocking {
        seedWatchedAnime(501, "Seed Politics", listOf("theme.political_intrigue", "genre.drama", "theme.strategic_conflict"))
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
                } / 1_000_000.0
                coordCachedMs = measureNanoTime {
                    coordinator.computeRecommendations(rawItems, emptyList(), emptyList(), emptyMap(), limit = 15)
                } / 1_000_000.0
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
                        val dim = if (fid.startsWith("theme.")) TaxonomyDimension.NARRATIVE_THEME else TaxonomyDimension.GENRE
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

    private suspend fun seedWatchedAnime(anilistId: Int, title: String, featureIds: List<String>) {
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
                    payload = YtieEventPayload.DetailsVisit("visit_end", "home", dwellActiveMs = 18_000L, convertedToPlayback = true),
                ),
            ),
        )
        ytieRepo.savePlaybackSessionAndUpdateTimeline(
            PlaybackSessionRecord(
                playbackSessionId = "tr-pb-$anilistId-$ts",
                appSessionId = "tr-sess-$anilistId",
                canonicalAnimeKey = key,
                localAnimeId = anilistId.toLong(),
                anilistId = anilistId,
                episodeKey = "ep:$anilistId:1",
                localEpisodeId = (anilistId * 10 + 1).toLong(),
                sourceId = 1L,
                editionKey = "ed:sub",
                startedAtUtcMs = ts,
                endedAtUtcMs = ts + 1_400_000L,
                startedMonotonicMs = 1_000L,
                endedMonotonicMs = 1_401_000L,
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
