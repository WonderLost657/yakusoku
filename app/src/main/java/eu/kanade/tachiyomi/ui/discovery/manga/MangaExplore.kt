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
internal fun MangaExplore(openSources: () -> Unit) {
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
            CatalogueResults(query.trim(), region, category, genre)
        }
    }
}

@Composable
private fun <T> Filters(options: List<T>, selected: T, label: (T) -> String, select: (T) -> Unit) {
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(options) { option -> CinematicFilterChip(option == selected, { select(option) }, label(option)) }
    }
}

@Composable
private fun CatalogueResults(query: String, region: MangaRegionFilter, category: MangaExploreCategory, genre: String?) {
    val repository = MangaCatalogRepository.SHARED_INSTANCE
    val navigator = LocalNavigator.currentOrThrow
    val editorial = category == MangaExploreCategory.FOR_YOU && query.isEmpty()
    var page by remember { mutableIntStateOf(1) }
    var retry by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var more by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var feed by remember { mutableStateOf(MangaExploreFeed()) }
    var rows by remember { mutableStateOf(emptyList<AnilistMedia>()) }
    LaunchedEffect(page, retry) {
        loading = true
        error = null
        try {
            if (query.isNotEmpty() && page == 1) delay(350)
            withContext(Dispatchers.IO) {
                if (editorial) {
                    feed = repository.getExploreFeed(region, genre, retry > 0)
                } else {
                    val next = if (query.isEmpty()) {
                        repository.getSectionPage(category, region, genre, page)
                    } else {
                        repository.searchCatalogue(query, region, genre, category.apiStatus, page, sort = if (category == MangaExploreCategory.FOR_YOU) listOf("SEARCH_MATCH") else category.apiSort)
                    }
                    rows = (rows + next).distinctBy { it.id }
                    more = next.size == MangaCatalogRepository.GRID_PER_PAGE
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = if (e is AnilistRateLimitException) "AniList is busy. Try again in ${e.retryAfterSeconds ?: 60}s."
                else "Couldn’t load AniList."
        } finally {
            loading = false
        }
    }
    val media = remember(feed, rows) { (if (editorial) feed.allDistinct else rows).associateBy { it.id } }
    val open: (HomeMediaItem) -> Unit = { item ->
        media[item.anilistId]?.let { navigator.push(CatalogueDetails(it.id)) }
    }
    if (error != null || feed.isOfflineFallback) {
        TextButton(onClick = { retry++ }, enabled = !loading) { Text("${error ?: "Showing cached titles."} Retry") }
    }
    when {
        media.isEmpty() && loading -> DiscoveryLoadingSkeleton()
        media.isEmpty() && error == null -> CinematicEmptyState(title = "No matching manga")
        media.isEmpty() -> Unit
        editorial -> {
            val picks = catalogueMatches(feed.allDistinct)
            LazyColumn(verticalArrangement = Arrangement.spacedBy(20.dp), contentPadding = PaddingValues(bottom = 32.dp)) {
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
            rows.map { it.toMangaHomeItem() }, open, { page++ }, loading, more && error == null,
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
