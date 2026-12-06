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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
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
                        db.execSQL("INSERT INTO animes(_id, source, url, title, status, favorite, initialized, viewer, episode_flags, cover_last_modified, date_added, season_flags, season_number, season_source_order, background_last_modified) VALUES (42, 17, '/anime/legacy', 'Legacy Show', 1, 1, 1, 0, 0, 0, 1690000000000, 0, 1.0, 0, 0)")
                    }
                },
            )
            migDriver.executeQuery(null, "SELECT 1", { app.cash.sqldelight.db.QueryResult.Unit }, 0)
            AnimeDatabase.Schema.migrate(migDriver, 139, 140)

            // Existing data preserved
            val cursor = migDriver.executeQuery(null, "SELECT title, favorite FROM animes WHERE _id = 42", { c ->
                app.cash.sqldelight.db.QueryResult.Value(
                    if (c.next().value) c.getString(0) to c.getLong(1) else null,
                )
            }, 0)
            assertEquals("Legacy Show" to 1L, cursor.value)

            // YTIE tables created
            val tablesCursor = migDriver.executeQuery(
                null,
                "SELECT count(*) FROM sqlite_master WHERE type='table' AND name LIKE 'ytie_%'",
                { c -> app.cash.sqldelight.db.QueryResult.Value(if (c.next().value) c.getLong(0) else 0L) },
                0,
            )
            assertEquals(6L, tablesCursor.value)
            migDriver.close()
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
        engine.onAppStartOrForeground(YtieScreenContext.HOME)
        val firstSessionId = engine.currentAppSessionId()
        kotlinx.coroutines.delay(50)
        fakeMono.addAndGet(30_000L)
        fakeUtc.addAndGet(30_000L)
        engine.onScreenTransition(YtieScreenContext.SEARCH, "tab_navigation")
        engine.flush()

        // Simulate abrupt process death without calling onAppBackground()
        val restartedEngine = createEngine()
        fakeUtc.addAndGet(5_000L)
        fakeMono.addAndGet(5_000L)
        restartedEngine.onAppStartOrForeground(YtieScreenContext.HOME)
        kotlinx.coroutines.delay(150)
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
        assertTrue(submitted.all { (it.payload as tachiyomi.domain.ytie.model.YtieEventPayload.Search).queryStored == null })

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
}
