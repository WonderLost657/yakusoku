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

/**
 * Renders YTIE-ranked AniList manga recommendations on Manga Home.
 */
@Composable
internal fun MangaMatches(
    model: MangaHomeScreenModel,
    items: List<HomeMediaItem>,
    isPersonalized: Boolean,
    onItemClick: (HomeMediaItem) -> Unit,
    modifier: Modifier = Modifier,
    showReasons: Boolean = true,
) {
    val state by model.state.collectAsState()
    if (items.isEmpty()) return
    val effectivePersonalized = isPersonalized && !state.incognitoMode
    val effectiveShowReasons = showReasons && effectivePersonalized
    val displayItems = remember(items, effectiveShowReasons) {
        if (effectiveShowReasons) items else items.map { it.copy(explanation = null) }
    }
    PickedForYourTasteSection(
        title = if (effectivePersonalized) "Picked for your taste" else "Recommended for you",
        items = displayItems,
        showReasons = effectiveShowReasons,
        showRowReasons = effectiveShowReasons,
        onItemClick = onItemClick,
        modifier = modifier,
    )
}

/**
 * Ranks an explicit list of local/source [MangaShowcaseItem] candidates against [ReadingStore].
 * Manga Home does not pass extension-scraped candidates here; used for non-Home surfaces and tests.
 */
@Composable
internal fun MangaMatches(
    model: MangaHomeScreenModel,
    surface: String,
    modifier: Modifier = Modifier,
    showReasons: Boolean = true,
    candidates: List<MangaShowcaseItem> = emptyList(),
) {
    val state by model.state.collectAsState()
    if (state.incognitoMode) return
    val store = remember { Injekt.get<ReadingStore>() }
    val navigator = LocalNavigator.currentOrThrow
    val visit = rememberSaveable { UUID.randomUUID().toString() }
    val pool = remember(candidates, state.continueReading) {
        val excluded = state.continueReading.map { it.mangaId }
        candidates
            .distinctBy { it.manga.readingKey() }
            .filter { it.manga.id !in excluded }
    }
    if (pool.isEmpty()) return
    val matches by produceState(emptyList<MangaShowcaseItem>(), pool) {
        value = emptyList()
        store.revision.collectLatest {
            val transfer = store.prefs.transfer().get()
            val profiles = if (transfer) store.animeProfiles() else flowOf(null)
            combine(
                profiles,
                store.prefs.rawEventRetentionDays().changes(),
                store.prefs.reading().changes(),
            ) { profile, days, reading -> Triple(profile, days, reading) }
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
