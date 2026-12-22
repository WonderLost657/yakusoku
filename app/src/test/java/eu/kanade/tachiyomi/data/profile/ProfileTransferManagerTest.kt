package eu.kanade.tachiyomi.data.profile

import android.app.Application
import android.content.Context
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import data.History
import data.Mangas
import dataanime.Animehistory
import dataanime.Animes
import dataanime.Episodes
import eu.kanade.domain.feedback.FeedbackRepository
import eu.kanade.domain.feedback.FeedbackTarget
import eu.kanade.domain.feedback.Reaction
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.domain.ui.model.CinematicAccent
import eu.kanade.domain.ui.model.CinematicCornerStyle
import eu.kanade.domain.ui.model.CinematicMotionStyle
import eu.kanade.domain.ui.model.CinematicSurfaceStyle
import eu.kanade.tachiyomi.animesource.model.AnimeUpdateStrategy
import eu.kanade.tachiyomi.animesource.model.FetchType
import eu.kanade.tachiyomi.data.ytie.YtiePreferences
import eu.kanade.tachiyomi.source.model.UpdateStrategy
import eu.kanade.tachiyomi.ui.player.PreferredAudioLanguage
import eu.kanade.tachiyomi.ui.player.settings.PlayerPreferences
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import tachiyomi.core.common.preference.AndroidPreferenceStore
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.data.AnimeUpdateStrategyColumnAdapter
import tachiyomi.data.Database
import tachiyomi.data.DateColumnAdapter
import tachiyomi.data.FetchTypeColumnAdapter
import tachiyomi.data.MangaUpdateStrategyColumnAdapter
import tachiyomi.data.MemoColumnAdapter
import tachiyomi.data.StringListColumnAdapter
import tachiyomi.data.handlers.anime.AndroidAnimeDatabaseHandler
import tachiyomi.data.handlers.manga.AndroidMangaDatabaseHandler
import tachiyomi.mi.data.AnimeDatabase
import java.io.File
import java.util.Date

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class ProfileTransferManagerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private class TestEnv(
        val animeHandler: AndroidAnimeDatabaseHandler,
        val mangaHandler: AndroidMangaDatabaseHandler,
        val animeDb: AnimeDatabase,
        val mangaDb: Database,
        val prefStore: PreferenceStore,
        val profilePrefs: LocalProfilePreferences,
        val feedbackRepo: FeedbackRepository,
        val ytiePrefs: YtiePreferences,
        val uiPrefs: UiPreferences,
        val playerPrefs: PlayerPreferences,
        val manager: ProfileTransferManager,
        var restoredCalls: Int = 0,
        private val closeables: List<AutoCloseable>,
    ) {
        fun close() = closeables.forEach { it.close() }
    }

    private fun createEnv(label: String): TestEnv {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val prefs = context.getSharedPreferences("profile_transfer_test_$label", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        val animeFile = File(tempFolder.root, "${label}_anime.db")
        val mangaFile = File(tempFolder.root, "${label}_manga.db")

        val animeDriver = AndroidSqliteDriver(
            AnimeDatabase.Schema,
            context,
            animeFile.absolutePath,
            factory = FrameworkSQLiteOpenHelperFactory(),
        )
        val mangaDriver = AndroidSqliteDriver(
            Database.Schema,
            context,
            mangaFile.absolutePath,
            factory = FrameworkSQLiteOpenHelperFactory(),
        )

        val animeDb = AnimeDatabase(
            driver = animeDriver,
            animehistoryAdapter = Animehistory.Adapter(last_seenAdapter = DateColumnAdapter),
            animesAdapter = Animes.Adapter(
                genreAdapter = StringListColumnAdapter,
                update_strategyAdapter = AnimeUpdateStrategyColumnAdapter,
                fetch_typeAdapter = FetchTypeColumnAdapter,
                memoAdapter = MemoColumnAdapter,
            ),
            episodesAdapter = Episodes.Adapter(memoAdapter = MemoColumnAdapter),
        )
        val mangaDb = Database(
            driver = mangaDriver,
            historyAdapter = History.Adapter(last_readAdapter = DateColumnAdapter),
            mangasAdapter = Mangas.Adapter(
                genreAdapter = StringListColumnAdapter,
                update_strategyAdapter = MangaUpdateStrategyColumnAdapter,
                memoAdapter = MemoColumnAdapter,
            ),
            chaptersAdapter = data.Chapters.Adapter(memoAdapter = MemoColumnAdapter),
        )

        val animeHandler = AndroidAnimeDatabaseHandler(animeDb, animeDriver)
        val mangaHandler = AndroidMangaDatabaseHandler(mangaDb, mangaDriver)
        val prefStore = AndroidPreferenceStore(context, prefs)
        val profilePrefs = LocalProfilePreferences(prefStore)
        val feedbackRepo = FeedbackRepository(prefStore, now = { 100L })
        val ytiePrefs = YtiePreferences(prefStore)
        val uiPrefs = UiPreferences(prefStore)
        val playerPrefs = PlayerPreferences(prefStore)

        lateinit var env: TestEnv
        val manager = ProfileTransferManager(
            animeDb = animeHandler,
            mangaDb = mangaHandler,
            preferenceStore = prefStore,
            profilePreferences = profilePrefs,
            feedbackRepository = feedbackRepo,
            ytiePreferences = ytiePrefs,
            playerPreferences = playerPrefs,
            appVersion = "0.18.2.1",
            onRestored = { env.restoredCalls++ },
        )
        env = TestEnv(
            animeHandler = animeHandler,
            mangaHandler = mangaHandler,
            animeDb = animeDb,
            mangaDb = mangaDb,
            prefStore = prefStore,
            profilePrefs = profilePrefs,
            feedbackRepo = feedbackRepo,
            ytiePrefs = ytiePrefs,
            uiPrefs = uiPrefs,
            playerPrefs = playerPrefs,
            manager = manager,
            closeables = listOf(animeDriver, mangaDriver),
        )
        return env
    }

    @Test
    fun exportAndImportTransfersFullLibraryTasteAndAppearanceState() = runTest {
        val source = createEnv("source")
        val target = createEnv("target")
        try {
            source.profilePrefs.setProfileName("Haru")
            source.uiPrefs.cinematicAccent().set(CinematicAccent.EMERALD_JADE)
            source.uiPrefs.cinematicSurfaceStyle().set(CinematicSurfaceStyle.AMOLED_BLACK)
            source.uiPrefs.cinematicCornerStyle().set(CinematicCornerStyle.SHARP)
            source.uiPrefs.cinematicMotionStyle().set(CinematicMotionStyle.REDUCED)
            source.playerPrefs.preferredAudioLanguage().set(PreferredAudioLanguage.SUB)
            source.ytiePrefs.enabled().set(true)
            source.ytiePrefs.reading().set(true)
            source.prefStore.getString("auth_secret_token").set("should-not-export")
            source.prefStore.getString("backup_directory_uri").set("/local/only")

            source.animeDb.categoriesQueries.insert("Favorites", 0L, 0L)
            val animeCatId = source.animeDb.categoriesQueries.selectLastInsertedRowId().executeAsOne()
            source.animeDb.animesQueries.insert(
                source = 17L, url = "/a/1", artist = null, author = null, description = "Desc",
                genre = listOf("Fantasy"), title = "Frieren", status = 1L, thumbnailUrl = null,
                favorite = true, lastUpdate = 0L, nextUpdate = 0L, calculateInterval = 0L,
                initialized = true, viewerFlags = 0L, episodeFlags = 0L, coverLastModified = 0L,
                dateAdded = 1000L, updateStrategy = AnimeUpdateStrategy.ALWAYS_UPDATE, version = 1L,
                fetchType = FetchType.Episodes, parentId = null, seasonFlags = 0L, seasonNumber = -1.0,
                seasonSourceOrder = 0L, backgroundUrl = null, backgroundLastModified = 0L,
                memo = JsonObject(emptyMap()),
            )
            val animeId = source.animeDb.animesQueries.selectLastInsertedRowId().executeAsOne()
            source.animeDb.animes_categoriesQueries.insert(animeId, animeCatId)
            source.animeDb.episodesQueries.insert(
                animeId = animeId, url = "/a/1/e/1", name = "Ep 1", scanlator = null,
                seen = true, bookmark = true, lastSecondSeen = 1234L, totalSeconds = 2000L,
                episodeNumber = 1.0, sourceOrder = 0L, dateFetch = 0L, dateUpload = 0L,
                version = 1L, summary = null, previewUrl = null, fillermark = false,
                memo = JsonObject(emptyMap()),
            )
            val epId = source.animeDb.episodesQueries.getEpisodeByUrlAndAnimeId("/a/1/e/1", animeId).executeAsOne()._id
            source.animeDb.animehistoryQueries.upsert(epId, Date(1700000000000L))

            source.mangaDb.mangasQueries.insert(
                source = 42L, url = "/m/1", artist = null, author = null, description = "Manga Desc",
                genre = listOf("Adventure"), title = "Dungeon Meshi", status = 1L, thumbnailUrl = null,
                favorite = true, lastUpdate = 0L, nextUpdate = 0L, calculateInterval = 0L,
                initialized = true, viewerFlags = 0L, chapterFlags = 0L, coverLastModified = 0L,
                dateAdded = 2000L, updateStrategy = UpdateStrategy.ALWAYS_UPDATE, version = 1L,
                memo = JsonObject(emptyMap()),
            )
            val mangaId = source.mangaDb.mangasQueries.selectLastInsertedRowId().executeAsOne()
            source.mangaDb.chaptersQueries.insert(
                mangaId = mangaId, url = "/m/1/c/3", name = "Ch 3", scanlator = null,
                read = true, bookmark = true, lastPageRead = 19L, chapterNumber = 3.0,
                sourceOrder = 0L, dateFetch = 0L, dateUpload = 0L, version = 1L,
                memo = JsonObject(emptyMap()),
            )

            source.feedbackRepo.toggle(FeedbackTarget("anilist:101", anilistId = 101), Reaction.LIKE)
            source.feedbackRepo.toggle(FeedbackTarget("manga:anilist:202", anilistId = 202), Reaction.DISLIKE)
            source.animeDb.ytie_readingQueries.choose("MANGA", "genre.fantasy", "PREFERRED")

            val exportedText = source.manager.exportProfile("my-pass-123".toCharArray())
            assertTrue(source.profilePrefs.lastExportedAt().get() > 0L)

            val header = target.manager.inspectProfile(exportedText)
            assertEquals("Haru", header.profileName)

            val summary = target.manager.importProfile(exportedText, "my-pass-123".toCharArray())
            assertEquals("Haru", summary.profileName)
            assertEquals(1, summary.animeCount)
            assertEquals(1, summary.mangaCount)
            assertEquals(2, summary.feedbackCount)
            assertEquals(1, target.restoredCalls)

            assertEquals("Haru", target.profilePrefs.effectiveProfileName())
            assertEquals(CinematicAccent.EMERALD_JADE, target.uiPrefs.cinematicAccent().get())
            assertEquals(CinematicSurfaceStyle.AMOLED_BLACK, target.uiPrefs.cinematicSurfaceStyle().get())
            assertEquals(CinematicCornerStyle.SHARP, target.uiPrefs.cinematicCornerStyle().get())
            assertEquals(CinematicMotionStyle.REDUCED, target.uiPrefs.cinematicMotionStyle().get())
            assertEquals(PreferredAudioLanguage.SUB, target.playerPrefs.preferredAudioLanguage().get())
            assertFalse(target.prefStore.getString("auth_secret_token").isSet())
            assertFalse(target.prefStore.getString("backup_directory_uri").isSet())

            val restoredAnime = target.animeDb.animesQueries.getFavorites().executeAsOne()
            assertEquals("Frieren", restoredAnime.title)
            val restoredEp = target.animeDb.episodesQueries.getEpisodesByAnimeId(restoredAnime._id).executeAsOne()
            assertTrue(restoredEp.seen)
            assertTrue(restoredEp.bookmark)
            assertEquals(1234L, restoredEp.last_second_seen)

            val restoredManga = target.mangaDb.mangasQueries.getFavorites().executeAsOne()
            assertEquals("Dungeon Meshi", restoredManga.title)
            val restoredCh = target.mangaDb.chaptersQueries.getChaptersByMangaId(restoredManga._id, 0L).executeAsOne()
            assertTrue(restoredCh.read)
            assertEquals(19L, restoredCh.last_page_read)

            assertEquals(
                Reaction.LIKE,
                target.feedbackRepo.state.value.document.records["anime|anilist:101"]?.reaction,
            )
            assertEquals(
                Reaction.DISLIKE,
                target.feedbackRepo.state.value.document.records["manga:anilist:202"]?.reaction,
            )
            assertEquals(1, target.animeDb.ytie_readingQueries.choices().executeAsList().size)
        } finally {
            source.close()
            target.close()
        }
    }

    @Test
    fun wrongPassphraseLeavesExistingTargetDataUntouched() = runTest {
        val source = createEnv("source_bad")
        val target = createEnv("target_bad")
        try {
            source.profilePrefs.setProfileName("SourceUser")
            target.profilePrefs.setProfileName("KeepMe")
            target.uiPrefs.cinematicAccent().set(CinematicAccent.SAKURA_ROSE)
            target.feedbackRepo.toggle(FeedbackTarget("anilist:555", anilistId = 555), Reaction.LIKE)

            val exported = source.manager.exportProfile("right-pass-999".toCharArray())
            val error = runCatching {
                target.manager.importProfile(exported, "wrong-pass-000".toCharArray())
            }.exceptionOrNull()

            assertTrue(error is ProfileDecryptionException)
            assertEquals("KeepMe", target.profilePrefs.effectiveProfileName())
            assertEquals(CinematicAccent.SAKURA_ROSE, target.uiPrefs.cinematicAccent().get())
            assertEquals(
                Reaction.LIKE,
                target.feedbackRepo.state.value.document.records["anime|anilist:555"]?.reaction,
            )
            assertEquals(0, target.restoredCalls)
        } finally {
            source.close()
            target.close()
        }
    }
}
