/*
 * Copyright 2026 Yakusoku Contributors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package eu.kanade.tachiyomi.ui.entries.anime

import eu.kanade.domain.entries.anime.interactor.UpdateAnime
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.metadata.anilist.AnilistGraphQLError
import eu.kanade.tachiyomi.metadata.anilist.AnilistGraphQLException
import eu.kanade.tachiyomi.metadata.anilist.AnilistMedia
import eu.kanade.tachiyomi.metadata.anilist.AnilistMetadataService
import eu.kanade.tachiyomi.metadata.anilist.getAnilistId
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assertions.fail
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.anime.model.AnimeUpdate
import tachiyomi.domain.entries.anime.model.getAnilistId
import tachiyomi.domain.entries.anime.model.withAnilistId
import java.io.IOException

class AnilistDetailsIntegrationTest {

    private lateinit var mockMetadataService: AnilistMetadataService
    private lateinit var mockUpdateAnime: UpdateAnime
    private lateinit var coordinator: AnilistDetailsCoordinator

    private val sampleExactMedia = AnilistMedia(
        id = 269,
        idMal = 269,
        preferredTitle = "Bleach",
        romajiTitle = "BLEACH",
        englishTitle = "Bleach",
        nativeTitle = "BLEACH",
        synonyms = listOf("The Substitute"),
        description = "Ichigo Kurosaki...",
        status = SAnime.COMPLETED,
        episodes = 366,
        seasonYear = 2004,
        coverImageUrl = "https://example.com/bleach.jpg",
        bannerImageUrl = "https://example.com/banner.jpg",
        genres = listOf("Action", "Adventure"),
        format = "TV",
        averageScore = 79,
    )

    private val sampleCandidate2 = AnilistMedia(
        id = 1544,
        idMal = 1544,
        preferredTitle = "Bleach: Memories of Nobody",
        romajiTitle = "Bleach: Memories of Nobody",
        englishTitle = "Bleach the Movie: Memories of Nobody",
        nativeTitle = null,
        synonyms = emptyList(),
        description = "Movie description...",
        status = SAnime.COMPLETED,
        episodes = 1,
        seasonYear = 2006,
        coverImageUrl = "https://example.com/movie.jpg",
        bannerImageUrl = null,
        genres = listOf("Action"),
        format = "MOVIE",
        averageScore = 73,
    )

    @BeforeEach
    fun setup() {
        mockMetadataService = mockk()
        mockUpdateAnime = mockk()
        coordinator = AnilistDetailsCoordinator(
            anilistMetadataService = mockMetadataService,
            updateAnime = mockUpdateAnime,
        )
    }

    private fun createAnime(
        id: Long = 100L,
        title: String = "Bleach",
        memo: JsonObject = JsonObject(emptyMap()),
    ): Anime {
        return Anime.create().copy(
            id = id,
            source = 3556703948634317295L,
            url = "/anime/$id",
            title = title,
            memo = memo,
        )
    }

    // =========================================================================
    // Requirement 1: Unique exact match automatically associates the AniList ID
    // =========================================================================

    @Test
    fun `1 Unique exact match automatically associates the AniList ID`() = runBlocking {
        val anime = createAnime(title = "Bleach")
        coEvery { mockMetadataService.searchAnime("Bleach") } returns listOf(sampleExactMedia, sampleCandidate2)
        coEvery { mockUpdateAnime.await(any()) } returns true

        var exactResult: AnilistMedia? = null
        var exactAnime: Anime? = null
        var ambiguousResult: List<AnilistMedia>? = null

        coordinator.loadOrMatch(
            anime = anime,
            onExactMatch = { updatedAnime, media ->
                exactAnime = updatedAnime
                exactResult = media
            },
            onAmbiguous = { ambiguousResult = it },
        )

        assertNotNull(exactResult)
        assertEquals(269, exactResult?.id)
        assertNotNull(exactAnime)
        assertEquals(269, exactAnime?.getAnilistId())
        assertNull(ambiguousResult)

        val slot = slot<AnimeUpdate>()
        coVerify(exactly = 1) { mockUpdateAnime.await(capture(slot)) }
        assertEquals(anime.id, slot.captured.id)
        assertEquals(269, slot.captured.memo?.getAnilistId())
    }

    // =========================================================================
    // Requirement 2: Multiple candidates trigger selection rather than silent association
    // =========================================================================

    @Test
    fun `2 Multiple candidates trigger selection rather than silent association`() = runBlocking {
        val anime = createAnime(title = "Fullmetal Alchemist")
        val c1 = sampleExactMedia.copy(
            id = 1,
            preferredTitle = "Fullmetal Alchemist",
            englishTitle = "Fullmetal Alchemist",
        )
        val c2 = sampleExactMedia.copy(
            id = 2,
            preferredTitle = "Fullmetal Alchemist",
            englishTitle = "Fullmetal Alchemist",
            seasonYear = 2009,
        )

        coEvery { mockMetadataService.searchAnime("Fullmetal Alchemist") } returns listOf(c1, c2)

        var exactResult: AnilistMedia? = null
        var ambiguousResult: List<AnilistMedia>? = null

        coordinator.loadOrMatch(
            anime = anime,
            onExactMatch = { _, media -> exactResult = media },
            onAmbiguous = { ambiguousResult = it },
        )

        assertNull(exactResult)
        assertNotNull(ambiguousResult)
        assertEquals(2, ambiguousResult?.size)

        // Must NOT silently associate or persist anything
        coVerify(exactly = 0) { mockUpdateAnime.await(any()) }
    }

    // =========================================================================
    // Requirement 3: Selecting a candidate persists its ID
    // =========================================================================

    @Test
    fun `3 Selecting a candidate persists its ID`() = runBlocking {
        val anime = createAnime(title = "Bleach Movies")
        coEvery { mockUpdateAnime.await(any()) } returns true

        val updatedAnime = coordinator.confirmCandidate(anime, sampleCandidate2)

        assertEquals(1544, updatedAnime.getAnilistId())

        val slot = slot<AnimeUpdate>()
        coVerify(exactly = 1) { mockUpdateAnime.await(capture(slot)) }
        assertEquals(anime.id, slot.captured.id)
        assertEquals(1544, slot.captured.memo?.getAnilistId())
    }

    // =========================================================================
    // Requirement 4: Dismissing the picker persists nothing
    // =========================================================================

    @Test
    fun `4 Dismissing the picker persists nothing`() = runBlocking {
        val anime = createAnime(title = "Ambiguous Title")
        val c1 = sampleExactMedia.copy(
            id = 1,
            preferredTitle = "Ambiguous Title (2020)",
            englishTitle = "Ambiguous Title (2020)",
        )
        val c2 = sampleCandidate2.copy(
            id = 2,
            preferredTitle = "Ambiguous Title (2022)",
            englishTitle = "Ambiguous Title (2022)",
        )
        coEvery { mockMetadataService.searchAnime("Ambiguous Title") } returns listOf(c1, c2)

        var pickerShown = false
        coordinator.loadOrMatch(
            anime = anime,
            onExactMatch = { _, _ -> },
            onAmbiguous = { pickerShown = true },
        )

        assertTrue(pickerShown)
        // User dismisses without selecting -> confirmCandidate is not called
        coVerify(exactly = 0) { mockUpdateAnime.await(any()) }
    }

    // =========================================================================
    // Requirement 5: No candidates produces a safe empty state
    // =========================================================================

    @Test
    fun `5 No candidates produces a safe empty state`() = runBlocking {
        val anime = createAnime(title = "Nonexistent Anime XYZ")
        coEvery { mockMetadataService.searchAnime("Nonexistent Anime XYZ") } returns emptyList()

        var noMatchCalled = false
        var exactCalled = false
        var ambiguousCalled = false

        coordinator.loadOrMatch(
            anime = anime,
            onExactMatch = { _, _ -> exactCalled = true },
            onAmbiguous = { ambiguousCalled = true },
            onNoMatch = { noMatchCalled = true },
        )

        assertTrue(noMatchCalled)
        assertFalse(exactCalled)
        assertFalse(ambiguousCalled)
        coVerify(exactly = 0) { mockUpdateAnime.await(any()) }
    }

    @Test
    fun `5b Irrelevant search candidates without title evidence return NoMatch instead of prompting Ambiguous`() =
        runBlocking {
            val anime = createAnime(title = "Naruto")
            // AniList search returned Bleach due to fuzzy search artifact
            coEvery { mockMetadataService.searchAnime("Naruto") } returns listOf(sampleExactMedia)

            var noMatchCalled = false
            var ambiguousCalled = false

            coordinator.loadOrMatch(
                anime = anime,
                onExactMatch = { _, _ -> },
                onAmbiguous = { ambiguousCalled = true },
                onNoMatch = { noMatchCalled = true },
            )

            assertTrue(noMatchCalled)
            assertFalse(ambiguousCalled)
            coVerify(exactly = 0) { mockUpdateAnime.await(any()) }
        }

    // =========================================================================
    // Requirement 6: Network or GraphQL errors do not create an association
    // =========================================================================

    @Test
    fun `6 Network or GraphQL errors do not create an association`() = runBlocking {
        val anime = createAnime(title = "Network Error Anime")
        coEvery { mockMetadataService.searchAnime("Network Error Anime") } throws IOException("Connection timeout")

        var errorCaught: Throwable? = null
        var exactCalled = false

        coordinator.loadOrMatch(
            anime = anime,
            onExactMatch = { _, _ -> exactCalled = true },
            onAmbiguous = {},
            onError = { errorCaught = it },
        )

        assertNotNull(errorCaught)
        assertTrue(errorCaught is IOException)
        assertFalse(exactCalled)
        coVerify(exactly = 0) { mockUpdateAnime.await(any()) }

        // Test GraphQL error
        coEvery { mockMetadataService.searchAnime("Network Error Anime") } throws AnilistGraphQLException(
            errors = listOf(AnilistGraphQLError(message = "Rate limit exceeded", status = 429)),
        )

        var graphqlErrorCaught: Throwable? = null
        coordinator.loadOrMatch(
            anime = anime,
            force = true,
            onExactMatch = { _, _ -> exactCalled = true },
            onAmbiguous = {},
            onError = { graphqlErrorCaught = it },
        )

        assertNotNull(graphqlErrorCaught)
        assertTrue(graphqlErrorCaught is AnilistGraphQLException)
        coVerify(exactly = 0) { mockUpdateAnime.await(any()) }
    }

    // =========================================================================
    // Requirement 7: Existing AniList associations are not silently overwritten
    // =========================================================================

    @Test
    fun `7 Existing AniList associations are not silently overwritten`() = runBlocking {
        val anime = createAnime(title = "Bleach Alternative")
            .withAnilistId(269)

        coEvery { mockMetadataService.getAnimeById(269) } returns sampleExactMedia

        var exactResult: AnilistMedia? = null

        coordinator.loadOrMatch(
            anime = anime,
            onExactMatch = { _, media -> exactResult = media },
            onAmbiguous = { fail("Should not trigger ambiguous when ID is already confirmed") },
        )

        assertEquals(269, exactResult?.id)
        // Verify searchAnime was NEVER called because we already had a confirmed ID
        coVerify(exactly = 0) { mockMetadataService.searchAnime(any(), any(), any()) }
        // Verify updateAnime was NEVER called (no overwrite)
        coVerify(exactly = 0) { mockUpdateAnime.await(any()) }
    }

    // =========================================================================
    // Requirement 8: Existing memo data, including anidb id, survives persistence
    // =========================================================================

    @Test
    fun `8 Existing memo data, including anidb id, survives persistence`() = runBlocking {
        val initialMemo = JsonObject(
            mapOf(
                "anidb.id" to JsonPrimitive(555),
                "custom_metadata_key" to JsonPrimitive("preserved_value"),
            ),
        )
        val anime = createAnime(title = "Bleach", memo = initialMemo)
        coEvery { mockUpdateAnime.await(any()) } returns true

        val updated = coordinator.confirmCandidate(anime, sampleExactMedia)

        val slot = slot<AnimeUpdate>()
        coVerify(exactly = 1) { mockUpdateAnime.await(capture(slot)) }

        val persistedMemo = slot.captured.memo
        assertNotNull(persistedMemo)
        assertEquals(269, persistedMemo?.getAnilistId())
        assertEquals(555, persistedMemo?.get("anidb.id")?.jsonPrimitive?.int)
        assertEquals("preserved_value", persistedMemo?.get("custom_metadata_key")?.jsonPrimitive?.content)

        assertEquals(555, updated.memo["anidb.id"]?.jsonPrimitive?.int)
        assertEquals("preserved_value", updated.memo["custom_metadata_key"]?.jsonPrimitive?.content)
    }

    // =========================================================================
    // Requirement 9: Repeated requests do not create duplicate dialogs or unnecessary network calls
    // =========================================================================

    @Test
    fun `9 Repeated requests do not create duplicate dialogs or unnecessary network calls`() = runBlocking {
        val anime = createAnime(title = "Bleach")
        coEvery { mockMetadataService.searchAnime("Bleach") } returns listOf(sampleCandidate2)

        var dialogCount = 0

        // First call triggers ambiguous dialog
        coordinator.loadOrMatch(
            anime = anime,
            onExactMatch = { _, _ -> },
            onAmbiguous = { dialogCount++ },
        )
        assertEquals(1, dialogCount)
        assertTrue(coordinator.hasAutoSearched)

        // Subsequent call without force: should NOT re-search or trigger dialog again
        coordinator.loadOrMatch(
            anime = anime,
            force = false,
            onExactMatch = { _, _ -> },
            onAmbiguous = { dialogCount++ },
        )
        assertEquals(1, dialogCount)
        coVerify(exactly = 1) { mockMetadataService.searchAnime("Bleach") }

        // Forced call allows re-search if user explicitly refreshes
        coordinator.loadOrMatch(
            anime = anime,
            force = true,
            onExactMatch = { _, _ -> },
            onAmbiguous = { dialogCount++ },
        )
        assertEquals(2, dialogCount)
        coVerify(exactly = 2) { mockMetadataService.searchAnime("Bleach") }
    }

    @Test
    fun `9 Concurrent calls are guarded against duplicate in-flight lookups`() = runBlocking {
        val anime = createAnime(title = "Bleach")
        coEvery { mockMetadataService.searchAnime("Bleach") } coAnswers {
            delay(100)
            listOf(sampleExactMedia)
        }
        coEvery { mockUpdateAnime.await(any()) } returns true

        var matchCount = 0

        val job1 = async {
            coordinator.loadOrMatch(
                anime = anime,
                onExactMatch = { _, _ -> matchCount++ },
                onAmbiguous = {},
            )
        }
        val job2 = async {
            delay(10) // start slightly after job1 while job1 is in-flight
            coordinator.loadOrMatch(
                anime = anime,
                onExactMatch = { _, _ -> matchCount++ },
                onAmbiguous = {},
            )
        }

        job1.await()
        job2.await()

        assertEquals(1, matchCount)
        coVerify(exactly = 1) { mockMetadataService.searchAnime("Bleach") }
    }

    @Test
    fun `9b Forced follow-up call during active in-flight lookup is not dropped and executes successfully`() =
        runBlocking {
            val anime = createAnime(title = "Bleach")
            coEvery { mockMetadataService.searchAnime("Bleach") } coAnswers {
                delay(50)
                listOf(sampleExactMedia)
            }
            coEvery { mockUpdateAnime.await(any()) } returns true

            var forcedExactCount = 0

            val job1 = async {
                coordinator.loadOrMatch(
                    anime = anime,
                    force = false,
                    onExactMatch = { _, _ -> },
                    onAmbiguous = {},
                )
            }
            val job2 = async {
                delay(10) // arrives while job1 is in-flight
                coordinator.loadOrMatch(
                    anime = anime,
                    force = true,
                    onExactMatch = { _, _ -> forcedExactCount++ },
                    onAmbiguous = {},
                )
            }

            job1.await()
            job2.await()

            assertEquals(1, forcedExactCount)
            coVerify(exactly = 2) { mockMetadataService.searchAnime("Bleach") }
        }

    // =========================================================================
    // Requirement 10: UI state and cancellation behave correctly according to the existing lifecycle architecture
    // =========================================================================

    @Test
    fun `10 Cancellation behaves correctly and propagates CancellationException`() = runBlocking {
        val anime = createAnime(title = "Bleach")
        coEvery { mockMetadataService.searchAnime("Bleach") } throws CancellationException("Screen disposed")

        try {
            coordinator.loadOrMatch(
                anime = anime,
                onExactMatch = { _, _ -> },
                onAmbiguous = {},
                onError = { fail("CancellationException should be rethrown, not handled as generic error") },
            )
            fail("Expected CancellationException to be thrown")
        } catch (e: CancellationException) {
            assertEquals("Screen disposed", e.message)
        }

        // Verify mutex was released and coordinator can handle subsequent request
        coEvery { mockMetadataService.searchAnime("Bleach") } returns listOf(sampleExactMedia)
        coEvery { mockUpdateAnime.await(any()) } returns true

        var exactCalled = false
        coordinator.loadOrMatch(
            anime = anime,
            force = true,
            onExactMatch = { _, _ -> exactCalled = true },
            onAmbiguous = {},
        )
        assertTrue(exactCalled)
    }

    // =========================================================================
    // ScreenModel State Contract Tests
    // =========================================================================

    @Test
    fun `AnimeScreenModel Dialog SelectAnilistCandidate preserves candidate list and anime`() {
        val anime = createAnime(title = "Bleach")
        val candidates = listOf(sampleExactMedia, sampleCandidate2)
        val dialog = AnimeScreenModel.Dialog.SelectAnilistCandidate(anime, candidates)

        assertEquals(anime, dialog.anime)
        assertEquals(2, dialog.candidates.size)
        assertEquals(269, dialog.candidates[0].id)
        assertEquals(1544, dialog.candidates[1].id)
    }

    @Test
    fun `AnimeScreenModel State Success correctly holds AniList metadata and loading states`() {
        val anime = createAnime(title = "Bleach")
        val source = mockk<eu.kanade.tachiyomi.animesource.AnimeSource>()

        val state = AnimeScreenModel.State.Success(
            anime = anime,
            source = source,
            isFromSource = false,
            episodes = emptyList(),
            seasons = emptyList(),
            anilistMedia = sampleExactMedia,
            isLoadingAnilist = false,
            dialog = null,
        )

        assertEquals(sampleExactMedia, state.anilistMedia)
        assertFalse(state.isLoadingAnilist)
        assertNull(state.dialog)

        val dialogState = state.copy(
            dialog = AnimeScreenModel.Dialog.SelectAnilistCandidate(anime, listOf(sampleCandidate2)),
            isLoadingAnilist = true,
        )

        assertTrue(dialogState.dialog is AnimeScreenModel.Dialog.SelectAnilistCandidate)
        assertTrue(dialogState.isLoadingAnilist)
    }
}
