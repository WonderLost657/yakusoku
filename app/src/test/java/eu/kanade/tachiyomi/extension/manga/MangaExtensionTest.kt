package eu.kanade.tachiyomi.extension.manga

import android.app.Application
import android.content.pm.*
import android.os.Bundle
import androidx.test.core.app.ApplicationProvider
import eu.kanade.domain.extension.manga.interactor.TrustMangaExtension
import eu.kanade.domain.source.manga.interactor.ToggleMangaSource
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.tachiyomi.data.cache.ChapterCache
import eu.kanade.tachiyomi.data.database.models.manga.ChapterImpl
import eu.kanade.tachiyomi.extension.manga.api.MangaExtensionApi
import eu.kanade.tachiyomi.extension.manga.api.repoBase
import eu.kanade.tachiyomi.extension.manga.model.MangaExtension
import eu.kanade.tachiyomi.extension.manga.model.MangaLoadResult
import eu.kanade.tachiyomi.extension.manga.util.MangaExtensionLoader
import eu.kanade.tachiyomi.source.MangaSourcePreferenceScope
import eu.kanade.tachiyomi.source.manga.AndroidMangaSourceManager
import eu.kanade.tachiyomi.source.manga.getNameForMangaInfo
import eu.kanade.tachiyomi.source.model.Filter
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.ui.reader.loader.HttpPageLoader
import eu.kanade.tachiyomi.ui.reader.model.ReaderChapter
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.serialization.json.Json
import mihon.domain.extensionrepo.model.ExtensionRepo
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import org.yakusoku.fixture.manga.Catalogue
import tachiyomi.core.common.preference.InMemoryPreferenceStore
import tachiyomi.domain.source.manga.model.StubMangaSource
import tachiyomi.domain.source.manga.repository.MangaStubSourceRepository
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.addSingleton
import android.graphics.BitmapFactory
import org.robolectric.annotation.GraphicsMode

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
    private val index = """[{"name":"Tachiyomi: Orbit","pkg":"$pkg","apk":"orbit.apk","lang":"en","code":2,"version":"1.5.2","nsfw":0}]"""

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

    @Test fun rejectsInvalidPackages() {
        assertEquals(1.4, loader.apiVersion("1.4.31"))
        assertEquals(1.5, loader.apiVersion("1.5.1"))
        listOf("1.6.1", "14.0.1", "1.4", "NaN.1", "1.45.1").forEach { assertNull(loader.apiVersion(it)) }
        assertTrue(loader.compatible(info()))
        assertFalse(loader.compatible(info().apply { reqFeatures = null }))
        assertFalse(loader.compatible(info().apply { applicationInfo!!.metaData = null }))
        assertFalse(loader.compatible(info().apply { applicationInfo!!.metaData.putInt("tachiyomi.extension.nsfw", 1) }))
    }

    @Test fun indexAndRepoConsent() {
        assertEquals(base, repoBase("$base/index.min.json"))
        assertNull(repoBase("http://fixture.invalid/index.min.json"))
        assertNull(repoBase("$base/index.min.json?token=x"))
        val api = MangaExtensionApi()
        assertEquals("$base/apk/orbit.apk", api.getApkUrl(api.parseIndex(Json, index, base).single()))
        assertTrue(api.parseIndex(Json, index.replace("orbit.apk", "../bad.apk"), base).isEmpty())
        assertTrue(api.parseIndex(Json, index.replace("1.5.2", "1.9.2"), base).isEmpty())
        assertTrue(api.parseIndex(Json, index.replace("nsfw\":0", "nsfw\":1"), base).isEmpty())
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
        val ext = MangaExtension.Installed("Orbit", pkg, "1.5.2", 2, 1.5, "en", false, null, listOf(source), null, isShared = true)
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
    @Test fun catalogueThroughReaderQueueAndDecode() = runBlocking {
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
        val reader = ReaderChapter(ChapterImpl().apply {
            id = 1
            manga_id = 1
            url = chapter.url
            name = chapter.name
        })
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
