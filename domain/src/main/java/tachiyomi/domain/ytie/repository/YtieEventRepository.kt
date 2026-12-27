package tachiyomi.domain.ytie.repository

import kotlinx.coroutines.flow.Flow
import tachiyomi.domain.ytie.model.AnimeBehaviouralFeatures
import tachiyomi.domain.ytie.model.EpisodeBehaviouralFeatures
import tachiyomi.domain.ytie.model.EpisodeTimeline
import tachiyomi.domain.ytie.model.PlaybackSessionRecord
import tachiyomi.domain.ytie.model.SessionBehaviouralFeatures
import tachiyomi.domain.ytie.model.SourceQualityStat
import tachiyomi.domain.ytie.model.SourceUsageStat
import tachiyomi.domain.ytie.model.YtieAnimeAggregateRecord
import tachiyomi.domain.ytie.model.YtieAppSessionRecord
import tachiyomi.domain.ytie.model.YtieEventEnvelope
import tachiyomi.domain.ytie.model.YtieEventType
import tachiyomi.domain.ytie.model.YtieExportDocument
import tachiyomi.domain.ytie.model.YtieStorageStats

interface YtieEventRepository {

    suspend fun recordEvents(events: List<YtieEventEnvelope>): Int

    suspend fun upsertAppSession(session: YtieAppSessionRecord)

    suspend fun getAppSession(sessionId: String): YtieAppSessionRecord?

    suspend fun getLatestAppSession(): YtieAppSessionRecord?

    suspend fun getAllAppSessions(limit: Int = 500): List<YtieAppSessionRecord>

    suspend fun savePlaybackSessionAndUpdateTimeline(session: PlaybackSessionRecord): EpisodeTimeline

    suspend fun getEventsForAnime(canonicalAnimeKey: String, limit: Int = 2000): List<YtieEventEnvelope>

    suspend fun countEventsForAnime(canonicalAnimeKey: String): Long

    suspend fun getEventCountsByAnime(): Map<String, Long> = emptyMap()

    suspend fun getTimelineStatsByAnime(): Map<String, Pair<Int, Long>> = emptyMap()

    suspend fun getSuccessfulSourceUsageStats(): List<SourceUsageStat> = emptyList()

    suspend fun getSourceQualityStats(): Map<Long, SourceQualityStat> = emptyMap()

    suspend fun getEventsForLocalAnime(localAnimeId: Long, limit: Int = 2000): List<YtieEventEnvelope>

    suspend fun getEventsByType(eventType: YtieEventType, limit: Int = 2000): List<YtieEventEnvelope>

    suspend fun getRecentEvents(limit: Int = 500): List<YtieEventEnvelope>

    suspend fun getPlaybackSessionsForAnime(canonicalAnimeKey: String): List<PlaybackSessionRecord>

    suspend fun getAllPlaybackSessions(): List<PlaybackSessionRecord> = emptyList()

    /**
     * Newest-first page of playback sessions for paged history screens.
     * Defaults to an empty page so non-database implementations stay source-compatible.
     */
    suspend fun getPlaybackSessionPage(limit: Int, offset: Int): List<PlaybackSessionRecord> = emptyList()

    suspend fun getPlaybackSessionPageForAnime(
        animeKey: String,
        limit: Int,
        offset: Int,
    ): List<PlaybackSessionRecord> = emptyList()

    suspend fun getPlaybackSessionsForEpisode(episodeKey: String): List<PlaybackSessionRecord>

    suspend fun getTimelinesForAnime(canonicalAnimeKey: String): List<EpisodeTimeline>

    suspend fun getTimelinesForEpisode(episodeKey: String): List<EpisodeTimeline>

    suspend fun getAnimeAggregate(canonicalAnimeKey: String): YtieAnimeAggregateRecord?

    suspend fun getAllAnimeAggregates(): List<YtieAnimeAggregateRecord>

    suspend fun getStorageStats(): YtieStorageStats

    fun subscribeStorageStats(): Flow<YtieStorageStats>

    suspend fun buildExportDocument(deviceId: String): YtieExportDocument

    suspend fun pruneRawEventsOlderThan(cutoffUtcMs: Long): Long

    suspend fun deleteBehaviouralDataForAnime(canonicalAnimeKey: String, localAnimeId: Long? = null)

    /**
     * Removes a single playback session and the raw events that belong to it, then rebuilds the
     * affected episode timeline and the anime aggregate playback counters from what remains.
     */
    suspend fun deletePlaybackSession(playbackSessionId: String) = Unit

    suspend fun clearAllBehaviouralData()

    suspend fun importLegacyDataIfNeeded(nowUtcMs: Long): Int

    suspend fun getAnimeFeatures(canonicalAnimeKey: String): AnimeBehaviouralFeatures?

    suspend fun getAnimeFeatures(
        canonicalAnimeKey: String,
        events: List<YtieEventEnvelope>,
        sessions: List<PlaybackSessionRecord>,
        timelines: List<EpisodeTimeline>,
    ): AnimeBehaviouralFeatures?

    suspend fun getEpisodeFeatures(episodeKey: String): EpisodeBehaviouralFeatures?

    suspend fun getSessionFeatures(appSessionId: String): SessionBehaviouralFeatures?

    suspend fun recoverUncleanPlaybackSessions(currentAppSessionId: String, nowUtcMs: Long): Int
}
