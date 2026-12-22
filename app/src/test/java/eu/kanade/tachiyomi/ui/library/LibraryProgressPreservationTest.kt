package eu.kanade.tachiyomi.ui.library

import cafe.adriel.voyager.core.annotation.InternalVoyagerApi
import cafe.adriel.voyager.core.model.ScreenModelStore
import eu.kanade.domain.base.BasePreferences
import eu.kanade.domain.items.episode.interactor.SetSeenStatus
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.ui.library.anime.AnimeLibraryScreenModel
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.single
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.InMemoryPreferenceStore
import tachiyomi.core.common.preference.TriState
import tachiyomi.domain.category.anime.interactor.GetVisibleAnimeCategories
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.entries.anime.interactor.GetLibraryAnime
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.library.anime.LibraryAnime
import tachiyomi.domain.library.anime.model.AnimeLibrarySort
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.domain.source.anime.service.AnimeSourceManager
import tachiyomi.domain.track.anime.interactor.GetTracksPerAnime
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.addSingleton

@OptIn(ExperimentalCoroutinesApi::class, InternalVoyagerApi::class)
class LibraryProgressPreservationTest {
    private class Harness(val mainDispatcher: TestDispatcher) {
        val holder = "saved-library-test-${java.util.UUID.randomUUID()}"
        val preferences = LibraryPreferences(InMemoryPreferenceStore())
        val library = MutableStateFlow(
            listOf(
                LibraryAnime(
                    Anime.create().copy(id = 1, source = 0L, title = "Alpha", favorite = true), 0, 12, 0, 0, 0, 0,
                    0, 1234,
                ),
                LibraryAnime(
                    Anime.create().copy(id = 2, source = 0L, title = "Zulu", favorite = true), 0, 12, 12, 0, 0, 0,
                    0, 5678,
                ),
            ),
        )
        val categories = MutableStateFlow(listOf(Category(0, "Default", 0, AnimeLibrarySort.default.flag, false)))
        val seen = mockk<SetSeenStatus>(relaxed = true)
        val model: AnimeLibraryScreenModel
        init {
            val source = mockk<AnimeSourceManager>(relaxed = true)
            every { source.getOrStub(any()) } answers {
                mockk<eu.kanade.tachiyomi.animesource.AnimeSource>(
                    relaxed =
                    true,
                )
            }
            every { source.get(any()) } returns mockk(relaxed = true)
            every { source.getOnlineSources() } returns emptyList()
            val base = BasePreferences(mockk(relaxed = true), InMemoryPreferenceStore())
            Injekt.addSingleton<BasePreferences>(base)
            Injekt.addSingleton<LibraryPreferences>(preferences)
            Injekt.addSingleton(source)
            Injekt.addSingleton(eu.kanade.domain.source.service.SourcePreferences(InMemoryPreferenceStore()))
            val getLibrary = mockk<GetLibraryAnime>()
            every { getLibrary.subscribe() } returns library
            val getCategories =
                mockk<GetVisibleAnimeCategories>()
            every { getCategories.subscribe() } returns categories
            val tracks = mockk<GetTracksPerAnime>()
            every { tracks.subscribe() } returns flowOf(emptyMap())
            val trackers =
                mockk<TrackerManager>()
            every { trackers.loggedInTrackersFlow() } returns flowOf(emptyList())
            model = ScreenModelStore.getOrPut(holder, null) {
                AnimeLibraryScreenModel(
                    getLibrary,
                    getCategories,
                    tracks,
                    mockk(relaxed = true),
                    seen,
                    mockk(relaxed = true),
                    mockk(relaxed = true),
                    preferences,
                    mockk(relaxed = true),
                    mockk(relaxed = true),
                    source,
                    mockk(relaxed = true),
                    trackers,
                )
            }
        }
        suspend fun ready(predicate: () -> Boolean = { !model.state.value.isLoading }) {
            withTimeout(5000) {
                while (!predicate()) {
                    mainDispatcher.scheduler.advanceTimeBy(100)
                    mainDispatcher.scheduler.runCurrent()
                    delay(10)
                }
            }
        }
        fun titles() = model.state.value.getAnimelibItemsByPage(0).map { it.libraryAnime.anime.title }
    }
    private fun check(block: suspend (Harness) -> Unit) = runBlocking {
        val mainDispatcher = UnconfinedTestDispatcher()
        Dispatchers.setMain(mainDispatcher)
        val h = Harness(mainDispatcher)
        try {
            h.ready()
            block(h)
        } finally {
            ScreenModelStore.onDisposeNavigator(h.holder)
            Dispatchers.resetMain()
        }
    }

    @Test fun `saved library loads directly and real search filters saved anime`() = check { h ->
        assertEquals(listOf("Alpha", "Zulu"), h.titles())
        h.model.search("Alpha")
        h.ready { h.titles() == listOf("Alpha") }
        h.model.search(null)
        h.ready { h.titles().size == 2 }
    }

    @Test fun `library filters and sorting remain reactive`() = check { h ->
        h.preferences.filterUnseen().set(TriState.ENABLED_IS)
        h.ready { h.titles() == listOf("Alpha") }
        h.preferences.filterUnseen().set(TriState.DISABLED)
        h.categories.value = listOf(
            h.categories.value.single().copy(
                flags = AnimeLibrarySort(
                    AnimeLibrarySort.Type.Alphabetical,
                    AnimeLibrarySort.Direction.Descending,
                ).flag,
            ),
        )
        h.ready { h.titles() == listOf("Zulu", "Alpha") }
    }

    @Test fun `saved download filter does not hide streaming titles`() = check { h ->
        h.preferences.filterDownloadedAnime().set(TriState.ENABLED_IS)
        h.model.search("Alpha")
        h.ready { h.titles() == listOf("Alpha") }
        assertFalse(h.model.state.value.hasActiveFilters)
    }

    @Test
    fun `library management selection still marks episodes through existing service`() = check { h ->
        val anime = h.library.value.first()
        h.model.toggleSelection(anime)
        assertTrue(h.model.state.value.selectionMode)
        h.model.markSeenSelection(true)
        withTimeout(15000) {
            while (h.model.state.value.selectionMode) delay(10)
        }
        coVerify(timeout = 15000) { h.seen.await(anime = anime.anime, seen = true) }
        assertEquals(0L, h.library.value.first().seenCount)
        assertEquals(1234L, h.library.value.first().lastSeen)
    }
}
