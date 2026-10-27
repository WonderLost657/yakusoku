package eu.kanade.tachiyomi.data.track.anilist

import tachiyomi.domain.track.anime.model.AnimeTrack

/**
 * Result states for AniList direct-ID read-only tracking refresh.
 */
sealed interface AnilistTrackRefreshResult {
    /**
     * AniList authentication is unavailable (user not signed in or credentials missing).
     */
    data object SignedOut : AnilistTrackRefreshResult

    /**
     * A tracking refresh is actively in progress.
     */
    data object Loading : AnilistTrackRefreshResult

    /**
     * The user's existing remote list entry was found and synchronized locally.
     *
     * @param track The persisted domain representation of the refreshed tracking state.
     */
    data class Tracked(val track: AnimeTrack) : AnilistTrackRefreshResult

    /**
     * The media exists on AniList but is not currently in the user's remote library list.
     *
     * @param mediaId The confirmed AniList media ID.
     */
    data class Untracked(val mediaId: Int) : AnilistTrackRefreshResult

    /**
     * The refresh failed with an error, preserving any existing local tracking state.
     *
     * @param cause The underlying exception.
     * @param isRetryable True if the failure is transient (network timeout, 429 rate limit, 5xx server error).
     */
    data class Error(val cause: Throwable, val isRetryable: Boolean) : AnilistTrackRefreshResult
}
