package eu.kanade.tachiyomi.data.accountsync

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
import tachiyomi.data.handlers.anime.AndroidAnimeDatabaseHandler
import tachiyomi.data.ytie.YtieEventRepositoryImpl
import tachiyomi.domain.ytie.model.ActiveViewingWindow
import tachiyomi.domain.ytie.model.PlaybackSessionRecord
import tachiyomi.domain.ytie.model.WatchedInterval
import tachiyomi.mi.data.AnimeDatabase
import java.io.File

@ConscryptMode(ConscryptMode.Mode.OFF)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class YtieSessionSyncProjectionTest {
    private lateinit var file: File
    private lateinit var driver: AndroidSqliteDriver
    private lateinit var db: AnimeDatabase
    private lateinit var repo: YtieEventRepositoryImpl
    private lateinit var projection: YtieSessionSyncProjection

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        file = File(context.cacheDir, "sync_ytie_${System.nanoTime()}.db")
        driver = AndroidSqliteDriver(AnimeDatabase.Schema, context, file.absolutePath, factory = FrameworkSQLiteOpenHelperFactory())
        db = AnimeDatabase(
            driver = driver,
            animehistoryAdapter = Animehistory.Adapter(last_seenAdapter = DateColumnAdapter),
            animesAdapter = Animes.Adapter(
                genreAdapter = StringListColumnAdapter, update_strategyAdapter = AnimeUpdateStrategyColumnAdapter,
                fetch_typeAdapter = FetchTypeColumnAdapter, memoAdapter = MemoColumnAdapter,
            ),
            episodesAdapter = Episodes.Adapter(memoAdapter = MemoColumnAdapter),
        )
        repo = YtieEventRepositoryImpl(AndroidAnimeDatabaseHandler(db = db, driver = driver))
        projection = YtieSessionSyncProjection(repo)
    }

    @After
    fun cleanup() { driver.close(); file.delete() }

    @Test
    fun `restored session counts once and timeline stays separately gated`() = runBlocking {
        val id = "00000000-0000-4000-8000-000000000001"
        val episode = "provider:1:" + "a".repeat(64)
        val edition = "edition:" + "b".repeat(24)
        val record = PlaybackSessionRecord(
            playbackSessionId = id, appSessionId = "app-session", canonicalAnimeKey = "anilist:1",
            localAnimeId = null, anilistId = 1, episodeKey = episode, localEpisodeId = null,
            sourceId = 1, editionKey = edition, startedAtUtcMs = 100, endedAtUtcMs = 200,
            startedMonotonicMs = 10, endedMonotonicMs = 110, initialPositionMs = 0, finalPositionMs = 10,
            episodeDurationMs = 100, activeWatchMs = 10, mediaConsumedMs = 10, pausedMs = 0,
            bufferingMs = 0, pipMs = 0, wallClockMs = 10, completionState = "PARTIAL",
            intervals = listOf(WatchedInterval(0, 10, editionKey = edition)),
            activeViewingWindows = listOf(ActiveViewingWindow(100, 110)),
        )
        repo.savePlaybackSessionAndUpdateTimeline(record)
        val sessions = mutableListOf<SyncRecord>()
        val timelines = mutableListOf<SyncRecord>()
        projection.capture(db, SyncCategory.HISTORY, sessions::add)
        projection.capture(db, SyncCategory.TIMELINE, timelines::add)
        val session = sessions.single()
        val timeline = timelines.single()
        db.ytie_behaviouralQueries.deletePlaybackSessionById(id)
        repo.rebuildSyncedTimeline(db.ytie_behaviouralQueries, episode, edition)
        repo.rebuildSyncedAnime(db.ytie_behaviouralQueries, "anilist:1")
        fun change(row: SyncRecord) = SyncChange(row.entity.wire, row.key, row.scope, 0, 0, 1, "upsert", row.payload)
        assertEquals(false, projection.apply(db, change(timeline)))
        assertTrue(projection.apply(db, change(session)))
        assertEquals("[]", db.ytie_behaviouralQueries.getPlaybackSessionById(id).executeAsOne().intervals_json)
        assertTrue(projection.apply(db, change(timeline)))
        assertTrue(projection.apply(db, change(session)))
        val restored = db.ytie_behaviouralQueries.getPlaybackSessionById(id).executeAsOne()
        assertEquals(0L, restored.is_imported)
        assertTrue(restored.active_windows_json.orEmpty().contains("100"))
        assertEquals(0L, db.ytie_behaviouralQueries.countEvents().executeAsOne())
        assertTrue(restored.intervals_json.contains("startMs"))
        assertEquals(1L, db.ytie_behaviouralQueries.getAnimeAggregate("anilist:1").executeAsOne().playback_session_count)
        assertEquals(1L, db.ytie_behaviouralQueries.getEpisodeTimelineByKeyAndEdition(episode, edition).executeAsOne().session_count)
        assertTrue(projection.apply(db, change(session).copy(intent = "delete", payload = null)))
        assertEquals(0L, db.ytie_behaviouralQueries.countPlaybackSessions().executeAsOne())
    }
}
