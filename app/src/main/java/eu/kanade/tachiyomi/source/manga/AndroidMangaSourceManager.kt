package eu.kanade.tachiyomi.source.manga

import android.content.Context
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.tachiyomi.extension.manga.MangaExtensionManager
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.MangaSource
import eu.kanade.tachiyomi.source.online.HttpSource
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import tachiyomi.domain.source.manga.model.StubMangaSource
import tachiyomi.domain.source.manga.repository.MangaStubSourceRepository
import tachiyomi.domain.source.manga.service.MangaSourceManager
import tachiyomi.source.local.entries.manga.LocalMangaSource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.util.concurrent.ConcurrentHashMap

class AndroidMangaSourceManager(
    context: Context,
    private val extensionManager: MangaExtensionManager,
    private val sourceRepository: MangaStubSourceRepository,
    preferences: SourcePreferences = Injekt.get(),
) : MangaSourceManager {
    private val local = LocalMangaSource(context, Injekt.get(), Injekt.get())
    private val disabled = preferences.disabledMangaSources()
    private val stubs = ConcurrentHashMap<Long, StubMangaSource>()
    private val installed = extensionManager.installedExtensionsFlow

    override val isInitialized: StateFlow<Boolean>
        get() {
            extensionManager.start()
            return extensionManager.isInitialized
        }

    // Keep hidden sources visible in the management list so they can be re-enabled.
    override val catalogueSources: Flow<List<CatalogueSource>> = installed
        .onStart { extensionManager.start() }
        .map { listOf(local) + it.flatMap { ext -> ext.sources }.filterIsInstance<CatalogueSource>() }

    init {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope.launch {
            sourceRepository.subscribeAllManga().collect { sources -> sources.forEach { stubs[it.id] = it } }
        }
        scope.launch {
            installed.collectLatest { extensions ->
                extensions.flatMap { it.sources }.forEach {
                    sourceRepository.upsertStubMangaSource(it.id, it.lang, it.name)
                }
            }
        }
    }

    override fun get(sourceKey: Long): MangaSource? {
        if (sourceKey == LocalMangaSource.ID) return local
        return getOnlineSources().find { it.id == sourceKey }
    }

    override fun getOrStub(sourceKey: Long) = get(sourceKey) ?: stubs.getOrPut(sourceKey) {
        runBlocking { sourceRepository.getStubMangaSource(sourceKey) } ?: StubMangaSource(sourceKey, "", "")
    }

    override fun getOnlineSources(): List<HttpSource> {
        extensionManager.start()
        return installed.value.flatMap { it.sources }.filterIsInstance<HttpSource>()
            .filterNot { it.id.toString() in disabled.get() }
    }

    override fun getCatalogueSources() = listOf(local) + getOnlineSources()
    override fun getStubSources() = stubs.values.filter { get(it.id) == null }
}
