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

package tachiyomi.domain.entries.anime.model

import io.kotest.matchers.shouldBe
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.jupiter.api.Test

class AnimeAnilistExtensionsTest {

    @Test
    fun `withAnilistId preserves anime identity and existing memo fields`() {
        val original = Anime.create().copy(
            id = 1001L,
            source = 2002L,
            url = "/anime/1001",
            title = "Test Anime",
            memo = JsonObject(
                mapOf(
                    "existing_key" to JsonPrimitive("existing_val"),
                    "anidb.id" to JsonPrimitive(555),
                ),
            ),
        )

        val updated = original.withAnilistId(269)

        // Preserves core identity and other fields
        updated.id shouldBe 1001L
        updated.source shouldBe 2002L
        updated.url shouldBe "/anime/1001"
        updated.title shouldBe "Test Anime"

        // Extracts new AniList ID
        updated.getAnilistId() shouldBe 269

        // Preserves prior memo keys
        updated.memo["existing_key"] shouldBe JsonPrimitive("existing_val")
        updated.memo["anidb.id"] shouldBe JsonPrimitive(555)
    }

    @Test
    fun `getAnilistId returns null when memo does not contain anilist key`() {
        val anime = Anime.create().copy(
            memo = JsonObject(emptyMap()),
        )
        anime.getAnilistId() shouldBe null
    }
}
