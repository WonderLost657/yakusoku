package eu.kanade.tachiyomi.data.track.anilist

import tachiyomi.domain.track.anime.model.AnimeTrack

/**
 * Result states for AniList user-initiated tracking mutations (Milestone 4.3).
 */
sealed interface AnilistTrackMutationResult {
    /**
     * The mutation succeeded remotely and was persisted locally.
     *
     * @param track The persisted domain representation of the updated or added tracking state.
     */
    data class Success(val track: AnimeTrack) : AnilistTrackMutationResult

    /**
     * The mutation failed, preserving any existing local tracking state.
     *
     * @param cause The underlying exception.
     * @param isRetryable True if the failure is transient (network timeout, 429 rate limit, 5xx server error).
     */
    data class Error(val cause: Throwable, val isRetryable: Boolean) : AnilistTrackMutationResult
}
