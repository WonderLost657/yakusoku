package eu.kanade.tachiyomi.ui.home

import android.app.Application
import android.net.Uri
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import cafe.adriel.voyager.navigator.tab.TabNavigator
import data.History
import data.Mangas
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.domain.ui.MediaMode
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.domain.ui.model.NavStyle
import eu.kanade.tachiyomi.data.backup.models.BackupChapter
import eu.kanade.tachiyomi.data.backup.models.BackupManga
import eu.kanade.tachiyomi.data.profile.LocalProfile
import eu.kanade.tachiyomi.source.model.FilterList
import eu.kanade.tachiyomi.ui.library.manga.MangaLibraryTab
import eu.kanade.tachiyomi.ui.more.MoreTab
import eu.kanade.tachiyomi.ui.reader.ReaderActivity
import eu.kanade.tachiyomi.ui.reader.loader.DirectoryPageLoader
import eu.kanade.tachiyomi.ui.search.SearchTab
import kotlinx.coroutines.runBlocking
import mihon.data.repository.manga.MangaExtensionRepoRepositoryImpl
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import tachiyomi.core.common.preference.InMemoryPreferenceStore
import tachiyomi.core.common.storage.AndroidStorageFolderProvider
import tachiyomi.data.Database
import tachiyomi.data.DateColumnAdapter
import tachiyomi.data.MangaUpdateStrategyColumnAdapter
import tachiyomi.data.StringListColumnAdapter
import tachiyomi.data.handlers.manga.AndroidMangaDatabaseHandler
import tachiyomi.data.history.manga.MangaHistoryRepositoryImpl
import tachiyomi.data.items.chapter.ChapterRepositoryImpl
import tachiyomi.data.updates.manga.MangaUpdatesRepositoryImpl
import tachiyomi.domain.history.manga.model.MangaHistoryUpdate
import tachiyomi.domain.items.chapter.model.ChapterUpdate
import tachiyomi.domain.library.model.LibraryDisplayMode
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.domain.storage.service.StorageManager
import tachiyomi.domain.storage.service.StoragePreferences
import tachiyomi.source.local.entries.manga.LocalMangaSource
import tachiyomi.source.local.image.manga.LocalMangaCoverManager
import tachiyomi.source.local.io.Format
import tachiyomi.source.local.io.manga.LocalMangaSourceFileSystem
import java.io.File
import java.util.Date

@ConscryptMode(ConscryptMode.Mode.OFF)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class MangaRestorationTest {
    @get:Rule val compose = createComposeRule()
    @get:Rule val folder = TemporaryFolder()
    private val context get() = ApplicationProvider.getApplicationContext<Application>()
    @Test fun primaryTabsMapInBothDirectionsWithoutOpeningContent() {
        val preferences = UiPreferences(InMemoryPreferenceStore())
        lateinit var navigator: TabNavigator
        lateinit var select: (MediaMode) -> Unit
        compose.setContent {
            HomeScreen.MediaNavigator(preferences) { tabs, _, _, switch ->
                navigator = tabs
                select = switch
            }
        }
        NavStyle.entries.first().tabs.zip(mangaTabs).forEach { (anime, manga) ->
            compose.runOnIdle { navigator.current = anime }
            compose.runOnIdle {
                select(MediaMode.MANGA)
                select(MediaMode.MANGA)
                assertEquals(manga, navigator.current)
                select(MediaMode.ANIME)
                assertEquals(anime, navigator.current)
                assertEquals(MediaMode.ANIME, preferences.mediaMode().get())
            }
        }
    }


    @Test fun switchRestoresIndependentDestinationsAndPersistsMode() {
        val preferences = UiPreferences(InMemoryPreferenceStore())
        val restore = StateRestorationTester(compose)
        lateinit var navigator: TabNavigator
        restore.setContent {
            HomeScreen.MediaNavigator(preferences) { tabs, mode, _, select ->
                navigator = tabs
                HomeScreen.MediaSelector(mode, select)
            }
        }
        compose.onNodeWithText("Anime").assertIsSelected()
        compose.runOnIdle { navigator.current = SearchTab("anime query") }
        compose.onNodeWithText("Manga").performClick()
        compose.runOnIdle {
            assertEquals(MediaMode.MANGA, preferences.mediaMode().get())
            assertEquals(MangaHomeTab, navigator.current)
            navigator.current = MangaLibraryTab
        }
        restore.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("Anime").performClick()
        compose.runOnIdle { assertEquals(SearchTab("anime query"), navigator.current) }
        compose.onNodeWithText("Manga").performClick()
        compose.runOnIdle { assertEquals(MangaLibraryTab, navigator.current) }
        assertEquals(listOf(MangaHomeTab, MangaExploreTab, MangaLibraryTab, MangaUpdatesTab, MoreTab), mangaTabs)
        NavStyle.entries.forEach { style ->
            assertEquals(setOf(MoreTab.key), style.tabs.map { it.key }.intersect(mangaTabs.map { it.key }.toSet()))
        }
    }

    @Test fun mangaRoutesStayOutsidePlaybackAndYtie() {
        val src = File("src/main/java").takeIf { it.isDirectory } ?: File("app/src/main/java")
        val ui = src.resolve("eu/kanade/tachiyomi/ui")
        val shell = ui.resolve("home/HomeScreen.kt").readText()
        assertTrue(shell.contains("if (mode == MediaMode.MANGA) return@LaunchedEffect"))
        assertTrue(shell.contains("navigator.push(MangaScreen(it.mangaIdToOpen))"))
        assertTrue(ui.resolve("entries/manga/MangaScreen.kt").readText().contains("ReaderActivity.newIntent"))
        val forbidden = Regex("\\b(?:YtieBehaviouralEngine|YtieEventRepository|AdaptiveSourceSelector|PlayerActivity)\\b")
        ui.walkTopDown().filter { it.extension == "kt" }.forEach { file ->
            val path = file.relativeTo(ui).invariantSeparatorsPath
            if (path.startsWith("reader/") || "/manga/" in path || path == "home/MangaTabs.kt") {
                assertFalse(path, forbidden.containsMatchIn(file.readText()))
            }
        }
    }

    @Test fun mangaPreferencesCannotChangeAnimeLayoutOrSearch() {
        val store = InMemoryPreferenceStore()
        val library = LibraryPreferences(store)
        val sources = SourcePreferences(store)
        library.displayMode().set(LibraryDisplayMode.ComfortableGrid)
        library.mangaDisplayMode().set(LibraryDisplayMode.List)
        library.lastUsedMangaCategory().set(4)
        library.mangaLastUpdatedTimestamp().set(123L)
        sources.mangaSearchFilterState().set(true)
        sources.mangaSourceDisplayMode().set(LibraryDisplayMode.List)
        assertEquals(LibraryDisplayMode.ComfortableGrid, library.displayMode().get())
        assertEquals(0, library.lastUsedAnimeCategory().get())
        assertEquals(0L, library.lastUpdatedTimestamp().get())
        assertFalse(sources.globalSearchFilterState().get())
        assertEquals(LibraryDisplayMode.default, sources.sourceDisplayMode().get())
    }

    @Test fun localCatalogueDetailsChaptersAndReaderIntentStayInProfile() = runBlocking {
        val prefs = StoragePreferences(AndroidStorageFolderProvider(context), InMemoryPreferenceStore())
        prefs.baseStorageDirectory().set(Uri.fromFile(folder.root).toString())
        val files = LocalMangaSourceFileSystem(StorageManager(context, prefs))
        val other = LocalMangaSourceFileSystem(StorageManager(context, prefs, "profile_other"))
        val chapter = folder.newFolder("local", "Series", "Chapter 1")
        File(chapter.parentFile, "cover.jpg").writeBytes(byteArrayOf(1))
        File(chapter, "1.jpg").writeBytes(byteArrayOf(2))
        val source = LocalMangaSource(context, files, LocalMangaCoverManager(context, files))
        assertTrue(other.getFilesInBaseDirectory().isEmpty())
        assertTrue(source.getSearchManga(1, "unrelated", FilterList()).mangas.isEmpty())
        val hit = source.getSearchManga(1, "serie", FilterList()).mangas.single()
        val details = source.getMangaDetails(hit)
        assertEquals("Series", details.title)
        val first = source.getChapterList(details).single()
        assertEquals("Series/Chapter 1", first.url)
        val directory = source.getFormat(first) as Format.Directory
        assertEquals(1, DirectoryPageLoader(directory.file).getPages().size)
        val intent = ReaderActivity.newIntent(context, 7L, 42L)
        assertEquals(ReaderActivity::class.java.name, intent.component?.className)
        assertEquals(7L, intent.getLongExtra("manga", -1))
        assertEquals(42L, intent.getLongExtra("chapter", -1))
    }

    @Test fun progressHistoryAndUpdatesSurviveReopenWithoutCrossingProfiles() = runBlocking {
        val guest = LocalProfile(null, "legacy", 0)
        val other = LocalProfile("other", "different", 1)
        fun open(profile: LocalProfile) = AndroidSqliteDriver(
            Database.Schema, context, File(folder.root, profile.mangaDatabase).absolutePath,
            factory = FrameworkSQLiteOpenHelperFactory(),
        )
        fun handler(driver: AndroidSqliteDriver) = AndroidMangaDatabaseHandler(
            Database(
                driver, historyAdapter = History.Adapter(DateColumnAdapter),
                mangasAdapter = Mangas.Adapter(StringListColumnAdapter, MangaUpdateStrategyColumnAdapter, tachiyomi.data.MemoColumnAdapter),
                chaptersAdapter = data.Chapters.Adapter(tachiyomi.data.MemoColumnAdapter),
            ),
            driver,
        )
        open(guest).use { driver ->
            driver.execute(null, """INSERT INTO mangas
                (_id,source,url,title,status,favorite,initialized,viewer,chapter_flags,cover_last_modified,date_added)
                VALUES (7,0,'Series','Series',0,1,1,0,0,0,1)""", 0)
            driver.execute(null, """INSERT INTO chapters
                (_id,manga_id,url,name,read,bookmark,last_page_read,chapter_number,source_order,date_fetch,date_upload)
                VALUES (42,7,'Series/1','One',0,0,0,1,1,2,2)""", 0)
            val db = handler(driver)
            MangaExtensionRepoRepositoryImpl(db).insertRepo("https://fixture.invalid", "Fixture", null, "", "a".repeat(64))
            ChapterRepositoryImpl(db).updateChapter(ChapterUpdate(42, lastPageRead = 5, memo = kotlinx.serialization.json.JsonObject(mapOf("page" to kotlinx.serialization.json.JsonPrimitive(7)))))
            MangaHistoryRepositoryImpl(db).upsertMangaHistory(MangaHistoryUpdate(42, Date(1000), 300))
        }
        open(guest).use { driver ->
            val db = handler(driver)
            val repos = MangaExtensionRepoRepositoryImpl(db)
            assertEquals("Fixture", repos.getAll().single().name)
            repos.deleteRepo("https://fixture.invalid")
            assertTrue(repos.getAll().isEmpty())
            assertEquals(5L, ChapterRepositoryImpl(db).getChapterById(42)?.lastPageRead)
            assertEquals("7", ChapterRepositoryImpl(db).getChapterById(42)?.memo?.get("page").toString())
            assertEquals(300L, MangaHistoryRepositoryImpl(db).getLastMangaHistory()?.readDuration)
            assertEquals(42L, MangaUpdatesRepositoryImpl(db).awaitWithRead(false, 0, 10).single().chapterId)
        }
        val path = File(folder.root, guest.mangaDatabase).absolutePath
        android.database.sqlite.SQLiteDatabase.openDatabase(path, null, android.database.sqlite.SQLiteDatabase.OPEN_READONLY).use {
            assertTrue(it.isDatabaseIntegrityOk)
            it.rawQuery("PRAGMA foreign_key_check", null).use { rows -> assertEquals(0, rows.count) }
        }
        open(other).use { driver -> assertNull(ChapterRepositoryImpl(handler(driver)).getChapterById(42)) }
        assertFalse(File(folder.root, guest.animeDatabase).exists())
    }

    @Test fun migrationPreservesLegacyChapterProgressAndDefaultsMemos() {
        verifyUpgrade(33)
        verifyUpgrade(34)
    }

    private fun verifyUpgrade(version: Int) {
        val file = File(folder.root, "legacy$version.db")
        AndroidSqliteDriver(Database.Schema, context, file.absolutePath, factory = FrameworkSQLiteOpenHelperFactory()).use {
            it.execute(null, "UPDATE mangas SET favorite = favorite", 0)
        }
        android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            if (version == 34) {
                db.execSQL("DROP TABLE mangas_categories")
                db.execSQL("CREATE TABLE mangas_categories(_id INTEGER PRIMARY KEY, manga_id INTEGER, category_id INTEGER)")
                db.execSQL("CREATE TRIGGER insert_manga_category_update_version AFTER INSERT ON mangas_categories BEGIN SELECT 1; END")
            }
            for (table in listOf("chapters", "mangas")) {
                val ddl = db.rawQuery("SELECT sql FROM sqlite_master WHERE name = '$table'", null).use {
                    assertTrue(it.moveToFirst())
                    val sql = it.getString(0)
                    if (version == 34) sql.replace("(CAST('{}' AS BLOB))", "'{}'") else sql.replace(",\\s*memo BLOB NOT NULL DEFAULT .*".toRegex(), if (table == "chapters") "," else "")
                }
                db.execSQL("DROP TABLE $table")
                db.execSQL(ddl)
            }
            db.execSQL("""INSERT INTO mangas
                (_id,source,url,title,status,favorite,initialized,viewer,chapter_flags,cover_last_modified,date_added)
                VALUES (1,0,'Series','Series',0,1,1,0,0,0,1)""")
            db.execSQL("""INSERT INTO chapters
                (_id,manga_id,url,name,read,bookmark,last_page_read,chapter_number,source_order,date_fetch,date_upload)
                VALUES (2,1,'Series/1','One',0,0,12,1,1,2,2)""")
            db.execSQL("INSERT INTO mangas_categories(_id,manga_id,category_id) VALUES (9,1,0)")
            db.version = version
        }
        AndroidSqliteDriver(Database.Schema, context, file.absolutePath, factory = FrameworkSQLiteOpenHelperFactory()).use {
            it.execute(null, "UPDATE mangas SET favorite = favorite", 0)
        }
        android.database.sqlite.SQLiteDatabase.openDatabase(file.absolutePath, null, android.database.sqlite.SQLiteDatabase.OPEN_READONLY).use { db ->
            assertEquals(35, db.version)
            db.rawQuery("SELECT last_modified_at FROM mangas_categories WHERE _id=9 AND manga_id=1", null).use {
                assertTrue(it.moveToFirst())
                assertEquals(0, it.getLong(0))
            }
            db.rawQuery("SELECT favorite,last_page_read,mangas.memo,chapters.memo FROM mangas,chapters", null).use {
                assertTrue(it.moveToFirst())
                assertEquals(1, it.getInt(0))
                assertEquals(12, it.getInt(1))
                assertEquals("{}", it.getBlob(2).decodeToString())
                assertEquals("{}", it.getBlob(3).decodeToString())
            }
        }
    }

    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @Test fun backupPreservesMemosAndReadingProgress() {
        val memo = kotlinx.serialization.json.buildJsonObject { put("key", kotlinx.serialization.json.JsonPrimitive("本")) }
        val bytes = tachiyomi.data.MemoColumnAdapter.encode(memo)
        val chapter = BackupChapter("one", "One", lastPageRead = 12, memo = bytes)
        val manga = BackupManga(1, "series", chapters = listOf(chapter), memo = bytes)
        val codec = kotlinx.serialization.protobuf.ProtoBuf
        val restored = codec.decodeFromByteArray(BackupManga.serializer(), codec.encodeToByteArray(BackupManga.serializer(), manga))
        assertEquals(memo, restored.getMangaImpl().memo)
        assertEquals(memo, restored.chapters.single().toChapterImpl().memo)
        assertEquals(12L, restored.chapters.single().toChapterImpl().lastPageRead)
    }
}
