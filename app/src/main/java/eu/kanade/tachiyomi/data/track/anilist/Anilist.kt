package eu.kanade.tachiyomi.data.track.anilist

import android.graphics.Color
import dev.icerock.moko.resources.StringResource
import eu.kanade.domain.base.BasePreferences
import eu.kanade.domain.track.anime.model.toDbTrack
import eu.kanade.domain.track.anime.model.toDomainTrack
import eu.kanade.domain.track.anime.store.DelayedAnimeTrackingStore
import eu.kanade.domain.track.manga.model.toDbTrack
import eu.kanade.domain.track.service.TrackPreferences
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.database.models.anime.AnimeTrack
import eu.kanade.tachiyomi.data.database.models.manga.MangaTrack
import eu.kanade.tachiyomi.data.track.AnimeTracker
import eu.kanade.tachiyomi.data.track.BaseTracker
import eu.kanade.tachiyomi.data.track.DeletableAnimeTracker
import eu.kanade.tachiyomi.data.track.DeletableMangaTracker
import eu.kanade.tachiyomi.data.track.MangaTracker
import eu.kanade.tachiyomi.data.track.anilist.dto.ALOAuth
import eu.kanade.tachiyomi.data.track.model.AnimeTrackSearch
import eu.kanade.tachiyomi.data.track.model.MangaTrackSearch
import eu.kanade.tachiyomi.data.ytie.tracker.TrackerMediaType
import eu.kanade.tachiyomi.data.ytie.tracker.TrackerTasteEntry
import eu.kanade.tachiyomi.network.HttpException
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import logcat.LogPriority
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.anime.model.getAnilistId
import tachiyomi.domain.track.anime.interactor.GetAnimeTracks
import tachiyomi.domain.track.anime.interactor.InsertAnimeTrack
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import uy.kohesive.injekt.injectLazy
import java.util.concurrent.ConcurrentHashMap
import tachiyomi.domain.track.anime.model.AnimeTrack as DomainAnimeTrack
import tachiyomi.domain.track.manga.model.MangaTrack as DomainMangaTrack

/**
 * Result states for processing queued AniList playback tracking updates (Milestone 4.5).
 */
sealed interface AnilistQueueProcessResult {
    data object Success : AnilistQueueProcessResult
    data object ReconciledNoOp : AnilistQueueProcessResult
    data object PermanentError : AnilistQueueProcessResult
    data class RetryableError(val cause: Throwable) : AnilistQueueProcessResult
}

class Anilist(id: Long) :
    BaseTracker(
        id,
        "AniList",
    ),
    MangaTracker,
    AnimeTracker,
    DeletableMangaTracker,
    DeletableAnimeTracker {

    companion object {
        const val READING = 1L
        const val WATCHING = 11L
        const val COMPLETED = 2L
        const val ON_HOLD = 3L
        const val DROPPED = 4L
        const val PLAN_TO_READ = 5L
        const val PLAN_TO_WATCH = 15L
        const val REREADING = 6L
        const val REWATCHING = 16L

        const val POINT_100 = "POINT_100"
        const val POINT_10 = "POINT_10"
        const val POINT_10_DECIMAL = "POINT_10_DECIMAL"
        const val POINT_5 = "POINT_5"
        const val POINT_3 = "POINT_3"
    }

    private val json: Json by injectLazy()

    private val interceptor by lazy { AnilistInterceptor(this, getPassword()) }

    internal var apiOverride: AnilistApi? = null

    internal val api: AnilistApi
        get() = apiOverride ?: defaultApi

    private val defaultApi by lazy { AnilistApi(client, interceptor) }

    internal var isLoggedInOverride: Boolean? = null

    override val isLoggedIn: Boolean
        get() = isLoggedInOverride ?: (getUsername().isNotEmpty() && getPassword().isNotEmpty())

    internal var usernameOverride: String? = null

    override fun getUsername(): String = usernameOverride ?: super.getUsername()

    internal var passwordOverride: String? = null

    override fun getPassword(): String = passwordOverride ?: super.getPassword()

    override val supportsReadingDates: Boolean = true

    override val supportsPrivateTracking: Boolean = true

    private val scorePreference by lazy { trackPreferences.anilistScoreType() }

    init {
        // If the preference is an int from APIv1, logout user to force using APIv2
        try {
            scorePreference.get()
        } catch (e: ClassCastException) {
            logout()
            scorePreference.delete()
        } catch (_: Throwable) {
            // Ignore in environments where Injekt preferences are not initialized
        }
    }

    override fun getLogo() = R.drawable.ic_tracker_anilist

    override fun getLogoColor() = Color.rgb(18, 25, 35)

    override fun getStatusListManga(): List<Long> {
        return listOf(READING, PLAN_TO_READ, COMPLETED, REREADING, ON_HOLD, DROPPED)
    }

    override fun getStatusListAnime(): List<Long> {
        return listOf(WATCHING, PLAN_TO_WATCH, COMPLETED, REWATCHING, ON_HOLD, DROPPED)
    }

    override fun getStatusForManga(status: Long): StringResource? = when (status) {
        READING -> MR.strings.reading
        PLAN_TO_READ -> MR.strings.plan_to_read
        COMPLETED -> MR.strings.completed
        REREADING -> MR.strings.repeating
        ON_HOLD -> MR.strings.paused
        DROPPED -> MR.strings.dropped
        else -> null
    }

    override fun getStatusForAnime(status: Long): StringResource? = when (status) {
        WATCHING -> AYMR.strings.watching
        PLAN_TO_WATCH -> AYMR.strings.plan_to_watch
        COMPLETED -> MR.strings.completed
        REWATCHING -> AYMR.strings.repeating_anime
        ON_HOLD -> MR.strings.paused
        DROPPED -> MR.strings.dropped
        else -> null
    }

    override fun getReadingStatus(): Long = READING

    override fun getWatchingStatus(): Long = WATCHING

    override fun getRereadingStatus(): Long = REREADING

    override fun getRewatchingStatus(): Long = REWATCHING

    override fun getCompletionStatus(): Long = COMPLETED

    override fun getScoreList(): ImmutableList<String> {
        return when (scorePreference.get()) {
            // 10 point
            POINT_10 -> IntRange(0, 10).map(Int::toString).toImmutableList()
            // 100 point
            POINT_100 -> IntRange(0, 100).map(Int::toString).toImmutableList()
            // 5 stars
            POINT_5 -> IntRange(0, 5).map { "$it ★" }.toImmutableList()
            // Smiley
            POINT_3 -> persistentListOf("-", "😦", "😐", "😊")
            // 10 point decimal
            POINT_10_DECIMAL -> IntRange(0, 100).map { (it / 10f).toString() }.toImmutableList()
            else -> throw Exception("Unknown score type")
        }
    }

    override fun get10PointScore(track: DomainMangaTrack): Double {
        // Score is stored in 100 point format
        return track.score / 10.0
    }

    override fun get10PointScore(track: DomainAnimeTrack): Double {
        // Score is stored in 100 point format
        return track.score / 10.0
    }

    override fun indexToScore(index: Int): Double {
        return when (scorePreference.get()) {
            // 10 point
            POINT_10 -> index * 10.0
            // 100 point
            POINT_100 -> index.toDouble()
            // 5 stars
            POINT_5 -> when (index) {
                0 -> 0.0
                else -> index * 20.0 - 10.0
            }
            // Smiley
            POINT_3 -> when (index) {
                0 -> 0.0
                else -> index * 25.0 + 10.0
            }
            // 10 point decimal
            POINT_10_DECIMAL -> index.toDouble()
            else -> throw Exception("Unknown score type")
        }
    }

    override fun displayScore(track: DomainMangaTrack): String {
        val score = track.score

        return when (scorePreference.get()) {
            POINT_5 -> when (score) {
                0.0 -> "0 ★"
                else -> "${((score + 10) / 20).toInt()} ★"
            }
            POINT_3 -> when {
                score == 0.0 -> "0"
                score <= 35 -> "😦"
                score <= 60 -> "😐"
                else -> "😊"
            }
            else -> track.toApiScore()
        }
    }

    override fun displayScore(track: DomainAnimeTrack): String {
        val score = track.score

        return when (scorePreference.get()) {
            POINT_5 -> when (score) {
                0.0 -> "0 ★"
                else -> "${((score + 10) / 20).toInt()} ★"
            }
            POINT_3 -> when {
                score == 0.0 -> "0"
                score <= 35 -> "😦"
                score <= 60 -> "😐"
                else -> "😊"
            }
            else -> track.toApiScore()
        }
    }

    private suspend fun add(track: MangaTrack): MangaTrack {
        return api.addLibManga(track)
    }

    private suspend fun add(track: AnimeTrack): AnimeTrack {
        return api.addLibAnime(track)
    }

    override suspend fun update(track: MangaTrack, didReadChapter: Boolean): MangaTrack {
        // If user was using API v1 fetch library_id
        if (track.library_id == null || track.library_id!! == 0L) {
            val libManga = api.findLibManga(track, getUsername().toInt())
                ?: throw Exception("$track not found on user library")
            track.library_id = libManga.library_id
        }

        if (track.status != COMPLETED) {
            if (didReadChapter) {
                if (track.last_chapter_read.toLong() == track.total_chapters && track.total_chapters > 0) {
                    track.status = COMPLETED
                    track.finished_reading_date = System.currentTimeMillis()
                } else if (track.status != REREADING) {
                    track.status = READING
                    if (track.last_chapter_read == 1.0) {
                        track.started_reading_date = System.currentTimeMillis()
                    }
                }
            }
        }

        return api.updateLibManga(track)
    }

    override suspend fun update(track: AnimeTrack, didWatchEpisode: Boolean): AnimeTrack {
        // If user was using API v1 fetch library_id
        if (track.library_id == null || track.library_id!! == 0L) {
            val libManga = api.findLibAnime(track, getUsername().toInt())
                ?: throw Exception("$track not found on user library")
            track.library_id = libManga.library_id
        }

        if (track.status != COMPLETED) {
            if (didWatchEpisode) {
                if (track.last_episode_seen.toLong() == track.total_episodes && track.total_episodes > 0) {
                    track.status = COMPLETED
                    track.finished_watching_date = System.currentTimeMillis()
                } else if (track.status != REWATCHING) {
                    track.status = WATCHING
                    if (track.last_episode_seen == 1.0) {
                        track.started_watching_date = System.currentTimeMillis()
                    }
                }
            }
        }

        return api.updateLibAnime(track)
    }

    override suspend fun delete(track: DomainMangaTrack) {
        if (track.libraryId == null || track.libraryId == 0L) {
            val libManga = api.findLibManga(track.toDbTrack(), getUsername().toInt()) ?: return
            return api.deleteLibManga(track.copy(id = libManga.library_id!!))
        }

        api.deleteLibManga(track)
    }

    override suspend fun delete(track: DomainAnimeTrack) {
        if (track.libraryId == null || track.libraryId!! == 0L) {
            val libAnime = api.findLibAnime(track.toDbTrack(), getUsername().toInt()) ?: return
            return api.deleteLibAnime(track.copy(id = libAnime.library_id!!))
        }

        api.deleteLibAnime(track)
    }

    override suspend fun bind(track: MangaTrack, hasReadChapters: Boolean): MangaTrack {
        val remoteTrack = api.findLibManga(track, getUsername().toInt())
        return if (remoteTrack != null) {
            track.copyPersonalFrom(remoteTrack, copyRemotePrivate = false)
            track.library_id = remoteTrack.library_id

            if (track.status != COMPLETED) {
                val isRereading = track.status == REREADING
                track.status = if (!isRereading && hasReadChapters) READING else track.status
            }

            update(track)
        } else {
            // Set default fields if it's not found in the list
            track.status = if (hasReadChapters) READING else PLAN_TO_READ
            track.score = 0.0
            add(track)
        }
    }

    override suspend fun bind(track: AnimeTrack, hasReadChapters: Boolean): AnimeTrack {
        val remoteTrack = api.findLibAnime(track, getUsername().toInt())
        return if (remoteTrack != null) {
            track.copyPersonalFrom(remoteTrack, copyRemotePrivate = false)
            track.library_id = remoteTrack.library_id

            if (track.status != COMPLETED) {
                val isRereading = track.status == REWATCHING
                track.status = if (!isRereading && hasReadChapters) WATCHING else track.status
            }

            update(track)
        } else {
            // Set default fields if it's not found in the list
            track.status = if (hasReadChapters) WATCHING else PLAN_TO_WATCH
            track.score = 0.0
            add(track)
        }
    }

    override suspend fun searchManga(query: String): List<MangaTrackSearch> {
        return api.search(query)
    }

    override suspend fun searchAnime(query: String): List<AnimeTrackSearch> {
        return api.searchAnime(query)
    }

    override suspend fun refresh(track: MangaTrack): MangaTrack {
        val remoteTrack = api.getLibManga(track, getUsername().toInt())
        track.copyPersonalFrom(remoteTrack)
        track.title = remoteTrack.title
        track.total_chapters = remoteTrack.total_chapters
        return track
    }

    override suspend fun refresh(track: AnimeTrack): AnimeTrack {
        val remoteTrack = api.getLibAnime(track, getUsername().toInt())
        track.copyPersonalFrom(remoteTrack)
        track.title = remoteTrack.title
        track.total_episodes = remoteTrack.total_episodes
        return track
    }

    override suspend fun login(username: String, password: String) = login(password)

    suspend fun login(token: String) {
        try {
            val oauth = api.createOAuth(token)
            interceptor.setAuth(oauth)
            val (username, scoreType) = api.getCurrentUser()
            scorePreference.set(scoreType)
            saveCredentials(username.toString(), oauth.accessToken)
        } catch (e: Throwable) {
            logout()
        }
    }

    override fun logout() {
        isLoggedInOverride = false
        usernameOverride = ""
        passwordOverride = ""
        try {
            super.logout()
            trackPreferences.trackToken(this).delete()
        } catch (_: Throwable) {
            // Ignore in environments where Injekt preferences are not initialized
        }
        try {
            interceptor.setAuth(null)
        } catch (_: Throwable) {
            // Ignore
        }
    }

    fun saveOAuth(alOAuth: ALOAuth?) {
        trackPreferences.trackToken(this).set(json.encodeToString(alOAuth))
    }

    fun loadOAuth(): ALOAuth? {
        return try {
            json.decodeFromString<ALOAuth>(trackPreferences.trackToken(this).get())
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Binds an anime with a confirmed AniList media ID directly to the user's AniList tracking entry.
     *
     * Semantics:
     * 1. If anilistId is invalid (<= 0) or user is signed out, returns null without network calls.
     * 2. If an existing tracking entry already exists locally for this anime, preserves it without resetting progress/score.
     * 3. Performs direct media-ID lookup via [AnilistApi.findLibAnime] without any fuzzy title search.
     * 4. If a remote entry exists on AniList, associates and persists it to local storage without resetting user data.
     * 5. If no remote entry exists, represents the anime as untracked (returns null) without creating a remote entry.
     * 6. Network errors preserve existing tracking and metadata state safely.
     * 7. HTTP 401 triggers logout() following existing tracker authentication handling.
     * 8. Repeated calls are idempotent.
     * 9. Cancellation propagates without corrupting state.
     */
    suspend fun bindWithConfirmedAnilistId(
        anime: Anime,
        anilistId: Int,
        getTracks: GetAnimeTracks = Injekt.get(),
        insertTrack: InsertAnimeTrack = Injekt.get(),
    ): AnimeTrack? {
        if (anilistId <= 0) return null
        if (!isLoggedIn) return null

        val userId = getUsername().toIntOrNull() ?: return null

        // Check if an existing AniList track already exists locally for this anime
        val existingTracks = withIOContext { getTracks.await(anime.id) }
        val existingTrack = existingTracks.find { it.trackerId == id }
        if (existingTrack != null) {
            return existingTrack.toDbTrack()
        }

        val queryTrack = AnimeTrack.create(id).apply {
            remote_id = anilistId.toLong()
        }

        val remoteTrack = try {
            withIOContext {
                api.findLibAnime(queryTrack, userId)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpException) {
            if (e.code == 401) {
                logout()
            }
            logcat(LogPriority.WARN, e) { "HTTP error looking up AniList list entry for media $anilistId" }
            return null
        } catch (e: Throwable) {
            if (e.message?.contains("expired", ignoreCase = true) == true ||
                e.message?.contains("Not authenticated", ignoreCase = true) == true
            ) {
                logout()
            }
            logcat(LogPriority.WARN, e) { "Failed to look up AniList list entry for media $anilistId" }
            return null
        }

        if (remoteTrack != null) {
            remoteTrack.anime_id = anime.id
            if (remoteTrack.tracking_url.isBlank()) {
                remoteTrack.tracking_url = AnilistApi.animeUrl(remoteTrack.remote_id)
            }
            val domainTrack = remoteTrack.toDomainTrack(idRequired = false)
            if (domainTrack != null) {
                withIOContext {
                    insertTrack.await(domainTrack)
                }
            }
            return remoteTrack
        }

        return null
    }

    /**
     * Refreshes the tracking state for an anime using its confirmed AniList media ID (Milestone 4.2).
     *
     * Semantics:
     * 1. Rejects missing (null) or invalid (<= 0) IDs safely, returning Error(IllegalArgumentException, false).
     * 2. Checks AniList authentication before making authenticated requests. Returns SignedOut if unauthenticated.
     * 3. Queries the user's AniList list entry using the exact media ID via [AnilistApi.findLibAnime].
     * 4. Maps remote fields accurately into [DomainAnimeTrack] (status, score, last_episode_seen, total_episodes, tracking_url).
     * 5. If existing local track is present, preserves its local primary key ID and updates the record in anime_sync.
     * 6. If media is not in the user's AniList library (remote entry is null), returns Untracked(mediaId).
     *    Never calls [AnilistApi.addLibAnime] or creates a remote entry.
     * 7. Preserves confirmed AniList ID in Anime.memo without modification.
     * 8. Does not erase or clear local tracking data on network/transient failures.
     * 9. Handles HTTP 401 via existing logout() and returns Error with isRetryable = false.
     * 10. Handles HTTP 429 and 5xx, timeouts, and IO exceptions with isRetryable = true (does NOT classify as Untracked).
     * 11. Rethrows CancellationException directly.
     */
    suspend fun refreshTrackingWithConfirmedAnilistId(
        anime: Anime,
        anilistId: Int?,
        getTracks: GetAnimeTracks = Injekt.get(),
        insertTrack: InsertAnimeTrack = Injekt.get(),
    ): AnilistTrackRefreshResult {
        if (anilistId == null) {
            return AnilistTrackRefreshResult.Error(
                IllegalArgumentException("Anime does not have a confirmed AniList ID"),
                isRetryable = false,
            )
        }
        if (anilistId <= 0) {
            return AnilistTrackRefreshResult.Error(
                IllegalArgumentException("Invalid AniList ID: $anilistId"),
                isRetryable = false,
            )
        }
        if (!isLoggedIn) {
            return AnilistTrackRefreshResult.SignedOut
        }

        val userId = getUsername().toIntOrNull() ?: return AnilistTrackRefreshResult.SignedOut

        val queryTrack = AnimeTrack.create(id).apply {
            remote_id = anilistId.toLong()
        }

        val remoteTrack = try {
            withIOContext {
                api.findLibAnime(queryTrack, userId)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpException) {
            if (e.code == 401) {
                logout()
                return AnilistTrackRefreshResult.Error(e, isRetryable = false)
            }
            logcat(LogPriority.WARN, e) { "HTTP error looking up AniList list entry for media $anilistId" }
            val isRetryable = e.code == 429 || e.code in 500..599
            return AnilistTrackRefreshResult.Error(e, isRetryable = isRetryable)
        } catch (e: Throwable) {
            if (e.message?.contains("expired", ignoreCase = true) == true ||
                e.message?.contains("Not authenticated", ignoreCase = true) == true
            ) {
                logout()
                return AnilistTrackRefreshResult.Error(e, isRetryable = false)
            }
            logcat(LogPriority.WARN, e) { "Failed to look up AniList list entry for media $anilistId" }
            val isRetryable = e is java.io.IOException
            return AnilistTrackRefreshResult.Error(e, isRetryable = isRetryable)
        }

        if (remoteTrack == null) {
            return AnilistTrackRefreshResult.Untracked(anilistId)
        }

        val existingTracks = withIOContext { getTracks.await(anime.id) }
        val existingTrack = existingTracks.find { it.trackerId == id }

        remoteTrack.anime_id = anime.id
        if (existingTrack != null) {
            remoteTrack.id = existingTrack.id
        }
        if (remoteTrack.tracking_url.isBlank()) {
            remoteTrack.tracking_url = AnilistApi.animeUrl(remoteTrack.remote_id)
        }

        val domainTrack = remoteTrack.toDomainTrack(idRequired = false)
            ?: return AnilistTrackRefreshResult.Error(
                IllegalStateException("Failed to convert remote track to domain model"),
                isRetryable = false,
            )

        withIOContext {
            insertTrack.await(domainTrack)
        }

        return AnilistTrackRefreshResult.Tracked(domainTrack)
    }

    /**
     * Mutates (adds or updates) the tracking state for an anime using its confirmed AniList media ID (Milestone 4.3).
     *
     * Preconditions & Semantics:
     * 1. Requires valid confirmed AniList ID (> 0).
     * 2. Validates progress (>= 0 and <= totalEpisodes when totalEpisodes > 0).
     * 3. Validates score (0.0..100.0).
     * 4. Validates status against supported AniList anime statuses.
     * 5. Checks AniList authentication before making authenticated requests.
     * 6. Calls [AnilistApi.updateLibAnime] if existing remote entry (libraryId) exists, otherwise calls [AnilistApi.addLibAnime].
     * 7. On ambiguous add failures (e.g. timeout / network exception), reconciles via read-only [AnilistApi.findLibAnime] before failing.
     * 8. Maps server response into [DomainAnimeTrack] and persists to anime_sync via [InsertAnimeTrack].
     * 9. On failure, preserves previous valid local tracking data.
     * 10. Handles HTTP 401 via [logout] and returns non-retryable error.
     * 11. Handles HTTP 429 and 5xx / IO exceptions with isRetryable = true.
     * 12. Propagates [CancellationException] directly.
     */
    suspend fun saveTrackingWithConfirmedAnilistId(
        anime: Anime,
        anilistId: Int?,
        status: Long,
        progress: Double,
        score: Double,
        totalEpisodes: Long = 0L,
        existingTrack: DomainAnimeTrack? = null,
        allowAdd: Boolean = true,
        getTracks: GetAnimeTracks = Injekt.get(),
        insertTrack: InsertAnimeTrack = Injekt.get(),
    ): AnilistTrackMutationResult {
        if (anilistId == null) {
            return AnilistTrackMutationResult.Error(
                IllegalArgumentException("Anime does not have a confirmed AniList ID"),
                isRetryable = false,
            )
        }
        if (anilistId <= 0) {
            return AnilistTrackMutationResult.Error(
                IllegalArgumentException("Invalid AniList ID: $anilistId"),
                isRetryable = false,
            )
        }
        if (progress < 0) {
            return AnilistTrackMutationResult.Error(
                IllegalArgumentException("Episode progress cannot be negative: $progress"),
                isRetryable = false,
            )
        }
        if (totalEpisodes > 0 && progress > totalEpisodes) {
            return AnilistTrackMutationResult.Error(
                IllegalArgumentException("Episode progress ($progress) cannot exceed total episodes ($totalEpisodes)"),
                isRetryable = false,
            )
        }
        if (score < 0.0 || score > 100.0) {
            return AnilistTrackMutationResult.Error(
                IllegalArgumentException("Score ($score) must be between 0 and 100"),
                isRetryable = false,
            )
        }

        val validStatuses = listOf(WATCHING, PLAN_TO_WATCH, COMPLETED, ON_HOLD, DROPPED, REWATCHING)
        if (status !in validStatuses) {
            return AnilistTrackMutationResult.Error(
                IllegalArgumentException("Invalid AniList status: $status"),
                isRetryable = false,
            )
        }

        if (!isLoggedIn) {
            return AnilistTrackMutationResult.Error(
                IllegalStateException("User is not signed in to AniList"),
                isRetryable = false,
            )
        }
        val userId = getUsername().toIntOrNull() ?: return AnilistTrackMutationResult.Error(
            IllegalStateException("Invalid AniList user ID"),
            isRetryable = false,
        )

        val currentTrack = existingTrack ?: withIOContext {
            getTracks.await(anime.id).find { it.trackerId == id }
        }
        var currentLibraryId = currentTrack?.libraryId
        var isUpdate = currentTrack != null && currentLibraryId != null && currentLibraryId > 0

        if (!allowAdd && !isUpdate) {
            if (currentTrack != null) {
                val remoteTrack = try {
                    withIOContext { api.findLibAnime(currentTrack.toDbTrack(), userId) }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    null
                }
                if (remoteTrack != null && remoteTrack.library_id != null && remoteTrack.library_id!! > 0) {
                    currentLibraryId = remoteTrack.library_id
                    isUpdate = true
                }
            }
            if (!isUpdate) {
                return AnilistTrackMutationResult.Error(
                    IllegalStateException("Cannot automatically add untracked anime to AniList"),
                    isRetryable = false,
                )
            }
        }

        if (isUpdate) {
            val latestTrack = if (!allowAdd) {
                withIOContext {
                    getTracks.await(anime.id).find { it.trackerId == id }
                }
            } else {
                null
            }
            if (!allowAdd && latestTrack != null && latestTrack.lastEpisodeSeen >= progress) {
                logcat(LogPriority.INFO) {
                    "Playback progress $progress is not newer than current recorded progress ${latestTrack.lastEpisodeSeen}. Skipping."
                }
                return AnilistTrackMutationResult.Success(latestTrack)
            }

            val effectiveScore = if (!allowAdd && latestTrack != null) latestTrack.score else score

            val trackToUpdate = currentTrack!!.toDbTrack().apply {
                this.library_id = currentLibraryId
                this.status = status
                this.last_episode_seen = progress
                this.score = effectiveScore
                if (totalEpisodes > 0) {
                    this.total_episodes = totalEpisodes
                }
                if (status == COMPLETED && finished_watching_date == 0L) {
                    finished_watching_date = System.currentTimeMillis()
                }
                if (status == WATCHING && started_watching_date == 0L) {
                    started_watching_date = System.currentTimeMillis()
                }
            }

            val remoteTrack = try {
                withIOContext {
                    api.updateLibAnime(trackToUpdate)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: HttpException) {
                if (e.code == 401) {
                    logout()
                    return AnilistTrackMutationResult.Error(e, isRetryable = false)
                }
                logcat(LogPriority.WARN, e) { "HTTP error updating AniList list entry for media $anilistId" }
                val isRetryable = e.code == 429 || e.code in 500..599
                return AnilistTrackMutationResult.Error(e, isRetryable = isRetryable)
            } catch (e: Throwable) {
                if (e.message?.contains("expired", ignoreCase = true) == true ||
                    e.message?.contains("Not authenticated", ignoreCase = true) == true
                ) {
                    logout()
                    return AnilistTrackMutationResult.Error(e, isRetryable = false)
                }
                logcat(LogPriority.WARN, e) { "Failed to update AniList list entry for media $anilistId" }
                val isRetryable = e is java.io.IOException
                return AnilistTrackMutationResult.Error(e, isRetryable = isRetryable)
            }

            remoteTrack.anime_id = anime.id
            remoteTrack.id = currentTrack.id
            try {
                if (remoteTrack.title.isBlank()) {
                    remoteTrack.title = anime.title
                }
            } catch (_: Throwable) {
                remoteTrack.title = anime.title
            }
            if (remoteTrack.tracking_url.isBlank()) {
                remoteTrack.tracking_url = AnilistApi.animeUrl(remoteTrack.remote_id)
            }

            val domainTrack = remoteTrack.toDomainTrack(idRequired = false)
                ?: return AnilistTrackMutationResult.Error(
                    IllegalStateException("Failed to convert remote track to domain model"),
                    isRetryable = false,
                )

            val trackAfterNetwork = if (!allowAdd) {
                withIOContext {
                    getTracks.await(anime.id).find { it.trackerId == id }
                }
            } else {
                null
            }
            val finalDomainTrack = if (!allowAdd && trackAfterNetwork != null) {
                domainTrack.copy(
                    lastEpisodeSeen = maxOf(domainTrack.lastEpisodeSeen, trackAfterNetwork.lastEpisodeSeen),
                    score = if (trackAfterNetwork.score > 0.0 &&
                        domainTrack.score == 0.0
                    ) {
                        trackAfterNetwork.score
                    } else {
                        domainTrack.score
                    },
                )
            } else {
                domainTrack
            }

            withIOContext {
                insertTrack.await(finalDomainTrack)
            }
            return AnilistTrackMutationResult.Success(finalDomainTrack)
        } else {
            if (!allowAdd) {
                return AnilistTrackMutationResult.Error(
                    IllegalStateException("Cannot automatically add untracked anime to AniList"),
                    isRetryable = false,
                )
            }

            val trackToAdd = AnimeTrack.create(id).apply {
                this.anime_id = anime.id
                this.remote_id = anilistId.toLong()
                this.title = anime.title
                this.status = status
                this.last_episode_seen = progress
                this.score = score
                this.total_episodes = totalEpisodes
                this.tracking_url = AnilistApi.animeUrl(remote_id)
                if (status == COMPLETED) {
                    finished_watching_date = System.currentTimeMillis()
                }
                if (status == WATCHING) {
                    started_watching_date = System.currentTimeMillis()
                }
            }

            val remoteTrack = try {
                withIOContext {
                    api.addLibAnime(trackToAdd)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: HttpException) {
                if (e.code == 401) {
                    logout()
                    return AnilistTrackMutationResult.Error(e, isRetryable = false)
                }
                logcat(LogPriority.WARN, e) { "HTTP error adding AniList list entry for media $anilistId" }
                val isRetryable = e.code == 429 || e.code in 500..599
                return AnilistTrackMutationResult.Error(e, isRetryable = isRetryable)
            } catch (e: Throwable) {
                if (e.message?.contains("expired", ignoreCase = true) == true ||
                    e.message?.contains("Not authenticated", ignoreCase = true) == true
                ) {
                    logout()
                    return AnilistTrackMutationResult.Error(e, isRetryable = false)
                }
                logcat(LogPriority.WARN, e) {
                    "Failed to add AniList list entry for media $anilistId, attempting reconciliation"
                }
                val reconciled = try {
                    withIOContext {
                        val queryTrack = AnimeTrack.create(id).apply { remote_id = anilistId.toLong() }
                        api.findLibAnime(queryTrack, userId)
                    }
                } catch (_: Throwable) {
                    null
                }
                if (reconciled != null) {
                    reconciled.anime_id = anime.id
                    try {
                        if (reconciled.title.isBlank()) {
                            reconciled.title = anime.title
                        }
                    } catch (_: Throwable) {
                        reconciled.title = anime.title
                    }
                    if (reconciled.tracking_url.isBlank()) {
                        reconciled.tracking_url = AnilistApi.animeUrl(reconciled.remote_id)
                    }
                    val domainTrack = reconciled.toDomainTrack(idRequired = false)
                    if (domainTrack != null) {
                        withIOContext { insertTrack.await(domainTrack) }
                        return AnilistTrackMutationResult.Success(domainTrack)
                    }
                }
                val isRetryable = e is java.io.IOException
                return AnilistTrackMutationResult.Error(e, isRetryable = isRetryable)
            }

            remoteTrack.anime_id = anime.id
            try {
                if (remoteTrack.title.isBlank()) {
                    remoteTrack.title = anime.title
                }
            } catch (_: Throwable) {
                remoteTrack.title = anime.title
            }
            if (remoteTrack.tracking_url.isBlank()) {
                remoteTrack.tracking_url = AnilistApi.animeUrl(remoteTrack.remote_id)
            }

            val domainTrack = remoteTrack.toDomainTrack(idRequired = false)
                ?: return AnilistTrackMutationResult.Error(
                    IllegalStateException("Failed to convert remote track to domain model"),
                    isRetryable = false,
                )

            withIOContext {
                insertTrack.await(domainTrack)
            }
            return AnilistTrackMutationResult.Success(domainTrack)
        }
    }

    /**
     * Updates an existing AniList tracking entry driven by playback completion (Milestone 4.4).
     *
     * Preconditions & Semantics:
     * 1. Requires authenticated user (isLoggedIn).
     * 2. Requires confirmed positive AniList media ID (> 0).
     * 3. Requires valid positive episode number (> 0).
     * 4. Enforces incognito privacy settings (respects both isIncognito and BasePreferences.incognitoMode).
     * 5. Enforces user preferences (TrackPreferences.autoUpdateTrack).
     * 6. Strictly verifies existing tracking entry in local database (NEVER adds an untracked anime to AniList).
     * 7. Only advances progress (never reduces progress for older/replayed episodes).
     * 8. Transitions to COMPLETED if known positive totalEpisodes is reached; otherwise preserves existing status.
     * 9. Preserves existing score and unrelated tracking fields.
     * 10. Reconciles with latest track state before mutating to prevent overwriting manual edits or newer progress.
     */
    suspend fun updateProgressFromPlayback(
        anime: Anime,
        episodeNumber: Double,
        isIncognito: Boolean = false,
        getTracks: GetAnimeTracks = Injekt.get(),
        insertTrack: InsertAnimeTrack = Injekt.get(),
        basePreferences: BasePreferences = Injekt.get(),
        trackPreferences: TrackPreferences = Injekt.get(),
        delayedTrackingStore: DelayedAnimeTrackingStore? = null,
    ): AnilistTrackMutationResult {
        if (isIncognito || basePreferences.incognitoMode().get()) {
            return AnilistTrackMutationResult.Error(
                IllegalStateException("Incognito mode prevents automatic tracking updates"),
                isRetryable = false,
            )
        }
        if (!trackPreferences.autoUpdateTrack().get()) {
            return AnilistTrackMutationResult.Error(
                IllegalStateException("Automatic tracking update is disabled in preferences"),
                isRetryable = false,
            )
        }
        if (!isLoggedIn) {
            return AnilistTrackMutationResult.Error(
                IllegalStateException("User is not signed in to AniList"),
                isRetryable = false,
            )
        }
        if (episodeNumber <= 0 || episodeNumber.isNaN() || episodeNumber.isInfinite()) {
            return AnilistTrackMutationResult.Error(
                IllegalArgumentException("Invalid episode number: $episodeNumber"),
                isRetryable = false,
            )
        }

        val lock = animeLocks.computeIfAbsent(anime.id) { Mutex() }
        return lock.withLock {
            val currentTrack = withIOContext {
                getTracks.await(anime.id).find { it.trackerId == id }
            }
            if (currentTrack == null || currentTrack.remoteId <= 0) {
                return@withLock AnilistTrackMutationResult.Error(
                    IllegalStateException("Anime is not tracked on AniList"),
                    isRetryable = false,
                )
            }

            val anilistId = anime.getAnilistId() ?: currentTrack.remoteId.toInt().takeIf { it > 0 }
            if (anilistId == null || anilistId <= 0) {
                return@withLock AnilistTrackMutationResult.Error(
                    IllegalArgumentException("Anime does not have a confirmed AniList ID"),
                    isRetryable = false,
                )
            }

            // Never reduce progress or send redundant updates
            if (episodeNumber <= currentTrack.lastEpisodeSeen) {
                return@withLock AnilistTrackMutationResult.Success(currentTrack)
            }

            // Pre-enqueue before in-flight mutation if store provided
            delayedTrackingStore?.addAnime(
                trackId = currentTrack.id,
                lastEpisodeSeen = episodeNumber,
                animeId = anime.id,
                mediaId = anilistId.toLong(),
                accountId = getUsername(),
            )

            // Determine new status
            val totalEpisodes = currentTrack.totalEpisodes
            val newStatus = if (totalEpisodes > 0 && episodeNumber.toLong() >= totalEpisodes) {
                COMPLETED
            } else if (currentTrack.status == PLAN_TO_WATCH) {
                WATCHING
            } else {
                currentTrack.status
            }

            val result = saveTrackingWithConfirmedAnilistId(
                anime = anime,
                anilistId = anilistId,
                status = newStatus,
                progress = episodeNumber,
                score = currentTrack.score,
                totalEpisodes = totalEpisodes,
                existingTrack = currentTrack,
                allowAdd = false,
                getTracks = getTracks,
                insertTrack = insertTrack,
            )

            when (result) {
                is AnilistTrackMutationResult.Success -> {
                    delayedTrackingStore?.removeAnimeItem(currentTrack.id)
                }
                is AnilistTrackMutationResult.Error -> {
                    if (!result.isRetryable) {
                        delayedTrackingStore?.removeAnimeItem(currentTrack.id)
                    }
                }
            }

            result
        }
    }

    /**
     * Reconciles a queued playback tracking item against remote AniList and local state (Milestone 4.5).
     *
     * Preconditions & Semantics:
     * 1. Requires authenticated user (isLoggedIn); stops retry loop on 401 logout.
     * 2. Requires automatic tracking permitted (autoUpdateTrack) and incognito off.
     * 3. Queries exact remote entry via findLibAnime; if null (removed from AniList), NEVER calls addLibAnime.
     * 4. Compares queued progress against current remote & local state: never regresses progress.
     * 5. If remote/local is already equal or ahead, returns ReconciledNoOp without sending mutation.
     * 6. If queued progress is ahead, mutates using latest remote status and score (unless reaching known positive total, then COMPLETED).
     * 7. Ambiguous failures / timeouts re-verify findLibAnime before deciding whether to retry.
     * 8. Serialized per anime via animeLocks to prevent racing with playback or manual edits.
     */
    suspend fun reconcileQueuedPlaybackProgress(
        item: DelayedAnimeTrackingStore.DelayedAnimeTrackingItem,
        track: tachiyomi.domain.track.anime.model.AnimeTrack,
        getTracks: GetAnimeTracks = Injekt.get(),
        insertTrack: InsertAnimeTrack = Injekt.get(),
        basePreferences: BasePreferences = Injekt.get(),
        trackPreferences: TrackPreferences = Injekt.get(),
    ): AnilistQueueProcessResult {
        if (basePreferences.incognitoMode().get()) {
            return AnilistQueueProcessResult.PermanentError
        }
        if (!trackPreferences.autoUpdateTrack().get()) {
            return AnilistQueueProcessResult.PermanentError
        }
        if (!isLoggedIn) {
            return AnilistQueueProcessResult.PermanentError
        }
        val mediaId = if (item.mediaId > 0) item.mediaId else track.remoteId
        if (mediaId <= 0) {
            return AnilistQueueProcessResult.PermanentError
        }

        val lock = animeLocks.computeIfAbsent(track.animeId) { Mutex() }
        return lock.withLock {
            val userId = try {
                getUsername().toInt()
            } catch (_: Exception) {
                return@withLock AnilistQueueProcessResult.PermanentError
            }

            if (item.accountId.isNotBlank() && item.accountId != userId.toString()) {
                return@withLock AnilistQueueProcessResult.PermanentError
            }

            val queryTrack = AnimeTrack.create(id).apply { remote_id = mediaId }
            val remoteTrack = try {
                withIOContext {
                    api.findLibAnime(queryTrack, userId)
                }
            } catch (e: HttpException) {
                if (e.code == 401) {
                    logout()
                    return@withLock AnilistQueueProcessResult.PermanentError
                }
                val isRetryable = e.code == 429 || e.code in 500..599
                return@withLock if (isRetryable) {
                    AnilistQueueProcessResult.RetryableError(
                        e,
                    )
                } else {
                    AnilistQueueProcessResult.PermanentError
                }
            } catch (e: Throwable) {
                val isRetryable = e is java.io.IOException
                return@withLock if (isRetryable) {
                    AnilistQueueProcessResult.RetryableError(
                        e,
                    )
                } else {
                    AnilistQueueProcessResult.PermanentError
                }
            }

            // Anime is not tracked remotely: permanent no-op; NEVER add remotely
            if (remoteTrack == null) {
                return@withLock AnilistQueueProcessResult.ReconciledNoOp
            }

            val currentLocalTrack = withIOContext { getTracks.awaitOne(track.id) } ?: track
            val effectiveCurrentProgress = maxOf(remoteTrack.last_episode_seen, currentLocalTrack.lastEpisodeSeen)

            val trackTitle = try {
                if (remoteTrack.title.isNotBlank()) remoteTrack.title else track.title
            } catch (_: Throwable) {
                track.title
            }

            // Never reduce progress or send redundant updates
            if (effectiveCurrentProgress >= item.lastEpisodeSeen) {
                if (remoteTrack.last_episode_seen > currentLocalTrack.lastEpisodeSeen) {
                    remoteTrack.anime_id = track.animeId
                    remoteTrack.id = track.id
                    try {
                        if (remoteTrack.title.isBlank()) {
                            remoteTrack.title = trackTitle
                        }
                    } catch (_: Throwable) {
                        remoteTrack.title = trackTitle
                    }
                    if (remoteTrack.tracking_url.isBlank()) {
                        remoteTrack.tracking_url = AnilistApi.animeUrl(remoteTrack.remote_id)
                    }
                    val refreshedDomainTrack = remoteTrack.toDomainTrack(idRequired = true)
                    if (refreshedDomainTrack != null) {
                        withIOContext { insertTrack.await(refreshedDomainTrack) }
                    }
                }
                return@withLock AnilistQueueProcessResult.ReconciledNoOp
            }

            // Queued progress is ahead! Update progress while preserving remote status and score
            val totalEpisodes = if (remoteTrack.total_episodes > 0) {
                remoteTrack.total_episodes
            } else {
                currentLocalTrack.totalEpisodes
            }
            val newStatus = if (totalEpisodes > 0 && item.lastEpisodeSeen.toLong() >= totalEpisodes) {
                COMPLETED
            } else if (remoteTrack.status == PLAN_TO_WATCH) {
                WATCHING
            } else {
                remoteTrack.status
            }

            val trackToUpdate = AnimeTrack.create(id).apply {
                this.anime_id = track.animeId
                this.remote_id = mediaId
                this.library_id = remoteTrack.library_id
                this.title = trackTitle
                this.last_episode_seen = item.lastEpisodeSeen.toDouble()
                this.score = remoteTrack.score
                this.status = newStatus
                this.total_episodes = totalEpisodes
                this.tracking_url = AnilistApi.animeUrl(remote_id)
                if (newStatus == COMPLETED) {
                    finished_watching_date = System.currentTimeMillis()
                }
            }

            val updatedRemoteTrack = try {
                withIOContext {
                    api.updateLibAnime(trackToUpdate)
                }
            } catch (e: HttpException) {
                if (e.code == 401) {
                    logout()
                    return@withLock AnilistQueueProcessResult.PermanentError
                }
                val isRetryable = e.code == 429 || e.code in 500..599
                return@withLock if (isRetryable) {
                    AnilistQueueProcessResult.RetryableError(
                        e,
                    )
                } else {
                    AnilistQueueProcessResult.PermanentError
                }
            } catch (e: Throwable) {
                // Ambiguous network outcome / timeout: recheck remote entry before deciding retry
                val recheck = try {
                    withIOContext { api.findLibAnime(queryTrack, userId) }
                } catch (_: Throwable) {
                    null
                }
                if (recheck != null && recheck.last_episode_seen >= item.lastEpisodeSeen) {
                    recheck.anime_id = track.animeId
                    recheck.id = track.id
                    try {
                        if (recheck.title.isBlank()) {
                            recheck.title = trackTitle
                        }
                    } catch (_: Throwable) {
                        recheck.title = trackTitle
                    }
                    if (recheck.tracking_url.isBlank()) {
                        recheck.tracking_url = AnilistApi.animeUrl(recheck.remote_id)
                    }
                    val domainTrack = recheck.toDomainTrack(idRequired = true)
                    if (domainTrack != null) {
                        withIOContext { insertTrack.await(domainTrack) }
                    }
                    return@withLock AnilistQueueProcessResult.Success
                }
                val isRetryable = e is java.io.IOException
                return@withLock if (isRetryable) {
                    AnilistQueueProcessResult.RetryableError(
                        e,
                    )
                } else {
                    AnilistQueueProcessResult.PermanentError
                }
            }

            updatedRemoteTrack.anime_id = track.animeId
            updatedRemoteTrack.id = track.id
            try {
                if (updatedRemoteTrack.title.isBlank()) {
                    updatedRemoteTrack.title = trackTitle
                }
            } catch (_: Throwable) {
                updatedRemoteTrack.title = trackTitle
            }
            if (updatedRemoteTrack.tracking_url.isBlank()) {
                updatedRemoteTrack.tracking_url = AnilistApi.animeUrl(updatedRemoteTrack.remote_id)
            }
            val finalDomainTrack = updatedRemoteTrack.toDomainTrack(idRequired = true)
                ?: return@withLock AnilistQueueProcessResult.PermanentError
            withIOContext {
                insertTrack.await(finalDomainTrack)
            }
            AnilistQueueProcessResult.Success
        }
    }

    suspend fun fetchTasteEntries(): Pair<List<TrackerTasteEntry>, List<TrackerTasteEntry>> {
        val userId = getUsername().toIntOrNull() ?: api.getCurrentUser().first
        val anime = api.getUserTasteList(userId, TrackerMediaType.ANIME)
        val manga = api.getUserTasteList(userId, TrackerMediaType.MANGA)
        return anime to manga
    }

    private val animeLocks = ConcurrentHashMap<Long, Mutex>()
}
