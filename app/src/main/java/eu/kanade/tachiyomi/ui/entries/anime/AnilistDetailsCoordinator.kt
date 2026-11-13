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
import eu.kanade.tachiyomi.metadata.anilist.AnilistMatchResult
import eu.kanade.tachiyomi.metadata.anilist.AnilistMatchingHelper
import eu.kanade.tachiyomi.metadata.anilist.AnilistMedia
import eu.kanade.tachiyomi.metadata.anilist.AnilistMetadataService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.anime.model.AnimeUpdate
import tachiyomi.domain.entries.anime.model.getAnilistId
import tachiyomi.domain.entries.anime.model.withAnilistId

/**
 * Coordinates fetching, matching, and persisting AniList metadata for an anime entry.
 *
 * Guarantees:
 * - High-confidence, unambiguous title match is automatically persisted to memo under `yakusoku.anilist_id`.
 * - Ambiguous matches require explicit candidate selection.
 * - Existing user-confirmed AniList IDs are never silently overwritten.
 * - All unrelated memo keys (such as `anidb.id`) are preserved.
 * - Duplicate concurrent lookups and repeated dialog triggers are prevented.
 * - Network/GraphQL errors and dialog dismissals never create associations.
 */
class AnilistDetailsCoordinator(
    private val anilistMetadataService: AnilistMetadataService,
    private val updateAnime: UpdateAnime,
) {
    private val lookupMutex = Mutex()
    private val attemptedAnimeIds = mutableSetOf<Long>()
    var hasAutoSearched: Boolean = false
        private set

    /**
     * Loads existing metadata if [Anime] already has an AniList ID in memo,
     * or searches AniList and matches against the anime title.
     */
    suspend fun loadOrMatch(
        anime: Anime,
        force: Boolean = false,
        onExactMatch: suspend (Anime, AnilistMedia) -> Unit,
        onAmbiguous: suspend (List<AnilistMedia>) -> Unit,
        onNoMatch: suspend () -> Unit = {},
        onError: suspend (Throwable) -> Unit = {},
    ) {
        lookupMutex.withLock {
            try {
                val confirmedId = anime.getAnilistId()
                if (confirmedId != null) {
                    val media = anilistMetadataService.getAnimeById(confirmedId)
                    if (media != null) {
                        onExactMatch(anime, media)
                    } else {
                        onNoMatch()
                    }
                    return
                }

                if (!force && anime.id in attemptedAnimeIds) {
                    return
                }

                if (anime.title.isBlank()) {
                    onNoMatch()
                    return
                }

                hasAutoSearched = true
                attemptedAnimeIds.add(anime.id)

                val candidates = anilistMetadataService.searchAnime(anime.title)
                when (val matchResult = AnilistMatchingHelper.findBestMatch(anime.title, candidates)) {
                    is AnilistMatchResult.ExactMatch -> {
                        val media = matchResult.media
                        val updatedAnime = persistAnilistId(anime, media.id)
                        onExactMatch(updatedAnime, media)
                    }
                    is AnilistMatchResult.Ambiguous -> {
                        onAmbiguous(matchResult.candidates)
                    }
                    is AnilistMatchResult.NoMatch -> {
                        onNoMatch()
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                logcat(LogPriority.WARN, e) { "AniList metadata coordinator error for anime ${anime.id}" }
                onError(e)
            }
        }
    }

    /**
     * Persists an explicitly selected candidate for the given anime.
     */
    suspend fun confirmCandidate(anime: Anime, candidate: AnilistMedia): Anime {
        return lookupMutex.withLock { persistAnilistId(anime, candidate.id) }
    }

    private suspend fun persistAnilistId(anime: Anime, anilistId: Int): Anime {
        val updatedAnime = anime.withAnilistId(anilistId)
        updateAnime.await(
            AnimeUpdate(
                id = anime.id,
                memo = updatedAnime.memo,
            ),
        )
        return updatedAnime
    }
}
