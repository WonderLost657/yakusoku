package eu.kanade.tachiyomi.ui.discovery.manga

import android.app.Application
import android.os.Looper
import androidx.compose.ui.test.junit4.createComposeRule
import eu.kanade.tachiyomi.metadata.anilist.AnilistMediaDto
import eu.kanade.tachiyomi.metadata.anilist.AnilistTitleDto
import eu.kanade.tachiyomi.metadata.anilist.toDomain
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

@ConscryptMode(ConscryptMode.Mode.OFF)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class MangaExploreModelTest {
    @get:Rule val compose = createComposeRule()
    private val work = AnilistMediaDto(
        id = 42,
        type = "MANGA",
        format = "MANGA",
        countryOfOrigin = "KR",
        title = AnilistTitleDto(english = "Aster"),
        status = "NOT_YET_RELEASED",
        isAdult = false,
    ).toDomain()

    @Test fun exploreRetainsPagesAndRejectsLateFilterResults() {
        val repository = mockk<MangaCatalogRepository>()
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        coEvery { repository.getSectionPage(MangaExploreCategory.TRENDING, MangaRegionFilter.ALL, null, 1) } coAnswers {
            started.complete(Unit)
            withContext(NonCancellable) { release.await() }
            listOf(work.copy(id = 99))
        }
        coEvery { repository.getSectionPage(MangaExploreCategory.POPULAR, MangaRegionFilter.ALL, null, 1) } returns
            List(20) { work.copy(id = it) }
        coEvery { repository.getSectionPage(MangaExploreCategory.POPULAR, MangaRegionFilter.ALL, null, 2) } returns
            listOf(work)
        val model = MangaExploreModel(repository)
        val filter = CatalogueFilter("", MangaRegionFilter.ALL, MangaExploreCategory.POPULAR, null)
        coVerify(exactly = 0) { repository.getSectionPage(any(), any(), any(), any()) }
        compose.runOnIdle { model.select(filter.copy(category = MangaExploreCategory.TRENDING)) }
        compose.waitUntil(5000) {
            shadowOf(Looper.getMainLooper()).idle()
            started.isCompleted
        }
        compose.runOnIdle { model.select(filter) }
        release.complete(Unit)
        compose.waitUntil(5000) {
            shadowOf(Looper.getMainLooper()).idle()
            !model.loading
        }
        compose.runOnIdle { model.load() }
        compose.waitUntil(5000) {
            shadowOf(Looper.getMainLooper()).idle()
            !model.loading
        }
        compose.runOnIdle {
            model.select(filter)
            assertEquals((0..19).toList() + 42, model.rows.map { it.id })
        }
        coVerify(exactly = 3) { repository.getSectionPage(any(), any(), any(), any()) }
    }
}
