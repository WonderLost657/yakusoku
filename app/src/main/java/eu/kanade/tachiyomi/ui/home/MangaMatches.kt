package eu.kanade.tachiyomi.ui.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.presentation.home.PickedForYourTasteSection
import eu.kanade.presentation.home.impressionModifier
import eu.kanade.presentation.home.toHomeMediaItem
import eu.kanade.tachiyomi.data.reading.ReadingStore
import eu.kanade.tachiyomi.ui.entries.manga.MangaScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.withContext
import tachiyomi.domain.behavioursense.model.ReadingKind
import tachiyomi.domain.behavioursense.model.ReadingObservation
import tachiyomi.domain.behavioursense.model.readingKey
import tachiyomi.domain.entries.manga.model.asMangaCover
import tachiyomi.domain.tasterank.service.TasteRankEngine
import tachiyomi.domain.tasterank.service.readingMatches
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.util.UUID

@Composable
internal fun MangaMatches(
    model: MangaHomeScreenModel,
    surface: String,
    modifier: Modifier = Modifier,
    showReasons: Boolean = true,
) {
    val state by model.state.collectAsState()
    if (state.incognitoMode) return
    val store = remember { Injekt.get<ReadingStore>() }
    val navigator = LocalNavigator.currentOrThrow
    val visit = rememberSaveable { UUID.randomUUID().toString() }
    val pool = remember(state.sourceCollections, state.localManga, state.libraryHighlights, state.continueReading) {
        val excluded = state.libraryHighlights.map { it.manga.id } + state.continueReading.map { it.mangaId }
        (state.sourceCollections.flatMap { it.popularItems + it.latestItems } + state.localManga)
            .distinctBy { it.manga.readingKey() }
            .filter { it.manga.id !in excluded && (surface != "Home" || it.manga.id != state.featuredItem?.manga?.id) }
    }
    if (pool.isEmpty()) return
    val matches by produceState(emptyList<MangaShowcaseItem>(), pool) {
        value = emptyList()
        store.revision.collectLatest {
            val transfer = store.prefs.transfer().get()
            val profiles = if (transfer) store.animeProfiles() else flowOf(null)
            combine(profiles, store.prefs.rawEventRetentionDays().changes()) { profile, days -> profile to days }
                .collectLatest {
                    value = emptyList()
                    value = withContext(Dispatchers.Default) {
                        val profile = store.project().profile
                        val items = pool.associateBy { it.manga.readingKey() }
                        TasteRankEngine().readingMatches(pool.map { it.manga }, profile).mapNotNull { (id, reason) ->
                            items[id]?.copy(reason = reason)
                        }
                    }
                }
        }
    }
    if (matches.isEmpty()) return
    fun observe(item: MangaShowcaseItem, kind: ReadingKind) {
        val time = System.currentTimeMillis()
        val context = "$surface:${store.prefs.transfer().get()}"
        val position = matches.indexOf(item)
        val revision = store.revision.value
        store.record {
            ReadingObservation(
                item.manga.readingKey(), item.sourceId, visit, kind, time, context = context,
                position = position, algorithm = tachiyomi.domain.tasterank.model.TasteRankSchema.ALGORITHM_VERSION,
                revision = revision,
            )
        }
    }
    val homeItems = remember(matches) { matches.map { it.toHomeMediaItem() } }
    val showcaseById = remember(matches, homeItems) {
        homeItems.zip(matches).associate { (home, showcase) -> home.id to showcase }
    }
    val coversById = remember(matches, homeItems) {
        homeItems.zip(matches).associate { (home, showcase) -> home.id to showcase.manga.asMangaCover() }
    }
    PickedForYourTasteSection(
        title = "Matches your taste",
        items = homeItems,
        showReasons = showReasons,
        showRowReasons = showReasons,
        artworkModel = { item -> coversById[item.id] },
        itemModifier = { item, _ ->
            val showcase = showcaseById[item.id]
            if (showcase != null) {
                impressionModifier(showcase) { observe(it, ReadingKind.IMPRESSION) }
            } else {
                Modifier
            }
        },
        onItemClick = { item ->
            showcaseById[item.id]?.let {
                observe(it, ReadingKind.SELECTION)
                navigator.push(MangaScreen(it.manga.id, fromSource = false))
            }
        },
        modifier = modifier,
    )
}
