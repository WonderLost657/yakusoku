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

package tachiyomi.domain.entries.anime.interactor

import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.anime.model.getAnilistId
import tachiyomi.domain.entries.anime.model.withAnilistId
import tachiyomi.domain.entries.anime.repository.AnimeRepository
import tachiyomi.domain.source.anime.service.AnimeSourceManager

class NetworkToLocalAnimeTest {

    private lateinit var animeRepository: AnimeRepository
    private lateinit var sourceManager: AnimeSourceManager
    private lateinit var networkToLocalAnime: NetworkToLocalAnime

    @BeforeEach
    fun setup() {
        animeRepository = mockk(relaxed = true)
        sourceManager = mockk(relaxed = true)
        networkToLocalAnime = NetworkToLocalAnime(animeRepository, sourceManager)
    }

    @Test
    fun `confirmed ID survives network-to-local conversion when creating new anime`() = runTest {
        val networkAnime = Anime.create().copy(
            url = "/anime/100",
            title = "Network Anime",
            source = 1L,
        ).withAnilistId(9999)

        coEvery { animeRepository.getAnimeByUrlAndSourceId(networkAnime.url, networkAnime.source) } returns null
        coEvery { animeRepository.insertAnime(any()) } returns 42L

        val result = networkToLocalAnime.await(networkAnime)

        result.id shouldBe 42L
        result.getAnilistId() shouldBe 9999
        coVerify(exactly = 1) {
            animeRepository.insertAnime(match { it.getAnilistId() == 9999 })
        }
    }

    @Test
    fun `conflicting incoming identity is rejected and existing local identity retained`() = runTest {
        val existingLocal = Anime.create().copy(
            id = 55L,
            url = "/anime/100",
            title = "Local Anime",
            source = 1L,
            favorite = true,
        ).withAnilistId(1234)

        val incomingNetworkAnime = Anime.create().copy(
            url = "/anime/100",
            title = "Network Anime",
            source = 1L,
        ).withAnilistId(5678)

        coEvery {
            animeRepository.getAnimeByUrlAndSourceId(incomingNetworkAnime.url, incomingNetworkAnime.source)
        } returns
            existingLocal

        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException::class.java) {
            kotlinx.coroutines.runBlocking { networkToLocalAnime.await(incomingNetworkAnime) }
        }
        existingLocal.getAnilistId() shouldBe 1234
    }

    @Test
    fun `confirmed ID from incoming anime is inherited when local anime has no ID`() = runTest {
        val existingLocalWithoutId = Anime.create().copy(
            id = 77L,
            url = "/anime/200",
            title = "Existing Local No ID",
            source = 1L,
            favorite = false,
        )

        val incomingNetworkAnime = Anime.create().copy(
            url = "/anime/200",
            title = "Incoming Network Anime",
            source = 1L,
        ).withAnilistId(4321)

        coEvery {
            animeRepository.getAnimeByUrlAndSourceId(incomingNetworkAnime.url, incomingNetworkAnime.source)
        } returns
            existingLocalWithoutId
        coEvery { animeRepository.updateAnime(any()) } returns true

        val result = networkToLocalAnime.await(incomingNetworkAnime)

        result.id shouldBe 77L
        result.getAnilistId() shouldBe 4321
        coVerify(exactly = 1) {
            animeRepository.updateAnime(match { it.id == 77L && it.memo != null })
        }
    }

    @Test
    fun `failed database update on inherited ID does not crash and preserves in-memory ID`() = runTest {
        val existingLocalWithoutId = Anime.create().copy(
            id = 88L,
            url = "/anime/300",
            title = "Local Anime",
            source = 1L,
            favorite = false,
        )

        val incomingNetworkAnime = Anime.create().copy(
            url = "/anime/300",
            title = "Incoming Network Anime",
            source = 1L,
        ).withAnilistId(8888)

        coEvery {
            animeRepository.getAnimeByUrlAndSourceId(incomingNetworkAnime.url, incomingNetworkAnime.source)
        } returns
            existingLocalWithoutId
        coEvery { animeRepository.updateAnime(any()) } returns false // DB write failed

        val result = networkToLocalAnime.await(incomingNetworkAnime)

        // In-memory confirmed ID is preserved
        result.id shouldBe 88L
        result.getAnilistId() shouldBe 8888
    }
}
