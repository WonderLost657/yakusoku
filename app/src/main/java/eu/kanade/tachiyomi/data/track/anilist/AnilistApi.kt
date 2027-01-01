package eu.kanade.tachiyomi.data.track.anilist

import android.net.Uri
import androidx.core.net.toUri
import eu.kanade.tachiyomi.data.database.models.anime.AnimeTrack
import eu.kanade.tachiyomi.data.database.models.manga.MangaTrack
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.data.track.anilist.dto.ALAddEntryResult
import eu.kanade.tachiyomi.data.track.anilist.dto.ALCurrentUserResult
import eu.kanade.tachiyomi.data.track.anilist.dto.ALOAuth
import eu.kanade.tachiyomi.data.track.anilist.dto.ALSearchResult
import eu.kanade.tachiyomi.data.track.anilist.dto.ALUserListEntryQueryResult
import eu.kanade.tachiyomi.data.track.model.AnimeTrackSearch
import eu.kanade.tachiyomi.data.track.model.MangaTrackSearch
import eu.kanade.tachiyomi.data.ytie.tracker.TrackerMediaType
import eu.kanade.tachiyomi.data.ytie.tracker.TrackerTasteEntry
import eu.kanade.tachiyomi.data.ytie.tracker.TrackerTasteStatus
import eu.kanade.tachiyomi.network.POST
import eu.kanade.tachiyomi.network.awaitSuccess
import eu.kanade.tachiyomi.network.interceptor.rateLimit
import eu.kanade.tachiyomi.network.jsonMime
import eu.kanade.tachiyomi.network.parseAs
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import tachiyomi.core.common.util.lang.withIOContext
import uy.kohesive.injekt.injectLazy
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.time.Duration.Companion.minutes
import tachiyomi.domain.track.anime.model.AnimeTrack as DomainAnimeTrack
import tachiyomi.domain.track.manga.model.MangaTrack as DomainMangaTrack

class AnilistApi(val client: OkHttpClient, interceptor: AnilistInterceptor) {

    private val json: Json by injectLazy()

    private val authClient = client.newBuilder()
        .addInterceptor(interceptor)
        .rateLimit(permits = 85, period = 1.minutes)
        .build()

    suspend fun addLibManga(track: MangaTrack): MangaTrack {
        return withIOContext {
            val query = """
            |mutation AddManga(${'$'}mangaId: Int, ${'$'}progress: Int, ${'$'}status: MediaListStatus, ${'$'}private: Boolean) {
                |SaveMediaListEntry (mediaId: ${'$'}mangaId, progress: ${'$'}progress, status: ${'$'}status, private: ${'$'}private) {
                |   id
                |   status
                |}
            |}
            |
            """.trimMargin()
            val payload = buildJsonObject {
                put("query", query)
                putJsonObject("variables") {
                    put("mangaId", track.remote_id)
                    put("progress", track.last_chapter_read.toInt())
                    put("status", track.toApiStatus())
                    put("private", track.private)
                }
            }
            with(json) {
                authClient.newCall(
                    POST(
                        API_URL,
                        body = payload.toString().toRequestBody(jsonMime),
                    ),
                )
                    .awaitSuccess()
                    .parseAs<ALAddEntryResult>()
                    .let {
                        track
                    }
            }
        }
    }

    suspend fun updateLibManga(track: MangaTrack): MangaTrack {
        return withIOContext {
            val query = """
            |mutation UpdateManga(
                |${'$'}listId: Int, ${'$'}progress: Int, ${'$'}status: MediaListStatus, ${'$'}private: Boolean,
                |${'$'}score: Int, ${'$'}startedAt: FuzzyDateInput, ${'$'}completedAt: FuzzyDateInput
            |) {
                |SaveMediaListEntry(
                    |id: ${'$'}listId, progress: ${'$'}progress, status: ${'$'}status, private: ${'$'}private,
                    |scoreRaw: ${'$'}score, startedAt: ${'$'}startedAt, completedAt: ${'$'}completedAt
                |) {
                    |id
                    |status
                    |progress
                |}
            |}
            |
            """.trimMargin()
            val payload = buildJsonObject {
                put("query", query)
                putJsonObject("variables") {
                    put("listId", track.library_id)
                    put("progress", track.last_chapter_read.toInt())
                    put("status", track.toApiStatus())
                    put("score", track.score.toInt())
                    put("startedAt", createDate(track.started_reading_date))
                    put("completedAt", createDate(track.finished_reading_date))
                    put("private", track.private)
                }
            }
            authClient.newCall(POST(API_URL, body = payload.toString().toRequestBody(jsonMime)))
                .awaitSuccess()
            track
        }
    }

    suspend fun deleteLibManga(track: DomainMangaTrack) {
        withIOContext {
            val query = """
            |mutation DeleteManga(${'$'}listId: Int) {
                |DeleteMediaListEntry(id: ${'$'}listId) {
                    |deleted
                |}
            |}
            |
            """.trimMargin()
            val payload = buildJsonObject {
                put("query", query)
                putJsonObject("variables") {
                    put("listId", track.libraryId)
                }
            }
            authClient.newCall(POST(API_URL, body = payload.toString().toRequestBody(jsonMime)))
                .awaitSuccess()
        }
    }

    suspend fun addLibAnime(track: AnimeTrack): AnimeTrack {
        return withIOContext {
            val query = """
            |mutation AddAnime(${'$'}animeId: Int, ${'$'}progress: Int, ${'$'}status: MediaListStatus, ${'$'}private: Boolean, ${'$'}score: Int) {
                |SaveMediaListEntry (mediaId: ${'$'}animeId, progress: ${'$'}progress, status: ${'$'}status, private: ${'$'}private, scoreRaw: ${'$'}score) {
                |   id
                |   status
                |}
            |}
            |
            """.trimMargin()
            val payload = buildJsonObject {
                put("query", query)
                putJsonObject("variables") {
                    put("animeId", track.remote_id)
                    put("progress", track.last_episode_seen.toInt())
                    put("status", track.toApiStatus())
                    put("private", track.private)
                    put("score", track.score.toInt())
                }
            }
            with(json) {
                authClient.newCall(
                    POST(
                        API_URL,
                        body = payload.toString().toRequestBody(jsonMime),
                    ),
                )
                    .awaitSuccess()
                    .parseAs<ALAddEntryResult>()
                    .let {
                        track.library_id = it.data.entry.id
                        if (track.tracking_url.isBlank()) {
                            track.tracking_url = animeUrl(track.remote_id)
                        }
                        track
                    }
            }
        }
    }

    suspend fun updateLibAnime(track: AnimeTrack): AnimeTrack {
        return withIOContext {
            val query = """
            |mutation UpdateAnime(
                |${'$'}listId: Int, ${'$'}progress: Int, ${'$'}status: MediaListStatus, ${'$'}private: Boolean,
                |${'$'}score: Int, ${'$'}startedAt: FuzzyDateInput, ${'$'}completedAt: FuzzyDateInput
            |) {
                |SaveMediaListEntry(
                    |id: ${'$'}listId, progress: ${'$'}progress, status: ${'$'}status, private: ${'$'}private,
                    |scoreRaw: ${'$'}score, startedAt: ${'$'}startedAt, completedAt: ${'$'}completedAt
                |) {
                    |id
                    |status
                    |progress
                |}
            |}
            |
            """.trimMargin()
            val payload = buildJsonObject {
                put("query", query)
                putJsonObject("variables") {
                    put("listId", track.library_id)
                    put("progress", track.last_episode_seen.toInt())
                    put("status", track.toApiStatus())
                    put("score", track.score.toInt())
                    put("startedAt", createDate(track.started_watching_date))
                    put("completedAt", createDate(track.finished_watching_date))
                    put("private", track.private)
                }
            }
            with(json) {
                authClient.newCall(POST(API_URL, body = payload.toString().toRequestBody(jsonMime)))
                    .awaitSuccess()
                    .parseAs<ALAddEntryResult>()
                    .let {
                        track.library_id = it.data.entry.id
                        if (track.tracking_url.isBlank()) {
                            track.tracking_url = animeUrl(track.remote_id)
                        }
                        track
                    }
            }
        }
    }

    suspend fun deleteLibAnime(track: DomainAnimeTrack) {
        return withIOContext {
            val query = """
            |mutation DeleteAnime(${'$'}listId: Int) {
                |DeleteMediaListEntry(id: ${'$'}listId) {
                    |deleted
                |}
            |}
            |
            """.trimMargin()
            val payload = buildJsonObject {
                put("query", query)
                putJsonObject("variables") {
                    put("listId", track.libraryId)
                }
            }
            authClient.newCall(POST(API_URL, body = payload.toString().toRequestBody(jsonMime)))
                .awaitSuccess()
        }
    }

    suspend fun search(search: String): List<MangaTrackSearch> {
        return withIOContext {
            val query = """
            |query Search(${'$'}query: String) {
                |Page (perPage: 50) {
                    |media(search: ${'$'}query, type: MANGA, format_not_in: [NOVEL]) {
                        |id
                        |staff {
                            |edges {
                                |role
                                |id
                                |node {
                                    |name {
                                        |full
                                        |userPreferred
                                        |native
                                    |}
                                |}
                            |}
                        |}
                        |title {
                            |userPreferred
                        |}
                        |coverImage {
                            |large
                        |}
                        |format
                        |status
                        |chapters
                        |description
                        |startDate {
                            |year
                            |month
                            |day
                        |}
                        |averageScore
                    |}
                |}
            |}
            |
            """.trimMargin()
            val payload = buildJsonObject {
                put("query", query)
                putJsonObject("variables") {
                    put("query", search)
                }
            }
            with(json) {
                authClient.newCall(
                    POST(
                        API_URL,
                        body = payload.toString().toRequestBody(jsonMime),
                    ),
                )
                    .awaitSuccess()
                    .parseAs<ALSearchResult>()
                    .data.page.media
                    .map { it.toALManga().toTrack() }
            }
        }
    }

    suspend fun searchAnime(search: String): List<AnimeTrackSearch> {
        return withIOContext {
            if (search.isBlank()) return@withIOContext emptyList()
            val mediaId = search.trim().toIntOrNull()
            val query = if (mediaId != null) {
                """
                |query SearchById(${'$'}id: Int) {
                    |Page (perPage: 50) {
                        |media(id: ${'$'}id, type: ANIME) {
                            |id
                            |studios {
                                |edges {
                                    |isMain
                                    |node {
                                        |name
                                    |}
                                |}
                            |}
                            |title {
                                |userPreferred
                            |}
                            |coverImage {
                                |large
                            |}
                            |format
                            |status
                            |episodes
                            |description
                            |startDate {
                                |year
                                |month
                                |day
                            |}
                            |averageScore
                        |}
                    |}
                |}
                |
                """.trimMargin()
            } else {
                """
                |query Search(${'$'}query: String) {
                    |Page (perPage: 50) {
                        |media(search: ${'$'}query, type: ANIME) {
                            |id
                            |studios {
                                |edges {
                                    |isMain
                                    |node {
                                        |name
                                    |}
                                |}
                            |}
                            |title {
                                |userPreferred
                            |}
                            |coverImage {
                                |large
                            |}
                            |format
                            |status
                            |episodes
                            |description
                            |startDate {
                                |year
                                |month
                                |day
                            |}
                            |averageScore
                        |}
                    |}
                |}
                |
                """.trimMargin()
            }
            val payload = buildJsonObject {
                put("query", query)
                putJsonObject("variables") {
                    if (mediaId != null) {
                        put("id", mediaId)
                    } else {
                        put("query", search)
                    }
                }
            }
            with(json) {
                authClient.newCall(
                    POST(
                        API_URL,
                        body = payload.toString().toRequestBody(jsonMime),
                    ),
                )
                    .awaitSuccess()
                    .parseAs<ALSearchResult>()
                    .data.page.media
                    .map { it.toALAnime().toTrack() }
            }
        }
    }

    suspend fun findLibManga(track: MangaTrack, userid: Int): MangaTrack? {
        return withIOContext {
            val query = """
            |query (${'$'}id: Int!, ${'$'}manga_id: Int!) {
                |Page {
                    |mediaList(userId: ${'$'}id, type: MANGA, mediaId: ${'$'}manga_id) {
                        |id
                        |status
                        |scoreRaw: score(format: POINT_100)
                        |progress
                        |private
                        |startedAt {
                            |year
                            |month
                            |day
                        |}
                        |completedAt {
                            |year
                            |month
                            |day
                        |}
                        |media {
                            |id
                            |title {
                                |userPreferred
                            |}
                            |coverImage {
                                |large
                            |}
                            |format
                            |status
                            |chapters
                            |description
                            |startDate {
                                |year
                                |month
                                |day
                            |}
                            |staff {
                                |edges {
                                    |role
                                    |id
                                    |node {
                                        |name {
                                            |full
                                            |userPreferred
                                            |native
                                        |}
                                    |}
                                |}
                            |}
                        |}
                    |}
                |}
            |}
            |
            """.trimMargin()
            val payload = buildJsonObject {
                put("query", query)
                putJsonObject("variables") {
                    put("id", userid)
                    put("manga_id", track.remote_id)
                }
            }
            with(json) {
                authClient.newCall(
                    POST(
                        API_URL,
                        body = payload.toString().toRequestBody(jsonMime),
                    ),
                )
                    .awaitSuccess()
                    .parseAs<ALUserListEntryQueryResult>()
                    .data.page.mediaList
                    .map { it.toALUserManga() }
                    .firstOrNull()
                    ?.toTrack()
            }
        }
    }

    suspend fun findLibAnime(track: AnimeTrack, userid: Int): AnimeTrack? {
        return withIOContext {
            val query = """
            |query (${'$'}id: Int!, ${'$'}anime_id: Int!) {
                |Page {
                    |mediaList(userId: ${'$'}id, type: ANIME, mediaId: ${'$'}anime_id) {
                        |id
                        |status
                        |scoreRaw: score(format: POINT_100)
                        |progress
                        |private
                        |startedAt {
                            |year
                            |month
                            |day
                        |}
                        |completedAt {
                            |year
                            |month
                            |day
                        |}
                        |media {
                            |id
                            |title {
                                |userPreferred
                            |}
                            |coverImage {
                                |large
                            |}
                            |format
                            |status
                            |episodes
                            |description
                            |startDate {
                                |year
                                |month
                                |day
                            |}
                            |studios {
                                |edges {
                                    |isMain
                                    |node {
                                        |name
                                    |}
                                |}
                            |}
                        |}
                    |}
                |}
            |}
            |
            """.trimMargin()
            val payload = buildJsonObject {
                put("query", query)
                putJsonObject("variables") {
                    put("id", userid)
                    put("anime_id", track.remote_id)
                }
            }
            with(json) {
                authClient.newCall(
                    POST(
                        API_URL,
                        body = payload.toString().toRequestBody(jsonMime),
                    ),
                )
                    .awaitSuccess()
                    .parseAs<ALUserListEntryQueryResult>()
                    .data.page.mediaList
                    .map { it.toALUserAnime() }
                    .firstOrNull()
                    ?.toTrack()
            }
        }
    }

    suspend fun getLibManga(track: MangaTrack, userId: Int): MangaTrack {
        return findLibManga(track, userId) ?: throw Exception("Could not find manga")
    }

    suspend fun getLibAnime(track: AnimeTrack, userId: Int): AnimeTrack {
        return findLibAnime(track, userId) ?: throw Exception("Could not find anime")
    }

    fun createOAuth(token: String): ALOAuth {
        return ALOAuth(token, "Bearer", System.currentTimeMillis() + 31536000000, 31536000000)
    }

    suspend fun getUserTasteList(userId: Int, mediaType: TrackerMediaType): List<TrackerTasteEntry> {
        return withIOContext {
            val query = """
            |query UserTasteList(${'$'}userId: Int!, ${'$'}type: MediaType!) {
                |MediaListCollection(userId: ${'$'}userId, type: ${'$'}type) {
                    |lists {
                        |entries {
                            |status
                            |score(format: POINT_100)
                            |progress
                            |repeat
                            |updatedAt
                            |media {
                                |id
                                |idMal
                                |title {
                                    |english
                                    |romaji
                                    |userPreferred
                                |}
                                |format
                                |seasonYear
                                |startDate {
                                    |year
                                |}
                                |countryOfOrigin
                                |episodes
                                |chapters
                                |genres
                                |tags {
                                    |name
                                    |rank
                                    |isMediaSpoiler
                                    |isGeneralSpoiler
                                |}
                                |studios(isMain: true) {
                                    |nodes {
                                        |name
                                    |}
                                |}
                            |}
                        |}
                    |}
                |}
            |}
            |
            """.trimMargin()
            val payload = buildJsonObject {
                put("query", query)
                putJsonObject("variables") {
                    put("userId", userId)
                    put("type", mediaType.name)
                }
            }
            with(json) {
                val result = authClient.newCall(
                    POST(
                        API_URL,
                        body = payload.toString().toRequestBody(jsonMime),
                    ),
                )
                    .awaitSuccess()
                    .parseAs<ALTasteCollectionResult>()
                parseUserTasteCollection(result, mediaType)
            }
        }
    }

    suspend fun getCurrentUser(): Pair<Int, String> {
        return withIOContext {
            val query = """
            |query User {
                |Viewer {
                    |id
                    |mediaListOptions {
                        |scoreFormat
                    |}
                |}
            |}
            |
            """.trimMargin()
            val payload = buildJsonObject {
                put("query", query)
            }
            with(json) {
                authClient.newCall(
                    POST(
                        API_URL,
                        body = payload.toString().toRequestBody(jsonMime),
                    ),
                )
                    .awaitSuccess()
                    .parseAs<ALCurrentUserResult>()
                    .let {
                        val viewer = it.data.viewer
                        Pair(viewer.id, viewer.mediaListOptions.scoreFormat)
                    }
            }
        }
    }

    private fun createDate(dateValue: Long): JsonObject {
        if (dateValue == 0L) {
            return buildJsonObject {
                put("year", JsonNull)
                put("month", JsonNull)
                put("day", JsonNull)
            }
        }

        val dateTime = ZonedDateTime.ofInstant(Instant.ofEpochMilli(dateValue), ZoneId.systemDefault())
        return buildJsonObject {
            put("year", dateTime.year)
            put("month", dateTime.monthValue)
            put("day", dateTime.dayOfMonth)
        }
    }

    companion object {
        private const val CLIENT_ID = "5338"
        private const val API_URL = "https://graphql.anilist.co/"
        private const val BASE_URL = "https://anilist.co/api/v2/"
        private const val BASE_MANGA_URL = "https://anilist.co/manga/"
        private const val BASE_ANIME_URL = "https://anilist.co/anime/"
        private const val MIN_TASTE_TAG_RANK = 60

        fun mangaUrl(mediaId: Long): String {
            return BASE_MANGA_URL + mediaId
        }

        fun animeUrl(mediaId: Long): String {
            return BASE_ANIME_URL + mediaId
        }

        fun authUrl(): Uri = "${BASE_URL}oauth/authorize".toUri().buildUpon()
            .appendQueryParameter("client_id", CLIENT_ID)
            .appendQueryParameter("response_type", "token")
            .build()

        internal fun mapTasteStatus(status: String?): TrackerTasteStatus? = when (status?.uppercase()) {
            "CURRENT" -> TrackerTasteStatus.CURRENT
            "COMPLETED" -> TrackerTasteStatus.COMPLETED
            "PAUSED" -> TrackerTasteStatus.PAUSED
            "DROPPED" -> TrackerTasteStatus.DROPPED
            "PLANNING" -> TrackerTasteStatus.PLANNING
            "REPEATING" -> TrackerTasteStatus.REPEATING
            else -> null
        }

        internal fun parseUserTasteCollection(
            result: ALTasteCollectionResult,
            mediaType: TrackerMediaType,
            trackerId: Long = TrackerManager.ANILIST,
            trackerName: String = "AniList",
        ): List<TrackerTasteEntry> {
            val deduped = linkedMapOf<Long, TrackerTasteEntry>()
            val lists = result.data?.mediaListCollection?.lists.orEmpty()
            for (list in lists) {
                for (item in list.entries.orEmpty()) {
                    val status = mapTasteStatus(item.status) ?: continue
                    val media = item.media
                    val title = media.title.userPreferred?.takeIf { it.isNotBlank() }
                        ?: media.title.english?.takeIf { it.isNotBlank() }
                        ?: media.title.romaji.orEmpty()
                    val normalizedScore = item.score
                        .takeIf { it > 0.0 }
                        ?.coerceIn(0.0, 100.0)
                    val totalUnits = when (mediaType) {
                        TrackerMediaType.ANIME -> media.episodes ?: 0
                        TrackerMediaType.MANGA -> media.chapters ?: 0
                    }
                    val tags = media.tags
                        .filter { !it.isMediaSpoiler && !it.isGeneralSpoiler && it.rank >= MIN_TASTE_TAG_RANK }
                        .sortedByDescending { it.rank }
                        .mapNotNull { it.name.takeIf(String::isNotBlank) }
                        .distinct()
                    val genres = media.genres
                        .map { it.trim() }
                        .filter { it.isNotBlank() }
                        .distinct()
                    val studios = media.studios?.nodes.orEmpty()
                        .mapNotNull { it.name?.trim()?.takeIf(String::isNotBlank) }
                        .distinct()
                    val entry = TrackerTasteEntry(
                        trackerId = trackerId,
                        trackerName = trackerName,
                        mediaType = mediaType,
                        remoteId = media.id,
                        anilistId = media.id,
                        malId = media.idMal?.takeIf { it > 0L },
                        title = title,
                        status = status,
                        normalizedScore = normalizedScore,
                        progress = item.progress.coerceAtLeast(0),
                        totalUnits = totalUnits.coerceAtLeast(0),
                        repeatCount = item.repeat.coerceAtLeast(0),
                        genres = genres,
                        tags = tags,
                        studiosOrAuthors = studios,
                        format = media.format?.takeIf { it.isNotBlank() },
                        updatedAtUtcMs = item.updatedAt?.takeIf { it > 0L }?.times(1000L),
                        releaseYear = media.seasonYear ?: media.startDate?.year,
                        countryOfOrigin = media.countryOfOrigin?.takeIf { it.isNotBlank() },
                    )
                    val existing = deduped[media.id]
                    if (existing == null || shouldReplaceTasteEntry(existing, entry)) {
                        deduped[media.id] = entry
                    }
                }
            }
            return deduped.values.toList()
        }

        private fun shouldReplaceTasteEntry(existing: TrackerTasteEntry, candidate: TrackerTasteEntry): Boolean {
            val existingUpdated = existing.updatedAtUtcMs ?: 0L
            val candidateUpdated = candidate.updatedAtUtcMs ?: 0L
            if (candidateUpdated != existingUpdated) return candidateUpdated > existingUpdated
            if (candidate.normalizedScore != null && existing.normalizedScore == null) return true
            return candidate.progress > existing.progress
        }
    }
}

@Serializable
internal data class ALTasteCollectionResult(
    val data: ALTasteCollectionData? = null,
)

@Serializable
internal data class ALTasteCollectionData(
    @SerialName("MediaListCollection")
    val mediaListCollection: ALTasteMediaListCollection? = null,
)

@Serializable
internal data class ALTasteMediaListCollection(
    val lists: List<ALTasteMediaListGroup>? = null,
)

@Serializable
internal data class ALTasteMediaListGroup(
    val entries: List<ALTasteMediaListEntry>? = null,
)

@Serializable
internal data class ALTasteMediaListEntry(
    val status: String? = null,
    val score: Double = 0.0,
    val progress: Int = 0,
    val repeat: Int = 0,
    val updatedAt: Long? = null,
    val media: ALTasteMedia,
)

@Serializable
internal data class ALTasteMedia(
    val id: Long,
    val idMal: Long? = null,
    val title: ALTasteTitle = ALTasteTitle(),
    val format: String? = null,
    val seasonYear: Int? = null,
    val startDate: ALTasteFuzzyDate? = null,
    val countryOfOrigin: String? = null,
    val episodes: Int? = null,
    val chapters: Int? = null,
    val genres: List<String> = emptyList(),
    val tags: List<ALTasteTag> = emptyList(),
    val studios: ALTasteStudios? = null,
)

@Serializable
internal data class ALTasteFuzzyDate(
    val year: Int? = null,
)

@Serializable
internal data class ALTasteTitle(
    val english: String? = null,
    val romaji: String? = null,
    val userPreferred: String? = null,
)

@Serializable
internal data class ALTasteTag(
    val name: String = "",
    val rank: Int = 0,
    val isMediaSpoiler: Boolean = false,
    val isGeneralSpoiler: Boolean = false,
)

@Serializable
internal data class ALTasteStudios(
    val nodes: List<ALTasteStudioNode>? = null,
)

@Serializable
internal data class ALTasteStudioNode(
    val name: String? = null,
)
