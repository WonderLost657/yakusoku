package eu.kanade.tachiyomi.data.ytie

import android.app.Application
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import dataanime.Animehistory
import dataanime.Animes
import dataanime.Episodes
import eu.kanade.tachiyomi.ui.home.HomeMediaItem
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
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
import tachiyomi.data.handlers.anime.AndroidAnimeDatabaseHandler
import tachiyomi.data.ytie.YtieEventRepositoryImpl
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.anime.model.withAnilistId
import tachiyomi.domain.items.episode.model.Episode
import tachiyomi.domain.ytie.model.EventOrigin
import tachiyomi.domain.ytie.model.EvidenceQuality
import tachiyomi.domain.ytie.model.PlaybackEdition
import tachiyomi.domain.ytie.model.SessionTerminationState
import tachiyomi.domain.ytie.model.TechnicalErrorCategory
import tachiyomi.domain.ytie.model.WatchLifecycleState
import tachiyomi.domain.ytie.model.YtieContentRef
import tachiyomi.domain.ytie.model.YtieEventType
import tachiyomi.domain.ytie.model.YtieExportDocument
import tachiyomi.domain.ytie.model.YtieScreenContext
import tachiyomi.domain.ytie.service.YtieFeatureExtractor
import tachiyomi.mi.data.AnimeDatabase
import java.io.File
import java.util.TimeZone
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

@ConscryptMode(ConscryptMode.Mode.OFF)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class YtieEngineAndStorageTest {

    private lateinit var tempDbFile: File
    private lateinit var driver: AndroidSqliteDriver
    private lateinit var database: AnimeDatabase
    private lateinit var handler: AndroidAnimeDatabaseHandler
    private lateinit var repository: YtieEventRepositoryImpl
    private lateinit var prefs: YtiePreferences
    private lateinit var engine: YtieBehaviouralEngine
    private val fakeUtc = AtomicLong(1_700_000_000_000L)
    private val fakeMono = AtomicLong(10_000L)
    private val fakeIncognito = AtomicBoolean(false)

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        tempDbFile = File(context.cacheDir, "ytie_test_${System.nanoTime()}.db")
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
        handler = AndroidAnimeDatabaseHandler(
            db = database,
            driver = driver,
        )
        repository = YtieEventRepositoryImpl(handler, YtieFeatureExtractor { fakeUtc.get() })
        prefs = YtiePreferences(InMemoryPreferenceStore())
        engine = createEngine()
    }

    @After
    fun tearDown() {
        driver.close()
        tempDbFile.delete()
    }

    private fun createEngine(): YtieBehaviouralEngine = YtieBehaviouralEngine(
        repository = repository,
        preferences = prefs,
        isIncognito = { fakeIncognito.get() },
        ioDispatcher = Dispatchers.IO,
        nowUtcMs = { fakeUtc.get() },
        elapsedMonoMs = { fakeMono.get() },
        timeZoneProvider = { TimeZone.getTimeZone("UTC") },
    )

    private fun sampleAnime(id: Long = 10L, anilistId: Int = 154274) = Anime.create().copy(
        id = id,
        source = 17L,
        url = "/anime/sample-$id",
        title = "Sample Anime $id",
        favorite = true,
        genre = listOf("Action", "Drama"),
    ).withAnilistId(anilistId)

    private fun sampleEpisode(id: Long = 100L, animeId: Long = 10L) = Episode.create().copy(
        id = id,
        animeId = animeId,
        url = "/ep/1",
        name = "Episode 1",
        episodeNumber = 1.0,
        lastSecondSeen = 0L,
        totalSeconds = 1_440_000L,
    )

    @Test
    fun `migration from 138 to 139 preserves existing tables and adds YTIE schema`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val migDbFile = File(context.cacheDir, "ytie_mig_${System.nanoTime()}.db")
        try {
            // Create a v138 database with a pre-existing anime row, then run migration 138 -> 139
            val migDriver = AndroidSqliteDriver(
                schema = AnimeDatabase.Schema,
                context = context,
                name = migDbFile.absolutePath,
                factory = FrameworkSQLiteOpenHelperFactory(),
                callback = object : AndroidSqliteDriver.Callback(AnimeDatabase.Schema) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        // Simulate pre-139 minimal tables without YTIE tables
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
                                "season_source_order, background_last_modified) VALUES (42, 17, '/anime/legacy', " +
                                "'Legacy Show', 1, 1, 1, 0, 0, 0, 1690000000000, 0, 1.0, 0, 0)",
                        )
                    }
                },
            )
            migDriver.executeQuery(null, "SELECT 1", { app.cash.sqldelight.db.QueryResult.Unit }, 0)
            AnimeDatabase.Schema.migrate(migDriver, 139, AnimeDatabase.Schema.version)

            // Existing data preserved
            val cursor = migDriver.executeQuery(null, "SELECT title, favorite FROM animes WHERE _id = 42", { c ->
                app.cash.sqldelight.db.QueryResult.Value(
                    if (c.next().value) c.getString(0) to c.getLong(1) else null,
                )
            }, 0)
            assertEquals("Legacy Show" to 1L, cursor.value)

            // YTIE tables created (including M4.5 schema 148 ytie_reading and ytie_local_choice)
            val ytieTables = mutableSetOf<String>()
            migDriver.executeQuery(
                null,
                "SELECT name FROM sqlite_master WHERE type='table' AND name LIKE 'ytie_%'",
                { c ->
                    while (c.next().value) {
                        ytieTables += c.getString(0)!!
                    }
                    app.cash.sqldelight.db.QueryResult.Unit
                },
                0,
            )
            assertEquals(
                setOf(
                    "ytie_app_sessions",
                    "ytie_events",
                    "ytie_playback_sessions",
                    "ytie_episode_timelines",
                    "ytie_anime_aggregates",
                    "ytie_sync_deletions",
                    "ytie_reading",
                    "ytie_local_choice",
                ),
                ytieTables,
            )
            migDriver.execute(
                null,
                "INSERT INTO ytie_reading(event_key, observed, work, payload) VALUES ('mig-k', 1700000001000, " +
                    "'manga:7:1', '{}')",
                0,
            )
            migDriver.close()

            // Reopen DB and verify legacy anime + migrated schema 148 rows persist with integrity ok
            val reopened = AndroidSqliteDriver(
                schema = AnimeDatabase.Schema,
                context = context,
                name = migDbFile.absolutePath,
                factory = FrameworkSQLiteOpenHelperFactory(),
            )
            try {
                val integrity = reopened.executeQuery(
                    null,
                    "PRAGMA integrity_check",
                    { c -> app.cash.sqldelight.db.QueryResult.Value(if (c.next().value) c.getString(0) else null) },
                    0,
                ).value
                assertEquals("ok", integrity)
                val persistedReading = reopened.executeQuery(
                    null,
                    "SELECT work FROM ytie_reading WHERE event_key = 'mig-k'",
                    { c -> app.cash.sqldelight.db.QueryResult.Value(if (c.next().value) c.getString(0) else null) },
                    0,
                ).value
                assertEquals("manga:7:1", persistedReading)
            } finally {
                reopened.close()
            }
        } finally {
            migDbFile.delete()
        }
    }

    @Test
    fun `legacy data import marks imported provenance and never fabricates missing timestamps`() = runBlocking {
        database.animesQueries.insert(
            source = 17L,
            url = "/anime/old",
            artist = null,
            author = null,
            description = null,
            genre = listOf("Sci-Fi"),
            title = "Legacy Imported",
            status = 2L,
            thumbnailUrl = null,
            favorite = true,
            lastUpdate = 0L,
            nextUpdate = 0L,
            initialized = true,
            viewerFlags = 0L,
            episodeFlags = 0L,
            coverLastModified = 0L,
            dateAdded = 0L, // Unknown! Must NOT fabricate current time
            updateStrategy = eu.kanade.tachiyomi.animesource.model.AnimeUpdateStrategy.ALWAYS_UPDATE,
            calculateInterval = 0L,
            version = 1L,
            fetchType = eu.kanade.tachiyomi.animesource.model.FetchType.Episodes,
            parentId = null,
            seasonFlags = 0L,
            seasonNumber = 1.0,
            seasonSourceOrder = 0L,
            backgroundUrl = null,
            backgroundLastModified = 0L,
            memo = kotlinx.serialization.json.JsonObject(emptyMap()),
        )
        val anime = database.animesQueries.getAllAnime().executeAsList().single()
        database.episodesQueries.insert(
            animeId = anime._id,
            url = "/ep/legacy1",
            name = "Ep 1",
            scanlator = null,
            seen = true,
            bookmark = false,
            lastSecondSeen = 1_200_000L,
            totalSeconds = 1_440_000L,
            episodeNumber = 1.0,
            sourceOrder = 0L,
            dateFetch = 0L,
            dateUpload = 0L,
            version = 1L,
            summary = null,
            previewUrl = null,
            fillermark = false,
            memo = kotlinx.serialization.json.JsonObject(emptyMap()),
        )

        val importedCount = engine.importLegacyIfNeeded()
        assertTrue(importedCount > 0)

        val animeKey = YtieContentRef.animeKey(null, anime.source, anime.url, anime._id)!!
        val events = repository.getEventsForAnime(animeKey)
        assertTrue(events.all { it.origin == EventOrigin.IMPORTED && it.isImported })
        // Unknown date_added -> occurredAtUtcMs remains 0L, not fabricated to fakeUtc
        assertEquals(0L, events.first().occurredAtUtcMs)

        val features = repository.getAnimeFeatures(animeKey)!!
        assertTrue(features.hasLegacyImportedObservations)
        assertEquals(EvidenceQuality.LEGACY_IMPORTED, features.evidenceQuality)
        assertEquals(1, features.episodesCompleted)
        // Must not fabricate active viewing duration for legacy rows without interval logs
        assertEquals(0L, features.totalActiveViewingMs)
    }

    @Test
    fun `application session foreground, background, PiP, and unclean process death recovery`() = runBlocking {
        engine.onAppStartOrForeground(YtieScreenContext.HOME).join()
        val firstSessionId = engine.currentAppSessionId()
        fakeMono.addAndGet(30_000L)
        fakeUtc.addAndGet(30_000L)
        engine.onScreenTransition(YtieScreenContext.SEARCH, "tab_navigation")
        engine.flush()

        // Simulate abrupt process death without calling onAppBackground()
        val restartedEngine = createEngine()
        fakeUtc.addAndGet(5_000L)
        fakeMono.addAndGet(5_000L)
        restartedEngine.onAppStartOrForeground(YtieScreenContext.HOME).join()
        restartedEngine.flush()

        val oldSession = repository.getAppSession(firstSessionId)!!
        assertEquals(SessionTerminationState.UNCLEAN_OR_PROCESS_DEATH, oldSession.terminationState)
        // Must NEVER fabricate endedAtUtcMs for an unobserved crash/process death!
        assertNull(oldSession.endedAtUtcMs)

        val interrupted = repository.getEventsByType(YtieEventType.APP_INTERRUPTED)
        assertEquals(1, interrupted.size)
    }

    @Test
    fun `recording disabled and incognito suppress all event persistence`() = runBlocking {
        prefs.enabled().set(false)
        val anime = sampleAnime()
        val visitId = engine.startDetailsVisit(anime, "home")
        fakeMono.addAndGet(15_000L)
        engine.endDetailsVisit(visitId)
        engine.flush()
        assertEquals(0L, repository.getStorageStats().eventCount)

        prefs.enabled().set(true)
        fakeIncognito.set(true)
        val visitId2 = engine.startDetailsVisit(anime, "home")
        engine.endDetailsVisit(visitId2)
        engine.flush()
        assertEquals(0L, repository.getStorageStats().eventCount)
    }

    @Test
    fun `details visit dwell excludes background time and tracks revisits and conversion`() = runBlocking {
        engine.onAppStartOrForeground(YtieScreenContext.HOME)
        val anime = sampleAnime()
        val v1 = engine.startDetailsVisit(anime, "search")
        fakeMono.addAndGet(10_000L)
        fakeUtc.addAndGet(10_000L)
        // App backgrounds for 60s -> must NOT count towards active dwell!
        engine.onAppBackground()
        fakeMono.addAndGet(60_000L)
        fakeUtc.addAndGet(60_000L)
        engine.onAppStartOrForeground(YtieScreenContext.ANIME_DETAILS)
        fakeMono.addAndGet(5_000L)
        fakeUtc.addAndGet(5_000L)
        engine.markDetailsSynopsisToggled(v1, anime, true)
        engine.endDetailsVisit(v1)

        // Second visit converts to playback
        fakeUtc.addAndGet(20_000L)
        fakeMono.addAndGet(20_000L)
        val v2 = engine.startDetailsVisit(anime, "home")
        fakeMono.addAndGet(4_000L)
        fakeUtc.addAndGet(4_000L)
        engine.markDetailsPlaybackConverted(v2, anime)
        engine.endDetailsVisit(v2)
        engine.flush()

        val animeKey = engine.contentRefForAnime(anime).canonicalAnimeKey!!
        val features = repository.getAnimeFeatures(animeKey)!!
        assertEquals(2, features.detailsVisitCount)
        // 10s + 5s + 4s = 19s (NOT 79s!)
        assertEquals(19_000L, features.activeDetailsDwellMs)
        assertEquals(1, features.visitsWithoutPlayback)
        assertEquals(0.5f, features.detailsToPlaybackConversionRate, 0.01f)
    }

    @Test
    fun `search intelligence respects query text privacy default and tracks abandonment vs selection`() = runBlocking {
        val item = HomeMediaItem(
            id = "anilist_154274",
            title = "Frieren",
            coverUrl = null,
            bannerUrl = null,
            description = null,
            score = "91%",
            format = "TV",
            year = "2023",
            status = "Completed",
            anilistId = 154274,
        )
        val s1 = engine.startSearchSession()
        engine.recordSearchSubmitted(s1, "Frieren", listOf("type:TV"), "relevance", 10)
        engine.recordSearchResultSelected(s1, item, rank = 0)
        engine.endSearchSession(s1)

        val s2 = engine.startSearchSession()
        engine.recordSearchSubmitted(s2, "Unknown Query", emptyList(), "relevance", 0)
        engine.endSearchSession(s2)
        engine.flush()

        val submitted = repository.getEventsByType(YtieEventType.SEARCH_SUBMITTED)
        assertEquals(2, submitted.size)
        // Privacy default: storeSearchQueryText == false -> no raw query stored!
        assertTrue(
            submitted.all {
                (it.payload as tachiyomi.domain.ytie.model.YtieEventPayload.Search)
                    .queryStored == null
            },
        )

        val abandoned = repository.getEventsByType(YtieEventType.SEARCH_ABANDONED)
        assertEquals(1, abandoned.size)

        val selected = repository.getEventsByType(YtieEventType.SEARCH_RESULT_SELECTED)
        assertEquals(1, selected.size)
        assertEquals("anilist:154274", selected.single().canonicalAnimeKey)
    }

    @Test
    fun `recommendation impressions deduplicate recompositions and attribute selections`() = runBlocking {
        val item = HomeMediaItem("anilist_777", "Test Rec", null, null, null, null, "TV", "2025", null, anilistId = 777)
        val reqId = engine.recordRecommendationListGenerated(isPersonalized = true, itemCount = 1)
        // Simulate recomposition firing impression 3 times for same item in same request
        repeat(3) {
            engine.recordRecommendationImpression(reqId, item, positionIndex = 0)
        }
        engine.recordRecommendationSelected(reqId, item, positionIndex = 0)
        engine.flush()

        val features = repository.getAnimeFeatures("anilist:777")!!
        assertEquals(1, features.recommendationImpressions)
        assertEquals(1, features.recommendationSelections)
    }

    @Test
    @Suppress("ktlint:standard:max-line-length")
    fun `end-to-end playback lifecycle persists session, timeline, edition separation, retention, export and deletion`() = runBlocking {
        val anime = sampleAnime()
        val ep = sampleEpisode()
        val pb1 = engine.startPlaybackSession(anime, ep, sourceId = 17L)
        engine.onStreamResolutionStarted(pb1)
        engine.onStreamResolutionSucceeded(pb1, variantCount = 2)
        val subEdition = PlaybackEdition(17L, "Mega", "1080p", 1080, "JapaneseSub")
        engine.onStreamSelected(pb1, subEdition)
        engine.onMediaLoaded(pb1, durationMs = 1_440_000L)
        engine.onPlaybackStarted(pb1, positionMs = 0L, speed = 1.0f, durationMs = 1_440_000L)
        fakeMono.addAndGet(120_000L)
        fakeUtc.addAndGet(120_000L)
        engine.onPositionCheckpoint(pb1, positionMs = 120_000L)
        engine.onPlaybackSeek(pb1, fromMs = 120_000L, toMs = 210_000L)
        fakeMono.addAndGet(180_000L)
        fakeUtc.addAndGet(180_000L)
        engine.onPositionCheckpoint(pb1, positionMs = 390_000L)
        engine.onEpisodeCompleted(pb1, positionMs = 1_300_000L, durationMs = 1_440_000L)
        engine.endPlaybackSession(pb1, positionMs = 1_300_000L, completionStateOverride = "COMPLETED")
        kotlinx.coroutines.delay(150)
        engine.flush()

        val animeKey = engine.contentRefForAnime(anime).canonicalAnimeKey!!
        val epKey = engine.contentRefForEpisode(anime, ep).episodeKey!!
        val epFeatures = repository.getEpisodeFeatures(epKey)!!
        assertTrue(epFeatures.completed)
        assertEquals(1, epFeatures.playbackSessionCount)
        assertTrue(epFeatures.uniqueCoverageMs > 0L)

        // Portable export round-trip
        val exportDoc = repository.buildExportDocument(prefs.deviceId())
        val encoded = Json { encodeDefaults = true }.encodeToString(exportDoc)
        val decoded = Json { ignoreUnknownKeys = true }.decodeFromString<YtieExportDocument>(encoded)
        assertEquals(exportDoc.events.size, decoded.events.size)
        assertFalse(encoded.contains("http://"))
        assertFalse(encoded.contains("https://"))

        // Retention prune removes old raw events while keeping timelines & aggregates!
        val deletedRaw = repository.pruneRawEventsOlderThan(fakeUtc.get() + 1_000_000L)
        assertTrue(deletedRaw > 0L)
        assertEquals(0L, repository.getStorageStats().eventCount)
        assertEquals(1L, repository.getStorageStats().episodeTimelineCount)
        assertNotNull(repository.getAnimeAggregate(animeKey))

        // Selective deletion removes all data for that anime cleanly
        repository.deleteBehaviouralDataForAnime(animeKey, anime.id)
        assertNull(repository.getAnimeAggregate(animeKey))
        assertEquals(0L, repository.getStorageStats().episodeTimelineCount)
        assertEquals(0L, repository.getStorageStats().playbackSessionCount)

        // Sync deletion tombstone exists
        val tombstones = driver.executeQuery(
            null,
            "SELECT count(*) FROM ytie_sync_deletions WHERE target_key = '$animeKey'",
            { c -> app.cash.sqldelight.db.QueryResult.Value(if (c.next().value) c.getLong(0) else 0L) },
            0,
        ).value
        assertEquals(1L, tombstones)
    }

    @Test
    fun `critical transitions survive standard channel saturation and bursts without silent loss`() = runBlocking {
        engine.onAppStartOrForeground(YtieScreenContext.HOME)
        val anime = sampleAnime()
        val ep = sampleEpisode()
        val pbId = engine.startPlaybackSession(anime, ep, sourceId = 17L)
        engine.onPlaybackStarted(pbId, positionMs = 0L, speed = 1.0f, durationMs = 1_440_000L)

        // Saturate standard channel with > 900 distinct recommendation impressions (> 512 capacity)
        val reqId = engine.recordRecommendationListGenerated(isPersonalized = true, itemCount = 900)
        repeat(900) { idx ->
            val item = HomeMediaItem(
                id = "anilist_${50_000 + idx}",
                title = "Burst Show $idx",
                coverUrl = null,
                bannerUrl = null,
                description = null,
                score = "80%",
                format = "TV",
                year = "2025",
                status = "Finished",
                anilistId = 50_000 + idx,
            )
            engine.recordRecommendationImpression(reqId, item, positionIndex = idx)
        }

        // Interleave critical playback transitions during saturation
        fakeMono.addAndGet(30_000L)
        fakeUtc.addAndGet(30_000L)
        engine.onPlaybackPaused(pbId, positionMs = 30_000L, reason = "user")
        fakeMono.addAndGet(5_000L)
        fakeUtc.addAndGet(5_000L)
        engine.onPlaybackResumed(pbId, positionMs = 30_000L)
        engine.onPlaybackSeek(pbId, fromMs = 30_000L, toMs = 90_000L)
        engine.onBufferingChanged(pbId, buffering = true, positionMs = 90_000L)
        fakeMono.addAndGet(2_000L)
        fakeUtc.addAndGet(2_000L)
        engine.onBufferingChanged(pbId, buffering = false, positionMs = 90_000L)
        engine.onEpisodeCompleted(pbId, positionMs = 1_320_000L, durationMs = 1_440_000L)
        engine.recordExplicitFeedback(
            canonicalAnimeKey = engine.contentRefForAnime(anime).canonicalAnimeKey,
            anilistId = 154274,
            sourceId = 17L,
            episodeKey = null,
            previousReaction = null,
            newReaction = "LIKE",
        )
        engine.endPlaybackSession(pbId, positionMs = 1_320_000L, completionStateOverride = "COMPLETED")
        engine.onAppBackground()
        kotlinx.coroutines.delay(150)
        engine.flush()

        val metrics = engine.getReliabilityMetrics()
        assertEquals(0L, metrics.droppedCriticalEvents)

        val animeKey = engine.contentRefForAnime(anime).canonicalAnimeKey!!
        val animeEvents = repository.getEventsForAnime(animeKey).map { it.eventType }.toSet()
        assertTrue(YtieEventType.PLAYBACK_STARTED in animeEvents)
        assertTrue(YtieEventType.PLAYBACK_PAUSED in animeEvents)
        assertTrue(YtieEventType.PLAYBACK_RESUMED in animeEvents)
        assertTrue(YtieEventType.PLAYBACK_SEEK in animeEvents)
        assertTrue(YtieEventType.PLAYBACK_BUFFERING_START in animeEvents)
        assertTrue(YtieEventType.PLAYBACK_BUFFERING_END in animeEvents)
        assertTrue(YtieEventType.EPISODE_COMPLETED in animeEvents)
        assertTrue(YtieEventType.EXPLICIT_FEEDBACK_SET in animeEvents)
        assertTrue(YtieEventType.PLAYBACK_EXITED in animeEvents)
    }

    @Test
    fun `persistence failures are measured and critical events recover on retry`() = runBlocking {
        var shouldFail = true
        val flakyRepo = object : tachiyomi.domain.ytie.repository.YtieEventRepository by repository {
            override suspend fun recordEvents(events: List<tachiyomi.domain.ytie.model.YtieEventEnvelope>): Int {
                if (shouldFail) throw java.io.IOException("Simulated SQLite write failure")
                return repository.recordEvents(events)
            }
        }
        val flakyEngine = YtieBehaviouralEngine(
            repository = flakyRepo,
            preferences = prefs,
            isIncognito = { false },
            ioDispatcher = Dispatchers.IO,
            nowUtcMs = { fakeUtc.get() },
            elapsedMonoMs = { fakeMono.get() },
            timeZoneProvider = { TimeZone.getTimeZone("UTC") },
        )

        val anime = sampleAnime(id = 88L, anilistId = 8801)
        val ep = sampleEpisode(id = 880L, animeId = 88L)
        val pbId = flakyEngine.startPlaybackSession(anime, ep, sourceId = 17L)
        flakyEngine.onPlaybackStarted(pbId, positionMs = 0L, durationMs = 1_440_000L)
        flakyEngine.flush()

        val failedMetrics = flakyEngine.getReliabilityMetrics()
        assertTrue(failedMetrics.persistenceFailures >= 1L)
        assertNotNull(failedMetrics.lastPersistenceError)
        assertTrue(failedMetrics.pendingCriticalEvents >= 2)

        // Recover DB availability and flush again -> critical events must be persisted
        shouldFail = false
        flakyEngine.flush()
        val recoveredMetrics = flakyEngine.getReliabilityMetrics()
        assertEquals(0, recoveredMetrics.pendingCriticalEvents)
        val events = repository.getEventsForAnime("anilist:8801")
        assertTrue(events.any { it.eventType == YtieEventType.PLAYBACK_STARTED })
    }

    @Test
    fun `unclean process death during playback marks session and timeline incomplete without inventing intervals`() =
        runBlocking {
            engine.onAppStartOrForeground(YtieScreenContext.HOME).join()
            val anime = sampleAnime(id = 77L, anilistId = 7701)
            val ep = sampleEpisode(id = 770L, animeId = 77L)
            val pbId = engine.startPlaybackSession(anime, ep, sourceId = 17L)
            engine.onPlaybackStarted(pbId, positionMs = 0L, durationMs = 1_440_000L)
            // Advance past checkpoint interval so an IN_PROGRESS snapshot is written
            fakeMono.addAndGet(20_000L)
            fakeUtc.addAndGet(20_000L)
            engine.onPositionCheckpoint(pbId, positionMs = 20_000L, durationMs = 1_440_000L)
            engine.flush()

            val epKey = engine.contentRefForEpisode(anime, ep).episodeKey!!
            val beforeRestart = repository.getPlaybackSessionsForEpisode(epKey).single()
            assertEquals("IN_PROGRESS", beforeRestart.completionState)
            assertNull(beforeRestart.endedAtUtcMs)

            // Process dies without endPlaybackSession(); new engine starts
            fakeUtc.addAndGet(60_000L)
            fakeMono.addAndGet(60_000L)
            val restarted = createEngine()
            restarted.onAppStartOrForeground(YtieScreenContext.HOME).join()
            restarted.flush()

            val afterRestart = repository.getPlaybackSessionsForEpisode(epKey).single()
            assertEquals("INTERRUPTED", afterRestart.completionState)
            assertEquals("process_death", afterRestart.interruptionReason)
            assertTrue(afterRestart.isIncomplete)
            assertNull(afterRestart.endedAtUtcMs)
            // Watched interval remains strictly the observed 20s, never invented to 80s
            assertEquals(20_000L, afterRestart.intervals.sumOf { it.mediaDurationMs })

            val timeline = repository.getTimelinesForEpisode(epKey).single()
            assertTrue(timeline.isIncomplete)
            assertEquals("process_death", timeline.incompleteReason)
            val epFeatures = repository.getEpisodeFeatures(epKey)!!
            assertTrue(epFeatures.hasIncompleteTimeline)
            assertEquals(EvidenceQuality.CONFOUNDED_TECHNICAL, epFeatures.evidenceQuality)
        }

    @Test
    fun `queued IO cannot persist an old batch after recording is re-enabled`() = runBlocking {
        val tasks = ArrayDeque<Runnable>()
        val dispatcher = object : CoroutineDispatcher() {
            override fun dispatch(context: kotlin.coroutines.CoroutineContext, block: Runnable) {
                tasks.addLast(block)
            }
        }
        val delayed = YtieBehaviouralEngine(repository, prefs, ioDispatcher = dispatcher)
        delayed.startDetailsVisit(sampleAnime(), "home")
        val flush = launch(start = CoroutineStart.UNDISPATCHED) { delayed.flush() }
        // Leave the background loop queued. The explicit flush has drained its batch.
        assertEquals(2, tasks.size)
        prefs.enabled().set(false)
        delayed.onRecordingToggled(false)
        prefs.enabled().set(true)
        delayed.onRecordingToggled(true)
        tasks.removeLast().run()
        flush.join()
        assertEquals(0L, repository.getStorageStats().eventCount)
    }

    @Test
    fun `disabling recording and clearing data discard pending events and prevent post-delete writes`() = runBlocking {
        // Part 1: Pending queued events are discarded immediately when recording is disabled
        val failWrite = AtomicBoolean(true)
        val gatedRepo = object : tachiyomi.domain.ytie.repository.YtieEventRepository by repository {
            override suspend fun recordEvents(events: List<tachiyomi.domain.ytie.model.YtieEventEnvelope>): Int {
                if (failWrite.get()) throw java.io.IOException("Simulated temporary lock")
                return repository.recordEvents(events)
            }
        }
        val gatedEngine = YtieBehaviouralEngine(
            repository = gatedRepo,
            preferences = prefs,
            isIncognito = { false },
            ioDispatcher = Dispatchers.IO,
            nowUtcMs = { fakeUtc.get() },
            elapsedMonoMs = { fakeMono.get() },
            timeZoneProvider = { TimeZone.getTimeZone("UTC") },
        )

        val anime = sampleAnime(id = 55L, anilistId = 5501)
        val visitId = gatedEngine.startDetailsVisit(anime, "home")
        gatedEngine.markDetailsSynopsisToggled(visitId, anime, true)
        gatedEngine.flush()
        assertTrue(gatedEngine.getReliabilityMetrics().pendingCriticalEvents >= 1)

        // Disable recording -> pending queued events discarded & post-disable events suppressed
        prefs.enabled().set(false)
        gatedEngine.onRecordingToggled(false)
        assertEquals(0, gatedEngine.getReliabilityMetrics().pendingCriticalEvents)
        failWrite.set(false)
        gatedEngine.endDetailsVisit(visitId)
        gatedEngine.flush()
        assertEquals(0L, repository.getStorageStats().eventCount)

        // Part 2: Re-enable, record, then clearAllData() -> no lingering writes remain
        prefs.enabled().set(true)
        engine.onRecordingToggled(true)
        val v2 = engine.startDetailsVisit(anime, "search")
        fakeMono.addAndGet(5_000L)
        engine.endDetailsVisit(v2)
        engine.clearAllData()
        engine.flush()
        assertEquals(0L, repository.getStorageStats().eventCount)
        assertEquals(0L, repository.getStorageStats().animeAggregateCount)
    }

    @Test
    fun batchRollbackRetryAndStorageSnapshots() = runBlocking {
        val events = List(201) { i ->
            tachiyomi.domain.ytie.model.YtieEventEnvelope(
                eventId = "batch-$i",
                eventType = YtieEventType.DETAILS_VISIT_END,
                occurredAtUtcMs = 1000L - i,
                timezoneOffsetMinutes = 0,
                timezoneId = "UTC",
                elapsedRealtimeMs = 1000L,
                appSessionId = "batch",
                canonicalAnimeKey = "anilist:$i",
                originScreen = YtieScreenContext.ANIME_DETAILS.name,
                payload = tachiyomi.domain.ytie.model.YtieEventPayload.DetailsVisit(
                    action = "visit_end",
                    navigationOrigin = "search",
                    dwellActiveMs = 1000L,
                    convertedToPlayback = false,
                ),
            )
        }
        driver.execute(
            null,
            """
            CREATE TRIGGER fail_last BEFORE INSERT ON ytie_anime_aggregates
            WHEN NEW.canonical_anime_key = 'anilist:200'
            BEGIN SELECT RAISE(ABORT, 'last aggregate'); END
            """.trimIndent(),
            0,
        )
        assertTrue(runCatching { repository.recordEvents(events) }.isFailure)
        assertEquals(0L, repository.getStorageStats().eventCount)
        assertEquals(0L, repository.getStorageStats().animeAggregateCount)
        driver.execute(null, "DROP TRIGGER fail_last", 0)

        val snapshots = mutableListOf<Long>()
        withTimeout(30_000) {
            repository.subscribeStorageStats().take(3).collect { stats ->
                snapshots.add(stats.eventCount)
                when (snapshots.size) {
                    1 -> assertEquals(201, repository.recordEvents(events))
                    2 -> {
                        assertEquals(201L, stats.animeAggregateCount)
                        assertEquals(800L, stats.oldestEventUtcMs)
                        assertEquals(1000L, stats.newestEventUtcMs)
                        assertEquals(0, repository.recordEvents(events.reversed()))
                        assertEquals(
                            201,
                            repository.recordEvents(events.map { it.copy(eventId = "again-${it.eventId}") }),
                        )
                    }
                    3 -> assertEquals(repository.getStorageStats(), stats)
                }
            }
        }
        assertEquals(listOf(0L, 201L, 402L), snapshots)
        assertEquals(2000L, repository.getAnimeAggregate("anilist:200")!!.detailsDwellMs)
    }

    @Test
    fun `idempotent event insertion does not inflate aggregates and retry preserves critical order`() = runBlocking {
        val anime = sampleAnime(id = 61L, anilistId = 6101)
        val ep = sampleEpisode(id = 610L, animeId = 61L)
        val animeKey = engine.contentRefForAnime(anime).canonicalAnimeKey!!
        val baseEvent = tachiyomi.domain.ytie.model.YtieEventEnvelope(
            eventId = "fixed-idemp-1",
            eventType = YtieEventType.DETAILS_VISIT_END,
            occurredAtUtcMs = fakeUtc.get(),
            timezoneOffsetMinutes = 0,
            timezoneId = "UTC",
            elapsedRealtimeMs = 1_000L,
            appSessionId = "app-idemp",
            canonicalAnimeKey = animeKey,
            localAnimeId = anime.id,
            anilistId = 6101,
            originScreen = YtieScreenContext.ANIME_DETAILS.name,
            origin = EventOrigin.USER,
            payload = tachiyomi.domain.ytie.model.YtieEventPayload.DetailsVisit(
                action = "visit_end",
                navigationOrigin = "search",
                dwellActiveMs = 12_000L,
                convertedToPlayback = false,
            ),
        )
        assertEquals(1, repository.recordEvents(listOf(baseEvent)))
        assertEquals(0, repository.recordEvents(listOf(baseEvent)))
        val agg = repository.getAnimeAggregate(animeKey)!!
        assertEquals(12_000L, agg.detailsDwellMs)
        assertEquals(1, agg.detailsVisitsWithoutPlayback)

        // Retry ordering after failure: critical events C1, C2 fail then retry ahead of newer C3
        val failGate = AtomicBoolean(true)
        val flakyRepo = object : tachiyomi.domain.ytie.repository.YtieEventRepository by repository {
            override suspend fun recordEvents(events: List<tachiyomi.domain.ytie.model.YtieEventEnvelope>): Int {
                if (failGate.get()) throw java.io.IOException("Simulated transient failure")
                return repository.recordEvents(events)
            }
        }
        val retryEngine = YtieBehaviouralEngine(
            repository = flakyRepo,
            preferences = prefs,
            isIncognito = { false },
            ioDispatcher = Dispatchers.IO,
            nowUtcMs = { fakeUtc.get() },
            elapsedMonoMs = { fakeMono.get() },
            timeZoneProvider = { TimeZone.getTimeZone("UTC") },
        )
        val pb = retryEngine.startPlaybackSession(anime, ep, sourceId = 17L)
        fakeUtc.addAndGet(1_000L)
        fakeMono.addAndGet(1_000L)
        retryEngine.onPlaybackStarted(pb, positionMs = 0L, durationMs = 1_440_000L)
        retryEngine.flush()
        assertTrue(retryEngine.getReliabilityMetrics().persistenceFailures >= 1L)

        // Enqueue C3 while C1, C2 are restored at the front
        fakeUtc.addAndGet(1_000L)
        fakeMono.addAndGet(1_000L)
        retryEngine.onPlaybackPaused(pb, positionMs = 1_000L)
        failGate.set(false)
        retryEngine.flush()

        val persisted = repository.getEventsForAnime(animeKey).filter { it.playbackSessionId == pb }
        assertEquals(
            listOf(
                YtieEventType.PLAYBACK_REQUESTED,
                YtieEventType.PLAYBACK_STARTED,
                YtieEventType.PLAYBACK_PAUSED,
            ),
            persisted.map { it.eventType },
        )
    }

    @Test
    fun `coalesced checkpoints do not double count and selective delete removes pending events`() = runBlocking {
        val target = sampleAnime(id = 91L, anilistId = 9101)
        val other = sampleAnime(id = 92L, anilistId = 9202)
        val targetEp = sampleEpisode(id = 910L, animeId = 91L)
        val otherEp = sampleEpisode(id = 920L, animeId = 92L)

        val pbTarget = engine.startPlaybackSession(target, targetEp, sourceId = 17L)
        engine.onPlaybackStarted(pbTarget, positionMs = 0L, durationMs = 1_440_000L)
        fakeMono.addAndGet(20_000L)
        fakeUtc.addAndGet(20_000L)
        engine.onPositionCheckpoint(pbTarget, positionMs = 20_000L)
        engine.flush()

        fakeMono.addAndGet(20_000L)
        fakeUtc.addAndGet(20_000L)
        engine.onPositionCheckpoint(pbTarget, positionMs = 40_000L)
        engine.endPlaybackSession(pbTarget, positionMs = 40_000L)
        engine.flush()

        val targetEpKey = engine.contentRefForEpisode(target, targetEp).episodeKey!!
        val tl = repository.getTimelinesForEpisode(targetEpKey).single()
        assertEquals(40_000L, tl.activeWatchMs)
        assertEquals(1, tl.sessionCount)

        // Pending events & checkpoints for target + other; delete only target while pending
        val pbOther = engine.startPlaybackSession(other, otherEp, sourceId = 17L)
        engine.onPlaybackStarted(pbOther, positionMs = 0L, durationMs = 1_440_000L)
        engine.endPlaybackSession(pbOther, positionMs = 10_000L)
        val vTarget = engine.startDetailsVisit(target, "search")
        engine.endDetailsVisit(vTarget)

        val targetKey = engine.contentRefForAnime(target).canonicalAnimeKey!!
        val otherKey = engine.contentRefForAnime(other).canonicalAnimeKey!!
        engine.deleteAnimeData(targetKey, target.id)
        engine.flush()

        assertTrue(repository.getEventsForAnime(targetKey).isEmpty())
        assertNull(repository.getAnimeAggregate(targetKey))
        assertTrue(repository.getEventsForAnime(otherKey).isNotEmpty())
    }

    @Test
    fun `deleting one playback session rebuilds timeline and aggregate without touching others`() = runBlocking {
        val anime = sampleAnime(id = 95L, anilistId = 9505)
        val ep = sampleEpisode(id = 950L, animeId = 95L)
        val animeKey = engine.contentRefForAnime(anime).canonicalAnimeKey!!
        val epKey = engine.contentRefForEpisode(anime, ep).episodeKey!!

        val pb1 = engine.startPlaybackSession(anime, ep, sourceId = 17L)
        engine.onPlaybackStarted(pb1, positionMs = 0L, durationMs = 1_440_000L)
        fakeMono.addAndGet(30_000L)
        fakeUtc.addAndGet(30_000L)
        engine.onPositionCheckpoint(pb1, positionMs = 30_000L)
        engine.endPlaybackSession(pb1, positionMs = 30_000L)
        engine.flush()

        val pb2 = engine.startPlaybackSession(anime, ep, sourceId = 17L)
        engine.onPlaybackStarted(pb2, positionMs = 0L, durationMs = 1_440_000L)
        fakeMono.addAndGet(10_000L)
        fakeUtc.addAndGet(10_000L)
        engine.onPositionCheckpoint(pb2, positionMs = 10_000L)
        engine.endPlaybackSession(pb2, positionMs = 10_000L)
        engine.flush()

        val analytics = database.viewing_intelligenceQueries
        val all = analytics.overview(Long.MAX_VALUE, 0).executeAsOne()
        assertEquals(2L, all.sessions)
        assertEquals(1L, all.episodes_watched)
        assertEquals(40_000L, all.active_ms)
        val beforeFirstSessionEnds = analytics.overview(fakeUtc.get() - 15_000L, 0).executeAsOne()
        assertEquals(1L, beforeFirstSessionEnds.sessions)
        assertNull(beforeFirstSessionEnds.active_ms)

        assertEquals(2, repository.getTimelinesForEpisode(epKey).single().sessionCount)
        assertEquals(2, repository.getAnimeAggregate(animeKey)!!.playbackSessionCount)
        assertEquals(2, repository.getStorageStats().playbackSessionCount)

        engine.deletePlaybackSession(animeKey, pb1)
        engine.flush()

        val timeline = repository.getTimelinesForEpisode(epKey).single()
        assertEquals(1L, analytics.overview(Long.MAX_VALUE, 0).executeAsOne().sessions)
        assertEquals(10_000L, analytics.overview(Long.MAX_VALUE, 0).executeAsOne().active_ms)
        assertEquals(1, timeline.sessionCount)
        assertEquals(10_000L, timeline.activeWatchMs)
        assertEquals(1, repository.getAnimeAggregate(animeKey)!!.playbackSessionCount)
        assertEquals(1, repository.getStorageStats().playbackSessionCount)
        assertTrue(repository.getEventsForAnime(animeKey).none { it.playbackSessionId == pb1 })
        assertTrue(repository.getEventsForAnime(animeKey).any { it.playbackSessionId == pb2 })
    }

    @Test
    fun `successful source usage stats count distinct loaded sessions and ignore failures and duplicates`() =
        runBlocking {
            val anime = sampleAnime(id = 96L, anilistId = 9606)
            val ep = sampleEpisode(id = 960L, animeId = 96L)

            // Negative MD5-derived sourceId (2 distinct sessions), with duplicate onMediaLoaded callback in session 1
            val srcA = -48271940123L
            val srcB = 9002L
            val srcFailed = 9003L

            // Session 1 on srcA: two MEDIA_LOADED callbacks >5s apart -> counts as 1 session
            val pbA1 = engine.startPlaybackSession(anime, ep, sourceId = srcA)
            engine.onMediaLoaded(pbA1, durationMs = 1_440_000L, positionMs = 0L)
            fakeUtc.addAndGet(6_000L)
            fakeMono.addAndGet(6_000L)
            engine.onMediaLoaded(pbA1, durationMs = 1_440_000L, positionMs = 1_000L)
            engine.endPlaybackSession(pbA1, positionMs = 10_000L)

            // Session 1 on srcB at intermediate timestamp
            fakeUtc.addAndGet(10_000L)
            fakeMono.addAndGet(10_000L)
            val pbB1 = engine.startPlaybackSession(anime, ep, sourceId = srcB)
            engine.onMediaLoaded(pbB1, durationMs = 1_440_000L, positionMs = 0L)
            engine.endPlaybackSession(pbB1, positionMs = 5_000L)

            // Session 2 on srcA (most recent)
            fakeUtc.addAndGet(10_000L)
            fakeMono.addAndGet(10_000L)
            val pbA2 = engine.startPlaybackSession(anime, ep, sourceId = srcA)
            engine.onMediaLoaded(pbA2, durationMs = 1_440_000L, positionMs = 0L)
            engine.endPlaybackSession(pbA2, positionMs = 5_000L)

            // Failed session on srcFailed (PLAYBACK_FAILED / no MEDIA_LOADED) -> must not count
            fakeUtc.addAndGet(10_000L)
            fakeMono.addAndGet(10_000L)
            val pbFail = engine.startPlaybackSession(anime, ep, sourceId = srcFailed)
            engine.onPlaybackError(
                pbFail,
                errorCategory = TechnicalErrorCategory.NETWORK_HTTP,
                errorCode = "503",
                positionMs = 0L,
            )
            engine.endPlaybackSession(pbFail, positionMs = 0L)

            // Imported MEDIA_LOADED row -> must not count
            driver.execute(
                identifier = null,
                sql = """
                INSERT INTO ytie_events(
                    event_id, event_type, schema_version, occurred_at_utc, timezone_offset_min,
                    timezone_id, elapsed_realtime_ms, app_session_id, playback_session_id,
                    source_id, origin_screen, event_origin, payload_json, is_imported
                ) VALUES (
                    'imported_media_load_1', 'MEDIA_LOADED', 1, ${fakeUtc.get()}, 0,
                    'UTC', 1, 'imp_app', 'imp_pb_1',
                    $srcFailed, 'PLAYER', 'IMPORTED', '{}', 1
                );
                """.trimIndent(),
                parameters = 0,
            )

            engine.flush()

            val stats = repository.getSuccessfulSourceUsageStats()
            assertEquals(2, stats.size)
            assertEquals(srcA, stats[0].sourceId)
            assertEquals(2L, stats[0].sessionCount)
            assertEquals(srcB, stats[1].sourceId)
            assertEquals(1L, stats[1].sessionCount)
            assertTrue(stats.none { it.sourceId == srcFailed })

            // Isolated profile/account database must see empty usage stats (zero cross-account leakage)
            val context = ApplicationProvider.getApplicationContext<Application>()
            val otherDbFile = File(context.cacheDir, "ytie_isolated_${System.nanoTime()}.db")
            val otherDriver = AndroidSqliteDriver(
                schema = AnimeDatabase.Schema,
                context = context,
                name = otherDbFile.absolutePath,
                factory = FrameworkSQLiteOpenHelperFactory(),
            )
            try {
                val otherDb = AnimeDatabase(
                    driver = otherDriver,
                    animehistoryAdapter = Animehistory.Adapter(last_seenAdapter = DateColumnAdapter),
                    animesAdapter = Animes.Adapter(
                        genreAdapter = StringListColumnAdapter,
                        update_strategyAdapter = AnimeUpdateStrategyColumnAdapter,
                        fetch_typeAdapter = FetchTypeColumnAdapter,
                        memoAdapter = MemoColumnAdapter,
                    ),
                    episodesAdapter = Episodes.Adapter(memoAdapter = MemoColumnAdapter),
                )
                val otherRepo = YtieEventRepositoryImpl(
                    AndroidAnimeDatabaseHandler(db = otherDb, driver = otherDriver),
                    YtieFeatureExtractor { fakeUtc.get() },
                )
                assertTrue(otherRepo.getSuccessfulSourceUsageStats().isEmpty())
            } finally {
                otherDriver.close()
                otherDbFile.delete()
            }
        }
}
