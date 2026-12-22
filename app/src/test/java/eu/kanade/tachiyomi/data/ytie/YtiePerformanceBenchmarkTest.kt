package eu.kanade.tachiyomi.data.ytie

import android.app.Application
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import dataanime.Animehistory
import dataanime.Animes
import dataanime.Episodes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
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
import java.util.UUID
import kotlin.system.measureNanoTime

/**
 * Realistic workload benchmark measuring actual YTIE event write, query,
 * feature extraction, and SQLite storage growth under heavy simulated load.
 */
@ConscryptMode(ConscryptMode.Mode.OFF)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class YtiePerformanceBenchmarkTest {

    private lateinit var tempDbFile: File
    private lateinit var driver: AndroidSqliteDriver
    private lateinit var handler: AndroidAnimeDatabaseHandler
    private lateinit var repository: YtieEventRepositoryImpl

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        tempDbFile = File(context.cacheDir, "ytie_bench_${System.nanoTime()}.db")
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
        handler = AndroidAnimeDatabaseHandler(db, driver)
        repository = YtieEventRepositoryImpl(handler, YtieFeatureExtractor())
    }

    @After
    fun tearDown() {
        driver.close()
        tempDbFile.delete()
    }

    @Test
    fun `benchmark realistic multi-month workload across 200 anime, 5000 events, and 500 playback sessions`() =
        runBlocking {
            val baseUtc = 1_700_000_000_000L
            val prefs = YtiePreferences(InMemoryPreferenceStore())
            val engine = YtieBehaviouralEngine(
                repository = repository,
                preferences = prefs,
                ioDispatcher = Dispatchers.IO,
                nowUtcMs = { baseUtc },
            )

            val initialSizeBytes = tempDbFile.length()

            // 1. Enqueue latency (non-blocking channel) for 1,000 events
            val enqueueNs = measureNanoTime {
                repeat(1_000) { i ->
                    engine.recordRecommendationImpression(
                        requestId = "bench-req",
                        item = eu.kanade.tachiyomi.ui.home.HomeMediaItem(
                            id = "anilist_${1000 + (i % 200)}",
                            title = "Bench Anime ${i % 200}",
                            coverUrl = null,
                            bannerUrl = null,
                            description = null,
                            score = "85%",
                            format = "TV",
                            year = "2025",
                            status = "Ongoing",
                            anilistId = 1000 + (i % 200),
                        ),
                        positionIndex = i % 15,
                    )
                }
            }
            val flushEnqueueMs = measureNanoTime { engine.flush() } / 1_000_000.0

            // 2. Batch write 5,000 events across 200 anime (100 batches of 50)
            val batchWriteNs = measureNanoTime {
                repeat(100) { batchIdx ->
                    val batch = (0 until 50).map { j ->
                        val idx = batchIdx * 50 + j
                        val animeIdx = idx % 200
                        YtieEventEnvelope(
                            eventId = UUID.randomUUID().toString(),
                            eventType = if (idx % 5 == 0) {
                                YtieEventType.DETAILS_VISIT_END
                            } else {
                                YtieEventType.PLAYBACK_SEEK
                            },
                            occurredAtUtcMs = baseUtc + idx * 60_000L,
                            timezoneOffsetMinutes = 0,
                            timezoneId = "UTC",
                            elapsedRealtimeMs = idx * 1_000L,
                            appSessionId = "session-${idx / 50}",
                            canonicalAnimeKey = "anilist:${1000 + animeIdx}",
                            localAnimeId = (1000 + animeIdx).toLong(),
                            anilistId = 1000 + animeIdx,
                            episodeKey = "ep:$animeIdx:${idx % 12}",
                            originScreen = YtieScreenContext.PLAYER.name,
                            origin = EventOrigin.USER,
                            payload = if (idx % 5 == 0) {
                                YtieEventPayload.DetailsVisit("visit_end", "home", dwellActiveMs = 15_000L)
                            } else {
                                YtieEventPayload.Playback(
                                    "seek_forward",
                                    positionMs = 300_000L,
                                    previousPositionMs = 210_000L,
                                    seekTargetMs = 300_000L,
                                )
                            },
                        )
                    }
                    repository.recordEvents(batch)
                }
            }

            // 3. Persist 500 playback sessions + incremental timeline reconstruction
            val timelineWriteNs = measureNanoTime {
                repeat(500) { i ->
                    val animeIdx = i % 100
                    val epIdx = i % 12
                    repository.savePlaybackSessionAndUpdateTimeline(
                        PlaybackSessionRecord(
                            playbackSessionId = "pb-$i",
                            appSessionId = "session-${i / 10}",
                            canonicalAnimeKey = "anilist:${1000 + animeIdx}",
                            localAnimeId = (1000 + animeIdx).toLong(),
                            anilistId = 1000 + animeIdx,
                            episodeKey = "ep:$animeIdx:$epIdx",
                            localEpisodeId = (animeIdx * 100 + epIdx).toLong(),
                            sourceId = 17L,
                            editionKey = "edition:sub-1080p",
                            startedAtUtcMs = baseUtc + i * 1_800_000L,
                            endedAtUtcMs = baseUtc + i * 1_800_000L + 1_200_000L,
                            startedMonotonicMs = i * 1_800_000L,
                            endedMonotonicMs = i * 1_800_000L + 1_200_000L,
                            initialPositionMs = 0L,
                            finalPositionMs = 1_320_000L,
                            episodeDurationMs = 1_440_000L,
                            activeWatchMs = 1_200_000L,
                            mediaConsumedMs = 1_200_000L,
                            pausedMs = 20_000L,
                            bufferingMs = 3_000L,
                            pipMs = 0L,
                            wallClockMs = 1_223_000L,
                            completionState = "COMPLETED",
                            seekCount = 3,
                            pauseCount = 2,
                            intervals = listOf(WatchedInterval(0L, 1_200_000L, 1, 1_200_000L, "edition:sub-1080p")),
                        ),
                    )
                }
            }

            // 4. Query latency & Feature extraction latency
            val queryNs = measureNanoTime {
                repeat(50) { i ->
                    repository.getEventsForAnime("anilist:${1000 + (i % 50)}")
                }
            }
            val featureNs = measureNanoTime {
                repeat(50) { i ->
                    repository.getAnimeFeatures("anilist:${1000 + (i % 50)}")
                }
            }

            val stats = repository.getStorageStats()
            val finalSizeBytes = tempDbFile.length()

            println(
                """
            YTIE_BENCHMARK_RESULTS:
            enqueue_1000_events_ms=${enqueueNs / 1_000_000.0}
            flush_enqueued_ms=$flushEnqueueMs
            batch_write_5000_events_ms=${batchWriteNs / 1_000_000.0}
            save_500_sessions_and_timelines_ms=${timelineWriteNs / 1_000_000.0}
            avg_anime_event_query_ms=${(queryNs / 50.0) / 1_000_000.0}
            avg_anime_feature_extract_ms=${(featureNs / 50.0) / 1_000_000.0}
            stored_events=${stats.eventCount}
            stored_sessions=${stats.playbackSessionCount}
            stored_timelines=${stats.episodeTimelineCount}
            stored_aggregates=${stats.animeAggregateCount}
            db_file_growth_bytes=${finalSizeBytes - initialSizeBytes}
                """.trimIndent(),
            )

            assertTrue(stats.eventCount >= 5_000L)
            assertTrue(stats.playbackSessionCount == 500L)
            assertTrue((enqueueNs / 1_000_000.0) < 500.0)
            assertTrue(((featureNs / 50.0) / 1_000_000.0) < 100.0)
        }
}
