package tachiyomi.domain.ytie.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.security.MessageDigest
import java.util.UUID

/**
 * Typed behavioural event contract for the Yakusoku Taste Intelligence Engine (YTIE).
 *
 * All identifiers are deterministic and device-independent where possible so future
 * synchronization and ContentSense alignment can operate without storing raw stream URLs,
 * cookies, tokens, coordinates, or sensitive user input.
 */
object YtieSchema {
    const val CURRENT_VERSION: Int = 1
    const val MAX_STRING_LEN: Int = 512
    const val MAX_LIST_ITEMS: Int = 32
}

@Serializable
enum class EventOrigin {
    USER,
    SYSTEM,
    IMPORTED,
    SYNC,
}

@Serializable
enum class YtieScreenContext {
    HOME,
    SEARCH,
    DISCOVERY,
    LIBRARY,
    SCHEDULE,
    ANIME_DETAILS,
    PLAYER,
    BROWSE,
    SETTINGS,
    MORE,
    EXTERNAL_INTENT,
    SYSTEM,
}

@Serializable
enum class EventCriticality {
    CRITICAL,
    STANDARD,
}

@Serializable
enum class YtieEventType {
    // Application & navigation lifecycle
    APP_SESSION_START,
    APP_SESSION_END,
    APP_FOREGROUND,
    APP_BACKGROUND,
    APP_INACTIVITY_GAP,
    APP_INTERRUPTED,
    SCREEN_TRANSITION,

    // Anime details session & interactions
    DETAILS_VISIT_START,
    DETAILS_VISIT_END,
    DETAILS_SYNOPSIS_TOGGLED,
    DETAILS_EPISODE_LIST_INTERACTED,
    DETAILS_RELATED_ANIME_SELECTED,
    DETAILS_SOURCE_CHANGED,
    DETAILS_PLAYBACK_CONVERTED,

    // Search & discovery intelligence
    SEARCH_SUBMITTED,
    SEARCH_FILTER_CHANGED,
    SEARCH_RESULT_SELECTED,
    SEARCH_ABANDONED,

    // Recommendation interactions
    RECOMMENDATION_LIST_GENERATED,
    RECOMMENDATION_IMPRESSION,
    RECOMMENDATION_SELECTED,
    RECOMMENDATION_DISMISSED,
    RECOMMENDATION_FEEDBACK,

    // Semantic navigation & content actions
    ANIME_OPENED,
    EPISODE_INFO_OPENED,
    FILTER_CHANGED,
    SORT_CHANGED,

    // Playback pipeline & session events
    PLAYBACK_REQUESTED,
    STREAM_RESOLUTION_STARTED,
    STREAM_RESOLUTION_SUCCEEDED,
    STREAM_RESOLUTION_FAILED,
    STREAM_SELECTED,
    MEDIA_LOADED,
    PLAYBACK_STARTED,
    PLAYBACK_PAUSED,
    PLAYBACK_RESUMED,
    PLAYBACK_SEEK,
    PLAYBACK_BUFFERING_START,
    PLAYBACK_BUFFERING_END,
    PLAYBACK_QUALITY_CHANGED,
    PLAYBACK_AUDIO_TRACK_CHANGED,
    PLAYBACK_SUBTITLE_TRACK_CHANGED,
    PLAYBACK_SPEED_CHANGED,
    PLAYBACK_INTERRUPTED,
    PLAYBACK_ERROR,
    EPISODE_COMPLETED,
    EPISODE_TRANSITION,
    PLAYBACK_EXITED,
    PLAYBACK_BACKGROUNDED,
    PLAYBACK_PIP_CHANGED,
    EXTERNAL_PLAYER_HANDOFF,

    // Library, tracking & explicit feedback
    LIBRARY_ANIME_ADDED,
    LIBRARY_ANIME_REMOVED,
    LIBRARY_CATEGORY_CHANGED,
    WATCH_STATUS_CHANGED,
    FAVORITE_CHANGED,
    RATING_CHANGED,
    EXPLICIT_FEEDBACK_SET,
    EPISODE_BOOKMARK_CHANGED,
    EPISODE_FILLERMARK_CHANGED,

    // Historical legacy import marker
    LEGACY_DATA_IMPORTED,
    ;

    val criticality: EventCriticality
        get() = when (this) {
            APP_SESSION_START,
            APP_SESSION_END,
            APP_FOREGROUND,
            APP_BACKGROUND,
            APP_INTERRUPTED,
            DETAILS_VISIT_START,
            DETAILS_VISIT_END,
            PLAYBACK_REQUESTED,
            STREAM_RESOLUTION_STARTED,
            STREAM_RESOLUTION_SUCCEEDED,
            STREAM_RESOLUTION_FAILED,
            STREAM_SELECTED,
            MEDIA_LOADED,
            PLAYBACK_STARTED,
            PLAYBACK_PAUSED,
            PLAYBACK_RESUMED,
            PLAYBACK_SEEK,
            PLAYBACK_BUFFERING_START,
            PLAYBACK_BUFFERING_END,
            PLAYBACK_SPEED_CHANGED,
            PLAYBACK_INTERRUPTED,
            PLAYBACK_ERROR,
            EPISODE_COMPLETED,
            EPISODE_TRANSITION,
            PLAYBACK_EXITED,
            PLAYBACK_BACKGROUNDED,
            PLAYBACK_PIP_CHANGED,
            EXTERNAL_PLAYER_HANDOFF,
            LIBRARY_ANIME_ADDED,
            LIBRARY_ANIME_REMOVED,
            LIBRARY_CATEGORY_CHANGED,
            WATCH_STATUS_CHANGED,
            FAVORITE_CHANGED,
            RATING_CHANGED,
            EXPLICIT_FEEDBACK_SET,
            EPISODE_BOOKMARK_CHANGED,
            EPISODE_FILLERMARK_CHANGED,
            RECOMMENDATION_DISMISSED,
            RECOMMENDATION_FEEDBACK,
            -> EventCriticality.CRITICAL

            else -> EventCriticality.STANDARD
        }

    val isCritical: Boolean
        get() = criticality == EventCriticality.CRITICAL
}

@Serializable
enum class TechnicalErrorCategory {
    NONE,
    EXTENSION_RESOLUTION,
    SOURCE_UNAVAILABLE,
    NETWORK_TIMEOUT,
    NETWORK_HTTP,
    UNSUPPORTED_MEDIA,
    DECODER_ERROR,
    NO_PLAYABLE_STREAMS,
    HTTP_SERVER_FAILURE,
    PROCESS_INTERRUPTION,
    UNKNOWN,
}

@Serializable
enum class SeekDirection {
    FORWARD,
    BACKWARD,
    JUMP,
}

@Serializable
enum class SessionTerminationState {
    ACTIVE,
    CLEAN_EXIT,
    BACKGROUNDED,
    UNCLEAN_OR_PROCESS_DEATH,
    INTERRUPTED,
}

/**
 * Stable, privacy-safe identity for an anime, episode, source, and playback edition.
 * Raw streaming URLs, credentials, headers, and tokens are never stored.
 */
@Serializable
data class YtieContentRef(
    val canonicalAnimeKey: String? = null,
    val localAnimeId: Long? = null,
    val anilistId: Int? = null,
    val sourceId: Long? = null,
    val episodeKey: String? = null,
    val localEpisodeId: Long? = null,
    val episodeNumber: Float? = null,
    val editionKey: String? = null,
) {
    companion object {
        fun animeKey(
            anilistId: Int?,
            sourceId: Long?,
            animeUrl: String?,
            localAnimeId: Long? = null,
        ): String? {
            val cleanAnilist = anilistId?.takeIf { it > 0 }
            if (cleanAnilist != null) return "anilist:$cleanAnilist"
            if (sourceId != null && !animeUrl.isNullOrBlank()) {
                return "provider:$sourceId:${sha256("$sourceId\n$animeUrl")}"
            }
            return localAnimeId?.takeIf { it > 0 }?.let { "local_anime:$it" }
        }

        fun episodeKey(
            sourceId: Long?,
            animeUrl: String?,
            episodeUrl: String?,
            localEpisodeId: Long? = null,
        ): String? {
            if (sourceId != null && !animeUrl.isNullOrBlank() && !episodeUrl.isNullOrBlank()) {
                return "provider:$sourceId:${sha256("$sourceId\n$animeUrl\n$episodeUrl")}"
            }
            return localEpisodeId?.takeIf { it > 0 }?.let { "local_episode:$it" }
        }

        fun sha256(input: String): String {
            val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
            val hex = "0123456789abcdef"
            val out = CharArray(bytes.size * 2)
            bytes.forEachIndexed { index, byte ->
                val unsigned = byte.toInt() and 0xff
                out[index * 2] = hex[unsigned ushr 4]
                out[index * 2 + 1] = hex[unsigned and 0xf]
            }
            return out.concatToString()
        }
    }
}

/**
 * Stable playback variant / edition context used to keep timelines from different
 * releases, Sub/Dub variants, or edits separated unless explicitly aligned.
 */
@Serializable
data class PlaybackEdition(
    val sourceId: Long,
    val hosterName: String? = null,
    val variantLabel: String? = null,
    val resolutionHeight: Int? = null,
    val streamLanguage: String? = null,
    val audioLanguage: String? = null,
    val subtitleLanguage: String? = null,
    val isExternalPlayer: Boolean = false,
) {
    val editionKey: String
        get() {
            val raw = listOf(
                sourceId.toString(),
                hosterName.orEmpty().trim().lowercase(),
                variantLabel.orEmpty().trim().lowercase(),
                resolutionHeight?.toString().orEmpty(),
                streamLanguage.orEmpty().trim().lowercase(),
                audioLanguage.orEmpty().trim().lowercase(),
                subtitleLanguage.orEmpty().trim().lowercase(),
                if (isExternalPlayer) "ext" else "mpv",
            ).joinToString("|")
            return "edition:${YtieContentRef.sha256(raw).take(24)}"
        }
}

@Serializable
sealed interface YtieEventPayload {

    @Serializable
    @SerialName("app_session")
    data class AppSession(
        val action: String,
        val activeForegroundMs: Long = 0L,
        val pipDurationMs: Long = 0L,
        val inactivityMs: Long = 0L,
        val terminationState: SessionTerminationState = SessionTerminationState.ACTIVE,
        val priorUncleanSessionId: String? = null,
    ) : YtieEventPayload

    @Serializable
    @SerialName("screen_transition")
    data class ScreenTransition(
        val fromScreen: String?,
        val toScreen: String,
        val trigger: String? = null,
    ) : YtieEventPayload

    @Serializable
    @SerialName("details_visit")
    data class DetailsVisit(
        val action: String,
        val navigationOrigin: String,
        val dwellActiveMs: Long = 0L,
        val dwellWallMs: Long = 0L,
        val synopsisExpanded: Boolean = false,
        val episodeListInteracted: Boolean = false,
        val relatedSelected: Boolean = false,
        val sourceChanged: Boolean = false,
        val libraryChanged: Boolean = false,
        val convertedToPlayback: Boolean = false,
        val isRevisit: Boolean = false,
        val timeSincePreviousVisitMs: Long? = null,
    ) : YtieEventPayload

    @Serializable
    @SerialName("details_interaction")
    data class DetailsInteraction(
        val interactionKind: String,
        val expanded: Boolean? = null,
        val targetAnimeKey: String? = null,
        val targetLocalAnimeId: Long? = null,
        val previousSourceId: Long? = null,
        val newSourceId: Long? = null,
    ) : YtieEventPayload

    @Serializable
    @SerialName("search")
    data class Search(
        val action: String,
        val queryStored: String? = null,
        val queryPresent: Boolean = false,
        val queryLength: Int = 0,
        val resultCount: Int = 0,
        val selectedRank: Int? = null,
        val filtersSummary: List<String> = emptyList(),
        val sortMode: String? = null,
        val transitionedTo: String? = null,
    ) : YtieEventPayload

    @Serializable
    @SerialName("recommendation")
    data class Recommendation(
        val action: String,
        val recommendationRequestId: String,
        val itemCount: Int = 0,
        val positionIndex: Int? = null,
        val isPersonalized: Boolean? = null,
        val feedbackReaction: String? = null,
        val reasonTag: String? = null,
        val algorithmVersion: String? = null,
        val profileRevision: Long? = null,
        val recommendationContext: String? = null,
        val candidateId: String? = null,
    ) : YtieEventPayload

    @Serializable
    @SerialName("semantic_interaction")
    data class SemanticInteraction(
        val action: String,
        val category: String? = null,
        val previousValue: String? = null,
        val newValue: String? = null,
        val extra: Map<String, String> = emptyMap(),
    ) : YtieEventPayload

    @Serializable
    @SerialName("playback")
    data class Playback(
        val stage: String,
        val positionMs: Long = 0L,
        val previousPositionMs: Long? = null,
        val seekTargetMs: Long? = null,
        val episodeDurationMs: Long? = null,
        val speed: Float = 1.0f,
        val selectedLanguage: String? = null,
        val selectedQuality: String? = null,
        val resolutionHeight: Int? = null,
        val hosterName: String? = null,
        val audioTrackId: Int? = null,
        val audioTrackLang: String? = null,
        val subtitleTrackId: Int? = null,
        val subtitleTrackLang: String? = null,
        val isPip: Boolean = false,
        val isBackgrounded: Boolean = false,
        val isExternalPlayer: Boolean = false,
        val completionRatio: Float? = null,
        val errorCategory: TechnicalErrorCategory = TechnicalErrorCategory.NONE,
        val errorCode: String? = null,
    ) : YtieEventPayload

    @Serializable
    @SerialName("library_feedback")
    data class LibraryFeedback(
        val changeKind: String,
        val previousValue: String? = null,
        val newValue: String? = null,
        val scoreNormalized: Double? = null,
        val categories: List<String> = emptyList(),
        val isImportedOrSync: Boolean = false,
    ) : YtieEventPayload
}

@Serializable
data class YtieEventEnvelope(
    val eventId: String = UUID.randomUUID().toString(),
    val eventType: YtieEventType,
    val schemaVersion: Int = YtieSchema.CURRENT_VERSION,
    val occurredAtUtcMs: Long,
    val timezoneOffsetMinutes: Int,
    val timezoneId: String,
    val elapsedRealtimeMs: Long,
    val appSessionId: String,
    val interactionSessionId: String? = null,
    val playbackSessionId: String? = null,
    val canonicalAnimeKey: String? = null,
    val localAnimeId: Long? = null,
    val anilistId: Int? = null,
    val episodeKey: String? = null,
    val localEpisodeId: Long? = null,
    val sourceId: Long? = null,
    val editionKey: String? = null,
    val originScreen: String,
    val origin: EventOrigin = EventOrigin.USER,
    val dedupKey: String? = null,
    val payload: YtieEventPayload,
    val isImported: Boolean = false,
) {
    fun validate(): Result<YtieEventEnvelope> {
        if (eventId.isBlank() || eventId.length > 128) {
            return Result.failure(IllegalArgumentException("Invalid eventId"))
        }
        if (schemaVersion <= 0) {
            return Result.failure(IllegalArgumentException("Invalid schemaVersion: $schemaVersion"))
        }
        if (occurredAtUtcMs < 0L) {
            return Result.failure(IllegalArgumentException("Negative occurredAtUtcMs"))
        }
        if (elapsedRealtimeMs < 0L) {
            return Result.failure(IllegalArgumentException("Negative elapsedRealtimeMs"))
        }
        if (appSessionId.isBlank() || originScreen.isBlank()) {
            return Result.failure(IllegalArgumentException("Missing appSessionId or originScreen"))
        }
        if (canonicalAnimeKey != null && containsForbiddenSecretOrRawUrl(canonicalAnimeKey)) {
            return Result.failure(IllegalArgumentException("Unsafe canonicalAnimeKey"))
        }
        if (episodeKey != null && containsForbiddenSecretOrRawUrl(episodeKey)) {
            return Result.failure(IllegalArgumentException("Unsafe episodeKey"))
        }
        if (payload is YtieEventPayload.Search &&
            payload.queryStored != null &&
            payload.queryStored.length > YtieSchema.MAX_STRING_LEN
        ) {
            return Result.failure(IllegalArgumentException("Search query exceeds max length"))
        }
        if (payload is YtieEventPayload.Playback) {
            if (payload.speed <= 0f || payload.speed > 16f) {
                return Result.failure(IllegalArgumentException("Invalid playback speed: ${payload.speed}"))
            }
            if (payload.positionMs < 0L) {
                return Result.failure(IllegalArgumentException("Negative playback position"))
            }
        }
        return Result.success(this)
    }

    companion object {
        private val forbiddenMarkers = listOf(
            "http://",
            "https://",
            "rtmp://",
            "magnet:?",
            "bearer ",
            "cookie=",
            "set-cookie",
            "authorization=",
            "access_token=",
            "refresh_token=",
        )

        fun containsForbiddenSecretOrRawUrl(value: String): Boolean {
            val lower = value.lowercase()
            return forbiddenMarkers.any { lower.contains(it) }
        }
    }
}
