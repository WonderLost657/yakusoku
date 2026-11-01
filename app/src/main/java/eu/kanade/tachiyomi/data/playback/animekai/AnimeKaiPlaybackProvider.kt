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

package eu.kanade.tachiyomi.data.playback.animekai

import eu.kanade.tachiyomi.data.playback.OnlineAnimeMatch
import eu.kanade.tachiyomi.data.playback.OnlineAnimeQuery
import eu.kanade.tachiyomi.data.playback.OnlineEpisodeMatch
import eu.kanade.tachiyomi.data.playback.OnlineEpisodeQuery
import eu.kanade.tachiyomi.data.playback.OnlinePlaybackProvider
import eu.kanade.tachiyomi.data.playback.PlaybackAuthorizationException
import eu.kanade.tachiyomi.data.playback.PlaybackSource

/**
 * AnimeKai Playback Provider Evaluation Stub.
 *
 * Feasibility Verdict: UNSUITABLE.
 *
 * Investigation Findings:
 * - Domain: https://animekai.be/
 * - Ownership: Unverifiable operator behind Cloudflare reverse proxy with standard pirate disclaimer.
 * - Official API: Non-existent. No public documentation, developer portal, or authorized endpoints.
 * - Authorization: Third-party integration is unauthorized; robots.txt restricts automated agents and reserves EU Directive 2019/790 rights.
 * - Access Controls: Operates behind Cloudflare Turnstile / reCAPTCHA challenges and tokenized session cookies.
 * - Media Delivery: Links to non-affiliated third-party cyberlockers. Direct stream extraction would require unauthorized scraping and anti-bot bypass.
 *
 * In accordance with project policy and Milestone 15A Section 3, unauthorized stream scraping and anti-bot bypass
 * are strictly prohibited. This provider evaluates to unauthorized and unavailable.
 */
class AnimeKaiPlaybackProvider : OnlinePlaybackProvider {

    override val providerId: String = PROVIDER_ID
    override val displayName: String = "AnimeKai"

    override val isAuthorized: Boolean = false

    override suspend fun isAvailable(): Boolean = false

    override suspend fun matchAnime(query: OnlineAnimeQuery): OnlineAnimeMatch? {
        throw PlaybackAuthorizationException(
            "AnimeKai (https://animekai.be/) is not an authorized playback provider. No official documented API is available.",
        )
    }

    override suspend fun matchEpisode(animeMatch: OnlineAnimeMatch, query: OnlineEpisodeQuery): OnlineEpisodeMatch? {
        throw PlaybackAuthorizationException(
            "AnimeKai (https://animekai.be/) is not an authorized playback provider. No official documented API is available.",
        )
    }

    override suspend fun resolveSources(episodeMatch: OnlineEpisodeMatch): List<PlaybackSource> {
        throw PlaybackAuthorizationException(
            "AnimeKai (https://animekai.be/) is not an authorized playback provider. No official documented API is available.",
        )
    }

    companion object {
        const val PROVIDER_ID = "animekai"
    }
}
