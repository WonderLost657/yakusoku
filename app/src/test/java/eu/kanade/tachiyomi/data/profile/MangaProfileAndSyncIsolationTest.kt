package eu.kanade.tachiyomi.data.profile

import android.app.Application
import android.content.Context
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import dataanime.Animehistory
import dataanime.Animes
import dataanime.Episodes
import eu.kanade.domain.recommendation.service.RecommendationPreferences
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.tachiyomi.data.accountsync.AndroidAccountSyncProjection
import eu.kanade.tachiyomi.data.accountsync.LibrarySyncProjection
import eu.kanade.tachiyomi.data.accountsync.SettingsSyncProjection
import eu.kanade.tachiyomi.data.accountsync.SyncCategory
import eu.kanade.tachiyomi.data.accountsync.SyncRecord
import eu.kanade.tachiyomi.data.accountsync.YtieSessionSyncProjection
import eu.kanade.tachiyomi.data.cache.ChapterCache
import eu.kanade.tachiyomi.data.cache.MangaCoverCache
import eu.kanade.tachiyomi.data.notification.NotificationReceiver
import eu.kanade.tachiyomi.data.ytie.YtiePreferences
import eu.kanade.tachiyomi.source.MangaSourcePreferenceScope
import eu.kanade.tachiyomi.ui.player.settings.AudioPreferences
import eu.kanade.tachiyomi.ui.player.settings.PlayerPreferences
import eu.kanade.tachiyomi.ui.player.settings.SubtitlePreferences
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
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
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.items.chapter.model.Chapter
import tachiyomi.mi.data.AnimeDatabase
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.addSingleton
import java.io.File

@ConscryptMode(ConscryptMode.Mode.OFF)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class MangaProfileAndSyncIsolationTest {

    @get:Rule val folder = TemporaryFolder()

    private val previousScope = Injekt
    private lateinit var context: Application

    @Before
    fun setUp() {
        dev.mihon.injekt.patchInjekt()
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("local_profiles", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @After
    fun tearDown() {
        Injekt = previousScope
    }

    @Test
    fun `overlapping numeric IDs isolate manga databases, caches, source prefs, and notification routes across profiles`() {
        val storeA = LocalProfileStore(context)
        assertTrue(storeA.activate(LocalPrincipal("firebase", "https://issuer", "user-a")))
        val activeA = LocalProfileStore(context)

        val sharedMangaId = 1L
        val sharedChapter = Chapter.create().copy(id = 1L, mangaId = sharedMangaId, url = "/c1", name = "Ch 1")
        val sharedManga = Manga.create().copy(id = sharedMangaId, source = 100L, title = "Same ID", thumbnailUrl = "https://img.invalid/1.jpg")

        // PendingIntents issued while Profile A is active match activeA cleanly
        dev.mihon.injekt.patchInjekt()
        Injekt.addSingleton(activeA)
        val openReaderIntent = shadowOf(
            NotificationReceiver.openChapterPendingActivity(context, sharedManga, sharedChapter),
        ).savedIntent
        val openDetailsIntent = shadowOf(
            NotificationReceiver.openMangaEntryPendingActivity(context, sharedMangaId),
        ).savedIntent
        val markReadBroadcast = shadowOf(
            NotificationReceiver.markAsViewedPendingBroadcast(context, sharedManga, arrayOf(sharedChapter), 42),
        ).savedIntent
        assertTrue(NotificationReceiver.matchesActiveProfile(openReaderIntent))
        assertTrue(NotificationReceiver.matchesActiveProfile(openDetailsIntent))
        assertTrue(NotificationReceiver.matchesActiveProfile(markReadBroadcast))

        // Activating Profile B rotates slot/DB/caches and rejects Profile A's stale PendingIntents
        assertTrue(activeA.activate(LocalPrincipal("firebase", "https://issuer", "user-b")))
        assertFalse(NotificationReceiver.matchesActiveProfile(openReaderIntent))
        val activeB = LocalProfileStore(context)

        // Separate DB names, preference namespaces, cover cache paths, chapter cache paths, configurable source scopes
        assertNotEquals(activeA.active.mangaDatabase, activeB.active.mangaDatabase)
        assertNotEquals(activeA.active.animeDatabase, activeB.active.animeDatabase)
        assertNotEquals(activeA.active.preferenceName, activeB.active.preferenceName)
        assertNotEquals(
            MangaSourcePreferenceScope(activeA.active.slot).file("source_100"),
            MangaSourcePreferenceScope(activeB.active.slot).file("source_100"),
        )
        val coverA = MangaCoverCache(context, activeA.active.preferenceName).getCoverFile(sharedManga.thumbnailUrl)!!
        val coverB = MangaCoverCache(context, activeB.active.preferenceName).getCoverFile(sharedManga.thumbnailUrl)!!
        assertNotEquals(coverA.absolutePath, coverB.absolutePath)

        val chapterCacheA = ChapterCache(context, Json, activeA.active.slot)
        val chapterCacheB = ChapterCache(context, Json, activeB.active.slot)
        assertNotEquals(
            chapterCacheA.getImageFile("https://img.invalid/page-1.jpg").absolutePath,
            chapterCacheB.getImageFile("https://img.invalid/page-1.jpg").absolutePath,
        )

        dev.mihon.injekt.patchInjekt()
        Injekt.addSingleton(activeB)
        assertFalse(NotificationReceiver.matchesActiveProfile(openReaderIntent))
        assertFalse(NotificationReceiver.matchesActiveProfile(openDetailsIntent))
        assertFalse(NotificationReceiver.matchesActiveProfile(markReadBroadcast))
    }

    @Test
    fun `outbound account sync excludes manga entities, reading observations, local choices, and manga source prefs`() {
        val dbFile = File(folder.root, "sync_boundary_${System.nanoTime()}.db")
        val driver = AndroidSqliteDriver(
            AnimeDatabase.Schema,
            context,
            dbFile.absolutePath,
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
        try {
            db.ytie_readingQueries.recordReading(
                event_key = "read-k1",
                observed = System.currentTimeMillis(),
                work = "manga:201:secret",
                payload = """{"work":"manga:201:secret","kind":"ENGAGED"}""",
            )
            db.ytie_readingQueries.choose("MANGA", "genre.action", "PREFERRED")

            val prefStore = InMemoryPreferenceStore()
            val ytiePrefs = YtiePreferences(prefStore).apply {
                reading().set(true)
                transfer().set(true)
            }
            val sourcePrefs = SourcePreferences(prefStore).apply {
                autoSelectPreferredMangaSource().set(false)
                mangaSelectedSourceId(1L).set(201L)
                mangaProviderUrl(1L, 201L).set("/secret-manga")
            }
            assertNotNull(sourcePrefs)

            val settings = SettingsSyncProjection(
                store = prefStore,
                ui = UiPreferences(prefStore),
                player = PlayerPreferences(prefStore),
                audio = AudioPreferences(prefStore),
                subtitles = SubtitlePreferences(prefStore),
                recommendation = RecommendationPreferences(prefStore),
                ytie = ytiePrefs,
            )
            val playback = YtieSessionSyncProjection(YtieEventRepositoryImpl(AndroidAnimeDatabaseHandler(db, driver)))
            val projection = AndroidAccountSyncProjection(LibrarySyncProjection(), settings, playback)

            val emitted = mutableListOf<SyncRecord>()
            SyncCategory.entries.forEach { category ->
                projection.capture(db, category) { emitted += it }
            }

            val serializedAll = emitted.joinToString("\n") { "${it.entity}:${it.scope}:${it.key}:${it.payload}" }
            assertFalse("ytie_reading leaked: $serializedAll", serializedAll.contains("read-k1"))
            assertFalse("manga work leaked: $serializedAll", serializedAll.contains("manga:201"))
            assertFalse("ytie_local_choice leaked: $serializedAll", serializedAll.contains("genre.action"))
            assertFalse("reading consent leaked: $serializedAll", serializedAll.contains("ytie_reading"))
            assertFalse("transfer toggle leaked: $serializedAll", serializedAll.contains("cross_media_transfer"))
            assertFalse("manga auto source leaked: $serializedAll", serializedAll.contains("auto_select_preferred_manga_source"))
            assertFalse("manga selected source leaked: $serializedAll", serializedAll.contains("manga_selected_source"))
            assertFalse("manga provider url leaked: $serializedAll", serializedAll.contains("manga_provider_url"))
        } finally {
            driver.close()
        }
    }
}
