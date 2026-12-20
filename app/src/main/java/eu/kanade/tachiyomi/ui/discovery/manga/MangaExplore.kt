package eu.kanade.tachiyomi.ui.discovery.manga

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.core.model.ScreenModel
import cafe.adriel.voyager.core.model.screenModelScope
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.domain.base.BasePreferences
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.presentation.home.AnimeContentRail
import eu.kanade.presentation.home.HeroArtwork
import eu.kanade.presentation.theme.*
import eu.kanade.tachiyomi.data.reading.ReadingStore
import eu.kanade.tachiyomi.metadata.anilist.AnilistMedia
import eu.kanade.tachiyomi.metadata.anilist.AnilistRateLimitException
import eu.kanade.tachiyomi.ui.discovery.DiscoveryAdaptiveGrid
import eu.kanade.tachiyomi.ui.discovery.DiscoveryLoadingSkeleton
import eu.kanade.tachiyomi.ui.entries.manga.CanonicalMangaMatcher
import eu.kanade.tachiyomi.ui.home.HomeMediaItem
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import tachiyomi.domain.entries.manga.interactor.GetLibraryManga
import tachiyomi.domain.tasterank.service.TasteRankEngine
import tachiyomi.domain.tasterank.service.rankReadingCatalog
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

@Composable
internal fun MangaExplore(model: MangaExploreModel, openSources: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var region by rememberSaveable { mutableStateOf(MangaRegionFilter.ALL) }
    var category by rememberSaveable { mutableStateOf(MangaExploreCategory.FOR_YOU) }
    var genre by rememberSaveable { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize().background(CinematicTokens.Canvas).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Explore", Modifier.weight(1f), style = CinematicTokens.ScreenHeadingStyle)
            TextButton(onClick = openSources) { Text("Sources") }
        }
        CinematicSearchField(query, { query = it }, "Search AniList manga", Modifier.padding(horizontal = 16.dp))
        Filters(MangaRegionFilter.entries, region, { it.displayName }) { region = it }
        Filters(MangaExploreCategory.entries, category, { it.displayName }) {
            category = it
            if (it != MangaExploreCategory.GENRES) genre = null
        }
        if (category == MangaExploreCategory.GENRES) {
            Filters(listOf(null) + mangaGenres, genre, { it ?: "All genres" }) { genre = it }
        }
        key(query.trim(), region, category, genre) {
            CatalogueResults(model, CatalogueFilter(query.trim(), region, category, genre))
        }
    }
}

@Composable
private fun <T> Filters(options: List<T>, selected: T, label: (T) -> String, select: (T) -> Unit) {
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(options) { option -> CinematicFilterChip(option == selected, { select(option) }, label(option)) }
    }
}

internal data class CatalogueFilter(
    val query: String,
    val region: MangaRegionFilter,
    val category: MangaExploreCategory,
    val genre: String?,
) {
    val editorial get() = category == MangaExploreCategory.FOR_YOU && query.isEmpty()
}

// Keep only the current query and its loaded pages while Voyager parks this tab.
internal class MangaExploreModel(
    private val repository: MangaCatalogRepository = MangaCatalogRepository.SHARED_INSTANCE,
) : ScreenModel {
    var filter by mutableStateOf<CatalogueFilter?>(null)
        private set
    var feed by mutableStateOf(MangaExploreFeed())
        private set
    var rows by mutableStateOf(emptyList<AnilistMedia>())
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var loading by mutableStateOf(false)
        private set
    var more by mutableStateOf(false)
        private set
    private var page = 1
    private var request: Job? = null

    fun select(next: CatalogueFilter) {
        if (filter == next) return
        request?.cancel()
        filter = next
        page = 1
        rows = emptyList()
        feed = MangaExploreFeed()
        more = false
        loading = false
        load()
    }

    fun load(retry: Boolean = false) {
        val selected = filter ?: return
        if (loading) return
        val (query, region, category, genre) = selected
        loading = true
        error = null
        request = screenModelScope.launch {
            try {
                if (query.isNotEmpty() && page == 1) delay(350)
                if (selected.editorial) {
                    feed = withContext(Dispatchers.IO) { repository.getExploreFeed(region, genre, retry) }
                } else {
                    val next = withContext(Dispatchers.IO) {
                        if (query.isEmpty()) {
                            repository.getSectionPage(category, region, genre, page)
                        } else {
                            val sort = if (category == MangaExploreCategory.FOR_YOU) listOf("SEARCH_MATCH") else category.apiSort
                            repository.searchCatalogue(query, region, genre, category.apiStatus, page, sort = sort)
                        }
                    }
                    rows = (rows + next).distinctBy { it.id }
                    more = next.size == MangaCatalogRepository.GRID_PER_PAGE
                    page++
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ensureActive()
                error = if (e is AnilistRateLimitException) "AniList is busy. Try again in ${e.retryAfterSeconds ?: 60}s."
                    else "Couldn’t load AniList."
            } finally {
                if (isActive) loading = false
            }
        }
    }
}

@Composable
private fun CatalogueResults(model: MangaExploreModel, filter: CatalogueFilter) {
    LaunchedEffect(filter) { model.select(filter) }
    if (model.filter != filter) {
        DiscoveryLoadingSkeleton()
        return
    }
    val navigator = LocalNavigator.currentOrThrow
    val editorial = filter.editorial
    val feed = model.feed
    val rows = model.rows
    val error = model.error
    val loading = model.loading
    val media = remember(feed, rows) { (if (editorial) feed.allDistinct else rows).associateBy { it.id } }
    val open: (HomeMediaItem) -> Unit = { item ->
        media[item.anilistId]?.let { navigator.push(CatalogueDetails(it.id)) }
    }
    if (error != null || feed.isOfflineFallback) {
        TextButton(onClick = { model.load(retry = true) }, enabled = !loading) { Text("${error ?: "Showing cached titles."} Retry") }
    }
    when {
        media.isEmpty() && loading -> DiscoveryLoadingSkeleton()
        media.isEmpty() && error == null -> CinematicEmptyState(title = "No matching manga")
        media.isEmpty() -> Unit
        editorial -> {
            val picks = catalogueMatches(feed.allDistinct)
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(20.dp),
                contentPadding = PaddingValues(bottom = 32.dp + LocalFloatingPillPadding.current),
            ) {
                feed.featured?.let { item { CatalogueHero(it, open) } }
                if (picks.isNotEmpty()) item { AnimeContentRail("Matches your taste", picks, open, showExplanation = true) }
                listOf(
                    "Trending" to feed.trending, "Popular" to feed.popular, "Top rated" to feed.topRated,
                    "Currently publishing" to feed.publishing, "Upcoming" to feed.upcoming,
                ).forEach { (title, works) ->
                    if (works.isNotEmpty()) item { AnimeContentRail(title, works.map { it.toMangaHomeItem() }, open) }
                }
            }
        }
        else -> DiscoveryAdaptiveGrid(
            rows.map { it.toMangaHomeItem() },
            open,
            { model.load() },
            loading,
            model.more && error == null,
            contentPadding = PaddingValues(
                start = CinematicTokens.OuterMarginPhone,
                end = CinematicTokens.OuterMarginPhone,
                top = 12.dp,
                bottom = 24.dp + LocalFloatingPillPadding.current,
            ),
        )
    }
}

@Composable
private fun catalogueMatches(pool: List<AnilistMedia>): List<HomeMediaItem> {
    val store = remember { Injekt.get<ReadingStore>() }
    val incognito by remember { Injekt.get<BasePreferences>().incognitoMode().changes() }.collectAsState(true)
    if (incognito || !store.hasCurrentOwner()) return emptyList()
    val picks by produceState(emptyList<HomeMediaItem>(), pool) {
        val library = Injekt.get<GetLibraryManga>().subscribe()
        val saved = Injekt.get<SourcePreferences>().savedMangaCatalogue().changes()
        store.revision.collectLatest {
            val profiles = if (store.prefs.transfer().get()) store.animeProfiles() else flowOf(null)
            combine(profiles, library, saved, store.prefs.rawEventRetentionDays().changes()) { _, works, bookmarks, _ ->
                works.map { CanonicalMangaMatcher.normalizeTitle(it.manga.title) }.toSet() to
                    bookmarks.map { it.substringBefore(':') }.toSet()
            }.collectLatest { (titles, ids) ->
                value = emptyList()
                value = withContext(Dispatchers.Default) {
                    val profile = store.project().profile
                    val eligible = pool.filter { work ->
                        work.id.toString() !in ids && work.allTitles().none { CanonicalMangaMatcher.normalizeTitle(it) in titles }
                    }
                    val result = TasteRankEngine().rankReadingCatalog(eligible.map { it.toReadingCatalogCandidate() }, profile)
                    result.ranked.mapNotNull { row ->
                        val content = row.candidate.content
                        val reason = content.deduplicatedFeatures.firstOrNull {
                            it.featureId in profile.explicitPreferences.preferredFeatureIds
                        }?.displayName ?: row.breakdown.positiveMatches.firstOrNull() ?: return@mapNotNull null
                        eligible.find { it.id == content.anilistId }?.toMangaHomeItem(reason)
                    }.take(12)
                }
            }
        }
    }
    return picks
}

@Composable
internal fun CatalogueHero(media: AnilistMedia, open: (HomeMediaItem) -> Unit) {
    val item = media.toMangaHomeItem()
    Box(Modifier.fillMaxWidth().height(260.dp).clickable { open(item) }) {
        HeroArtwork(item, Modifier.matchParentSize())
        Column(
            Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, CinematicTokens.Canvas)))
                .padding(16.dp),
            verticalArrangement = Arrangement.Bottom,
        ) {
            Text("Featured · AniList", color = CinematicTokens.AccentGoldText)
            Text(item.title, style = MaterialTheme.typography.headlineSmall, maxLines = 2)
            item.format?.let { Text(it, color = CinematicTokens.TextSecondary) }
        }
    }
}
