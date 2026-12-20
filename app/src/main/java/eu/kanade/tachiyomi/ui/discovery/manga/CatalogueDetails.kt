package eu.kanade.tachiyomi.ui.discovery.manga

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import coil3.compose.AsyncImage
import eu.kanade.domain.base.BasePreferences
import eu.kanade.domain.entries.manga.model.toDomainManga
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.data.reading.ReadingStore
import eu.kanade.tachiyomi.extension.manga.MangaExtensionManager
import eu.kanade.tachiyomi.metadata.anilist.AnilistMedia
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.ui.browse.anime.extension.ExtensionHubScreen
import eu.kanade.tachiyomi.ui.entries.manga.CanonicalMangaMatcher
import eu.kanade.tachiyomi.ui.entries.manga.MangaAdaptiveSourceSelector
import eu.kanade.tachiyomi.ui.entries.manga.MangaMatchOutcome
import eu.kanade.tachiyomi.ui.entries.manga.MangaScreen
import eu.kanade.tachiyomi.ui.entries.manga.MangaSourceSearchQueries
import kotlinx.coroutines.*
import tachiyomi.domain.entries.manga.interactor.NetworkToLocalManga
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.presentation.core.components.material.Scaffold
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

internal class SavedCatalogue : Screen() {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val saved by remember { Injekt.get<SourcePreferences>().savedMangaCatalogue().changes() }.collectAsState(emptySet())
        Scaffold(topBar = { AppBar(title = "Saved catalogue titles", navigateUp = { navigator.pop() }) }) { padding ->
            LazyColumn(Modifier.padding(padding).padding(horizontal = 16.dp)) {
                item { Text("Saved on this device · No reading source required") }
                items(saved.sortedBy { it.substringAfter(':') }) { entry ->
                    val id = entry.substringBefore(':').toIntOrNull() ?: return@items
                    TextButton(onClick = { navigator.push(CatalogueDetails(id)) }) { Text(entry.substringAfter(':')) }
                }
            }
        }
    }
}

internal class CatalogueDetails(private val id: Int) : Screen() {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val repository = MangaCatalogRepository.SHARED_INSTANCE
        var retry by remember { mutableIntStateOf(0) }
        var failed by remember { mutableStateOf(false) }
        var work by remember(id) { mutableStateOf(repository.candidatePool.value.find { it.id == id }) }
        LaunchedEffect(id, retry) {
            if (work != null) return@LaunchedEffect
            failed = false
            try {
                work = withContext(Dispatchers.IO) { repository.getDetails(id) }
                failed = work == null
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                failed = true
            }
        }
        Scaffold(
            topBar = { AppBar(title = "Manga details", navigateUp = { navigator.pop() }) },
            containerColor = CinematicTokens.Canvas,
        ) { padding ->
            LazyColumn(Modifier.padding(padding), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val media = work
                if (media == null) {
                    item {
                        if (failed) TextButton(onClick = { retry++ }) { Text("Metadata unavailable · Retry") }
                        else LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                    return@LazyColumn
                }
                media.bannerImageUrl?.let { item { AsyncImage(it, null, Modifier.fillMaxWidth().height(160.dp), contentScale = ContentScale.Crop) } }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        AsyncImage(media.coverImageUrl, null, Modifier.width(112.dp).aspectRatio(0.7f), contentScale = ContentScale.Crop)
                        Column {
                            Text(media.preferredTitle, style = MaterialTheme.typography.headlineSmall)
                            Text(listOfNotNull(media.toMangaHomeItem().format, media.format, media.countryOfOrigin,
                                media.averageScore?.let { "$it%" }).distinct().joinToString(" · "))
                            val bookmarks = remember { Injekt.get<SourcePreferences>().savedMangaCatalogue() }
                            val saved by remember { bookmarks.changes() }.collectAsState(bookmarks.get())
                            val existing = saved.find { it.startsWith("$id:") }
                            TextButton(onClick = {
                                if (Injekt.get<ReadingStore>().hasCurrentOwner()) {
                                    bookmarks.set(if (existing == null) saved + "$id:${media.preferredTitle}" else saved - existing)
                                }
                            }) { Text(if (existing == null) "Save to Library" else "Remove saved title") }
                        }
                    }
                }
                item { ReadingSources(media) }
                item {
                    Text(media.genres.joinToString(" · "), color = CinematicTokens.AccentGoldText)
                    media.staff.forEach { Text(listOfNotNull(it.role, it.name).joinToString(" · ")) }
                }
                media.description?.let { item { Text(it) } }
                items(media.relations) { relation ->
                    val label = "${relation.relationType.replace('_', ' ')} · ${relation.title}"
                    if (relation.type == "MANGA" && relation.format != "NOVEL") {
                        TextButton(onClick = { navigator.push(CatalogueDetails(relation.id)) }) { Text(label) }
                    } else Text(label)
                }
            }
        }
    }
}

internal sealed interface CatalogueMatchResult {
    data class Matched(val manga: SManga) : CatalogueMatchResult
    data class Unmatched(val outcome: MangaMatchOutcome) : CatalogueMatchResult
}

internal suspend fun matchCatalogueWork(media: AnilistMedia, source: CatalogueSource): SManga? {
    return (matchCatalogueWorkOutcome(media, source) as? CatalogueMatchResult.Matched)?.manga
}

internal suspend fun matchCatalogueWorkOutcome(
    media: AnilistMedia,
    source: CatalogueSource,
    boundUrl: String? = null,
): CatalogueMatchResult {
    val cleanBound = boundUrl?.takeIf { it.isNotBlank() }
    if (cleanBound != null) {
        val seed = SManga.create().apply {
            url = cleanBound
            title = media.preferredTitle
        }
        val details = source.getMangaUpdate(seed, emptyList(), fetchDetails = true, fetchChapters = false).manga
        return CatalogueMatchResult.Matched(details.apply { this.url = cleanBound })
    }

    val target = Manga.create().copy(
        title = media.preferredTitle,
        author = media.staff.filter { it.role?.contains("Story", true) == true }.joinToString { it.name },
        artist = media.staff.filter { it.role?.contains("Art", true) == true }.joinToString { it.name },
    )
    val queries = MangaSourceSearchQueries.build(
        primaryTitle = media.preferredTitle,
        englishTitle = media.englishTitle,
        romajiTitle = media.romajiTitle,
        synonyms = media.synonyms,
    )
    val outcome = MangaSourceSearchQueries.searchWithCascade(
        source = source,
        queries = queries,
        target = target,
        verifiedAliases = media.allTitles(),
    )
    if (outcome !is MangaMatchOutcome.Matched) {
        return CatalogueMatchResult.Unmatched(outcome)
    }
    val match = outcome.candidate
    val url = match.url.takeIf { it.isNotBlank() }
        ?: return CatalogueMatchResult.Unmatched(MangaMatchOutcome.NotFound(emptyList()))
    val details = source.getMangaUpdate(match, emptyList(), fetchDetails = true, fetchChapters = false).manga
    if (!CanonicalMangaMatcher.verifyDetailsCompatible(target, details, media.allTitles())) {
        return CatalogueMatchResult.Unmatched(MangaMatchOutcome.NotFound(listOf(match)))
    }
    return CatalogueMatchResult.Matched(details.apply { this.url = url })
}

@Composable
private fun ReadingSources(media: AnilistMedia) {
    val navigator = LocalNavigator.currentOrThrow
    val manager = remember { Injekt.get<MangaExtensionManager>() }
    val prefs = remember { Injekt.get<SourcePreferences>() }
    val store = remember { Injekt.get<ReadingStore>() }
    LaunchedEffect(manager) { manager.start() }
    val installed by manager.installedExtensionsFlow.collectAsState()
    val ready by manager.isInitialized.collectAsState()
    val disabled by remember { prefs.disabledMangaSources().changes() }.collectAsState(prefs.disabledMangaSources().get())
    val languages by remember { prefs.mangaLanguages().changes() }.collectAsState(prefs.mangaLanguages().get())
    val automatic by remember { prefs.autoSelectPreferredMangaSource().changes() }.collectAsState(false)
    val incognito by remember { Injekt.get<BasePreferences>().incognitoMode().changes() }.collectAsState(true)
    val consent by remember { store.prefs.reading().changes() }.collectAsState(false)
    val manual = remember { prefs.catalogueMangaSource(media.id) }
    var choice by remember { mutableLongStateOf(manual.get()) }
    var manualBinding by remember { mutableStateOf<Pair<Long, SManga>?>(null) }
    val eligible = remember(installed, disabled, languages) {
        MangaAdaptiveSourceSelector.eligibleSources(installed, disabled, languages, false).filterIsInstance<eu.kanade.tachiyomi.source.online.HttpSource>()
    }
    var attempt by remember { mutableIntStateOf(0) }
    key(eligible, choice, automatic, incognito, consent, attempt) {
        var result by remember { mutableStateOf<Pair<CatalogueSource, SManga>?>(null) }
        var message by remember { mutableStateOf("Choose a reading source") }
        var busy by remember { mutableStateOf(false) }
        var manualCandidates by remember { mutableStateOf<List<SManga>>(emptyList()) }
        var manualSourceId by remember { mutableStateOf<Long?>(null) }
        var isManualSearching by remember { mutableStateOf(false) }
        var manualSearchError by remember { mutableStateOf<String?>(null) }
        var manualSearchJob by remember { mutableStateOf<Job?>(null) }
        val scope = rememberCoroutineScope()
        LaunchedEffect(Unit) {
            if (eligible.isEmpty() || !store.hasCurrentOwner()) return@LaunchedEffect
            val activeManual = manualBinding?.takeIf { it.first == choice }
            if (activeManual != null) {
                val src = eligible.find { it.id == activeManual.first }
                if (src != null) {
                    result = src to activeManual.second
                    return@LaunchedEffect
                }
            }
            busy = true
            try {
                val candidates = when {
                    choice != -1L -> eligible.filter { it.id == choice }
                    !automatic || incognito || !consent -> return@LaunchedEffect
                    else -> MangaAdaptiveSourceSelector.rankCandidates(
                        installed, store.successfulSourceUsageStats(), disabled, languages, false, eligible,
                    ).mapNotNull { it.source as? CatalogueSource }.take(3)
                }
                message = if (candidates.isEmpty()) "Selected source unavailable" else "No unambiguous match"
                for (source in candidates) {
                    try {
                        val savedUrl = prefs.catalogueMangaProviderUrl(media.id, source.id).get().takeIf { it.isNotBlank() }
                        val outcome = withContext(Dispatchers.IO) {
                            withTimeoutOrNull(8_000) { matchCatalogueWorkOutcome(media, source, savedUrl) }
                        }
                        when (outcome) {
                            is CatalogueMatchResult.Matched -> {
                                result = source to outcome.manga
                                manualCandidates = emptyList()
                                manualSourceId = null
                                manualSearchError = null
                                break
                            }
                            is CatalogueMatchResult.Unmatched -> {
                                if (choice != -1L) {
                                    manualSourceId = source.id
                                    manualCandidates = when (val inner = outcome.outcome) {
                                        is MangaMatchOutcome.Ambiguous -> inner.candidates
                                        is MangaMatchOutcome.NotFound -> inner.candidates
                                        is MangaMatchOutcome.Matched -> listOf(inner.candidate)
                                    }
                                    message = if (outcome.outcome is MangaMatchOutcome.Ambiguous) {
                                        "Multiple possible matches found"
                                    } else {
                                        "No unambiguous match"
                                    }
                                }
                            }
                            null -> {
                                if (choice != -1L) {
                                    manualSourceId = source.id
                                    manualCandidates = emptyList()
                                    message = "Search timed out"
                                }
                            }
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        message = "Source lookup failed"
                        if (choice != -1L) {
                            manualSourceId = source.id
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                message = "Automatic selection unavailable. Choose a source."
            } finally {
                busy = false
            }
        }
        Column {
            Text("Reading sources", style = MaterialTheme.typography.titleMedium)
            when {
                !ready -> LinearProgressIndicator()
                eligible.isEmpty() -> TextButton(onClick = { navigator.push(ExtensionHubScreen(true)) }) {
                    Text("No eligible source · Extension Hub")
                }
                else -> {
                    if (busy) LinearProgressIndicator()
                    val found = result
                    if (!busy && found == null) Text(message)
                    if (found != null) {
                        val (source, manga) = found
                        Button(enabled = !busy, onClick = {
                            busy = true
                            scope.launch {
                                try {
                                    if (!store.hasCurrentOwner() || manager.getExtensionPackage(source.id) == null ||
                                        source.id.toString() in prefs.disabledMangaSources().get()) return@launch
                                    val local = Injekt.get<NetworkToLocalManga>().await(manga.toDomainManga(source.id))
                                    ensureActive()
                                    check(local.id > 0)
                                    if (!incognito && manga.url.isNotBlank()) {
                                        prefs.mangaProviderUrl(local.id, source.id).set(manga.url)
                                    }
                                    if (store.hasCurrentOwner()) navigator.push(MangaScreen(local.id, fromSource = true))
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (_: Exception) {
                                    result = null
                                    message = "Couldn’t open this source"
                                } finally {
                                    busy = false
                                }
                            }
                        }) { Text("View chapters · ${source.name} (${source.lang})") }
                    }
                    eu.kanade.presentation.entries.manga.components.MangaSourcePicker(
                        selectedSourceId = choice.takeIf { it != -1L } ?: found?.first?.id,
                        availableSources = eligible,
                        mangaTitle = media.preferredTitle,
                        resetLabel = "Clear manual choice",
                        isLoading = busy,
                        errorText = if (!busy && found == null && manualSourceId != null) message else null,
                        manualCandidates = manualCandidates,
                        manualSourceId = manualSourceId,
                        isManualSearching = isManualSearching,
                        manualSearchError = manualSearchError,
                        onSourceSelected = { id ->
                            if (store.hasCurrentOwner()) {
                                manualBinding = null
                                choice = id ?: -1L
                                attempt++
                                if (!incognito) {
                                    if (id == null) manual.delete() else manual.set(id)
                                }
                            }
                        },
                        onSearchManualCandidates = { srcId, query ->
                            val source = eligible.find { it.id == srcId } ?: return@MangaSourcePicker
                            val trimmed = query.trim()
                            if (trimmed.isEmpty()) return@MangaSourcePicker
                            manualSearchJob?.cancel()
                            manualSourceId = srcId
                            isManualSearching = true
                            manualSearchError = null
                            manualSearchJob = scope.launch {
                                try {
                                    val page = withContext(Dispatchers.IO) {
                                        withTimeoutOrNull(8_000) {
                                            source.getSearchManga(1, trimmed, source.getFilterList())
                                        }
                                    }
                                    if (page == null) {
                                        manualCandidates = emptyList()
                                        manualSearchError = "Search timed out. Try another query."
                                    } else {
                                        manualCandidates = page.mangas
                                            .filter { it.url.isNotBlank() && it.title.isNotBlank() }
                                            .distinctBy { it.url }
                                    }
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (_: Exception) {
                                    manualCandidates = emptyList()
                                    manualSearchError = "Source search failed. Try again."
                                } finally {
                                    isManualSearching = false
                                }
                            }
                        },
                        onSelectManualCandidate = { srcId, candidate ->
                            if (!store.hasCurrentOwner()) return@MangaSourcePicker
                            val source = eligible.find { it.id == srcId } ?: return@MangaSourcePicker
                            manualBinding = srcId to candidate
                            choice = srcId
                            result = source to candidate
                            manualCandidates = emptyList()
                            manualSourceId = null
                            manualSearchError = null
                            if (!incognito) {
                                manual.set(srcId)
                                prefs.catalogueMangaProviderUrl(media.id, srcId).set(candidate.url)
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
internal fun SavedCatalogueLink() {
    val navigator = LocalNavigator.currentOrThrow
    val saved by remember { Injekt.get<SourcePreferences>().savedMangaCatalogue().changes() }.collectAsState(emptySet())
    if (saved.isNotEmpty()) TextButton(onClick = { navigator.push(SavedCatalogue()) }) {
        Text("Saved catalogue titles (${saved.size})")
    }
}
