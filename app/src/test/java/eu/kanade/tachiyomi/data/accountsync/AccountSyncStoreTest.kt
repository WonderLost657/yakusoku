package eu.kanade.tachiyomi.data.accountsync

import android.app.Application
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import dataanime.Animehistory
import dataanime.Animes
import dataanime.Episodes
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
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
import tachiyomi.mi.data.AnimeDatabase
import java.io.File

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@Config(sdk = [28], application = Application::class)
class AccountSyncStoreTest {
    private val category = SyncCategory.SETTINGS
    private val allowed = { true }
    private lateinit var file: File
    private lateinit var driver: AndroidSqliteDriver
    private lateinit var store: AccountSyncStore
    private val projection = TestProjection()

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        file = File(context.cacheDir, "account-sync-${System.nanoTime()}.db")
        open()
    }

    @After
    fun tearDown() {
        driver.close()
        file.delete()
    }

    @Test
    fun offlineOutboxSurvivesReopenAndLostAcknowledgement() = runBlocking {
        initialize()
        projection.local = "DARK"
        store.capture(category, allowed)
        val change = store.batch(category).single()
        driver.close()
        open()
        assertEquals(change, store.batch(category).single())
        assertEquals(1L, store.pendingCount())
        store.acknowledge(listOf(change), ack(change, 1, "duplicate"), allowed)
        assertEquals(0L, store.pendingCount())
    }

    @Test
    fun acknowledgedEchoDoesNotOverwriteNewerLocalEdit() = runBlocking {
        initialize()
        projection.local = "DARK"
        store.capture(category, allowed)
        val mutation = store.batch(category).single()
        projection.local = "LIGHT"
        store.acknowledge(listOf(mutation), ack(mutation, 1), allowed)
        store.applyPage(category, 0, AccountSyncPage(1, listOf(echo(mutation, 1)), 1, false), allowed)
        assertEquals("LIGHT", projection.local)
        store.capture(category, allowed)
        assertEquals(1L, store.batch(category).single().baseRevision)
    }

    @Test
    fun eraseFencesOldQueueAndReplayIsIdempotent() = runBlocking {
        initialize()
        projection.local = "DARK"
        store.capture(category, allowed)
        val marker = SyncChange("erase", category.wire, generation = 1, revision = 2, intent = "erase")
        val page = AccountSyncPage(1, listOf(marker), 2, false)
        assertEquals(1, store.applyPage(category, 0, page, allowed))
        assertEquals(0, store.applyPage(category, 0, page, allowed))
        assertEquals(1, projection.erases)
        assertTrue(store.batch(category).isEmpty())
        projection.local = "LIGHT"
        store.capture(category, allowed)
        val mutation = store.batch(category).single()
        assertEquals(1L, mutation.generation)
        assertEquals(2L, mutation.baseRevision)
    }

    @Test
    fun disabledCategoryDoesNotCaptureOrApply() = runBlocking {
        projection.local = "DARK"
        store.capture(category) { false }
        val page = AccountSyncPage(1, emptyList(), 9, false)
        assertEquals(0, store.applyPage(category, 0, page) { false })
        assertEquals(0L, store.cursor(category))
        assertEquals(0L, store.pendingCount())
    }

    private suspend fun initialize() {
        store.applyPage(category, 0, AccountSyncPage(1, emptyList(), 0, false), allowed)
    }

    private fun open() {
        driver = AndroidSqliteDriver(
            schema = AnimeDatabase.Schema,
            context = ApplicationProvider.getApplicationContext<Application>(),
            name = file.absolutePath,
            factory = FrameworkSQLiteOpenHelperFactory(),
        )
        val db = AnimeDatabase(
            driver = driver,
            animehistoryAdapter = Animehistory.Adapter(DateColumnAdapter),
            animesAdapter = Animes.Adapter(StringListColumnAdapter, AnimeUpdateStrategyColumnAdapter, FetchTypeColumnAdapter, MemoColumnAdapter),
            episodesAdapter = Episodes.Adapter(MemoColumnAdapter),
        )
        store = AccountSyncStore(AndroidAnimeDatabaseHandler(db, driver), projection)
    }

    private fun ack(mutation: SyncMutation, revision: Long, status: String = "applied") =
        AccountSyncPushResult(1, listOf(SyncAcknowledgement(mutation.operationId, revision, status)))

    private fun echo(mutation: SyncMutation, revision: Long) =
        SyncChange(mutation.entity, mutation.key, mutation.scope, mutation.generation, mutation.scopeGeneration, revision, mutation.intent, mutation.payload)

    private class TestProjection : AccountSyncProjection {
        var local: String? = null
        var erases = 0

        override fun capture(db: AnimeDatabase, category: SyncCategory, stage: (SyncRecord) -> Unit) {
            val value = local ?: return
            stage(SyncRecord(SyncEntity.SETTING, "theme_mode", payload = buildJsonObject { put("value", value) }))
        }

        override fun apply(db: AnimeDatabase, category: SyncCategory, change: SyncChange): Boolean {
            local = change.payload?.get("value")?.toString()?.trim('"')
            return true
        }

        override fun erase(db: AnimeDatabase, category: SyncCategory, scope: String) {
            ++erases
            local = null
        }
    }
}
