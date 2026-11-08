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

package tachiyomi.domain.entries.anime.model.franchise

import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.jupiter.api.Test
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.anime.model.withAnilistId

class FranchiseGraphPersistenceTest {

    private fun sampleGraph(primaryId: Int = 101): FranchiseGraph {
        val s1 = FranchiseNode(
            anilistId = 101,
            title = "Sample Season 1",
            format = "TV",
            startDate = FranchiseDate(2020, 1, 10),
            sequels = listOf(102),
        )
        val s2 = FranchiseNode(
            anilistId = 102,
            title = "Sample Season 2",
            format = "TV",
            startDate = FranchiseDate(2021, 1, 10),
            prequels = listOf(101),
        )
        val movie = FranchiseNode(
            anilistId = 201,
            title = "Sample The Movie",
            format = "MOVIE",
            startDate = FranchiseDate(2022, 5, 20),
        )
        return FranchiseGraph(
            franchiseId = "anilist:101",
            rootAnilistId = 101,
            primaryAnilistId = primaryId,
            canonSeasons = listOf(s1, s2),
            relatedMedia = listOf(movie),
            integrity = GraphIntegrity.VALID,
            lastUpdatedEpoch = System.currentTimeMillis(),
            validationNotes = listOf("Verified linear chain"),
        )
    }

    @Test
    fun `withFranchiseGraph persists graph into memo and preserves other memo keys`() {
        val original = Anime.create().copy(
            id = 500L,
            memo = JsonObject(
                mapOf(
                    "custom_key" to JsonPrimitive("preserved_value"),
                    "anidb.id" to JsonPrimitive(12345),
                ),
            ),
        )

        val graph = sampleGraph()
        val updated = original.withFranchiseGraph(graph)

        // Existing keys preserved
        updated.memo["custom_key"] shouldBe JsonPrimitive("preserved_value")
        updated.memo["anidb.id"] shouldBe JsonPrimitive(12345)

        // Franchise container exists
        updated.memo.containsKey(FRANCHISE_CACHE_KEY) shouldBe true
    }

    @Test
    fun `getFranchiseGraph deserializes complete graph accurately`() {
        val anime = Anime.create().copy(id = 500L)
            .withAnilistId(101)
            .withFranchiseGraph(sampleGraph(101))

        val loaded = anime.getFranchiseGraph()
        loaded shouldNotBe null
        loaded!!.franchiseId shouldBe "anilist:101"
        loaded.rootAnilistId shouldBe 101
        loaded.primaryAnilistId shouldBe 101
        loaded.integrity shouldBe GraphIntegrity.VALID
        loaded.canonSeasons.map { it.anilistId } shouldContainExactly listOf(101, 102)
        loaded.relatedMedia.map { it.anilistId } shouldContainExactly listOf(201)
        loaded.validationNotes shouldContainExactly listOf("Verified linear chain")
    }

    @Test
    fun `invalidation occurs when anime anilist ID mismatches cached primaryAnilistId`() {
        val anime = Anime.create().copy(id = 500L)
            .withAnilistId(101)
            .withFranchiseGraph(sampleGraph(101))

        // Confirm it loads when IDs match
        anime.getFranchiseGraph() shouldNotBe null

        // Retarget anime to a different confirmed AniList ID
        val retargeted = anime.withAnilistId(999)
        retargeted.getFranchiseGraph() shouldBe null
    }

    @Test
    fun `schema version mismatch invalidates cached graph`() {
        val original = Anime.create().copy(id = 500L).withAnilistId(101)
        val validPayload = original.withFranchiseGraph(sampleGraph(101)).memo

        // Construct invalid schema version
        val oldContainer = validPayload[FRANCHISE_CACHE_KEY] as JsonObject
        val mutatedContainer = oldContainer.toMutableMap()
        mutatedContainer["schema_version"] = JsonPrimitive(999) // Incompatible future version

        val mutatedMemo = validPayload.toMutableMap()
        mutatedMemo[FRANCHISE_CACHE_KEY] = JsonObject(mutatedContainer)

        val incompatibleAnime = original.copy(memo = JsonObject(mutatedMemo))
        incompatibleAnime.getFranchiseGraph() shouldBe null
    }

    @Test
    fun `isFranchiseGraphFresh enforces 24-hour TTL accurately`() {
        val now = 1_700_000_000_000L
        val freshGraph = sampleGraph(101).copy(lastUpdatedEpoch = now - (2 * 60 * 60 * 1000L)) // 2 hours ago
        val staleGraph = sampleGraph(101).copy(lastUpdatedEpoch = now - (25 * 60 * 60 * 1000L)) // 25 hours ago

        val freshAnime = Anime.create().copy(id = 1L).withAnilistId(101).withFranchiseGraph(freshGraph)
        val staleAnime = Anime.create().copy(id = 2L).withAnilistId(101).withFranchiseGraph(staleGraph)

        freshAnime.isFranchiseGraphFresh(nowEpoch = now) shouldBe true
        staleAnime.isFranchiseGraphFresh(nowEpoch = now) shouldBe false
    }

    @Test
    fun `withoutFranchiseGraph removes cache entry while preserving other keys`() {
        val anime = Anime.create().copy(
            id = 500L,
            memo = JsonObject(mapOf("keep_me" to JsonPrimitive("yes"))),
        )
            .withFranchiseGraph(sampleGraph())

        anime.memo.containsKey(FRANCHISE_CACHE_KEY) shouldBe true

        val cleared = anime.copy(memo = anime.memo.withoutFranchiseGraph())
        cleared.memo.containsKey(FRANCHISE_CACHE_KEY) shouldBe false
        cleared.memo["keep_me"] shouldBe JsonPrimitive("yes")
    }

    @Test
    fun `malformed or corrupted JSON payload returns null without throwing exception`() {
        val corruptContainer = JsonObject(
            mapOf(
                "schema_version" to JsonPrimitive(CURRENT_FRANCHISE_SCHEMA_VERSION),
                "payload" to JsonPrimitive("{corrupted_json: true, unexpected}"),
            ),
        )
        val corruptAnime = Anime.create().copy(
            id = 500L,
            memo = JsonObject(mapOf(FRANCHISE_CACHE_KEY to corruptContainer)),
        )

        corruptAnime.getFranchiseGraph() shouldBe null
    }

    @Test
    fun `opening Season 3 does not invalidate cached graph when Season 1 is its root`() {
        // Graph is seeded from Season 1 (101), containing Season 1 (101) and Season 2 (102)
        val graph = sampleGraph(primaryId = 101)

        // Anime entry represents Season 2 (102) of the same franchise
        val season2Anime = Anime.create().copy(id = 502L)
            .withAnilistId(102)
            .withFranchiseGraph(graph)

        val loaded = season2Anime.getFranchiseGraph()
        loaded shouldNotBe null
        loaded!!.rootAnilistId shouldBe 101
        loaded.primaryAnilistId shouldBe 101
        loaded.canonSeasons.map { it.anilistId } shouldContainExactly listOf(101, 102)
    }

    @Test
    fun `opening related media does not invalidate cached graph`() {
        // Movie node 201 is in relatedMedia of sampleGraph
        val graph = sampleGraph(primaryId = 101)

        val movieAnime = Anime.create().copy(id = 503L)
            .withAnilistId(201)
            .withFranchiseGraph(graph)

        val loaded = movieAnime.getFranchiseGraph()
        loaded shouldNotBe null
        loaded!!.rootAnilistId shouldBe 101
    }

    @Test
    fun `changing confirmed anilist ID to completely unrelated anime invalidates cached graph`() {
        val graph = sampleGraph(primaryId = 101)

        val anime = Anime.create().copy(id = 500L)
            .withAnilistId(101)
            .withFranchiseGraph(graph)

        anime.getFranchiseGraph() shouldNotBe null

        // Retarget anime to unrelated AniList ID 99999
        val retargeted = anime.withAnilistId(99999)
        retargeted.getFranchiseGraph() shouldBe null
    }

    @Test
    fun `containsAnilistId recognizes root canon seasons related media and seed`() {
        val graph = sampleGraph(primaryId = 101).copy(seedAnilistId = 102)
        graph.containsAnilistId(101) shouldBe true // root and primary
        graph.containsAnilistId(102) shouldBe true // canon season and seed
        graph.containsAnilistId(201) shouldBe true // related media
        graph.containsAnilistId(999) shouldBe false // non-member
    }
}
