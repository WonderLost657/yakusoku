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

package eu.kanade.tachiyomi.ui.entries.anime.model

import java.io.Serializable

/**
 * Authoritative canonical anime identity model separating:
 * - Canonical franchise ID (e.g. "franchise_solo_leveling")
 * - Individual anime entry ID (e.g. "animekai_/watch/solo-leveling-season-2-12345")
 * - Season number (e.g. 2.0f for Season 2, null for standalone movies)
 * - Parent/prequel/sequel relationships
 * - Format (TV, MOVIE, OVA, ONA, SPECIAL, etc.)
 * - Release year
 * - Canonical season ordering key (e.g. 2.01 for S2 Part 1)
 * - External tracking/metadata identities (AniList, Kitsu)
 * - Authoritative AnimeKai playback identity and URL
 */
data class CanonicalAnimeIdentity(
    val franchiseId: String,
    val entryId: String,
    val title: String,
    val seasonNumber: Float? = null,
    val relationshipType: RelationshipType = RelationshipType.SEASON,
    val format: String? = null,
    val releaseYear: Int? = null,
    val seasonOrder: Float = 1.0f,
    val anilistId: Int? = null,
    val kitsuId: Long? = null,
    val animeKaiId: String? = null,
    val animeKaiUrl: String? = null,
) : Serializable {

    val isMovie: Boolean
        get() = format.equals("MOVIE", ignoreCase = true) || relationshipType == RelationshipType.MOVIE

    val isTelevision: Boolean
        get() = format == null || format.contains("TV", ignoreCase = true)

    companion object {
        fun createFromPlaybackUrl(
            url: String,
            title: String,
            seasonNumber: Float? = null,
            format: String? = "TV",
            year: Int? = null,
            anilistId: Int? = null,
            kitsuId: Long? = null,
        ): CanonicalAnimeIdentity {
            val cleanUrl = url.removePrefix("animekai_").removePrefix("anidb_").trim()
            val entryId = "animekai_$cleanUrl"
            val franchise = cleanUrl.substringBefore("-season").substringBefore("-s").trim('/')
            return CanonicalAnimeIdentity(
                franchiseId = "franchise_$franchise",
                entryId = entryId,
                title = title,
                seasonNumber = seasonNumber,
                format = format,
                releaseYear = year,
                seasonOrder = seasonNumber ?: 1.0f,
                anilistId = anilistId,
                kitsuId = kitsuId,
                animeKaiId = entryId,
                animeKaiUrl = cleanUrl,
            )
        }
    }
}
