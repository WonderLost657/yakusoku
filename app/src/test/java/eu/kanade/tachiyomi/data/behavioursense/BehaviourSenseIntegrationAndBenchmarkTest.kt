package eu.kanade.tachiyomi.data.behavioursense

import android.app.Application
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import dataanime.Animehistory
import dataanime.Animes
import dataanime.Episodes
import eu.kanade.tachiyomi.data.ytie.YtieBehaviouralEngine
import eu.kanade.tachiyomi.data.ytie.YtiePreferences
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
import tachiyomi.data.contentsense.ContentSenseRepositoryImpl
import tachiyomi.data.entries.anime.AnimeRepositoryImpl
import tachiyomi.data.handlers.anime.AndroidAnimeDatabaseHandler
import tachiyomi.data.items.episode.EpisodeRepositoryImpl
import tachiyomi.data.ytie.YtieEventRepositoryImpl
import tachiyomi.domain.behavioursense.model.EvidenceDirection
import tachiyomi.domain.behavioursense.model.PreferenceCorrectionKind
import tachiyomi.domain.contentsense.model.AnimeContentProfile
import tachiyomi.domain.contentsense.model.CanonicalAnimeIdentity
import tachiyomi.domain.contentsense.model.ContentFeatureObservation
import tachiyomi.domain.contentsense.model.ContentLevel
import tachiyomi.domain.contentsense.model.ExtractionMethod
import tachiyomi.domain.contentsense.model.HierarchicalAnimeContent
import tachiyomi.domain.contentsense.model.MetadataOriginKind
import tachiyomi.domain.contentsense.model.MetadataProvenance
import tachiyomi.domain.contentsense.model.SceneContentAnnotation
import tachiyomi.domain.contentsense.model.SceneType
import tachiyomi.domain.contentsense.model.TaxonomyDimension
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.anime.model.withAnilistId
import tachiyomi.domain.items.episode.model.Episode
import tachiyomi.domain.ytie.model.EventOrigin
import tachiyomi.domain.ytie.model.PlaybackEdition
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
class BehaviourSenseIntegrationAndBenchmarkTest {

    private lateinit var tempDbFile: File
    private lateinit var driver: AndroidSqliteDriver
    private lateinit var database: AnimeDatabase
    private lateinit var handler: AndroidAnimeDatabaseHandler
    private lateinit var ytieRepo: YtieEventRepositoryImpl
    private lateinit var csRepo: ContentSenseRepositoryImpl
    private lateinit var bsRepo: tachiyomi.data.behavioursense.BehaviourSenseRepositoryImpl
    private lateinit var prefs: YtiePreferences
    private lateinit var ytieEngine: YtieBehaviouralEngine
    private lateinit var bsPipeline: BehaviourSensePipeline
    private val fakeUtc = AtomicLong(1_750_000_000_000L)
    private val fakeMono = AtomicLong(10_000L)

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        tempDbFile = File(context.cacheDir, "bs_test_${System.nanoTime()}.db")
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
        ytieRepo = YtieEventRepositoryImpl(handler, YtieFeatureExtractor { fakeUtc.get() })
        csRepo = ContentSenseRepositoryImpl(handler)
        bsRepo = tachiyomi.data.behavioursense.BehaviourSenseRepositoryImpl(handler)
        prefs = YtiePreferences(InMemoryPreferenceStore())
        ytieEngine = YtieBehaviouralEngine(
            repository = ytieRepo,
            preferences = prefs,
            ioDispatcher = Dispatchers.IO,
            nowUtcMs = { fakeUtc.get() },
            elapsedMonoMs = { fakeMono.get() },
            timeZoneProvider = { TimeZone.getTimeZone("UTC") },
        )

        bsPipeline = BehaviourSensePipeline(
            ytieRepository = ytieRepo,
            contentSenseRepository = csRepo,
            behaviourSenseRepository = bsRepo,
            animeRepository = AnimeRepositoryImpl(handler),
            episodeRepository = EpisodeRepositoryImpl(handler),
            ytiePreferences = prefs,
            ytieEngine = ytieEngine,
            nowUtcMs = { fakeUtc.get() },
        )
    }

    @After
    fun tearDown() {
        driver.close()
        tempDbFile.delete()
    }

    @Test
    fun `migration from 142 to 143 preserves existing anime, ytie, and contentsense tables and adds bs tables`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val migDbFile = File(context.cacheDir, "bs_mig_${System.nanoTime()}.db")
        try {
            val migDriver = AndroidSqliteDriver(
                schema = AnimeDatabase.Schema,
                context = context,
                name = migDbFile.absolutePath,
                factory = FrameworkSQLiteOpenHelperFactory(),
                callback = object : AndroidSqliteDriver.Callback(AnimeDatabase.Schema) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE animes(_id INTEGER NOT NULL PRIMARY KEY, title TEXT NOT NULL)")
                        db.execSQL("INSERT INTO animes(_id, title) VALUES (1, 'Preserved Anime')")
                    }
                },
            )
            AnimeDatabase.Schema.migrate(migDriver, 139, 142)
            migDriver.execute(
                null,
                "INSERT INTO cs_anime_profiles(canonical_anime_key, preferred_title, last_refreshed_utc) VALUES " +
                    "('anilist:1', 'Preserved Profile', 1700000000000)",
                0,
            )
            AnimeDatabase.Schema.migrate(migDriver, 142, 143)

            val titleCur = migDriver.executeQuery(
                null,
                "SELECT preferred_title FROM cs_anime_profiles WHERE canonical_anime_key='anilist:1'",
                { c -> app.cash.sqldelight.db.QueryResult.Value(if (c.next().value) c.getString(0) else null) },
                0,
            )
            assertEquals("Preserved Profile", titleCur.value)

            val bsCountCur = migDriver.executeQuery(
                null,
                "SELECT count(*) FROM sqlite_master WHERE type='table' AND name LIKE 'bs_%'",
                { c -> app.cash.sqldelight.db.QueryResult.Value(if (c.next().value) c.getLong(0) else 0L) },
                0,
            )
            assertEquals(6L, bsCountCur.value)
            AnimeDatabase.Schema.migrate(migDriver, 143, AnimeDatabase.Schema.version)
            val anime = migDriver.executeQuery(
                null,
                "SELECT title FROM animes WHERE _id=1",
                { c -> app.cash.sqldelight.db.QueryResult.Value(if (c.next().value) c.getString(0) else null) },
                0,
            )
            assertEquals("Preserved Anime", anime.value)
            migDriver.close()
        } finally {
            migDbFile.delete()
        }
    }

    @Test
    fun `incremental processing, unknown scene backfill without duplication, corrections, and deletion`() =
        runBlocking {
            val anime = Anime.create().copy(
                id = 50L,
                source = 17L,
                url = "/anime/50",
                title = "Strategic Show",
            ).withAnilistId(5001)
            val ep = Episode.create().copy(
                id = 500L,
                animeId = 50L,
                url = "/ep/1",
                name = "Ep 1",
                episodeNumber = 1.0,
                totalSeconds = 1_440_000L,
            )
            val animeKey = ytieEngine.contentRefForAnime(anime).canonicalAnimeKey!!
            val epKey = ytieEngine.contentRefForEpisode(anime, ep).episodeKey!!
            val edition = PlaybackEdition(17L, "Mega", "1080p", 1080, "JapaneseSub")

            // Record playback with a repeated [400s..500s] interval across 2 sessions (no scenes yet)
            val pb1 = ytieEngine.startPlaybackSession(anime, ep, 17L)
            ytieEngine.onStreamSelected(pb1, edition)
            ytieEngine.onPlaybackStarted(pb1, 0L, 1.0f, 1_440_000L)
            fakeMono.addAndGet(500_000L)
            fakeUtc.addAndGet(500_000L)
            ytieEngine.onPositionCheckpoint(pb1, 500_000L)
            ytieEngine.onPlaybackSeek(pb1, 500_000L, 400_000L)
            fakeMono.addAndGet(100_000L)
            fakeUtc.addAndGet(100_000L)
            ytieEngine.onPositionCheckpoint(pb1, 500_000L)
            ytieEngine.onPlaybackSeek(pb1, 500_000L, 400_000L)
            fakeMono.addAndGet(100_000L)
            fakeUtc.addAndGet(100_000L)
            ytieEngine.onPositionCheckpoint(pb1, 500_000L)
            ytieEngine.onEpisodeCompleted(pb1, 1_440_000L, 1_440_000L)
            ytieEngine.endPlaybackSession(pb1, 1_440_000L, "COMPLETED")
            ytieEngine.flush()

            // First incremental run -> preserves unresolved replay without scene metadata
            val r1 = bsPipeline.runIncrementalUpdate()
            assertEquals(1, r1.updatedAnimeCount)
            assertEquals(0, r1.skippedUnchangedCount)
            val unresolved1 = bsRepo.getPendingUnresolvedObservations()
            assertTrue(unresolved1.any { it.episodeKey == epKey })

            // Second incremental run with no changes -> skips cleanly!
            val r2 = bsPipeline.runIncrementalUpdate()
            assertEquals(0, r2.updatedAnimeCount)
            assertEquals(1, r2.skippedUnchangedCount)

            // Now ContentSense scene annotation arrives for [400s..500s] on the exact same edition!
            fakeUtc.addAndGet(60_000L)
            csRepo.saveHierarchicalContent(
                HierarchicalAnimeContent(
                    anime = AnimeContentProfile(
                        canonicalAnimeKey = animeKey,
                        identity = CanonicalAnimeIdentity(animeKey, 5001),
                        preferredTitle = "Strategic Show",
                        lastRefreshedUtcMs = fakeUtc.get(),
                    ),
                    scenes = listOf(
                        SceneContentAnnotation(
                            sceneId = "sc-strat-1",
                            canonicalAnimeKey = animeKey,
                            episodeKey = epKey,
                            referenceEditionKey = edition.editionKey,
                            startPositionMs = 400_000L,
                            endPositionMs = 500_000L,
                            sceneType = SceneType.STRATEGIC_REVELATION,
                            features = listOf(
                                ContentFeatureObservation(
                                    featureId = "scene.strategic_revelation",
                                    dimension = TaxonomyDimension.SCENE_CHARACTERISTIC,
                                    relevance = 0.9f,
                                    confidence = 0.9f,
                                    provenance = MetadataProvenance(
                                        "user_anno",
                                        MetadataOriginKind.USER_ANNOTATION,
                                        ExtractionMethod.MANUAL_USER_ANNOTATION,
                                        lastRefreshedUtcMs =
                                        fakeUtc.get(),
                                        applicableLevel = ContentLevel.SCENE,
                                    ),
                                ),
                            ),
                            timestampAlignmentConfidence = 1.0f,
                            annotationConfidence = 0.95f,
                            originKind = MetadataOriginKind.USER_ANNOTATION,
                            refreshedAtUtcMs = fakeUtc.get(),
                        ),
                    ),
                ),
            )

            // Incremental run backfills unresolved replay into scene-level evidence WITHOUT duplicating prior evidence
            val r3 = bsPipeline.runIncrementalUpdate(includeSpoilers = true)
            assertEquals(1, r3.updatedAnimeCount)
            assertTrue(r3.backfilledObservationCount >= 1)
            assertTrue(bsRepo.getPendingUnresolvedObservations().isEmpty())
            val afterBackfillEvidences = bsRepo.getEvidencesForAnime(animeKey)
            assertTrue(
                afterBackfillEvidences.any {
                    it.sceneId == "sc-strat-1" &&
                        it.contentFeatureId == "scene.strategic_revelation"
                },
            )

            // Explicit user correction overrides inferred positive preference
            fakeUtc.addAndGet(5_000L)
            bsPipeline.submitCorrection(PreferenceCorrectionKind.DISLIKED_ANIME, animeKey)
            val ledger = bsPipeline.getEvidenceLedger()
            assertEquals(EvidenceDirection.NEGATIVE, ledger.animeSummaries[animeKey]?.netDirection)

            // Deletion clears BehaviourSense data while preserving public ContentSense profile
            ytieEngine.deleteAnimeData(animeKey, anime.id)
            assertTrue(bsRepo.getEvidencesForAnime(animeKey).isEmpty())
            assertNull(bsRepo.getProcessingState(animeKey))
            assertNotNull(csRepo.getAnimeProfile(animeKey))
        }

    @Test
    fun `benchmark BehaviourSense sequence reconstruction, baseline, incremental update, rebuild, and storage`() =
        runBlocking {
            val baseUtc = 1_750_000_000_000L
            val animeCount = 60
            repeat(animeCount) { idx ->
                val animeKey = "anilist:${8000 + idx}"
                val events = (0 until 10).map { j ->
                    YtieEventEnvelope(
                        eventId = "bench-ev-$idx-$j",
                        eventType =
                        if (j % 2 == 0) YtieEventType.DETAILS_VISIT_END else YtieEventType.SEARCH_RESULT_SELECTED,
                        occurredAtUtcMs = baseUtc + idx * 100_000L + j * 1_000L,
                        timezoneOffsetMinutes = 0,
                        timezoneId = "UTC",
                        elapsedRealtimeMs = j * 1_000L,
                        appSessionId = "bench-app-${j / 3}",
                        canonicalAnimeKey = animeKey,
                        localAnimeId = (8000 + idx).toLong(),
                        anilistId = 8000 + idx,
                        originScreen = YtieScreenContext.ANIME_DETAILS.name,
                        origin = EventOrigin.USER,
                        payload = if (j % 2 == 0) {
                            YtieEventPayload.DetailsVisit(
                                "visit_end",
                                "search",
                                dwellActiveMs = 15_000L,
                                convertedToPlayback = true,
                            )
                        } else {
                            YtieEventPayload.Search("result_selected", selectedRank = 0)
                        },
                    )
                }
                ytieRepo.recordEvents(events)
                ytieRepo.savePlaybackSessionAndUpdateTimeline(
                    PlaybackSessionRecord(
                        playbackSessionId = "bench-pb-$idx",
                        appSessionId = "bench-app-0",
                        canonicalAnimeKey = animeKey,
                        localAnimeId = (8000 + idx).toLong(),
                        anilistId = 8000 + idx,
                        episodeKey = "ep:$idx:1",
                        localEpisodeId = (idx * 10 + 1).toLong(),
                        sourceId = 17L,
                        editionKey = "ed:sub",
                        startedAtUtcMs = baseUtc + idx * 100_000L + 20_000L,
                        endedAtUtcMs = baseUtc + idx * 100_000L + 1_420_000L,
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
                        intervals = listOf(WatchedInterval(0L, 1_400_000L, 1, 1_400_000L, "ed:sub")),
                    ),
                )
                csRepo.saveHierarchicalContent(
                    HierarchicalAnimeContent(
                        anime = AnimeContentProfile(
                            canonicalAnimeKey = animeKey,
                            identity = CanonicalAnimeIdentity(animeKey, 8000 + idx),
                            preferredTitle = "Bench Show $idx",
                            genres = listOf("Action", "Drama"),
                            features = listOf(
                                ContentFeatureObservation(
                                    featureId = if (idx % 2 == 0) "theme.strategic_conflict" else "theme.survival",
                                    dimension = TaxonomyDimension.NARRATIVE_THEME,
                                    relevance = 0.85f,
                                    confidence = 0.90f,
                                    provenance = MetadataProvenance(
                                        "bench",
                                        MetadataOriginKind.PROVIDER_STRUCTURED,
                                        ExtractionMethod.STRUCTURED_TAG_MAP,
                                        lastRefreshedUtcMs = baseUtc,
                                        applicableLevel =
                                        ContentLevel.ANIME,
                                    ),
                                ),
                            ),
                            lastRefreshedUtcMs = baseUtc,
                        ),
                    ),
                )
            }

            val initialSize = tempDbFile.length()
            val fullRebuildMs = measureNanoTime {
                val report = bsPipeline.runIncrementalUpdate(forceRebuild = true)
                assertEquals(animeCount, report.updatedAnimeCount)
            } /
                1_000_000.0

            val noOpIncrementalMs = measureNanoTime {
                val report = bsPipeline.runIncrementalUpdate(forceRebuild = false)
                assertEquals(0, report.updatedAnimeCount)
                assertEquals(animeCount, report.skippedUnchangedCount)
            } /
                1_000_000.0

            // Single-anime incremental update latency
            fakeUtc.addAndGet(50_000L)
            ytieRepo.recordEvents(
                listOf(
                    YtieEventEnvelope(
                        eventId = "bench-single-inc",
                        eventType = YtieEventType.EXPLICIT_FEEDBACK_SET,
                        occurredAtUtcMs = fakeUtc.get(),
                        timezoneOffsetMinutes = 0,
                        timezoneId = "UTC",
                        elapsedRealtimeMs = 1_000L,
                        appSessionId = "bench-app-inc",
                        canonicalAnimeKey = "anilist:8000",
                        originScreen = YtieScreenContext.ANIME_DETAILS.name,
                        payload = YtieEventPayload.LibraryFeedback("anime_reaction", null, "LIKE"),
                    ),
                ),
            )
            val singleIncrementalMs = measureNanoTime {
                val report = bsPipeline.runIncrementalUpdate(forceRebuild = false)
                assertEquals(1, report.updatedAnimeCount)
                assertEquals(animeCount - 1, report.skippedUnchangedCount)
            } /
                1_000_000.0

            val ledgerReadMs = measureNanoTime {
                val ledger = bsPipeline.getEvidenceLedger()
                assertTrue(ledger.evidences.isNotEmpty())
            } /
                1_000_000.0

            val dbGrowthBytes = (tempDbFile.length() - initialSize).coerceAtLeast(0L)
            println(
                "BEHAVIOURSENSE_BENCHMARK: anime=$animeCount fullRebuildMs=${"%.2f".format(fullRebuildMs)} " +
                    "noOpIncrementalMs=${"%.2f".format(noOpIncrementalMs)} " +
                    "singleIncrementalMs=${"%.2f".format(singleIncrementalMs)} " +
                    "ledgerReadMs=${"%.2f".format(ledgerReadMs)} dbGrowthBytes=$dbGrowthBytes",
            )
            assertFalse(fullRebuildMs.isNaN())
            assertTrue(singleIncrementalMs < fullRebuildMs)
        }
}
