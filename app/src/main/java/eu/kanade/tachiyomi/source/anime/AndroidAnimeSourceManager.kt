package eu.kanade.tachiyomi.source.anime

import android.content.Context
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import eu.kanade.tachiyomi.data.download.anime.AnimeDownloadManager
import eu.kanade.tachiyomi.extension.anime.AnimeExtensionManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.source.anime.model.StubAnimeSource
import tachiyomi.domain.source.anime.repository.AnimeStubSourceRepository
import tachiyomi.domain.source.anime.service.AnimeSourceManager
import tachiyomi.source.local.entries.anime.LocalAnimeSource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import uy.kohesive.injekt.injectLazy
import java.util.concurrent.ConcurrentHashMap

class AndroidAnimeSourceManager(
    private val context: Context,
    private val extensionManager: AnimeExtensionManager,
    private val sourceRepository: AnimeStubSourceRepository,
) : AnimeSourceManager {

    private val _isInitialized = MutableStateFlow(false)
    override val isInitialized: StateFlow<Boolean> = _isInitialized.asStateFlow()

    private val downloadManager: AnimeDownloadManager by injectLazy()

    private val scope = CoroutineScope(Job() + Dispatchers.IO)

    private val sourcesMapFlow = MutableStateFlow(ConcurrentHashMap<Long, AnimeSource>())

    private val stubSourcesMap = ConcurrentHashMap<Long, StubAnimeSource>()

    override val sources: Flow<List<AnimeSource>> = sourcesMapFlow.map { it.values.toList() }

    init {
        // Built-in sources only: Local anime
        val builtInSources = ConcurrentHashMap<Long, AnimeSource>(
            mapOf(
                LocalAnimeSource.ID to LocalAnimeSource(
                    context,
                    Injekt.get(),
                    Injekt.get(),
                    Injekt.get(),
                    Injekt.get(),
                    Injekt.get(),
                ),
            ),
        )
        sourcesMapFlow.value = builtInSources
        _isInitialized.value = true

        scope.launch {
            extensionManager.installedExtensionsFlow
                .collectLatest { installedExtensions ->
                    val newSourcesMap = ConcurrentHashMap<Long, AnimeSource>(builtInSources)
                    installedExtensions.sortedBy { it.pkgName }.forEach { extension ->
                        extension.sources.forEach sourceLoop@{ source ->
                            if (newSourcesMap.putIfAbsent(source.id, source) != null) {
                                logcat(LogPriority.WARN) {
                                    "Ignoring duplicate anime source ID ${source.id} from extension ${extension.pkgName}"
                                }
                                return@sourceLoop
                            }
                            registerStubSource(
                                StubAnimeSource(id = source.id, lang = source.lang, name = source.name),
                            )
                        }
                    }
                    sourcesMapFlow.value = newSourcesMap
                }
        }

        scope.launch {
            sourceRepository.subscribeAllAnime()
                .collectLatest { sources ->
                    stubSourcesMap.clear()
                    sources.forEach { stubSourcesMap[it.id] = it }
                }
        }
    }

    override fun get(sourceKey: Long): AnimeSource? {
        return sourcesMapFlow.value[sourceKey]
    }

    override fun getOrStub(sourceKey: Long): AnimeSource {
        return sourcesMapFlow.value[sourceKey] ?: stubSourcesMap.getOrPut(sourceKey) {
            runBlocking { createStubSource(sourceKey) }
        }
    }

    override fun getAll(): List<AnimeSource> = sourcesMapFlow.value.values.toList()

    override fun getOnlineSources(): List<AnimeHttpSource> {
        return sourcesMapFlow.value.values.filterIsInstance<AnimeHttpSource>()
    }

    override fun getStubSources(): List<StubAnimeSource> {
        val onlineSourceIds = getAll().map { it.id }
        return stubSourcesMap.values.filterNot { it.id in onlineSourceIds }
    }

    private fun registerStubSource(source: StubAnimeSource) {
        scope.launch {
            val dbSource = sourceRepository.getStubAnimeSource(source.id)
            if (dbSource == source) return@launch
            sourceRepository.upsertStubAnimeSource(source.id, source.lang, source.name)
            if (dbSource != null) {
                downloadManager.renameSource(dbSource, source)
            }
        }
    }

    private suspend fun createStubSource(id: Long): StubAnimeSource {
        if (id == 1571236147208399860L) {
            return StubAnimeSource(id = id, lang = "en", name = "AnimeKai (Unavailable)")
        }
        sourceRepository.getStubAnimeSource(id)?.let {
            return it
        }
        return StubAnimeSource(id = id, lang = "", name = "")
    }
}
