package tachiyomi.data.ytie

import dataanime.Ytie_anime_aggregates
import dataanime.Ytie_app_sessions
import dataanime.Ytie_episode_timelines
import dataanime.Ytie_events
import dataanime.Ytie_playback_sessions
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonPrimitive
import tachiyomi.data.handlers.anime.AnimeDatabaseHandler
import tachiyomi.domain.ytie.model.ActiveViewingWindow
import tachiyomi.domain.ytie.model.AnimeBehaviouralFeatures
import tachiyomi.domain.ytie.model.EpisodeBehaviouralFeatures
import tachiyomi.domain.ytie.model.EpisodeTimeline
import tachiyomi.domain.ytie.model.EpisodeTimelineReconstructor
import tachiyomi.domain.ytie.model.EventOrigin
import tachiyomi.domain.ytie.model.PauseObservation
import tachiyomi.domain.ytie.model.PlaybackSessionRecord
import tachiyomi.domain.ytie.model.SeekObservation
import tachiyomi.domain.ytie.model.SessionBehaviouralFeatures
import tachiyomi.domain.ytie.model.SessionTerminationState
import tachiyomi.domain.ytie.model.SourceQualityStat
import tachiyomi.domain.ytie.model.SourceUsageStat
import tachiyomi.domain.ytie.model.TechnicalErrorCategory
import tachiyomi.domain.ytie.model.WatchedInterval
import tachiyomi.domain.ytie.model.YtieAnimeAggregateRecord
import tachiyomi.domain.ytie.model.YtieAppSessionRecord
import tachiyomi.domain.ytie.model.YtieContentRef
import tachiyomi.domain.ytie.model.YtieEventEnvelope
import tachiyomi.domain.ytie.model.YtieEventPayload
import tachiyomi.domain.ytie.model.YtieEventType
import tachiyomi.domain.ytie.model.YtieExportDocument
import tachiyomi.domain.ytie.model.YtieSchema
import tachiyomi.domain.ytie.model.YtieScreenContext
import tachiyomi.domain.ytie.model.YtieStorageStats
import tachiyomi.domain.ytie.repository.YtieEventRepository
import tachiyomi.domain.ytie.service.YtieFeatureExtractor
import java.util.TimeZone

class YtieEventRepositoryImpl(
    private val handler: AnimeDatabaseHandler,
    private val featureExtractor: YtieFeatureExtractor = YtieFeatureExtractor(),
) : YtieEventRepository {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    override suspend fun recordEvents(events: List<YtieEventEnvelope>): Int {
        val valid = events.filter { it.validate().isSuccess }
        if (valid.isEmpty()) return 0

        return handler.await(inTransaction = true) {
            val queries = ytie_behaviouralQueries
            val existingEventIds = valid.map { it.eventId }
                .distinct()
                .chunked(200)
                .flatMapTo(HashSet()) { chunk ->
                    queries.getExistingEventIds(chunk).executeAsList()
                }
            val dedupCandidates = valid.mapNotNull { ev ->
                ev.dedupKey?.let { key -> key to (ev.occurredAtUtcMs - DEDUP_WINDOW_MS).coerceAtLeast(0L) }
            }
            val latestByDedupKey = if (dedupCandidates.isEmpty()) {
                emptyMap()
            } else {
                val minSince = dedupCandidates.minOf { it.second }
                dedupCandidates.map { it.first }
                    .distinct()
                    .chunked(200)
                    .flatMap { chunk ->
                        queries.getLatestEventTimesByDedupKeys(chunk, minSince).executeAsList()
                    }
                    .mapNotNull { row ->
                        val k = row.dedup_key
                        val ts = row.latest_utc ?: return@mapNotNull null
                        k to ts
                    }
                    .toMap()
            }

            val batchEventIds = HashSet<String>(valid.size)
            val batchDedup = HashSet<String>()
            var insertedCount = 0

            val aggregateDeltas = mutableMapOf<String, AggregateDelta>()

            for (event in valid) {
                if (event.eventId in existingEventIds || !batchEventIds.add(event.eventId)) {
                    continue
                }
                val dedup = event.dedupKey
                if (dedup != null) {
                    if (!batchDedup.add(dedup)) continue
                    val since = (event.occurredAtUtcMs - DEDUP_WINDOW_MS).coerceAtLeast(0L)
                    val existingTs = latestByDedupKey[dedup]
                    if (existingTs != null && existingTs >= since) {
                        continue
                    }
                }

                queries.insertEventIgnore(
                    eventId = event.eventId,
                    eventType = event.eventType.name,
                    schemaVersion = event.schemaVersion.toLong(),
                    occurredAtUtc = event.occurredAtUtcMs,
                    timezoneOffsetMin = event.timezoneOffsetMinutes.toLong(),
                    timezoneId = event.timezoneId,
                    elapsedRealtimeMs = event.elapsedRealtimeMs,
                    appSessionId = event.appSessionId,
                    interactionSessionId = event.interactionSessionId,
                    playbackSessionId = event.playbackSessionId,
                    canonicalAnimeKey = event.canonicalAnimeKey,
                    localAnimeId = event.localAnimeId,
                    anilistId = event.anilistId?.toLong(),
                    episodeKey = event.episodeKey,
                    localEpisodeId = event.localEpisodeId,
                    sourceId = event.sourceId,
                    editionKey = event.editionKey,
                    originScreen = event.originScreen,
                    eventOrigin = event.origin.name,
                    dedupKey = event.dedupKey,
                    payloadJson = json.encodeToString(event.payload),
                    isImported = if (event.isImported) 1L else 0L,
                )
                insertedCount++

                val animeKey = event.canonicalAnimeKey ?: continue
                val delta = aggregateDeltas.getOrPut(animeKey) {
                    AggregateDelta(
                        canonicalAnimeKey = animeKey,
                        localAnimeId = event.localAnimeId,
                        anilistId = event.anilistId,
                    )
                }
                delta.applyEvent(event)
            }

            for (batch in aggregateDeltas.entries.asSequence().chunked(200)) {
                val existing = queries.getBatchAggregates(batch.map { it.key }).executeAsList()
                    .associateBy { it.canonical_anime_key }
                for ((animeKey, delta) in batch) {
                    val updated = delta.mergeWith(existing[animeKey])
                    queries.upsertAnimeAggregate(
                        canonicalAnimeKey = updated.canonicalAnimeKey,
                        localAnimeId = updated.localAnimeId,
                        anilistId = updated.anilistId?.toLong(),
                        firstInteractionUtc = updated.firstInteractionUtcMs,
                        lastInteractionUtc = updated.lastInteractionUtcMs,
                        detailsVisitCount = updated.detailsVisitCount.toLong(),
                        detailsDwellMs = updated.detailsDwellMs,
                        detailsVisitsWithoutPlayback = updated.detailsVisitsWithoutPlayback.toLong(),
                        searchVisitCount = updated.searchVisitCount.toLong(),
                        recommendationImpressions = updated.recommendationImpressions.toLong(),
                        recommendationSelections = updated.recommendationSelections.toLong(),
                        playbackSessionCount = updated.playbackSessionCount.toLong(),
                        activeWatchMs = updated.activeWatchMs,
                        mediaConsumedMs = updated.mediaConsumedMs,
                        episodesStarted = updated.episodesStarted.toLong(),
                        episodesCompleted = updated.episodesCompleted.toLong(),
                        rewatchCount = updated.rewatchCount.toLong(),
                        technicalFailureCount = updated.technicalFailureCount.toLong(),
                        lastUpdatedUtc = updated.lastUpdatedUtcMs,
                    )
                }
            }

            insertedCount
        }
    }

    override suspend fun upsertAppSession(session: YtieAppSessionRecord) {
        handler.await {
            ytie_behaviouralQueries.upsertAppSession(
                sessionId = session.sessionId,
                startedAtUtc = session.startedAtUtcMs,
                endedAtUtc = session.endedAtUtcMs,
                startedMonotonicMs = session.startedMonotonicMs,
                endedMonotonicMs = session.endedMonotonicMs,
                activeForegroundMs = session.activeForegroundMs,
                backgroundPipMs = session.backgroundPipMs,
                inactivityMs = session.inactivityMs,
                terminationState = session.terminationState.name,
                lastScreen = session.lastScreen,
                screenTransitionsJson = json.encodeToString(session.screenTransitions),
                updatedAtUtc = session.updatedAtUtcMs,
            )
        }
    }

    override suspend fun getAppSession(sessionId: String): YtieAppSessionRecord? {
        return handler.awaitOneOrNull {
            ytie_behaviouralQueries.getAppSession(sessionId)
        }?.toDomain()
    }

    override suspend fun getLatestAppSession(): YtieAppSessionRecord? {
        return handler.awaitOneOrNull {
            ytie_behaviouralQueries.getLatestAppSession()
        }?.toDomain()
    }

    override suspend fun getAllAppSessions(limit: Int): List<YtieAppSessionRecord> {
        return handler.awaitList {
            ytie_behaviouralQueries.getAllAppSessions(limit.toLong())
        }.map { it.toDomain() }
    }

    override suspend fun savePlaybackSessionAndUpdateTimeline(session: PlaybackSessionRecord): EpisodeTimeline {
        return handler.await(inTransaction = true) {
            val queries = ytie_behaviouralQueries
            val prevSessionRow = queries.getPlaybackSessionById(session.playbackSessionId).executeAsOneOrNull()
            val prevSession = prevSessionRow?.toDomain()

            queries.upsertPlaybackSession(
                playbackSessionId = session.playbackSessionId,
                appSessionId = session.appSessionId,
                canonicalAnimeKey = session.canonicalAnimeKey,
                localAnimeId = session.localAnimeId,
                anilistId = session.anilistId?.toLong(),
                episodeKey = session.episodeKey,
                localEpisodeId = session.localEpisodeId,
                sourceId = session.sourceId,
                editionKey = session.editionKey,
                startedAtUtc = session.startedAtUtcMs,
                endedAtUtc = session.endedAtUtcMs,
                startedMonotonicMs = session.startedMonotonicMs,
                endedMonotonicMs = session.endedMonotonicMs,
                initialPositionMs = session.initialPositionMs,
                finalPositionMs = session.finalPositionMs,
                episodeDurationMs = session.episodeDurationMs,
                activeWatchMs = session.activeWatchMs,
                mediaConsumedMs = session.mediaConsumedMs,
                pausedMs = session.pausedMs,
                bufferingMs = session.bufferingMs,
                pipMs = session.pipMs,
                wallClockMs = session.wallClockMs,
                completionState = session.completionState,
                interruptionReason = session.interruptionReason,
                errorCategory = session.errorCategory.name,
                lastSpeed = session.lastSpeed.toDouble(),
                selectedLanguage = session.selectedLanguage,
                selectedQuality = session.selectedQuality,
                seekCount = session.seekCount.toLong(),
                pauseCount = session.pauseCount.toLong(),
                bufferCount = session.bufferCount.toLong(),
                intervalsJson = json.encodeToString(session.intervals),
                pausesJson = json.encodeToString(session.pauses),
                seeksJson = json.encodeToString(session.seeks),
                isImported = if (session.isImported) 1L else 0L,
                isIncomplete = if (session.isIncomplete) 1L else 0L,
                incompleteReason = session.incompleteReason,
                activeWindowsJson = session.activeViewingWindows.takeIf {
                    it.isNotEmpty()
                }?.let { json.encodeToString(it) },
            )

            val existingTimeline = queries.getEpisodeTimelineByKeyAndEdition(
                episodeKey = session.episodeKey,
                editionKey = session.editionKey,
            ).executeAsOneOrNull()?.toDomain()

            // When updating an already-persisted checkpointed session, rebuild idempotently from
            // all sessions for this (episodeKey, editionKey) so intermediate checkpoints never
            // double-count coverage, activeWatchMs, sessionCount, or rewatchCount.
            // For a brand-new session (prevSession == null), incremental merge with existingTimeline
            // is exact and avoids re-reading & deserializing all prior sessions.
            val finalTimeline = if (prevSession != null) {
                val allEditionSessions = queries.getPlaybackSessionsForEpisodeAndEdition(
                    episodeKey = session.episodeKey,
                    editionKey = session.editionKey,
                ).executeAsList().map { it.toDomain() }

                var merged: EpisodeTimeline? = null
                for (s in allEditionSessions) {
                    merged = EpisodeTimelineReconstructor.mergeIntoTimeline(
                        existing = merged,
                        canonicalAnimeKey = s.canonicalAnimeKey,
                        localAnimeId = s.localAnimeId,
                        episodeKey = s.episodeKey,
                        localEpisodeId = s.localEpisodeId,
                        editionKey = s.editionKey,
                        sourceId = s.sourceId,
                        session = s,
                    )
                }
                merged ?: EpisodeTimelineReconstructor.mergeIntoTimeline(
                    existing = existingTimeline,
                    canonicalAnimeKey = session.canonicalAnimeKey,
                    localAnimeId = session.localAnimeId,
                    episodeKey = session.episodeKey,
                    localEpisodeId = session.localEpisodeId,
                    editionKey = session.editionKey,
                    sourceId = session.sourceId,
                    session = session,
                )
            } else {
                EpisodeTimelineReconstructor.mergeIntoTimeline(
                    existing = existingTimeline,
                    canonicalAnimeKey = session.canonicalAnimeKey,
                    localAnimeId = session.localAnimeId,
                    episodeKey = session.episodeKey,
                    localEpisodeId = session.localEpisodeId,
                    editionKey = session.editionKey,
                    sourceId = session.sourceId,
                    session = session,
                )
            }

            queries.upsertEpisodeTimeline(
                canonicalAnimeKey = finalTimeline.canonicalAnimeKey,
                localAnimeId = finalTimeline.localAnimeId,
                episodeKey = finalTimeline.episodeKey,
                localEpisodeId = finalTimeline.localEpisodeId,
                editionKey = finalTimeline.editionKey,
                sourceId = finalTimeline.sourceId,
                episodeDurationMs = finalTimeline.episodeDurationMs,
                intervalsJson = json.encodeToString(finalTimeline.intervals),
                pausesJson = json.encodeToString(finalTimeline.pauses),
                seeksJson = json.encodeToString(finalTimeline.seeks),
                uniqueCoverageMs = finalTimeline.uniqueCoverageMs,
                totalMediaConsumedMs = finalTimeline.totalMediaConsumedMs,
                activeWatchMs = finalTimeline.activeWatchMs,
                sessionCount = finalTimeline.sessionCount.toLong(),
                rewatchCount = finalTimeline.rewatchCount.toLong(),
                lastPositionMs = finalTimeline.lastPositionMs,
                completed = if (finalTimeline.completed) 1L else 0L,
                firstWatchedUtc = finalTimeline.firstWatchedUtcMs,
                lastWatchedUtc = finalTimeline.lastWatchedUtcMs,
                isImported = if (finalTimeline.isImported) 1L else 0L,
                isIncomplete = if (finalTimeline.isIncomplete) 1L else 0L,
                incompleteReason = finalTimeline.incompleteReason,
            )

            val animeKey = session.canonicalAnimeKey
            if (animeKey != null) {
                val prevAgg = queries.getAnimeAggregate(animeKey).executeAsOneOrNull()
                val isNewSession = prevSession == null
                val activeDelta = (session.activeWatchMs - (prevSession?.activeWatchMs ?: 0L)).coerceAtLeast(0L)
                val mediaDelta = (session.mediaConsumedMs - (prevSession?.mediaConsumedMs ?: 0L)).coerceAtLeast(0L)
                val newlyStarted = if (existingTimeline == null) 1L else 0L
                val newlyCompleted = if (existingTimeline?.completed != true && finalTimeline.completed) 1L else 0L
                val rewatchDelta = (finalTimeline.rewatchCount - (existingTimeline?.rewatchCount ?: 0)).coerceAtLeast(
                    0,
                ).toLong()
                val hadPrevFailure = prevSession != null && prevSession.errorCategory != TechnicalErrorCategory.NONE
                val failureDelta = if (!hadPrevFailure &&
                    session.errorCategory != TechnicalErrorCategory.NONE
                ) {
                    1L
                } else {
                    0L
                }
                val sessionEndUtc = session.endedAtUtcMs ?: session.startedAtUtcMs

                queries.upsertAnimeAggregate(
                    canonicalAnimeKey = animeKey,
                    localAnimeId = session.localAnimeId ?: prevAgg?.local_anime_id,
                    anilistId = session.anilistId?.toLong() ?: prevAgg?.anilist_id,
                    firstInteractionUtc = listOfNotNull(
                        prevAgg?.first_interaction_utc,
                        session.startedAtUtcMs.takeIf {
                            it >
                                0L
                        },
                    ).minOrNull(),
                    lastInteractionUtc = listOfNotNull(
                        prevAgg?.last_interaction_utc,
                        sessionEndUtc.takeIf {
                            it > 0L
                        },
                    ).maxOrNull(),
                    detailsVisitCount = prevAgg?.details_visit_count ?: 0L,
                    detailsDwellMs = prevAgg?.details_dwell_ms ?: 0L,
                    detailsVisitsWithoutPlayback = prevAgg?.details_visits_without_playback ?: 0L,
                    searchVisitCount = prevAgg?.search_visit_count ?: 0L,
                    recommendationImpressions = prevAgg?.recommendation_impressions ?: 0L,
                    recommendationSelections = prevAgg?.recommendation_selections ?: 0L,
                    playbackSessionCount = (prevAgg?.playback_session_count ?: 0L) + if (isNewSession) 1L else 0L,
                    activeWatchMs = (prevAgg?.active_watch_ms ?: 0L) + activeDelta,
                    mediaConsumedMs = (prevAgg?.media_consumed_ms ?: 0L) + mediaDelta,
                    episodesStarted = (prevAgg?.episodes_started ?: 0L) + newlyStarted,
                    episodesCompleted = (prevAgg?.episodes_completed ?: 0L) + newlyCompleted,
                    rewatchCount = (prevAgg?.rewatch_count ?: 0L) + rewatchDelta,
                    technicalFailureCount = (prevAgg?.technical_failure_count ?: 0L) + failureDelta,
                    lastUpdatedUtc = sessionEndUtc.coerceAtLeast(prevAgg?.last_updated_utc ?: 0L),
                )
            }

            finalTimeline
        }
    }

    override suspend fun getEventsForAnime(canonicalAnimeKey: String, limit: Int): List<YtieEventEnvelope> {
        return handler.awaitList {
            ytie_behaviouralQueries.getEventsForAnime(canonicalAnimeKey, limit.toLong())
        }.mapNotNull { it.toDomainOrNull() }
    }

    override suspend fun countEventsForAnime(canonicalAnimeKey: String): Long {
        return handler.awaitOne {
            ytie_behaviouralQueries.countEventsForAnime(canonicalAnimeKey)
        }
    }

    override suspend fun getEventCountsByAnime(): Map<String, Long> {
        return handler.awaitList {
            ytie_behaviouralQueries.getEventCountsByAnime()
        }.associate { row ->
            row.canonical_anime_key to row.event_count
        }
    }

    override suspend fun getTimelineStatsByAnime(): Map<String, Pair<Int, Long>> {
        return handler.awaitList {
            ytie_behaviouralQueries.getTimelineStatsByAnime()
        }.associate { row ->
            row.canonical_anime_key to (row.timeline_count.toInt() to row.max_last_watched_utc)
        }
    }

    override suspend fun getSuccessfulSourceUsageStats(): List<SourceUsageStat> {
        return handler.awaitList {
            ytie_behaviouralQueries.getSuccessfulSourceUsageStats()
        }.mapNotNull { row ->
            val sourceId = row.source_id
            if (sourceId == 0L || sourceId == -1L) return@mapNotNull null
            SourceUsageStat(
                sourceId = sourceId,
                sessionCount = row.session_count,
                lastLoadedUtcMs = row.last_loaded_utc,
            )
        }
    }

    override suspend fun getSourceQualityStats(): Map<Long, SourceQualityStat> {
        return handler.awaitList {
            ytie_behaviouralQueries.getSourceQualitySessions()
        }
            .groupBy { it.source_id }
            .mapValues { (sourceId, rows) ->
                val total = rows.size.toLong()
                val peakResolutionP = rows.mapNotNull { parseResolutionP(it.selected_quality) }.maxOrNull()
                val lowBufferCount = rows.count { it.buffering_ms <= LOW_BUFFER_THRESHOLD_MS }
                val errorFreeCount = rows.count { it.error_category == TechnicalErrorCategory.NONE.name }
                SourceQualityStat(
                    sourceId = sourceId,
                    peakResolutionP = peakResolutionP,
                    lowBufferRatio = if (total > 0L) lowBufferCount.toFloat() / total.toFloat() else 1f,
                    errorFreeRatio = if (total > 0L) errorFreeCount.toFloat() / total.toFloat() else 1f,
                    sessionCount = total,
                )
            }
    }

    override suspend fun getEventsForLocalAnime(localAnimeId: Long, limit: Int): List<YtieEventEnvelope> {
        return handler.awaitList {
            ytie_behaviouralQueries.getEventsForLocalAnime(localAnimeId, limit.toLong())
        }.mapNotNull { it.toDomainOrNull() }
    }

    override suspend fun getEventsByType(eventType: YtieEventType, limit: Int): List<YtieEventEnvelope> {
        return handler.awaitList {
            ytie_behaviouralQueries.getEventsByType(eventType.name, limit.toLong())
        }.mapNotNull { it.toDomainOrNull() }
    }

    override suspend fun getRecentEvents(limit: Int): List<YtieEventEnvelope> {
        return handler.awaitList {
            ytie_behaviouralQueries.getRecentEvents(limit.toLong())
        }.mapNotNull { it.toDomainOrNull() }
    }

    override suspend fun getPlaybackSessionsForAnime(canonicalAnimeKey: String): List<PlaybackSessionRecord> {
        return handler.awaitList {
            ytie_behaviouralQueries.getPlaybackSessionsForAnime(canonicalAnimeKey)
        }.map { it.toDomain() }
    }

    override suspend fun getAllPlaybackSessions(): List<PlaybackSessionRecord> {
        return handler.awaitList {
            ytie_behaviouralQueries.getAllPlaybackSessions()
        }.map { it.toDomain() }
    }

    override suspend fun getPlaybackSessionPage(limit: Int, offset: Int): List<PlaybackSessionRecord> {
        if (limit <= 0) return emptyList()
        return handler.awaitList {
            ytie_behaviouralQueries.getPlaybackSessionPage(limit.toLong(), offset.coerceAtLeast(0).toLong())
        }.map { it.toDomain() }
    }

    override suspend fun getPlaybackSessionPageForAnime(
        animeKey: String,
        limit: Int,
        offset: Int,
    ): List<PlaybackSessionRecord> {
        if (limit <= 0) return emptyList()
        val localId = animeKey.takeIf { it.startsWith("local_anime:") }?.substringAfter(':')?.toLongOrNull()
        return handler.awaitList {
            val start = offset.coerceAtLeast(0).toLong()
            if (localId == null) {
                ytie_behaviouralQueries.getCanonicalPage(animeKey, limit.toLong(), start)
            } else {
                ytie_behaviouralQueries.getPlaybackSessionPageForAnime(animeKey, localId, limit.toLong(), start)
            }
        }.map { it.toDomain() }
    }

    override suspend fun getPlaybackSessionsForEpisode(episodeKey: String): List<PlaybackSessionRecord> {
        return handler.awaitList {
            ytie_behaviouralQueries.getPlaybackSessionsForEpisode(episodeKey)
        }.map { it.toDomain() }
    }

    override suspend fun getTimelinesForAnime(canonicalAnimeKey: String): List<EpisodeTimeline> {
        return handler.awaitList {
            ytie_behaviouralQueries.getEpisodeTimelinesForAnime(canonicalAnimeKey)
        }.map { it.toDomain() }
    }

    override suspend fun getTimelinesForEpisode(episodeKey: String): List<EpisodeTimeline> {
        return handler.awaitList {
            ytie_behaviouralQueries.getEpisodeTimelinesForEpisode(episodeKey)
        }.map { it.toDomain() }
    }

    override suspend fun getAnimeAggregate(canonicalAnimeKey: String): YtieAnimeAggregateRecord? {
        return handler.awaitOneOrNull {
            ytie_behaviouralQueries.getAnimeAggregate(canonicalAnimeKey)
        }?.toDomain()
    }

    override suspend fun getAllAnimeAggregates(): List<YtieAnimeAggregateRecord> {
        return handler.awaitList {
            ytie_behaviouralQueries.getAllAnimeAggregates()
        }.map { it.toDomain() }
    }

    override suspend fun getStorageStats(): YtieStorageStats {
        return handler.awaitOne { ytie_behaviouralQueries.storageSnapshot(::storageStats) }
    }

    private fun storageStats(
        events: Long,
        apps: Long,
        playback: Long,
        timelines: Long,
        aggregates: Long,
        oldest: Long?,
        newest: Long?,
        bytes: Long,
    ) = YtieStorageStats(
        eventCount = events,
        appSessionCount = apps,
        playbackSessionCount = playback,
        episodeTimelineCount = timelines,
        animeAggregateCount = aggregates,
        approxSizeBytes = bytes + apps * 240L + playback * 320L + timelines * 320L + aggregates * 192L,
        oldestEventUtcMs = oldest,
        newestEventUtcMs = newest,
    )

    override fun subscribeStorageStats(): Flow<YtieStorageStats> {
        return handler.subscribeToOne { ytie_behaviouralQueries.storageSnapshot(::storageStats) }
            .distinctUntilChanged()
    }

    override suspend fun buildExportDocument(deviceId: String): YtieExportDocument {
        val stats = getStorageStats()
        return handler.await {
            val queries = ytie_behaviouralQueries
            YtieExportDocument(
                exportSchemaVersion = YtieSchema.CURRENT_VERSION,
                exportedAtUtcMs = System.currentTimeMillis(),
                deviceId = deviceId,
                stats = stats,
                appSessions = queries.getAllAppSessions(10_000L).executeAsList().map { it.toDomain() },
                animeAggregates = queries.getAllAnimeAggregates().executeAsList().map { it.toDomain() },
                playbackSessions = queries.getAllPlaybackSessions().executeAsList().map { it.toDomain() },
                episodeTimelines = queries.getAllEpisodeTimelines().executeAsList().map { it.toDomain() },
                events = queries.getAllEventsForExport().executeAsList().mapNotNull { it.toDomainOrNull() },
            )
        }
    }

    override suspend fun pruneRawEventsOlderThan(cutoffUtcMs: Long): Long {
        if (cutoffUtcMs <= 0L) return 0L
        return handler.await(inTransaction = true) {
            val before = ytie_behaviouralQueries.countEvents().executeAsOne()
            ytie_behaviouralQueries.pruneRawEventsOlderThan(cutoffUtcMs)
            ytie_readingQueries.expireReading(cutoffUtcMs)
            val after = ytie_behaviouralQueries.countEvents().executeAsOne()
            (before - after).coerceAtLeast(0L)
        }
    }

    override suspend fun deleteBehaviouralDataForAnime(canonicalAnimeKey: String, localAnimeId: Long?) {
        handler.await(inTransaction = true) {
            val queries = ytie_behaviouralQueries
            queries.deleteEventsForAnime(canonicalAnimeKey, localAnimeId)
            queries.deletePlaybackSessionsForAnime(canonicalAnimeKey, localAnimeId)
            queries.deleteEpisodeTimelinesForAnime(canonicalAnimeKey, localAnimeId)
            queries.deleteAnimeAggregate(canonicalAnimeKey, localAnimeId)
            ytie_contentsenseQueries.deleteAttachmentsForAnime(canonicalAnimeKey)
            ytie_behavioursenseQueries.deleteAllEvidenceForAnime(canonicalAnimeKey)
            ytie_behavioursenseQueries.deleteCrossAnimeEvidence()
            ytie_behavioursenseQueries.deleteInterpretationForAnime(canonicalAnimeKey)
            ytie_behavioursenseQueries.deleteUnresolvedForAnime(canonicalAnimeKey)
            ytie_behavioursenseQueries.deleteProcessingStateForAnime(canonicalAnimeKey)
            ytie_behavioursenseQueries.deleteCorrectionsForAnime(canonicalAnimeKey)
            ytie_tastefusionQueries.deleteAnimePreference(canonicalAnimeKey)
            ytie_tastefusionQueries.deleteCharacterPreferencesForAnime(canonicalAnimeKey)
            ytie_tastefusionQueries.deleteProcessingState("default")
            queries.insertSyncDeletion(
                targetType = "anime",
                targetKey = canonicalAnimeKey,
                deletedAtUtc = System.currentTimeMillis(),
                schemaVersion = YtieSchema.CURRENT_VERSION.toLong(),
            )
        }
    }

    override suspend fun deletePlaybackSession(playbackSessionId: String) {
        handler.await(inTransaction = true) {
            val queries = ytie_behaviouralQueries
            val target = queries.getPlaybackSessionById(playbackSessionId).executeAsOneOrNull() ?: return@await

            queries.deleteEventsForPlaybackSession(playbackSessionId)
            queries.deletePlaybackSessionById(playbackSessionId)

            rebuildEpisodeTimelineAfterSessionDeletion(
                queries = queries,
                episodeKey = target.episode_key,
                editionKey = target.edition_key,
            )

            val animeKey = target.canonical_anime_key
            if (animeKey != null) {
                rebuildAnimeAggregatePlaybackCounters(queries = queries, canonicalAnimeKey = animeKey)
            }
        }
    }

    /**
     * Merges whatever sessions remain for one (episodeKey, editionKey) pair into a single timeline,
     * or removes the timeline when the last session for that edition is gone.
     */
    private fun rebuildEpisodeTimelineAfterSessionDeletion(
        queries: dataanime.Ytie_behaviouralQueries,
        episodeKey: String,
        editionKey: String,
    ) {
        val remaining = queries.getPlaybackSessionsForEpisodeAndEdition(episodeKey, editionKey)
            .executeAsList()
            .map { it.toDomain() }

        if (remaining.isEmpty()) {
            queries.deleteEpisodeTimelineByKeyAndEdition(episodeKey, editionKey)
            return
        }

        var merged: EpisodeTimeline? = null
        for (s in remaining) {
            merged = EpisodeTimelineReconstructor.mergeIntoTimeline(
                existing = merged,
                canonicalAnimeKey = s.canonicalAnimeKey,
                localAnimeId = s.localAnimeId,
                episodeKey = s.episodeKey,
                localEpisodeId = s.localEpisodeId,
                editionKey = s.editionKey,
                sourceId = s.sourceId,
                session = s,
            )
        }

        val timeline = merged ?: return
        queries.upsertEpisodeTimeline(
            canonicalAnimeKey = timeline.canonicalAnimeKey,
            localAnimeId = timeline.localAnimeId,
            episodeKey = timeline.episodeKey,
            localEpisodeId = timeline.localEpisodeId,
            editionKey = timeline.editionKey,
            sourceId = timeline.sourceId,
            episodeDurationMs = timeline.episodeDurationMs,
            intervalsJson = json.encodeToString(timeline.intervals),
            pausesJson = json.encodeToString(timeline.pauses),
            seeksJson = json.encodeToString(timeline.seeks),
            uniqueCoverageMs = timeline.uniqueCoverageMs,
            totalMediaConsumedMs = timeline.totalMediaConsumedMs,
            activeWatchMs = timeline.activeWatchMs,
            sessionCount = timeline.sessionCount.toLong(),
            rewatchCount = timeline.rewatchCount.toLong(),
            lastPositionMs = timeline.lastPositionMs,
            completed = if (timeline.completed) 1L else 0L,
            firstWatchedUtc = timeline.firstWatchedUtcMs,
            lastWatchedUtc = timeline.lastWatchedUtcMs,
            isImported = if (timeline.isImported) 1L else 0L,
            isIncomplete = if (timeline.isIncomplete) 1L else 0L,
            incompleteReason = timeline.incompleteReason,
        )
    }

    /**
     * Recomputes the playback portion of an anime aggregate from the sessions and timelines that
     * still exist, leaving interaction counters (details, search, recommendations) untouched.
     */
    private fun rebuildAnimeAggregatePlaybackCounters(
        queries: dataanime.Ytie_behaviouralQueries,
        canonicalAnimeKey: String,
        preserveInteractions: Boolean = false,
    ) {
        val existing = queries.getAnimeAggregate(canonicalAnimeKey).executeAsOneOrNull() ?: return
        val sessions = queries.getPlaybackSessionsForAnime(canonicalAnimeKey)
            .executeAsList()
            .map { it.toDomain() }
        val timelines = queries.getEpisodeTimelinesForAnime(canonicalAnimeKey)
            .executeAsList()
            .map { it.toDomain() }

        if (!preserveInteractions && sessions.isEmpty() && timelines.isEmpty()) {
            queries.deleteAnimeAggregate(canonicalAnimeKey, null)
            return
        }

        queries.upsertAnimeAggregate(
            canonicalAnimeKey = existing.canonical_anime_key,
            localAnimeId = existing.local_anime_id,
            anilistId = existing.anilist_id,
            firstInteractionUtc = existing.first_interaction_utc,
            lastInteractionUtc = existing.last_interaction_utc,
            detailsVisitCount = existing.details_visit_count,
            detailsDwellMs = existing.details_dwell_ms,
            detailsVisitsWithoutPlayback = existing.details_visits_without_playback,
            searchVisitCount = existing.search_visit_count,
            recommendationImpressions = existing.recommendation_impressions,
            recommendationSelections = existing.recommendation_selections,
            playbackSessionCount = sessions.size.toLong(),
            activeWatchMs = sessions.sumOf { it.activeWatchMs },
            mediaConsumedMs = sessions.sumOf { it.mediaConsumedMs },
            episodesStarted = timelines.size.toLong(),
            episodesCompleted = timelines.count { it.completed }.toLong(),
            rewatchCount = timelines.sumOf { it.rewatchCount.toLong() },
            technicalFailureCount = sessions.count { it.errorCategory != TechnicalErrorCategory.NONE }.toLong(),
            lastUpdatedUtc = existing.last_updated_utc,
        )
    }

    override suspend fun clearAllBehaviouralData() {
        handler.await(inTransaction = true) {
            val queries = ytie_behaviouralQueries
            queries.clearEvents()
            queries.clearPlaybackSessions()
            queries.clearEpisodeTimelines()
            queries.clearAnimeAggregates()
            queries.clearAppSessions()
            ytie_contentsenseQueries.clearAllAttachments()
            ytie_behavioursenseQueries.clearAllEvidence()
            ytie_behavioursenseQueries.clearPersonalBaselines()
            ytie_behavioursenseQueries.clearAllInterpretations()
            ytie_behavioursenseQueries.clearAllUnresolved()
            ytie_behavioursenseQueries.clearAllProcessingStates()
            ytie_behavioursenseQueries.clearAllCorrections()
            ytie_tastefusionQueries.clearAllProfiles()
            ytie_tastefusionQueries.clearFeaturePreferences()
            ytie_tastefusionQueries.clearConditionalPreferences()
            ytie_tastefusionQueries.clearCharacterPreferences()
            ytie_tastefusionQueries.clearAnimePreferences()
            ytie_tastefusionQueries.deleteProcessingState("default")
            ytie_tastefusionQueries.clearSnapshotsForProfile("default")
            queries.insertSyncDeletion(
                targetType = "all",
                targetKey = "*",
                deletedAtUtc = System.currentTimeMillis(),
                schemaVersion = YtieSchema.CURRENT_VERSION.toLong(),
            )
        }
    }

    override suspend fun importLegacyDataIfNeeded(nowUtcMs: Long): Int {
        return handler.await(inTransaction = true) {
            val queries = ytie_behaviouralQueries
            if (queries.countAnimeAggregates().executeAsOne() > 0L ||
                queries.countEvents().executeAsOne() > 0L
            ) {
                return@await 0
            }

            val tz = TimeZone.getDefault()
            val offsetMin = tz.getOffset(nowUtcMs) / 60_000
            val tzId = tz.id
            val allAnimes = animesQueries.getAllAnime().executeAsList()
            val allTracks = anime_syncQueries.getAnimeTracks().executeAsList().groupBy { it.anime_id }
            var importedEvents = 0

            for (anime in allAnimes) {
                val anilistId = runCatching {
                    anime.memo["anilist.id"]?.jsonPrimitive?.content?.toIntOrNull()
                        ?: anime.memo["yakusoku.anilist_id"]?.jsonPrimitive?.content?.toIntOrNull()
                }.getOrNull()
                val animeKey = YtieContentRef.animeKey(
                    anilistId = anilistId,
                    sourceId = anime.source,
                    animeUrl = anime.url,
                    localAnimeId = anime._id,
                ) ?: continue

                val episodes = episodesQueries.getEpisodesByAnimeId(anime._id).executeAsList()
                val historyByEp = animehistoryQueries.getHistoryByAnimeId(anime._id).executeAsList()
                    .associateBy { it.episode_id }
                val tracks = allTracks[anime._id].orEmpty()

                val watchedEps = episodes.filter {
                    it.seen ||
                        it.last_second_seen > 0L ||
                        historyByEp.containsKey(it._id)
                }
                if (!anime.favorite && watchedEps.isEmpty() && tracks.isEmpty()) continue

                val observedDates = buildList {
                    if (anime.date_added > 0L) add(anime.date_added)
                    anime.favorite_modified_at?.takeIf { it > 0L }?.let { add(it * 1000L) }
                    historyByEp.values.mapNotNull { it.last_seen?.time?.takeIf { t -> t > 0L } }.forEach { add(it) }
                }
                val firstUtc = observedDates.minOrNull()
                val lastUtc = observedDates.maxOrNull()

                if (anime.favorite) {
                    val addTs = anime.favorite_modified_at?.takeIf { it > 0L }?.times(1000L)
                        ?: anime.date_added.takeIf { it > 0L } ?: 0L
                    queries.insertEventIgnore(
                        eventId = "legacy:lib:${anime._id}",
                        eventType = YtieEventType.LIBRARY_ANIME_ADDED.name,
                        schemaVersion = YtieSchema.CURRENT_VERSION.toLong(),
                        occurredAtUtc = addTs,
                        timezoneOffsetMin = offsetMin.toLong(),
                        timezoneId = tzId,
                        elapsedRealtimeMs = 0L,
                        appSessionId = "legacy_import",
                        interactionSessionId = null,
                        playbackSessionId = null,
                        canonicalAnimeKey = animeKey,
                        localAnimeId = anime._id,
                        anilistId = anilistId?.toLong(),
                        episodeKey = null,
                        localEpisodeId = null,
                        sourceId = anime.source,
                        editionKey = null,
                        originScreen = YtieScreenContext.SYSTEM.name,
                        eventOrigin = EventOrigin.IMPORTED.name,
                        dedupKey = "legacy:lib:${anime._id}",
                        payloadJson = json.encodeToString<YtieEventPayload>(
                            YtieEventPayload.LibraryFeedback(
                                changeKind = "library_favorite_imported",
                                newValue = "true",
                                isImportedOrSync = true,
                            ),
                        ),
                        isImported = 1L,
                    )
                    importedEvents++
                }

                for (track in tracks) {
                    val trackTs = track.finish_date.takeIf { it > 0L } ?: track.start_date.takeIf { it > 0L } ?: 0L
                    if (track.score > 0.0) {
                        queries.insertEventIgnore(
                            eventId = "legacy:rating:${anime._id}:${track.sync_id}",
                            eventType = YtieEventType.RATING_CHANGED.name,
                            schemaVersion = YtieSchema.CURRENT_VERSION.toLong(),
                            occurredAtUtc = trackTs,
                            timezoneOffsetMin = offsetMin.toLong(),
                            timezoneId = tzId,
                            elapsedRealtimeMs = 0L,
                            appSessionId = "legacy_import",
                            interactionSessionId = null,
                            playbackSessionId = null,
                            canonicalAnimeKey = animeKey,
                            localAnimeId = anime._id,
                            anilistId = anilistId?.toLong(),
                            episodeKey = null,
                            localEpisodeId = null,
                            sourceId = anime.source,
                            editionKey = null,
                            originScreen = YtieScreenContext.SYSTEM.name,
                            eventOrigin = EventOrigin.IMPORTED.name,
                            dedupKey = "legacy:rating:${anime._id}:${track.sync_id}",
                            payloadJson = json.encodeToString<YtieEventPayload>(
                                YtieEventPayload.LibraryFeedback(
                                    changeKind = "tracker_rating_imported",
                                    newValue = track.score.toString(),
                                    scoreNormalized = (track.score / 100.0).coerceIn(0.0, 1.0),
                                    isImportedOrSync = true,
                                ),
                            ),
                            isImported = 1L,
                        )
                        importedEvents++
                    }
                }

                var epStartedCount = 0L
                var epCompletedCount = 0L
                for (ep in watchedEps) {
                    val epKey = YtieContentRef.episodeKey(anime.source, anime.url, ep.url, ep._id) ?: continue
                    val seenAt = historyByEp[ep._id]?.last_seen?.time?.takeIf { it > 0L }
                    val durMs = ep.total_seconds.takeIf { it > 0L }
                    val posMs = ep.last_second_seen.coerceAtLeast(0L)
                    epStartedCount++
                    if (ep.seen) epCompletedCount++

                    queries.upsertEpisodeTimeline(
                        canonicalAnimeKey = animeKey,
                        localAnimeId = anime._id,
                        episodeKey = epKey,
                        localEpisodeId = ep._id,
                        editionKey = LEGACY_EDITION_KEY,
                        sourceId = anime.source,
                        episodeDurationMs = durMs,
                        intervalsJson = "[]",
                        pausesJson = "[]",
                        seeksJson = "[]",
                        uniqueCoverageMs = 0L,
                        totalMediaConsumedMs = 0L,
                        activeWatchMs = 0L,
                        sessionCount = 0L,
                        rewatchCount = 0L,
                        lastPositionMs = posMs,
                        completed = if (ep.seen) 1L else 0L,
                        firstWatchedUtc = seenAt,
                        lastWatchedUtc = seenAt,
                        isImported = 1L,
                        isIncomplete = 0L,
                        incompleteReason = null,
                    )
                }

                queries.upsertAnimeAggregate(
                    canonicalAnimeKey = animeKey,
                    localAnimeId = anime._id,
                    anilistId = anilistId?.toLong(),
                    firstInteractionUtc = firstUtc,
                    lastInteractionUtc = lastUtc,
                    detailsVisitCount = 0L,
                    detailsDwellMs = 0L,
                    detailsVisitsWithoutPlayback = 0L,
                    searchVisitCount = 0L,
                    recommendationImpressions = 0L,
                    recommendationSelections = 0L,
                    playbackSessionCount = 0L,
                    activeWatchMs = 0L,
                    mediaConsumedMs = 0L,
                    episodesStarted = epStartedCount,
                    episodesCompleted = epCompletedCount,
                    rewatchCount = 0L,
                    technicalFailureCount = 0L,
                    lastUpdatedUtc = nowUtcMs,
                )
            }
            importedEvents
        }
    }

    override suspend fun getAnimeFeatures(canonicalAnimeKey: String): AnimeBehaviouralFeatures? = getAnimeFeatures(
        canonicalAnimeKey,
        getEventsForAnime(canonicalAnimeKey),
        getPlaybackSessionsForAnime(canonicalAnimeKey),
        getTimelinesForAnime(canonicalAnimeKey),
    )

    override suspend fun getAnimeFeatures(
        canonicalAnimeKey: String,
        events: List<YtieEventEnvelope>,
        sessions: List<PlaybackSessionRecord>,
        timelines: List<EpisodeTimeline>,
    ): AnimeBehaviouralFeatures? {
        val agg = getAnimeAggregate(canonicalAnimeKey)
        if (agg == null && events.isEmpty() && sessions.isEmpty() && timelines.isEmpty()) return null

        val localId = agg?.localAnimeId ?: events.firstNotNullOfOrNull { it.localAnimeId }
        val localAnime = localId?.let { id -> handler.awaitOneOrNull { animesQueries.getAnimeById(id) } }
        val tracks = localId?.let { id -> handler.awaitList { anime_syncQueries.getTracksByAnimeId(id) } }.orEmpty()
        val totalEpisodes =
            localId?.let { id -> handler.awaitList { episodesQueries.getEpisodesByAnimeId(id) }.size } ?: 0

        val latestTrack = tracks.maxByOrNull { it.score }
        val ratingNorm = latestTrack?.score?.takeIf { it > 0.0 }?.let { (it / 100.0).coerceIn(0.0, 1.0) }
        val trackStatus = tracks.firstOrNull()?.status

        return featureExtractor.extractAnimeFeatures(
            canonicalAnimeKey = canonicalAnimeKey,
            aggregate = agg,
            events = events,
            sessions = sessions,
            timelines = timelines,
            isFavorite = localAnime?.favorite ?: false,
            explicitRatingNormalized = ratingNorm,
            explicitTrackerStatus = trackStatus,
            totalKnownEpisodes = totalEpisodes,
        )
    }

    override suspend fun getEpisodeFeatures(episodeKey: String): EpisodeBehaviouralFeatures? {
        val timelines = getTimelinesForEpisode(episodeKey)
        val sessions = getPlaybackSessionsForEpisode(episodeKey)
        if (timelines.isEmpty() && sessions.isEmpty()) return null
        return featureExtractor.extractEpisodeFeatures(episodeKey, timelines, sessions)
    }

    override suspend fun getSessionFeatures(appSessionId: String): SessionBehaviouralFeatures? {
        val appSession = getAppSession(appSessionId) ?: return null
        val events = handler.awaitList {
            ytie_behaviouralQueries.getEventsForAppSession(appSessionId, 5000L)
        }.mapNotNull { it.toDomainOrNull() }
        val pbSessions = handler.awaitList {
            ytie_behaviouralQueries.getPlaybackSessionsForAppSession(appSessionId)
        }.map { it.toDomain() }
        return featureExtractor.extractSessionFeatures(appSession, events, pbSessions)
    }

    override suspend fun recoverUncleanPlaybackSessions(currentAppSessionId: String, nowUtcMs: Long): Int {
        return handler.await(inTransaction = true) {
            val queries = ytie_behaviouralQueries
            val uncleanRows = queries.getUncleanInProgressPlaybackSessions(currentAppSessionId).executeAsList()
            if (uncleanRows.isEmpty()) return@await 0

            val affectedEditions = linkedSetOf<Pair<String, String>>()
            for (row in uncleanRows) {
                val updated = row.toDomain().copy(
                    completionState = "INTERRUPTED",
                    interruptionReason = row.interruption_reason ?: "process_death",
                    errorCategory = TechnicalErrorCategory.PROCESS_INTERRUPTION,
                    isIncomplete = true,
                    incompleteReason = row.incomplete_reason ?: "process_death",
                )
                queries.upsertPlaybackSession(
                    playbackSessionId = updated.playbackSessionId,
                    appSessionId = updated.appSessionId,
                    canonicalAnimeKey = updated.canonicalAnimeKey,
                    localAnimeId = updated.localAnimeId,
                    anilistId = updated.anilistId?.toLong(),
                    episodeKey = updated.episodeKey,
                    localEpisodeId = updated.localEpisodeId,
                    sourceId = updated.sourceId,
                    editionKey = updated.editionKey,
                    startedAtUtc = updated.startedAtUtcMs,
                    endedAtUtc = null,
                    startedMonotonicMs = updated.startedMonotonicMs,
                    endedMonotonicMs = null,
                    initialPositionMs = updated.initialPositionMs,
                    finalPositionMs = updated.finalPositionMs,
                    episodeDurationMs = updated.episodeDurationMs,
                    activeWatchMs = updated.activeWatchMs,
                    mediaConsumedMs = updated.mediaConsumedMs,
                    pausedMs = updated.pausedMs,
                    bufferingMs = updated.bufferingMs,
                    pipMs = updated.pipMs,
                    wallClockMs = updated.wallClockMs,
                    completionState = updated.completionState,
                    interruptionReason = updated.interruptionReason,
                    errorCategory = updated.errorCategory.name,
                    lastSpeed = updated.lastSpeed.toDouble(),
                    selectedLanguage = updated.selectedLanguage,
                    selectedQuality = updated.selectedQuality,
                    seekCount = updated.seekCount.toLong(),
                    pauseCount = updated.pauseCount.toLong(),
                    bufferCount = updated.bufferCount.toLong(),
                    intervalsJson = json.encodeToString(updated.intervals),
                    pausesJson = json.encodeToString(updated.pauses),
                    seeksJson = json.encodeToString(updated.seeks),
                    isImported = if (updated.isImported) 1L else 0L,
                    isIncomplete = 1L,
                    incompleteReason = updated.incompleteReason,
                    activeWindowsJson = updated.activeViewingWindows.takeIf {
                        it.isNotEmpty()
                    }?.let { json.encodeToString(it) },
                )
                affectedEditions.add(updated.episodeKey to updated.editionKey)
            }

            for ((epKey, edKey) in affectedEditions) {
                val allEditionSessions = queries.getPlaybackSessionsForEpisodeAndEdition(epKey, edKey)
                    .executeAsList()
                    .map { it.toDomain() }
                var merged: EpisodeTimeline? = null
                for (s in allEditionSessions) {
                    merged = EpisodeTimelineReconstructor.mergeIntoTimeline(
                        existing = merged,
                        canonicalAnimeKey = s.canonicalAnimeKey,
                        localAnimeId = s.localAnimeId,
                        episodeKey = s.episodeKey,
                        localEpisodeId = s.localEpisodeId,
                        editionKey = s.editionKey,
                        sourceId = s.sourceId,
                        session = s,
                    )
                }
                if (merged != null) {
                    queries.upsertEpisodeTimeline(
                        canonicalAnimeKey = merged.canonicalAnimeKey,
                        localAnimeId = merged.localAnimeId,
                        episodeKey = merged.episodeKey,
                        localEpisodeId = merged.localEpisodeId,
                        editionKey = merged.editionKey,
                        sourceId = merged.sourceId,
                        episodeDurationMs = merged.episodeDurationMs,
                        intervalsJson = json.encodeToString(merged.intervals),
                        pausesJson = json.encodeToString(merged.pauses),
                        seeksJson = json.encodeToString(merged.seeks),
                        uniqueCoverageMs = merged.uniqueCoverageMs,
                        totalMediaConsumedMs = merged.totalMediaConsumedMs,
                        activeWatchMs = merged.activeWatchMs,
                        sessionCount = merged.sessionCount.toLong(),
                        rewatchCount = merged.rewatchCount.toLong(),
                        lastPositionMs = merged.lastPositionMs,
                        completed = if (merged.completed) 1L else 0L,
                        firstWatchedUtc = merged.firstWatchedUtcMs,
                        lastWatchedUtc = merged.lastWatchedUtcMs,
                        isImported = if (merged.isImported) 1L else 0L,
                        isIncomplete = if (merged.isIncomplete) 1L else 0L,
                        incompleteReason = merged.incompleteReason,
                    )
                }
            }
            uncleanRows.size
        }
    }

    private fun Ytie_app_sessions.toDomain(): YtieAppSessionRecord {
        return YtieAppSessionRecord(
            sessionId = session_id,
            startedAtUtcMs = started_at_utc,
            endedAtUtcMs = ended_at_utc,
            startedMonotonicMs = started_monotonic_ms,
            endedMonotonicMs = ended_monotonic_ms,
            activeForegroundMs = active_foreground_ms,
            backgroundPipMs = background_pip_ms,
            inactivityMs = inactivity_ms,
            terminationState = runCatching { SessionTerminationState.valueOf(termination_state) }
                .getOrDefault(SessionTerminationState.UNCLEAN_OR_PROCESS_DEATH),
            lastScreen = last_screen,
            screenTransitions = runCatching { json.decodeFromString<List<String>>(screen_transitions_json) }
                .getOrDefault(emptyList()),
            updatedAtUtcMs = updated_at_utc,
        )
    }

    private fun Ytie_events.toDomainOrNull(): YtieEventEnvelope? {
        val type = runCatching { YtieEventType.valueOf(event_type) }.getOrNull() ?: return null
        val originEnum = runCatching { EventOrigin.valueOf(event_origin) }.getOrDefault(EventOrigin.USER)
        val decodedPayload = runCatching { json.decodeFromString<YtieEventPayload>(payload_json) }.getOrNull()
            ?: return null
        return YtieEventEnvelope(
            eventId = event_id,
            eventType = type,
            schemaVersion = schema_version.toInt(),
            occurredAtUtcMs = occurred_at_utc,
            timezoneOffsetMinutes = timezone_offset_min.toInt(),
            timezoneId = timezone_id,
            elapsedRealtimeMs = elapsed_realtime_ms,
            appSessionId = app_session_id,
            interactionSessionId = interaction_session_id,
            playbackSessionId = playback_session_id,
            canonicalAnimeKey = canonical_anime_key,
            localAnimeId = local_anime_id,
            anilistId = anilist_id?.toInt(),
            episodeKey = episode_key,
            localEpisodeId = local_episode_id,
            sourceId = source_id,
            editionKey = edition_key,
            originScreen = origin_screen,
            origin = originEnum,
            dedupKey = dedup_key,
            payload = decodedPayload,
            isImported = is_imported != 0L,
        )
    }

    /** Transaction-level helpers for imported sync data. Caller owns the database transaction. */
    fun syncPlaybackRecord(row: Ytie_playback_sessions): PlaybackSessionRecord = row.toDomain()

    fun rebuildSyncedTimeline(queries: dataanime.Ytie_behaviouralQueries, episodeKey: String, editionKey: String) {
        rebuildEpisodeTimelineAfterSessionDeletion(queries, episodeKey, editionKey)
    }

    fun rebuildSyncedAnime(queries: dataanime.Ytie_behaviouralQueries, animeKey: String) {
        val sessions = queries.getPlaybackSessionsForAnime(animeKey).executeAsList()
        if (sessions.isNotEmpty() && queries.getAnimeAggregate(animeKey).executeAsOneOrNull() == null) {
            queries.upsertAnimeAggregate(
                canonicalAnimeKey = animeKey, localAnimeId = null, anilistId = null,
                firstInteractionUtc = null, lastInteractionUtc = null, detailsVisitCount = 0L,
                detailsDwellMs = 0L, detailsVisitsWithoutPlayback = 0L, searchVisitCount = 0L,
                recommendationImpressions = 0L, recommendationSelections = 0L, playbackSessionCount = 0L,
                activeWatchMs = 0L, mediaConsumedMs = 0L, episodesStarted = 0L,
                episodesCompleted = 0L, rewatchCount = 0L, technicalFailureCount = 0L,
                lastUpdatedUtc = sessions.maxOf { it.ended_at_utc ?: it.started_at_utc },
            )
        }
        rebuildAnimeAggregatePlaybackCounters(queries, animeKey, preserveInteractions = true)
    }

    private fun Ytie_playback_sessions.toDomain(): PlaybackSessionRecord {
        return PlaybackSessionRecord(
            playbackSessionId = playback_session_id,
            appSessionId = app_session_id,
            canonicalAnimeKey = canonical_anime_key,
            localAnimeId = local_anime_id,
            anilistId = anilist_id?.toInt(),
            episodeKey = episode_key,
            localEpisodeId = local_episode_id,
            sourceId = source_id,
            editionKey = edition_key,
            startedAtUtcMs = started_at_utc,
            endedAtUtcMs = ended_at_utc,
            startedMonotonicMs = started_monotonic_ms,
            endedMonotonicMs = ended_monotonic_ms,
            initialPositionMs = initial_position_ms,
            finalPositionMs = final_position_ms,
            episodeDurationMs = episode_duration_ms,
            activeWatchMs = active_watch_ms,
            mediaConsumedMs = media_consumed_ms,
            pausedMs = paused_ms,
            bufferingMs = buffering_ms,
            pipMs = pip_ms,
            wallClockMs = wall_clock_ms,
            completionState = completion_state,
            interruptionReason = interruption_reason,
            errorCategory = runCatching { TechnicalErrorCategory.valueOf(error_category) }
                .getOrDefault(TechnicalErrorCategory.NONE),
            lastSpeed = last_speed.toFloat(),
            selectedLanguage = selected_language,
            selectedQuality = selected_quality,
            seekCount = seek_count.toInt(),
            pauseCount = pause_count.toInt(),
            bufferCount = buffer_count.toInt(),
            intervals = runCatching {
                json.decodeFromString<List<WatchedInterval>>(intervals_json)
            }.getOrDefault(emptyList()),
            pauses = runCatching {
                json.decodeFromString<List<PauseObservation>>(pauses_json)
            }.getOrDefault(emptyList()),
            seeks = runCatching { json.decodeFromString<List<SeekObservation>>(seeks_json) }.getOrDefault(emptyList()),
            isImported = is_imported != 0L,
            isIncomplete = is_incomplete != 0L,
            incompleteReason = incomplete_reason,
            activeViewingWindows = active_windows_json?.let {
                runCatching { json.decodeFromString<List<ActiveViewingWindow>>(it) }.getOrNull()
            }.orEmpty(),
        )
    }

    private fun Ytie_episode_timelines.toDomain(): EpisodeTimeline {
        return EpisodeTimeline(
            canonicalAnimeKey = canonical_anime_key,
            localAnimeId = local_anime_id,
            episodeKey = episode_key,
            localEpisodeId = local_episode_id,
            editionKey = edition_key,
            sourceId = source_id,
            episodeDurationMs = episode_duration_ms,
            intervals = runCatching {
                json.decodeFromString<List<WatchedInterval>>(intervals_json)
            }.getOrDefault(emptyList()),
            pauses = runCatching {
                json.decodeFromString<List<PauseObservation>>(pauses_json)
            }.getOrDefault(emptyList()),
            seeks = runCatching { json.decodeFromString<List<SeekObservation>>(seeks_json) }.getOrDefault(emptyList()),
            uniqueCoverageMs = unique_coverage_ms,
            totalMediaConsumedMs = total_media_consumed_ms,
            activeWatchMs = active_watch_ms,
            sessionCount = session_count.toInt(),
            rewatchCount = rewatch_count.toInt(),
            lastPositionMs = last_position_ms,
            completed = completed != 0L,
            firstWatchedUtcMs = first_watched_utc,
            lastWatchedUtcMs = last_watched_utc,
            isImported = is_imported != 0L,
            isIncomplete = is_incomplete != 0L,
            incompleteReason = incomplete_reason,
        )
    }

    private fun Ytie_anime_aggregates.toDomain(): YtieAnimeAggregateRecord {
        return YtieAnimeAggregateRecord(
            canonicalAnimeKey = canonical_anime_key,
            localAnimeId = local_anime_id,
            anilistId = anilist_id?.toInt(),
            firstInteractionUtcMs = first_interaction_utc,
            lastInteractionUtcMs = last_interaction_utc,
            detailsVisitCount = details_visit_count.toInt(),
            detailsDwellMs = details_dwell_ms,
            detailsVisitsWithoutPlayback = details_visits_without_playback.toInt(),
            searchVisitCount = search_visit_count.toInt(),
            recommendationImpressions = recommendation_impressions.toInt(),
            recommendationSelections = recommendation_selections.toInt(),
            playbackSessionCount = playback_session_count.toInt(),
            activeWatchMs = active_watch_ms,
            mediaConsumedMs = media_consumed_ms,
            episodesStarted = episodes_started.toInt(),
            episodesCompleted = episodes_completed.toInt(),
            rewatchCount = rewatch_count.toInt(),
            technicalFailureCount = technical_failure_count.toInt(),
            lastUpdatedUtcMs = last_updated_utc,
        )
    }

    private class AggregateDelta(
        val canonicalAnimeKey: String,
        var localAnimeId: Long?,
        var anilistId: Int?,
    ) {
        var firstUtc: Long? = null
        var lastUtc: Long? = null
        var detailsVisits = 0L
        var detailsDwellMs = 0L
        var detailsWithoutPlayback = 0L
        var searchVisits = 0L
        var recImpressions = 0L
        var recSelections = 0L
        var techFailures = 0L
        var lastUpdatedUtc = 0L

        fun applyEvent(event: YtieEventEnvelope) {
            if (localAnimeId == null) localAnimeId = event.localAnimeId
            if (anilistId == null) anilistId = event.anilistId
            if (event.occurredAtUtcMs > 0L) {
                firstUtc = listOfNotNull(firstUtc, event.occurredAtUtcMs).minOrNull()
                lastUtc = listOfNotNull(lastUtc, event.occurredAtUtcMs).maxOrNull()
                lastUpdatedUtc = maxOf(lastUpdatedUtc, event.occurredAtUtcMs)
            }
            when (event.eventType) {
                YtieEventType.DETAILS_VISIT_START -> detailsVisits++
                YtieEventType.DETAILS_VISIT_END -> {
                    val p = event.payload as? YtieEventPayload.DetailsVisit
                    if (p != null) {
                        detailsDwellMs += p.dwellActiveMs
                        if (!p.convertedToPlayback) detailsWithoutPlayback++
                    }
                }
                YtieEventType.SEARCH_RESULT_SELECTED -> searchVisits++
                YtieEventType.RECOMMENDATION_IMPRESSION -> recImpressions++
                YtieEventType.RECOMMENDATION_SELECTED -> recSelections++
                YtieEventType.PLAYBACK_ERROR, YtieEventType.STREAM_RESOLUTION_FAILED -> techFailures++
                else -> Unit
            }
        }

        fun mergeWith(existing: Ytie_anime_aggregates?): YtieAnimeAggregateRecord {
            return YtieAnimeAggregateRecord(
                canonicalAnimeKey = canonicalAnimeKey,
                localAnimeId = localAnimeId ?: existing?.local_anime_id,
                anilistId = anilistId ?: existing?.anilist_id?.toInt(),
                firstInteractionUtcMs = listOfNotNull(existing?.first_interaction_utc, firstUtc).minOrNull(),
                lastInteractionUtcMs = listOfNotNull(existing?.last_interaction_utc, lastUtc).maxOrNull(),
                detailsVisitCount = ((existing?.details_visit_count ?: 0L) + detailsVisits).toInt(),
                detailsDwellMs = (existing?.details_dwell_ms ?: 0L) + detailsDwellMs,
                detailsVisitsWithoutPlayback = (
                    (existing?.details_visits_without_playback ?: 0L) +
                        detailsWithoutPlayback
                    ).toInt(),
                searchVisitCount = ((existing?.search_visit_count ?: 0L) + searchVisits).toInt(),
                recommendationImpressions = ((existing?.recommendation_impressions ?: 0L) + recImpressions).toInt(),
                recommendationSelections = ((existing?.recommendation_selections ?: 0L) + recSelections).toInt(),
                playbackSessionCount = (existing?.playback_session_count ?: 0L).toInt(),
                activeWatchMs = existing?.active_watch_ms ?: 0L,
                mediaConsumedMs = existing?.media_consumed_ms ?: 0L,
                episodesStarted = (existing?.episodes_started ?: 0L).toInt(),
                episodesCompleted = (existing?.episodes_completed ?: 0L).toInt(),
                rewatchCount = (existing?.rewatch_count ?: 0L).toInt(),
                technicalFailureCount = ((existing?.technical_failure_count ?: 0L) + techFailures).toInt(),
                lastUpdatedUtcMs = maxOf(existing?.last_updated_utc ?: 0L, lastUpdatedUtc),
            )
        }
    }

    companion object {
        const val DEDUP_WINDOW_MS = 2_000L
        const val LEGACY_EDITION_KEY = "edition:legacy_imported"
        const val LOW_BUFFER_THRESHOLD_MS = 5_000L

        private val RESOLUTION_P_REGEX = Regex("""\b(\d{3,4})\s*p\b""", RegexOption.IGNORE_CASE)
        private val RESOLUTION_DIM_REGEX = Regex("""\b\d{3,4}\s*[x×]\s*(\d{3,4})\b""", RegexOption.IGNORE_CASE)
        private val STANDARD_RESOLUTIONS = setOf(2160, 1440, 1080, 720, 480, 360)

        internal fun parseResolutionP(raw: String?): Int? {
            if (raw.isNullOrBlank()) return null
            val trimmed = raw.trim()
            if (trimmed.equals("4k", ignoreCase = true) || trimmed.equals("uhd", ignoreCase = true)) {
                return 2160
            }
            RESOLUTION_P_REGEX.find(trimmed)?.groupValues?.get(1)?.toIntOrNull()?.let { value ->
                if (value in 144..4320) return value
            }
            RESOLUTION_DIM_REGEX.find(trimmed)?.groupValues?.get(1)?.toIntOrNull()?.let { value ->
                if (value in 144..4320) return value
            }
            val numeric = trimmed.toIntOrNull()
            if (numeric != null && numeric in STANDARD_RESOLUTIONS) return numeric
            return null
        }
    }
}
