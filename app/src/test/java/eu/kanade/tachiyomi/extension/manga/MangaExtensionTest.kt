package eu.kanade.tachiyomi.extension.manga

import android.app.Application
import android.content.pm.ApplicationInfo
import android.content.pm.FeatureInfo
import android.content.pm.PackageInfo
import android.content.pm.Signature
import android.content.pm.SigningInfo
import android.graphics.BitmapFactory
import android.os.Bundle
import androidx.test.core.app.ApplicationProvider
import eu.kanade.domain.extension.manga.interactor.TrustMangaExtension
import eu.kanade.domain.source.manga.interactor.ToggleMangaSource
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.tachiyomi.data.cache.ChapterCache
import eu.kanade.tachiyomi.data.database.models.manga.ChapterImpl
import eu.kanade.tachiyomi.extension.manga.api.MangaExtensionApi
import eu.kanade.tachiyomi.extension.manga.api.NetworkMangaExtensionStore
import eu.kanade.tachiyomi.extension.manga.api.repoBase
import eu.kanade.tachiyomi.extension.manga.model.MangaExtension
import eu.kanade.tachiyomi.extension.manga.model.MangaLoadFailure
import eu.kanade.tachiyomi.extension.manga.model.MangaLoadResult
import eu.kanade.tachiyomi.extension.manga.util.MangaExtensionLoader
import eu.kanade.tachiyomi.source.MangaSourcePreferenceScope
import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.source.SourceFactory
import eu.kanade.tachiyomi.source.manga.AndroidMangaSourceManager
import eu.kanade.tachiyomi.source.manga.getNameForMangaInfo
import eu.kanade.tachiyomi.source.model.Filter
import eu.kanade.tachiyomi.source.model.FilterList
import eu.kanade.tachiyomi.source.model.MangasPage
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.source.model.SMangaUpdate
import eu.kanade.tachiyomi.source.online.HttpSource
import eu.kanade.tachiyomi.ui.reader.loader.HttpPageLoader
import eu.kanade.tachiyomi.ui.reader.model.ReaderChapter
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.encodeToByteArray
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.protobuf.ProtoBuf
import mihon.domain.extensionrepo.model.ExtensionRepo
import okio.Buffer
import okio.buffer
import okio.gzip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import org.robolectric.annotation.GraphicsMode
import org.yakusoku.fixture.manga.Catalogue
import tachiyomi.core.common.preference.InMemoryPreferenceStore
import tachiyomi.domain.source.manga.model.StubMangaSource
import tachiyomi.domain.source.manga.repository.MangaStubSourceRepository
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.addSingleton

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@Config(sdk = [35], application = Application::class)
class MangaExtensionTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val prefs = SourcePreferences(InMemoryPreferenceStore())
    private val trust = TrustMangaExtension(prefs)
    private val manager = MangaExtensionManager(context, prefs, trust) { _, _ -> Catalogue::class.java.classLoader!! }
    private val loader = MangaExtensionLoader
    private val base = "https://fixture.invalid"
    private val pkg = "org.yakusoku.fixture.manga"
    private val index =
        """[{"name":"Tachiyomi: Orbit","pkg":"$pkg","apk":"orbit.apk","lang":"en","code":2,"version":"1.5.2","nsfw":0}]"""

    private fun info(code: Long = 2, key: Byte = 1) = PackageInfo().apply {
        packageName = pkg
        longVersionCode = code
        versionName = "1.5.$code"
        signingInfo = SigningInfo().also { shadowOf(it).setSignatures(arrayOf(Signature(byteArrayOf(key)))) }
        reqFeatures = arrayOf(FeatureInfo().apply { name = "tachiyomi.extension" })
        applicationInfo = ApplicationInfo().apply {
            packageName = pkg
            enabled = true
            sourceDir = "/test/fixture.apk"
            nonLocalizedLabel = "Orbit"
            metaData = Bundle().apply {
                putInt("tachiyomi.extension.nsfw", 0)
                putString("tachiyomi.extension.class", ".Catalogue")
            }
        }
    }

    @Test fun rejectsInvalidPackagesAndClassifiesDiagnostics() {
        assertEquals(1.4, loader.apiVersion("1.4.31"))
        assertEquals(1.5, loader.apiVersion("1.5.1"))
        assertEquals(1.6, loader.apiVersion("1.6.7"))
        listOf("1.3.0", "1.7.0", "14.0.1", "1.4", "NaN.1", "1.45.1", "1.60.2", null).forEach {
            assertNull(loader.apiVersion(it))
        }
        assertTrue(loader.compatible(info()))
        assertTrue(loader.compatible(info().apply { versionName = "1.6.1" }))
        assertTrue(
            loader.compatible(
                info().apply {
                    versionName = "2.1.0"
                    applicationInfo!!.metaData.apply {
                        putFloat("tachiyomix.extensionLib", 1.6f)
                        putInt("tachiyomix.contentWarning", 0)
                    }
                },
            ),
        )

        assertFalse(
            loader.compatible(
                info().apply {
                    versionName =
                        null
                    applicationInfo!!.metaData.putString("tachiyomix.extensionLib", "1.6")
                },
            ),
        )
        assertFalse(loader.compatible(info().apply { reqFeatures = null }))
        assertFalse(loader.compatible(info().apply { applicationInfo!!.metaData = null }))
        assertFalse(
            loader.compatible(
                info().apply {
                    applicationInfo!!.metaData.putInt(
                        "tachiyomi.extension.nsfw",
                        1,
                    )
                },
            ),
        )
        assertFalse(
            loader.compatible(
                info().apply {
                    applicationInfo!!.metaData.putInt(
                        "tachiyomix.contentWarning",
                        1,
                    )
                },
            ),
        )

        val unsupportedApi = loader.loadMangaExtension(
            context,
            info().apply { versionName = "1.7.0" },
            trust,
        ) as MangaLoadResult.Error
        assertTrue(unsupportedApi.failure is MangaLoadFailure.UnsupportedApiVersion)

        val missingMeta = loader.loadMangaExtension(
            context,
            info().apply { applicationInfo!!.metaData.remove("tachiyomi.extension.class") },
            trust,
        ) as MangaLoadResult.Error
        assertTrue(missingMeta.failure is MangaLoadFailure.MissingRequiredMetadata)

        val contentRestricted = loader.loadMangaExtension(
            context,
            info().apply { applicationInfo!!.metaData.putInt("tachiyomi.extension.nsfw", 1) },
            trust,
        ) as MangaLoadResult.Error
        assertTrue(contentRestricted.failure is MangaLoadFailure.ContentRestriction)

        val malformedVersion = loader.loadMangaExtension(
            context,
            info().apply { versionName = "1.4" },
            trust,
        ) as MangaLoadResult.Error
        assertTrue(malformedVersion.failure is MangaLoadFailure.InvalidPackage)

        val badSigner = loader.loadMangaExtension(
            context,
            info().apply { signingInfo = null },
            trust,
        ) as MangaLoadResult.Error
        assertTrue(badSigner.failure is MangaLoadFailure.InvalidPackage)
    }

    @Test fun loadsExtensionsLib16ContractsAndMultiSourceFactory() = runBlocking {
        val lib16Pkg = "org.yakusoku.fixture.manga16"
        val lib16Info = info().apply {
            packageName = lib16Pkg
            versionName = "1.6.4"
            applicationInfo!!.apply {
                packageName = lib16Pkg
                metaData = Bundle().apply {
                    putString("tachiyomix.name", "Orbit 1.6")
                    putFloat("tachiyomix.extensionLib", 1.6f)
                    putInt("tachiyomi.extension.nsfw", 0)
                    putInt("tachiyomix.contentWarning", 0)
                    putString("tachiyomi.extension.class", MultiSourceFactory16::class.java.name)
                }
            }
        }
        val untrusted = loader.loadMangaExtension(context, lib16Info, trust) as MangaLoadResult.Untrusted
        assertEquals("Orbit 1.6", untrusted.extension.name)
        assertEquals(1.6, untrusted.extension.libVersion, 0.001)
        trust.trust(
            loader.identity(
                lib16Pkg,
                lib16Info.longVersionCode,
                untrusted.extension.signatureHash,
                lib16Info.lastUpdateTime,
            ),
        )

        val loaded = loader.loadMangaExtension(
            context,
            lib16Info,
            trust,
        ) { _, _ -> MultiSourceFactory16::class.java.classLoader!! } as MangaLoadResult.Success
        assertEquals(2, loaded.extension.sources.size)
        assertEquals("all", loaded.extension.lang)
        val firstSource = loaded.extension.sources.first() as HttpSource
        assertEquals("https://home.fixture.invalid", firstSource.getHomeUrl())
        val update = firstSource.getMangaUpdate(
            SManga.create().apply {
                url = "/s1"
                title = "Work"
            },
            emptyList(),
            fetchDetails = true,
            fetchChapters = true,
        )
        assertEquals("tag-1", update.manga.memo["fixture.key"]?.let { (it as JsonPrimitive).content })
        assertEquals("c-1", update.chapters.single().memo["chapter.key"]?.let { (it as JsonPrimitive).content })
        val page = Page("/p1", "https://fixture.invalid/p1.png")
        assertEquals(0, page.index)
        assertEquals("https://fixture.invalid/p1.png", page.imageUrl)

        val badInterfaceInfo = info().apply {
            packageName = "org.yakusoku.fixture.badiface"
            applicationInfo!!.metaData.putString("tachiyomi.extension.class", InvalidInterfaceFixture::class.java.name)
        }
        trust.trust(
            loader.identity(
                "org.yakusoku.fixture.badiface",
                badInterfaceInfo.longVersionCode,
                loader.signer(badInterfaceInfo)!!,
                badInterfaceInfo.lastUpdateTime,
            ),
        )
        val badInterfaceResult = loader.loadMangaExtension(context, badInterfaceInfo, trust) { _, _ ->
            InvalidInterfaceFixture::class.java.classLoader!!
        } as MangaLoadResult.Error
        assertTrue(badInterfaceResult.failure is MangaLoadFailure.UnsupportedSourceInterface)

        val throwingInitInfo = info().apply {
            packageName = "org.yakusoku.fixture.throwinit"
            applicationInfo!!.metaData.putString("tachiyomi.extension.class", ThrowingInitFixture::class.java.name)
        }
        trust.trust(
            loader.identity(
                "org.yakusoku.fixture.throwinit",
                throwingInitInfo.longVersionCode,
                loader.signer(throwingInitInfo)!!,
                throwingInitInfo.lastUpdateTime,
            ),
        )
        val throwingInitResult = loader.loadMangaExtension(context, throwingInitInfo, trust) { _, _ ->
            ThrowingInitFixture::class.java.classLoader!!
        } as MangaLoadResult.Error
        assertTrue(throwingInitResult.failure is MangaLoadFailure.ExtensionInitFailure)
        assertFalse(throwingInitResult.failure.userMessage.contains("secret-token"))
        assertFalse(throwingInitResult.failure.userMessage.contains("https://private.invalid"))
    }

    @Test fun indexAndRepoConsent() {
        assertEquals(base, repoBase("$base/index.min.json"))
        assertEquals(base, repoBase("$base/repo.json"))
        assertNull(repoBase("http://fixture.invalid/index.min.json"))
        assertNull(repoBase("$base/index.min.json?token=x"))
        val api = MangaExtensionApi()
        assertEquals("$base/apk/orbit.apk", api.getApkUrl(api.parseIndex(Json, index, base).single()))
        assertEquals(
            "$base/apk/orbit16.apk",
            api.getApkUrl(
                api.parseIndex(
                    Json,
                    index.replace("1.5.2", "1.6.2").replace("orbit.apk", "orbit16.apk"),
                    base,
                ).single(),
            ),
        )
        assertTrue(api.parseIndex(Json, index.replace("orbit.apk", "../bad.apk"), base).isEmpty())
        assertTrue(api.parseIndex(Json, index.replace("1.5.2", "1.9.2"), base).isEmpty())
        assertTrue(api.parseIndex(Json, index.replace("nsfw\":0", "nsfw\":1"), base).isEmpty())

        val diag = api.parseIndexWithDiagnostics(
            Json,
            """[
                {"name":"Safe 1.6","pkg":"org.yakusoku.safe","apk":"safe.apk","lang":"en","code":1,"version":"1.6.1","nsfw":0},
                {"name":"Restricted","pkg":"org.yakusoku.nsfw","apk":"nsfw.apk","lang":"en","code":1,"version":"1.6.1","nsfw":1},
                {"name":"Future","pkg":"org.yakusoku.future","apk":"future.apk","lang":"en","code":1,"version":"1.7.0","nsfw":0}
            ]""",
            base,
        )
        assertEquals(1, diag.extensions.size)
        assertEquals(1, diag.diagnostic.contentRestrictedCount)
        assertEquals(1, diag.diagnostic.unsupportedApiCount)

        val store = NetworkMangaExtensionStore(
            name = "Keiyoushi Fixture",
            badgeLabel = "FIX",
            signingKey = loader.signer(info())!!,
            extensionList = NetworkMangaExtensionStore.ExtensionList(
                listOf(
                    NetworkMangaExtensionStore.Extension(
                        name = "Safe V2",
                        packageName = "org.yakusoku.v2.safe",
                        resources = NetworkMangaExtensionStore.Resources(
                            apkUrl = "https://cdn.fixture.invalid/safe-v1.6.3.apk",
                            iconUrl = "https://cdn.fixture.invalid/safe.png",
                        ),
                        extensionLib = "1.6",
                        versionCode = 106003,
                        versionName = "1.6.3",
                        contentWarning = NetworkMangaExtensionStore.ContentWarning.SAFE,
                        sources = listOf(
                            NetworkMangaExtensionStore.Source(
                                id = 42L,
                                name = "Safe V2",
                                language = "en",
                                homeUrl = "https://safe.invalid",
                            ),
                        ),
                    ),
                    NetworkMangaExtensionStore.Extension(
                        name = "Mixed V2",
                        packageName = "org.yakusoku.v2.mixed",
                        resources = NetworkMangaExtensionStore.Resources("mixed.apk"),
                        extensionLib = "1.6",
                        versionCode = 106001,
                        versionName = "1.6.1",
                        contentWarning = NetworkMangaExtensionStore.ContentWarning.MIXED,
                    ),
                ),
            ),
        )
        val rawPb = ProtoBuf.encodeToByteArray(store)
        val gzippedPb = Buffer().also { out ->
            okio.GzipSink(out).buffer().use { it.write(rawPb) }
        }.readByteArray()
        val parsedV2 = api.parseStoreV2(gzippedPb, base)
        assertEquals(1, parsedV2.extensions.size)
        assertEquals("org.yakusoku.v2.safe", parsedV2.extensions.single().pkgName)
        assertEquals(1.6, parsedV2.extensions.single().libVersion, 0.001)
        assertEquals("https://cdn.fixture.invalid/safe-v1.6.3.apk", api.getApkUrl(parsedV2.extensions.single()))
        assertEquals(1, parsedV2.diagnostic.contentRestrictedCount)
        val repo = ExtensionRepo(base, "Test", null, base, loader.signer(info())!!)
        manager.approveRepo(repo, true)
        assertTrue(manager.approved(repo))
        assertFalse(manager.approved(repo.copy(signingKeyFingerprint = "changed")))
        manager.approveRepo(repo, false)
        assertFalse(manager.approved(repo))
    }

    @Test fun validatesInstallAndUpdateBeforeHandoff() {
        val item = MangaExtensionApi().parseIndex(Json, index, base).single()
        val repo = ExtensionRepo(base, "Test", null, base, loader.signer(info())!!)
        assertTrue(validArchive(info(), null, item, repo))
        assertTrue(validArchive(info(), info(1), item, repo))
        assertFalse(validArchive(info(), info(), item, repo))
        assertFalse(validArchive(info(), info(1, 2), item, repo))
        assertFalse(validArchive(info(key = 2), null, item, repo))
        assertFalse(validArchive(info(), null, item.copy(pkgName = "wrong"), repo))
        assertFalse(validArchive(info(), null, item.copy(versionCode = 9), repo))
        assertFalse(validArchive(info(), null, item.copy(libVersion = 1.6), repo))
    }

    @Test fun discoversUntrustedPackageAndHandlesRemoval() = runBlocking {
        val pm = shadowOf(context.packageManager)
        pm.installPackage(info())
        manager.start()
        withTimeout(5000) { manager.isInitialized.first { it } }
        assertEquals(pkg, manager.untrustedExtensionsFlow.value.single().pkgName)
        assertTrue(manager.installedExtensionsFlow.value.isEmpty())
        manager.trust(manager.untrustedExtensionsFlow.value.single())
        withTimeout(5000) { manager.installedExtensionsFlow.first { it.isNotEmpty() } }
        assertEquals(pkg, manager.getExtensionPackage(Catalogue().id))
        manager.enable(pkg, false)
        withTimeout(5000) { manager.blocked.first { it[pkg] == "Disabled" } }
        assertNull(manager.getExtensionPackage(Catalogue().id))
        manager.enable(pkg, true)
        manager.revoke(pkg)
        withTimeout(5000) { manager.untrustedExtensionsFlow.first { it.isNotEmpty() } }
        assertNull(manager.getExtensionPackage(Catalogue().id))
        pm.removePackage(pkg)
        manager.refresh(pkg)
        withTimeout(5000) { manager.versions.first { it.isEmpty() } }
        assertTrue(manager.untrustedExtensionsFlow.value.isEmpty())
    }

    @Test fun trustIsProfileAndBuildScoped() {
        val ext = (loader.loadMangaExtension(context, info(), trust) as MangaLoadResult.Untrusted).extension
        val key = loader.identity(pkg, 2, ext.signatureHash, 0)
        trust.trust(key)
        assertTrue(trust.isTrusted(key))
        assertFalse(TrustMangaExtension(SourcePreferences(InMemoryPreferenceStore())).isTrusted(key))
        assertTrue(loader.loadMangaExtension(context, info(3), trust) is MangaLoadResult.Untrusted)
        assertTrue(loader.loadMangaExtension(context, info(key = 2), trust) is MangaLoadResult.Untrusted)
        trust.revoke(pkg)
        assertFalse(trust.isTrusted(key))
    }

    @Test fun duplicateIdsAndMediaPreferences() {
        val file = MangaSourcePreferenceScope("a").file("manga_source_7")
        assertNotEquals("source_7", file)
        assertNotEquals(file, MangaSourcePreferenceScope("b").file("manga_source_7"))
        val source = Catalogue()
        val ext = MangaExtension.Installed(
            "Orbit", pkg, "1.5.2", 2, 1.5, "en", false, null, listOf(source), null,
            isShared = true,
        )
        assertEquals(listOf(ext), listOf(ext).withoutConflicts())
        assertTrue(listOf(ext, ext.copy(pkgName = "another")).withoutConflicts().isEmpty())
        prefs.enabledLanguages().set(setOf("ja"))
        prefs.mangaLanguages().set(setOf("en"))
        assertEquals(setOf("ja"), prefs.enabledLanguages().get())
        ToggleMangaSource(prefs).await(source.id, false)
        assertTrue(source.id.toString() in prefs.disabledMangaSources().get())
        assertFalse(source.id.toString() in prefs.disabledAnimeSources().get())
        Injekt.addSingleton(prefs)
        assertEquals(source.name, source.getNameForMangaInfo())
    }

    @Test fun registersMangaSourceDisablesAndFallsBackToStub() = runBlocking {
        Injekt.addSingleton(mockk<tachiyomi.source.local.io.manga.LocalMangaSourceFileSystem>(relaxed = true))
        Injekt.addSingleton(mockk<tachiyomi.source.local.image.manga.LocalMangaCoverManager>(relaxed = true))
        val stubRepo = mockk<MangaStubSourceRepository>(relaxed = true)
        val expectedStub = StubMangaSource(Catalogue().id, "en", "Controlled catalogue")
        coEvery { stubRepo.subscribeAllManga() } returns flowOf(listOf(expectedStub))
        coEvery { stubRepo.getStubMangaSource(expectedStub.id) } returns expectedStub
        val sourceManager = AndroidMangaSourceManager(context, manager, stubRepo, prefs)

        shadowOf(context.packageManager).installPackage(info())
        sourceManager.isInitialized.first { it }
        assertNull(sourceManager.get(expectedStub.id))
        assertTrue(sourceManager.getOrStub(expectedStub.id) is StubMangaSource)

        manager.trust(manager.untrustedExtensionsFlow.value.single())
        withTimeout(5000) { sourceManager.catalogueSources.first { list -> list.any { it.id == expectedStub.id } } }
        assertEquals(expectedStub.id, sourceManager.get(expectedStub.id)?.id)
        coVerify { stubRepo.upsertStubMangaSource(expectedStub.id, "en", "Controlled catalogue") }

        ToggleMangaSource(prefs).await(expectedStub.id, false)
        assertNull(sourceManager.get(expectedStub.id))
        assertTrue(sourceManager.getOrStub(expectedStub.id) is StubMangaSource)

        ToggleMangaSource(prefs).await(expectedStub.id, true)
        assertEquals(expectedStub.id, sourceManager.get(expectedStub.id)?.id)

        manager.revoke(pkg)
        withTimeout(5000) { manager.untrustedExtensionsFlow.first { it.isNotEmpty() } }
        assertNull(sourceManager.get(expectedStub.id))
        assertTrue(sourceManager.getOrStub(expectedStub.id) is StubMangaSource)
    }

    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Test
    fun catalogueThroughReaderQueueAndDecode() = runBlocking {
        val source = Catalogue()
        val first = source.getPopularManga(1)
        assertTrue(first.hasNextPage)
        assertEquals("/2", source.getPopularManga(2).mangas.single().url)
        assertEquals("/2", source.getLatestUpdates(1).mangas.single().url)
        val filters = source.getFilterList()
        (filters.first() as Filter.CheckBox).state = true
        assertEquals("/2", source.getSearchManga(1, "orbit", filters).mangas.single().url)
        assertTrue(source.getSearchManga(1, "miss", filters).mangas.isEmpty())
        val work = source.getMangaDetails(first.mangas.single())
        assertEquals("Fixture", work.author)
        val chapter = source.getChapterList(work).single()
        val reader = ReaderChapter(
            ChapterImpl().apply {
                id = 1
                manga_id = 1
                url = chapter.url
                name = chapter.name
            },
        )
        val cache = ChapterCache(context, Json, "owner")
        val pages = HttpPageLoader(reader, source, cache, prefs)
        try {
            val list = pages.getPages()
            assertEquals(6, list.size)
            list.forEach { it.chapter = reader }
            reader.state = ReaderChapter.State.Loaded(list)
            val job = launch { pages.loadPage(list.first()) }
            withTimeout(5000) { list[4].statusFlow.first { it == Page.State.READY || it == Page.State.ERROR } }
            job.cancelAndJoin()
            assertEquals(Page.State.READY, list[4].status)
            assertEquals(Page.State.QUEUE, list[5].status)
            assertEquals(1, list.first().stream!!().use { BitmapFactory.decodeStream(it)!!.width })
            assertFalse(ChapterCache(context, Json, "other").isImageInCache(list.first().imageUrl!!))
            list.first().status = Page.State.ERROR
            pages.retryPage(list.first())
            withTimeout(5000) { list.first().statusFlow.first { it == Page.State.READY } }
            Unit
        } finally {
            pages.recycle()
        }
    }
}

class Catalogue16(
    override val id: Long = 77992001503016L,
    override val name: String = "Lib 1.6 Source",
    override val lang: String = "en",
) : HttpSource() {
    override val supportsLatest = true
    override val baseUrl = "https://fixture.invalid"
    override fun getHomeUrl() = "https://home.fixture.invalid"
    override fun getMangaUrl(manga: SManga) = "$baseUrl${manga.url}"
    override fun getChapterUrl(chapter: SChapter) = "$baseUrl${chapter.url}"

    override suspend fun getPopularManga(page: Int) = MangasPage(emptyList(), false)
    override suspend fun getLatestUpdates(page: Int) = MangasPage(emptyList(), false)
    override suspend fun getSearchManga(page: Int, query: String, filters: FilterList) = MangasPage(emptyList(), false)
    override suspend fun getMangaUpdate(
        manga: SManga,
        chapters: List<SChapter>,
        fetchDetails: Boolean,
        fetchChapters: Boolean,
    ): SMangaUpdate {
        val updatedManga = manga.copy().apply {
            memo = buildJsonObject { put("fixture.key", JsonPrimitive("tag-1")) }
        }
        val updatedChapters = listOf(
            SChapter.create().apply {
                url = "${manga.url}/c1"
                name = "Chapter 1"
                memo = buildJsonObject { put("chapter.key", JsonPrimitive("c-1")) }
            },
        )
        return SMangaUpdate(updatedManga, updatedChapters)
    }

    override suspend fun getPageList(chapter: SChapter) = listOf(Page("/p1", "https://fixture.invalid/p1.png"))
}

class MultiSourceFactory16 : SourceFactory {
    override fun createSources(): List<Source> = listOf(
        Catalogue16(id = 77992001503016L, name = "Source EN", lang = "en"),
        Catalogue16(id = 77992001503017L, name = "Source JA", lang = "ja"),
    )
}

class InvalidInterfaceFixture

class ThrowingInitFixture : SourceFactory {
    init {
        throw IllegalStateException("Boom at https://private.invalid/secret?token=secret-token")
    }

    override fun createSources(): List<Source> = emptyList()
}
