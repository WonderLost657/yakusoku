package eu.kanade.tachiyomi.data.tastefusion

import android.app.Application
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import dataanime.Animehistory
import dataanime.Animes
import dataanime.Episodes
import eu.kanade.domain.feedback.FeedbackRepository
import eu.kanade.domain.recommendation.service.RecommendationPreferences
import eu.kanade.tachiyomi.data.behavioursense.BehaviourSensePipeline
import eu.kanade.tachiyomi.data.reading.ReadingStore
import eu.kanade.tachiyomi.data.tasterank.TasteRankRecommendationCache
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
import tachiyomi.core.common.preference.Preference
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
import tachiyomi.domain.behavioursense.model.PreferenceCorrectionKind
import tachiyomi.domain.behavioursense.model.PreferenceCorrectionRecord
import tachiyomi.domain.behavioursense.model.PreferenceEvidence
import tachiyomi.domain.behavioursense.model.ReadingKind
import tachiyomi.domain.behavioursense.model.ReadingObservation
import tachiyomi.domain.behavioursense.repository.BehaviourSenseRepository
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
import tachiyomi.domain.tastefusion.model.PlaybackLanguagePreference
import tachiyomi.domain.tastefusion.service.TasteScope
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
import kotlin.math.abs
import kotlin.system.measureNanoTime

@ConscryptMode(ConscryptMode.Mode.OFF)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class TasteFusionIntegrationAndBenchmarkTest {

    private lateinit var tempDbFile: File
    private lateinit var driver: AndroidSqliteDriver
    private lateinit var database: AnimeDatabase
    private lateinit var handler: AndroidAnimeDatabaseHandler
    private lateinit var ytieRepo: YtieEventRepositoryImpl
    private lateinit var csRepo: ContentSenseRepositoryImpl
    private lateinit var bsRepo: BehaviourSenseRepositoryImpl
    private lateinit var tfRepo: TasteFusionRepositoryImpl
    private lateinit var prefs: YtiePreferences
    private lateinit var recPrefs: RecommendationPreferences
    private lateinit var feedbackRepo: FeedbackRepository
    private lateinit var ytieEngine: YtieBehaviouralEngine
    private lateinit var bsPipeline: BehaviourSensePipeline
    private lateinit var tfPipeline: TasteFusionPipeline
    private val rankCache = TasteRankRecommendationCache()
    private val fakeUtc = AtomicLong(1_760_000_000_000L)
    private val fakeMono = AtomicLong(10_000L)

    @Test
    fun readingConsentIsolationAndReopen() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val owner = eu.kanade.tachiyomi.data.profile.LocalProfileStore(context)
        val base = eu.kanade.domain.base.BasePreferences(context, InMemoryPreferenceStore())
        val incognito = io.mockk.mockk<eu.kanade.domain.source.manga.interactor.GetMangaIncognitoState>()
        io.mockk.every { incognito.await(7L) } returns false
        fun store() = ReadingStore(
            handler,
            owner,
            prefs,
            base,
            rankCache,
            TasteFusionRepositoryImpl(handler),
            incognito,
        )
        val first = store()
        assertTrue(first.active())
        assertTrue(prefs.transfer().get())
        assertTrue(Preference.isAppState(prefs.reading().key()))
        assertTrue(Preference.isAppState(prefs.transfer().key()))
        first.setRecording(false)
        assertFalse(first.active())
        first.setRecording(true)
        base.incognitoMode().set(true)
        assertFalse(first.active())
        base.incognitoMode().set(false)
        assertTrue(first.active())
        val event = ReadingObservation("manga:7:1:abc", 7, "s", ReadingKind.ENGAGED, System.currentTimeMillis(), 1)
        first.record { event }
        kotlinx.coroutines.withTimeout(5000L) {
            while (first.events().isEmpty()) kotlinx.coroutines.delay(20)
        }
        first.choose(TasteScope.MANGA, "genre.action", "PREFERRED")
        first.choose(TasteScope.MANGA_REJECTION, "genre.action", "1000")
        first.choose(TasteScope.SHARED, "genre.drama", "HARD_EXCLUDED")
        val on = measureNanoTime {
            first.setTransfer(true)
            assertTrue("genre.drama" in first.project().profile.explicitPreferences.hardExcludedFeatureIds)
        }
        val off = measureNanoTime {
            first.setTransfer(false)
            assertTrue(first.project().profile.explicitPreferences.hardExcludedFeatureIds.isEmpty())
        }
        println("V4 transferOnNs=$on transferOffNs=$off")
        assertTrue(first.export().contains(event.work))
        driver.close()
        openDatabase(context)
        val reopened = store()
        assertEquals(listOf(event), reopened.events())
        assertTrue("genre.action" in reopened.project().profile.explicitPreferences.preferredFeatureIds)
        reopened.choose(TasteScope.MANGA_REJECTION, "genre.action", null)
        reopened.delete(event.work)
        assertTrue(reopened.events().isEmpty())
        assertTrue("genre.action" in reopened.project().profile.explicitPreferences.preferredFeatureIds)
        assertTrue(reopened.project().profile.explicitPreferences.rejectedInferredFeatures.isEmpty())
        assertTrue(TasteFusionRepositoryImpl(handler).getExplicitPreferences().preferredFeatureIds.isEmpty())
        reopened.delete(reset = true)
        assertTrue(reopened.choices().isEmpty())
    }

    @Test
    fun sameInstantRequiresUnchangedInputs() = runBlocking {
        seedAnimeRange(1, 3, "genre.action")
        bsPipeline.runIncrementalUpdate(forceRebuild = true)
        assertTrue(tfPipeline.runIncrementalUpdate().updated)
        val revision = tfRepo.getProfile()!!.profileRevision
        assertTrue(tfPipeline.runIncrementalUpdate().skippedUnchanged)
        assertEquals(revision, tfRepo.getProfile()!!.profileRevision)
        val row = bsRepo.getAllActiveEvidences().first()
        val replacement = row.copy(evidenceId = "replacement", dedupGroupId = "replacement")
        bsRepo.saveCrossAnimeEvidence(listOf(replacement))
        assertTrue(tfPipeline.runIncrementalUpdate().updated)
        bsRepo.saveCrossAnimeEvidence(listOf(replacement.copy(magnitude = 0.01f)))
        assertTrue(tfPipeline.runIncrementalUpdate().updated)
        val changed = tfRepo.getProfile()!!
        tfPipeline.runIncrementalUpdate(forceRebuild = true)
        val forced = tfRepo.getProfile()!!
        assertEquals(forced.featurePreferences, changed.featurePreferences)
        assertEquals(forced.animePreferences, changed.animePreferences)
        assertEquals(forced.conditionalPreferences, changed.conditionalPreferences)
        assertEquals(forced.characterPreferences, changed.characterPreferences)
        fakeUtc.addAndGet(365L * 86400000L)
        assertTrue(tfPipeline.runIncrementalUpdate().updated)
        assertTrue(tfPipeline.runIncrementalUpdate(includeSpoilers = true).updated)
        prefs.enabled().set(false)
        assertTrue(tfPipeline.runIncrementalUpdate(includeSpoilers = true).updated)
        assertTrue(tfRepo.getProfile()!!.animePreferences.isEmpty())
    }

    @Test
    fun failedReadOrSupersededInputsCannotPublish() = runBlocking {
        seedAnimeRange(1, 2, "genre.action")
        bsPipeline.runIncrementalUpdate(forceRebuild = true)
        tfPipeline.runIncrementalUpdate(forceRebuild = true)
        val initial = tfRepo.getProfile()
        val before = bsRepo.getAllProcessingStates()
        var current = true
        var incognito = false
        val guarded = YtieBehaviouralEngine(ytieRepo, prefs, isIncognito = { incognito }, ownerCurrent = { current })
        fun pipeline(interrupt: suspend () -> Unit): TasteFusionPipeline {
            val source = object : BehaviourSenseRepository by bsRepo {
                override suspend fun getAllActiveEvidences() = bsRepo.getAllActiveEvidences().also { interrupt() }
            }
            return TasteFusionPipeline(
                ytieRepo,
                csRepo,
                source,
                tfRepo,
                AnimeRepositoryImpl(handler),
                prefs,
                ytieEngine = guarded,
                nowUtcMs = { fakeUtc.get() },
            )
        }
        val failed = runCatching { pipeline { error("fixture read failure") }.runIncrementalUpdate() }
        assertEquals("fixture read failure", failed.exceptionOrNull()?.message)
        assertEquals(initial, tfRepo.getProfile())
        assertFalse(pipeline { current = false }.runIncrementalUpdate().updated)
        current = true
        assertFalse(pipeline { incognito = true }.runIncrementalUpdate().updated)
        incognito = false
        val disabled = pipeline { prefs.enabled().set(false) }.runIncrementalUpdate()
        assertFalse(disabled.updated)
        assertEquals(initial, tfRepo.getProfile())
        prefs.enabled().set(true)
        val interrupted = object : BehaviourSenseRepository by bsRepo {
            override suspend fun saveCrossAnimeEvidence(evidences: List<PreferenceEvidence>) {
                prefs.enabled().set(false)
                bsRepo.saveCrossAnimeEvidence(evidences)
            }
        }
        val behaviour = BehaviourSensePipeline(
            ytieRepo,
            csRepo,
            interrupted,
            AnimeRepositoryImpl(handler),
            EpisodeRepositoryImpl(handler),
            prefs,
            ytieEngine = ytieEngine,
            nowUtcMs = { fakeUtc.get() },
        )
        seedAnimeRange(3, 1, "genre.action")
        val aborted = runCatching { behaviour.runIncrementalUpdate(forceRebuild = true) }
        assertEquals("BehaviourSense inputs changed during processing", aborted.exceptionOrNull()?.message)
        assertEquals(before, bsRepo.getAllProcessingStates())
        prefs.enabled().set(true)
        assertFalse(pipeline { ytieEngine.clearAllData() }.runIncrementalUpdate().updated)
        assertNull(tfRepo.getProfile())
        assertTrue(bsRepo.getAllActiveEvidences().isEmpty())
    }

    @Test
    fun incrementalAndForcedProfilesAgreeAfterEdits() = runBlocking {
        suspend fun compare(name: String) {
            val elapsed = measureNanoTime { assertTrue(tfPipeline.runIncrementalUpdate().updated) }
            val incremental = tfRepo.getProfile()!!
            val full = measureNanoTime { assertTrue(tfPipeline.runIncrementalUpdate(forceRebuild = true).updated) }
            val rebuilt = tfRepo.getProfile()!!
            assertEquals(name, rebuilt.featurePreferences, incremental.featurePreferences)
            assertEquals(name, rebuilt.conditionalPreferences, incremental.conditionalPreferences)
            assertEquals(name, rebuilt.animePreferences, incremental.animePreferences)
            assertEquals(name, rebuilt.characterPreferences, incremental.characterPreferences)
            assertEquals(name, rebuilt.playbackPreferences, incremental.playbackPreferences)
            assertEquals(name, rebuilt.explicitPreferences, incremental.explicitPreferences)
            assertEquals(name, rebuilt.stats, incremental.stats)
            println("V4 $name incrementalNs=$elapsed forcedNs=$full")
        }
        var start = 1
        for (n in listOf(1, 5, 50)) {
            fakeUtc.addAndGet(1_000L)
            seedAnimeRange(start, n, null)
            start += n
            bsPipeline.runIncrementalUpdate()
            compare("batch$n")
        }
        val content = csRepo.getHierarchicalContent("anilist:9001")!!
        csRepo.saveHierarchicalContent(content.copy(anime = content.anime.copy(preferredTitle = "Edited")))
        compare("metadata")
        bsRepo.saveCorrection(
            PreferenceCorrectionRecord(
                "edit",
                PreferenceCorrectionKind.ENJOYED_ANIME,
                "anilist:9001",
                createdAtUtcMs = fakeUtc.get(),
            ),
        )
        compare("correction")
        ytieEngine.deleteAnimeData("anilist:9001", 9001L)
        compare("deletion")
        ytieEngine.clearAllData()
        compare("clear")
    }

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        tempDbFile = File(context.cacheDir, "tf_test_${System.nanoTime()}.db")
        openDatabase(context)
        ytieRepo = YtieEventRepositoryImpl(handler, YtieFeatureExtractor { fakeUtc.get() })
        csRepo = ContentSenseRepositoryImpl(handler)
        bsRepo = BehaviourSenseRepositoryImpl(handler)
        tfRepo = TasteFusionRepositoryImpl(handler)

        val prefStore = InMemoryPreferenceStore()
        prefs = YtiePreferences(prefStore)
        recPrefs = RecommendationPreferences(prefStore)
        feedbackRepo = FeedbackRepository(prefStore)

        ytieEngine = YtieBehaviouralEngine(
            repository = ytieRepo,
            preferences = prefs,
            ioDispatcher = Dispatchers.IO,
            nowUtcMs = { fakeUtc.get() },
            elapsedMonoMs = { fakeMono.get() },
            timeZoneProvider = { TimeZone.getTimeZone("UTC") },
        )
        val animeRepo = AnimeRepositoryImpl(handler)
        val episodeRepo = EpisodeRepositoryImpl(handler)

        bsPipeline = BehaviourSensePipeline(
            ytieRepository = ytieRepo,
            contentSenseRepository = csRepo,
            behaviourSenseRepository = bsRepo,
            animeRepository = animeRepo,
            episodeRepository = episodeRepo,
            ytiePreferences = prefs,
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
            ytiePreferences = prefs,
            feedbackRepository = feedbackRepo,
            recommendationPreferences = recPrefs,
            ytieEngine = ytieEngine,
            nowUtcMs = { fakeUtc.get() },
            onProfileUpdated = rankCache::invalidateAll,
        )
    }

    private fun openDatabase(context: Application) {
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
    }

    @After
    fun tearDown() {
        driver.close()
        tempDbFile.delete()
    }

    @Test
    fun `migration 143 to 144 preserves existing bs and cs tables and creates all tf tables`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val migDbFile = File(context.cacheDir, "tf_mig_${System.nanoTime()}.db")
        try {
            val migDriver = AndroidSqliteDriver(
                schema = AnimeDatabase.Schema,
                context = context,
                name = migDbFile.absolutePath,
                factory = FrameworkSQLiteOpenHelperFactory(),
                callback = object : AndroidSqliteDriver.Callback(AnimeDatabase.Schema) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        // The v139 parent of account_sync_category_key (ec42fdf87^).
                        db.execSQL(
                            "CREATE TABLE categories(_id INTEGER NOT NULL PRIMARY KEY, name TEXT NOT NULL, sort " +
                                "INTEGER NOT NULL, flags INTEGER NOT NULL, hidden INTEGER NOT NULL DEFAULT 0)",
                        )
                        db.execSQL("INSERT INTO categories VALUES (0, '', -1, 0, 0)")
                    }
                },
            )
            // Build the YTIE, ContentSense and BehaviourSense tables from their own migrations.
            AnimeDatabase.Schema.migrate(migDriver, 139, 143)
            migDriver.execute(
                null,
                "INSERT INTO cs_anime_profiles(canonical_anime_key, preferred_title, last_refreshed_utc) VALUES " +
                    "('anilist:1', 'Preserved Show', 1700000000000)",
                0,
            )
            migDriver.execute(null, "INSERT INTO bs_personal_baselines VALUES ('default', 1, 1700000000000, '{}')", 0)
            AnimeDatabase.Schema.migrate(migDriver, 143, 144)

            val titleCur = migDriver.executeQuery(
                null,
                "SELECT preferred_title FROM cs_anime_profiles WHERE canonical_anime_key='anilist:1'",
                { c -> app.cash.sqldelight.db.QueryResult.Value(if (c.next().value) c.getString(0) else null) },
                0,
            )
            assertEquals("Preserved Show", titleCur.value)

            val tfCountCur = migDriver.executeQuery(
                null,
                "SELECT count(*) FROM sqlite_master WHERE type='table' AND name LIKE 'tf_%'",
                { c -> app.cash.sqldelight.db.QueryResult.Value(if (c.next().value) c.getLong(0) else 0L) },
                0,
            )
            assertEquals(8L, tfCountCur.value)
            val baseline = migDriver.executeQuery(
                null,
                "SELECT baseline_json FROM bs_personal_baselines WHERE baseline_id='default'",
                { c -> app.cash.sqldelight.db.QueryResult.Value(if (c.next().value) c.getString(0) else null) },
                0,
            )
            assertEquals("{}", baseline.value)
            AnimeDatabase.Schema.migrate(migDriver, 144, AnimeDatabase.Schema.version)
            migDriver.close()
        } finally {
            migDbFile.delete()
        }
    }

    @Test
    @Suppress("ktlint:standard:max-line-length")
    fun `incremental update equals full rebuild, handles explicit corrections, restart persistence, deletion, and reset`() = runBlocking {
        seedAnimeRange(startIdx = 1, count = 5, featureId = "theme.political_intrigue")
        bsPipeline.runIncrementalUpdate(forceRebuild = true)

        val r1 = tfPipeline.runIncrementalUpdate()
        assertTrue(r1.updated)
        assertFalse(r1.skippedUnchanged)

        // No-op skips cleanly
        val rNoOp = tfPipeline.runIncrementalUpdate()
        assertFalse(rNoOp.updated)
        assertTrue(rNoOp.skippedUnchanged)

        // Add one more anime & run incremental vs full rebuild equivalence
        fakeUtc.addAndGet(60_000L)
        seedAnimeRange(startIdx = 6, count = 1, featureId = "theme.political_intrigue")
        bsPipeline.runIncrementalUpdate(forceRebuild = false)
        val rInc = tfPipeline.runIncrementalUpdate(forceRebuild = false)
        assertTrue(rInc.updated)
        val incProfile = tfPipeline.getProfile()!!

        tfPipeline.runIncrementalUpdate(forceRebuild = true)
        val rebuildProfile = tfPipeline.getProfile()!!
        assertTrue(
            abs(
                incProfile.featureAffinity("theme.political_intrigue") -
                    rebuildProfile.featureAffinity("theme.political_intrigue"),
            ) < 1e-4f,
        )

        // Explicit feature polarity & language override persist across reloads
        tfPipeline.setExplicitFeaturePolarity("genre.horror", ExplicitPreferencePolarity.HARD_EXCLUDED)
        tfPipeline.setPlaybackLanguagePreference(PlaybackLanguagePreference.SUB, setOf("EnglishDub"))
        val reloaded = tfRepo.getProfile()!!
        assertEquals(-1.0f, reloaded.featureAffinity("genre.horror"))
        assertEquals(PlaybackLanguagePreference.SUB, reloaded.playbackPreferences.explicitLanguageMode)

        // Deletion of one anime clears its anime summary while keeping other anime and explicit preferences
        ytieEngine.deleteAnimeData("anilist:9001", 9001L)
        val afterDel = tfRepo.getProfile()
        // Processing state was invalidated so next rebuild drops anilist:9001
        assertNull(tfRepo.getProcessingState())
        val rPostDel = tfPipeline.runIncrementalUpdate()
        assertTrue(rPostDel.updated)
        val postDelProfile = tfRepo.getProfile()!!
        assertFalse(postDelProfile.animePreferences.containsKey("anilist:9001"))
        assertEquals(-1.0f, postDelProfile.featureAffinity("genre.horror"))

        // Profile reset clears inferred state while preserving explicit preferences
        tfPipeline.resetInferredProfile(includeExplicit = false)
        assertNull(tfRepo.getProfile())
        val preservedExplicit = tfRepo.getExplicitPreferences()
        assertTrue("genre.horror" in preservedExplicit.hardExcludedFeatureIds)

        // Clearing all behavioural data wipes inferred data cleanly without touching explicit prefs
        ytieEngine.clearAllData()
        assertNull(tfRepo.getProfile())
        assertTrue("genre.horror" in tfRepo.getExplicitPreferences().hardExcludedFeatureIds)
    }

    @Test
    fun `inferred corrections can be cleared without removing title-specific feedback`() = runBlocking {
        val feature = "genre.horror"
        bsRepo.saveCorrection(
            PreferenceCorrectionRecord(
                "title-feedback",
                PreferenceCorrectionKind.ENJOYED_ANIME,
                "anilist:99",
                createdAtUtcMs = fakeUtc.get(),
            ),
        )
        tfPipeline.rejectInferredFeature(feature)
        assertTrue(feature in tfRepo.getExplicitPreferences().rejectedInferredFeatures)
        assertEquals(2, bsRepo.getAllActiveCorrections().size)

        tfPipeline.clearInferredFeatureCorrection(feature)
        assertFalse(feature in tfRepo.getExplicitPreferences().rejectedInferredFeatures)
        assertEquals(listOf("title-feedback"), bsRepo.getAllActiveCorrections().map { it.correctionId })

        tfPipeline.confirmInferredFeature(feature)
        assertTrue(feature in tfRepo.getExplicitPreferences().confirmedInferredFeatureIds)
        tfPipeline.clearInferredFeatureCorrection(feature)
        assertFalse(feature in tfRepo.getExplicitPreferences().confirmedInferredFeatureIds)

        tfPipeline.confirmInferredFeature(feature)
        tfPipeline.setExplicitFeaturePolarity(feature, ExplicitPreferencePolarity.PREFERRED)
        val explicitCleared = tfPipeline.clearExplicitPreferences().explicitPreferences
        assertTrue(feature in explicitCleared.confirmedInferredFeatureIds)
        assertNull(explicitCleared.polarityForFeature(feature))
    }

    @Test
    fun `clearing global rejection preserves every explicit polarity and invalidates TasteRank`() = runBlocking {
        val feature = "genre.horror"
        val unrelated = "genre.action"
        tfPipeline.setExplicitFeaturePolarity(unrelated, ExplicitPreferencePolarity.PREFERRED)
        tfPipeline.rejectInferredFeature(unrelated)

        for (polarity in ExplicitPreferencePolarity.entries) {
            tfPipeline.rejectInferredFeature(feature)
            tfPipeline.setExplicitFeaturePolarity(feature, polarity)
            assertEquals(setOf(feature, unrelated), tfPipeline.globalRejectedFeatureIds())
            val revision = tfRepo.getProfile()!!.profileRevision
            val epoch = rankCache.currentEpoch()

            val profile = tfPipeline.clearInferredFeatureCorrection(feature)

            assertEquals(polarity, tfRepo.getExplicitPreferences().polarityForFeature(feature))
            assertEquals(polarity, profile.explicitPreferences.polarityForFeature(feature))
            assertEquals(
                ExplicitPreferencePolarity.PREFERRED,
                profile.explicitPreferences.polarityForFeature(unrelated),
            )
            assertFalse(feature in profile.explicitPreferences.rejectedInferredFeatures)
            assertTrue(unrelated in profile.explicitPreferences.rejectedInferredFeatures)
            assertEquals(setOf(unrelated), tfPipeline.globalRejectedFeatureIds())
            assertTrue(profile.profileRevision > revision)
            assertEquals(epoch + 1, rankCache.currentEpoch())
        }
    }

    @Test
    fun `clearing explicit polarity and resetting feature choices preserve title rejection on reopen`() = runBlocking {
        val feature = "genre.horror"
        val unrelated = "genre.action"
        val titleRejectionTime = fakeUtc.get()
        tfPipeline.setExplicitFeaturePolarity(unrelated, ExplicitPreferencePolarity.PREFERRED)
        tfPipeline.rejectInferredFeature(feature, canonicalAnimeKey = "anilist:99")
        fakeUtc.incrementAndGet()
        tfPipeline.rejectInferredFeature(feature)
        tfPipeline.setExplicitFeaturePolarity(feature, ExplicitPreferencePolarity.HARD_EXCLUDED)

        val explicitCleared = tfPipeline.setExplicitFeaturePolarity(feature, null)
        assertNull(explicitCleared.explicitPreferences.polarityForFeature(feature))
        assertEquals(
            fakeUtc.get(),
            explicitCleared.explicitPreferences.rejectedInferredFeatures[feature]?.rejectedAtUtcMs,
        )
        assertEquals(setOf(feature), tfPipeline.globalRejectedFeatureIds())

        tfPipeline.setExplicitFeaturePolarity(feature, ExplicitPreferencePolarity.DISLIKED)
        prefs.enabled().set(false)
        val cleared = tfPipeline.clearInferredFeatureCorrection(feature)
        assertEquals(ExplicitPreferencePolarity.DISLIKED, cleared.explicitPreferences.polarityForFeature(feature))
        assertEquals(titleRejectionTime, cleared.explicitPreferences.rejectedInferredFeatures[feature]?.rejectedAtUtcMs)

        tfPipeline.rejectInferredFeature(feature)
        tfPipeline.resetFeatureChoices(feature)
        assertTrue(tfPipeline.runIncrementalUpdate(forceRebuild = true).updated)
        driver.close()
        openDatabase(ApplicationProvider.getApplicationContext<Application>())

        val reloaded = TasteFusionRepositoryImpl(handler)
        val explicit = reloaded.getExplicitPreferences()
        assertNull(explicit.polarityForFeature(feature))
        assertEquals(ExplicitPreferencePolarity.PREFERRED, explicit.polarityForFeature(unrelated))
        assertEquals(titleRejectionTime, explicit.rejectedInferredFeatures[feature]?.rejectedAtUtcMs)
        assertEquals(explicit, reloaded.getProfile()!!.explicitPreferences)
        val active = BehaviourSenseRepositoryImpl(handler).getAllActiveCorrections()
        assertEquals(listOf("anilist:99"), active.map { it.canonicalAnimeKey })
    }

    @Test
    fun `scalability benchmark for 200 anime and large event history`() = runBlocking {
        val animeCount = 200
        seedAnimeRange(startIdx = 1, count = animeCount, featureId = null)
        bsPipeline.runIncrementalUpdate(forceRebuild = true)

        val initialDbBytes = tempDbFile.length()
        val fullRebuildMs = measureNanoTime {
            val r = tfPipeline.runIncrementalUpdate(forceRebuild = true)
            assertTrue(r.updated)
        } /
            1_000_000.0

        val noOpMs = measureNanoTime {
            val r = tfPipeline.runIncrementalUpdate(forceRebuild = false)
            assertTrue(r.skippedUnchanged)
        } /
            1_000_000.0

        if (System.getenv("VELOCITY_BENCH") == "1") {
            println("V4 active=" + bsRepo.getAllActiveEvidences().size)
            val hits = List(40) {
                measureNanoTime { check(tfPipeline.runIncrementalUpdate().skippedUnchanged) }
            }.sorted()
            println("V4 sameInstant medianNs=${(hits[19] + hits[20]) / 2} p95Ns=${hits[37]}")
        }
        fakeUtc.addAndGet(50_000L)
        seedAnimeRange(startIdx = animeCount + 1, count = 1, featureId = "theme.strategic_conflict")
        bsPipeline.runIncrementalUpdate(forceRebuild = false)
        val singleIncMs = measureNanoTime {
            val r = tfPipeline.runIncrementalUpdate(forceRebuild = false)
            assertTrue(r.updated)
        } /
            1_000_000.0

        val readProfileMs = measureNanoTime {
            val p = tfPipeline.getProfile()
            assertNotNull(p)
        } /
            1_000_000.0

        val consumerScoreMs = measureNanoTime {
            val consumer = tfPipeline.getTasteRankConsumer()
            val vec = mapOf(
                "theme.strategic_conflict" to 0.9f,
                "genre.action" to 0.7f,
                "genre.drama" to 0.6f,
            )
            repeat(500) {
                consumer.scoreContentVector(vec)
            }
        } /
            1_000_000.0

        val dbGrowthBytes = (tempDbFile.length() - initialDbBytes).coerceAtLeast(0L)
        println(
            "TASTEFUSION_BENCHMARK: anime=$animeCount fullRebuildMs=${"%.2f".format(fullRebuildMs)} " +
                "noOpMs=${"%.2f".format(noOpMs)} singleIncMs=${"%.2f".format(singleIncMs)} " +
                "readProfileMs=${"%.2f".format(readProfileMs)} " +
                "score500CandidatesMs=${"%.2f".format(consumerScoreMs)} " +
                "dbGrowthBytes=$dbGrowthBytes",
        )
        assertTrue(noOpMs < fullRebuildMs)
    }

    private suspend fun seedAnimeRange(startIdx: Int, count: Int, featureId: String?) {
        val baseUtc = fakeUtc.get()
        val featuresCycle = listOf(
            "theme.political_intrigue",
            "theme.strategic_conflict",
            "theme.survival",
            "theme.investigation",
        )
        for (idx in startIdx until (startIdx + count)) {
            val animeKey = "anilist:${9000 + idx}"
            val fid = featureId ?: featuresCycle[idx % featuresCycle.size]
            val events = (0 until 4).map { j ->
                YtieEventEnvelope(
                    eventId = "tf-ev-$idx-$j-$baseUtc",
                    eventType =
                    if (j % 2 == 0) YtieEventType.DETAILS_VISIT_END else YtieEventType.SEARCH_RESULT_SELECTED,
                    occurredAtUtcMs = baseUtc + idx * 1_000L + j * 100L,
                    timezoneOffsetMinutes = 0,
                    timezoneId = "UTC",
                    elapsedRealtimeMs = j * 100L,
                    appSessionId = "tf-app-${idx % 10}",
                    canonicalAnimeKey = animeKey,
                    localAnimeId = (9000 + idx).toLong(),
                    anilistId = 9000 + idx,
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
                    playbackSessionId = "tf-pb-$idx-$baseUtc",
                    appSessionId = "tf-app-${idx % 10}",
                    canonicalAnimeKey = animeKey,
                    localAnimeId = (9000 + idx).toLong(),
                    anilistId = 9000 + idx,
                    episodeKey = "ep:$idx:1",
                    localEpisodeId = (idx * 10 + 1).toLong(),
                    sourceId = 17L,
                    editionKey = "ed:sub",
                    startedAtUtcMs = baseUtc + idx * 1_000L + 500L,
                    endedAtUtcMs = baseUtc + idx * 1_000L + 1_400_500L,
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
            csRepo.saveHierarchicalContent(
                HierarchicalAnimeContent(
                    anime = AnimeContentProfile(
                        canonicalAnimeKey = animeKey,
                        identity = CanonicalAnimeIdentity(animeKey, 9000 + idx),
                        preferredTitle = "Show $idx",
                        genres = listOf("Action", "Drama"),
                        features = listOf(
                            ContentFeatureObservation(
                                featureId = fid,
                                dimension = TaxonomyDimension.NARRATIVE_THEME,
                                relevance = 0.85f,
                                confidence = 0.88f,
                                provenance = MetadataProvenance(
                                    "tf-bench",
                                    MetadataOriginKind.PROVIDER_STRUCTURED,
                                    ExtractionMethod.STRUCTURED_TAG_MAP,
                                    lastRefreshedUtcMs = baseUtc,
                                    applicableLevel =
                                    ContentLevel.ANIME,
                                ),
                            ),
                            ContentFeatureObservation(
                                featureId = "genre.action",
                                dimension = TaxonomyDimension.GENRE,
                                relevance = 0.70f,
                                confidence = 0.90f,
                                provenance = MetadataProvenance(
                                    "tf-bench",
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
    }

    @Test
    fun trackerTasteSnapshotFeedsAnimeAndMangaAndRespectsLocalPrecedenceAndToggle() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val snapshotDir = File(context.cacheDir, "tracker_taste_it_${System.nanoTime()}").apply { mkdirs() }
        try {
            val snapshotStore = eu.kanade.tachiyomi.data.ytie.tracker.TrackerTasteSnapshotStore(snapshotDir)
            val snapshot = eu.kanade.tachiyomi.data.ytie.tracker.TrackerTasteSnapshot(
                syncedAtUtcMs = 1_760_000_123_000L,
                connectedTrackerIds = listOf(2L),
                animeEntries = listOf(
                    eu.kanade.tachiyomi.data.ytie.tracker.TrackerTasteEntry(
                        trackerId = 2L,
                        trackerName = "AniList",
                        mediaType = eu.kanade.tachiyomi.data.ytie.tracker.TrackerMediaType.ANIME,
                        remoteId = 1001L,
                        anilistId = 1001L,
                        title = "Action Classic",
                        status = eu.kanade.tachiyomi.data.ytie.tracker.TrackerTasteStatus.REPEATING,
                        normalizedScore = 90.0,
                        progress = 12,
                        genres = listOf("Action"),
                    ),
                    eu.kanade.tachiyomi.data.ytie.tracker.TrackerTasteEntry(
                        trackerId = 2L,
                        trackerName = "AniList",
                        mediaType = eu.kanade.tachiyomi.data.ytie.tracker.TrackerMediaType.ANIME,
                        remoteId = 1002L,
                        anilistId = 1002L,
                        title = "Dropped Romance",
                        status = eu.kanade.tachiyomi.data.ytie.tracker.TrackerTasteStatus.DROPPED,
                        normalizedScore = 25.0,
                        progress = 2,
                        genres = listOf("Romance"),
                    ),
                ),
                mangaEntries = listOf(
                    eu.kanade.tachiyomi.data.ytie.tracker.TrackerTasteEntry(
                        trackerId = 2L,
                        trackerName = "AniList",
                        mediaType = eu.kanade.tachiyomi.data.ytie.tracker.TrackerMediaType.MANGA,
                        remoteId = 2001L,
                        anilistId = 2001L,
                        title = "Sci-Fi Manga",
                        status = eu.kanade.tachiyomi.data.ytie.tracker.TrackerTasteStatus.COMPLETED,
                        normalizedScore = 92.0,
                        progress = 40,
                        genres = listOf("Sci-Fi"),
                    ),
                    eu.kanade.tachiyomi.data.ytie.tracker.TrackerTasteEntry(
                        trackerId = 2L,
                        trackerName = "AniList",
                        mediaType = eu.kanade.tachiyomi.data.ytie.tracker.TrackerMediaType.MANGA,
                        remoteId = 2002L,
                        anilistId = 2002L,
                        title = "Dropped Comedy Manga",
                        status = eu.kanade.tachiyomi.data.ytie.tracker.TrackerTasteStatus.DROPPED,
                        normalizedScore = 30.0,
                        progress = 3,
                        genres = listOf("Comedy"),
                    ),
                ),
            )
            assertTrue(snapshotStore.save(snapshot))

            val animePipeline = TasteFusionPipeline(
                ytieRepository = ytieRepo,
                contentSenseRepository = csRepo,
                behaviourSenseRepository = bsRepo,
                tasteFusionRepository = tfRepo,
                animeRepository = AnimeRepositoryImpl(handler),
                ytiePreferences = prefs,
                feedbackRepository = feedbackRepo,
                recommendationPreferences = recPrefs,
                ytieEngine = ytieEngine,
                nowUtcMs = { fakeUtc.get() },
                trackerTasteSnapshotStore = snapshotStore,
            )

            // Local explicit DISLIKE on anilist:1001 must beat tracker REPEATING/90%
            feedbackRepo.toggle(
                target = eu.kanade.domain.feedback.FeedbackTarget(
                    animeKey = "anilist:1001",
                    anilistId = 1001,
                    features = mapOf("genres" to listOf("action")),
                ),
                selected = eu.kanade.domain.feedback.Reaction.DISLIKE,
            )

            prefs.useTrackerTaste().set(true)
            assertTrue(animePipeline.runIncrementalUpdate().updated)
            val animeProfile = tfRepo.getProfile()!!
            assertTrue(animeProfile.featurePreferences.values.any { it.affinity > 0f })
            assertTrue(animeProfile.featurePreferences.values.any { it.affinity < 0f })
            assertEquals("DISLIKE", animeProfile.explicitPreferences.explicitAnimeReactions["anilist:1001"])
            assertEquals("DISLIKE", animeProfile.explicitPreferences.explicitAnimeReactions["anilist:1002"])
            assertFalse("anilist:1001" in animeProfile.explicitPreferences.favoriteAnimeKeys)

            // Fresh sync timestamp must bypass stale checkpoint and recompute
            snapshotStore.save(snapshot.copy(syncedAtUtcMs = snapshot.syncedAtUtcMs + 10_000L))
            assertTrue(animePipeline.runIncrementalUpdate().updated)

            // Disabling useTrackerTaste clears tracker cold-start features
            prefs.useTrackerTaste().set(false)
            assertTrue(animePipeline.runIncrementalUpdate().updated)
            val disabledAnimeProfile = tfRepo.getProfile()!!
            assertNull(disabledAnimeProfile.explicitPreferences.explicitAnimeReactions["anilist:1002"])
            assertTrue(disabledAnimeProfile.featurePreferences.isEmpty())

            // Manga ReadingStore parity check
            val owner = eu.kanade.tachiyomi.data.profile.LocalProfileStore(context)
            val base = eu.kanade.domain.base.BasePreferences(context, InMemoryPreferenceStore())
            val incognito = io.mockk.mockk<eu.kanade.domain.source.manga.interactor.GetMangaIncognitoState>()
            io.mockk.every { incognito.await(any()) } returns false
            val mangaStore = ReadingStore(
                db = handler,
                owner = owner,
                prefs = prefs,
                base = base,
                cache = rankCache,
                anime = tfRepo,
                incognito = incognito,
                feedbackRepositoryProvider = { feedbackRepo },
                trackerTasteSnapshotStore = snapshotStore,
            )

            prefs.useTrackerTaste().set(true)
            prefs.transfer().set(false)
            // Explicit local manga DISLIKE on manga:anilist:2001 wins over tracker LIKE/92%
            feedbackRepo.toggle(
                target = eu.kanade.domain.feedback.FeedbackTarget(
                    animeKey = "manga:anilist:2001",
                    anilistId = 2001,
                    features = mapOf("genres" to listOf("sci-fi")),
                ),
                selected = eu.kanade.domain.feedback.Reaction.DISLIKE,
            )
            val mangaProfile = mangaStore.project().profile
            assertTrue(mangaProfile.featurePreferences.values.any { it.affinity > 0f })
            assertTrue(mangaProfile.featurePreferences.values.any { it.affinity < 0f })
            assertEquals("DISLIKE", mangaProfile.explicitPreferences.explicitAnimeReactions["anilist_manga:2001"])
            assertEquals("DISLIKE", mangaProfile.explicitPreferences.explicitAnimeReactions["anilist_manga:2002"])

            prefs.useTrackerTaste().set(false)
            val disabledMangaProfile = mangaStore.project().profile
            assertTrue(disabledMangaProfile.featurePreferences.isEmpty())
            assertNull(disabledMangaProfile.explicitPreferences.explicitAnimeReactions["anilist_manga:2002"])
        } finally {
            snapshotDir.deleteRecursively()
        }
    }
}
