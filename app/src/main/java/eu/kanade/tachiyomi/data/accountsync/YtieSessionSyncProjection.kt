package eu.kanade.tachiyomi.data.accountsync

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import tachiyomi.data.ytie.YtieEventRepositoryImpl
import tachiyomi.domain.ytie.model.PlaybackSessionRecord
import tachiyomi.mi.data.AnimeDatabase
import java.util.UUID

/** Projects sessions and their separately consented timeline details in the caller's transaction. */
internal class YtieSessionSyncProjection(private val repository: YtieEventRepositoryImpl) {
    private val json = Json { encodeDefaults = true; explicitNulls = true; ignoreUnknownKeys = false }
    private val excluded = setOf(
        "localAnimeId", "localEpisodeId", "intervals", "pauses", "seeks", "isImported",
        "interruptionReason", "selectedLanguage", "selectedQuality", "incompleteReason",
    )

    fun capture(db: AnimeDatabase, category: SyncCategory, stage: (SyncRecord) -> Unit) = with(db) {
        if (category != SyncCategory.HISTORY && category != SyncCategory.TIMELINE) return@with
        val entity = if (category == SyncCategory.HISTORY) SyncEntity.SESSION else SyncEntity.TIMELINE
        var after = ""
        while (true) {
            val page = ytie_behaviouralQueries.syncPlaybackPage(after, 200).executeAsList()
            if (page.isEmpty()) break
            for (row in page) {
                val session = repository.syncPlaybackRecord(row)
                // Never restore an active session as an unclean session on another device.
                if (session.isImported || session.endedAtUtcMs == null || session.completionState == "IN_PROGRESS") continue
                val scope = session.canonicalAnimeKey?.takeIf { ANIME_KEY.matches(it) } ?: continue
                if (!EPISODE_KEY.matches(session.episodeKey) || !EDITION_KEY.matches(session.editionKey)) continue
                if (runCatching { UUID.fromString(session.playbackSessionId) }.isFailure) continue
                if (category == SyncCategory.HISTORY) {
                    val payload = json.encodeToJsonElement(session).jsonObject.filterKeys { it !in excluded }
                    if (session.activeViewingWindows.size <= MAX_ITEMS) {
                        stage(SyncRecord(entity, session.playbackSessionId, scope, JsonObject(payload)))
                    }
                } else if (session.intervals.size <= MAX_ITEMS && session.pauses.size <= MAX_ITEMS && session.seeks.size <= MAX_ITEMS) {
                    val payload = buildJsonObject {
                        put("episodeKey", JsonPrimitive(session.episodeKey))
                        put("editionKey", JsonPrimitive(session.editionKey))
                        put("intervals", json.encodeToJsonElement(session.intervals))
                        put("pauses", JsonArray(json.encodeToJsonElement(session.pauses).jsonArray.map {
                            JsonObject(it.jsonObject.filterKeys { key -> key != "reason" })
                        }))
                        put("seeks", json.encodeToJsonElement(session.seeks))
                    }
                    stage(SyncRecord(entity, timelineKey(session.playbackSessionId, session.editionKey), scope, payload))
                }
            }
            after = page.last().playback_session_id
            if (page.size < 200) break
        }
        for (row in account_syncQueries.baselinesByEntity(entity.wire).executeAsList()) {
            if (row.fingerprint.isEmpty()) continue
            val id = if (entity == SyncEntity.SESSION) row.entity_key else parseTimelineKey(row.entity_key)?.first ?: continue
            if (ytie_behaviouralQueries.getPlaybackSessionById(id).executeAsOneOrNull() == null) {
                stage(SyncRecord(entity, row.entity_key, row.scope, intent = "delete"))
            }
        }
    }

    fun apply(db: AnimeDatabase, change: SyncChange, batch: AccountSyncBatch? = null): Boolean = with(db) {
        val queries = ytie_behaviouralQueries
        when (change.entity) {
            SyncEntity.SESSION.wire -> {
                if (runCatching { UUID.fromString(change.key) }.isFailure) return@with false
                val previous = queries.getPlaybackSessionById(change.key).executeAsOneOrNull()
                if (previous != null && previous.canonical_anime_key != change.scope) return@with false
                if (change.payload == null) {
                    if (previous != null) {
                        queries.deleteEventsForPlaybackSession(change.key)
                        queries.deletePlaybackSessionById(change.key)
                        ytie_contentsenseQueries.deleteAttachmentsForAnime(change.scope)
                        ytie_behavioursenseQueries.deleteAllEvidenceForAnime(change.scope)
                        ytie_behavioursenseQueries.deleteCrossAnimeEvidence()
                        ytie_behavioursenseQueries.deleteInterpretationForAnime(change.scope)
                        ytie_behavioursenseQueries.deleteUnresolvedForAnime(change.scope)
                        ytie_tastefusionQueries.deleteAnimePreference(change.scope)
                        ytie_tastefusionQueries.deleteCharacterPreferencesForAnime(change.scope)
                        rebuild(this, previous.episode_key, previous.edition_key, change.scope, batch)
                    }
                    return@with true
                }
                val data = change.payload.toMutableMap().apply {
                    put("localAnimeId", JsonNull)
                    put("localEpisodeId", JsonNull)
                    put("isImported", JsonPrimitive(false))
                }
                val session = runCatching { json.decodeFromJsonElement<PlaybackSessionRecord>(JsonObject(data)) }.getOrNull() ?: return@with false
                if (session.playbackSessionId != change.key || session.canonicalAnimeKey != change.scope) return@with false
                if (!ANIME_KEY.matches(change.scope) || !EPISODE_KEY.matches(session.episodeKey) || !EDITION_KEY.matches(session.editionKey)) return@with false
                if (previous != null && (previous.episode_key != session.episodeKey || previous.edition_key != session.editionKey)) return@with false
                queries.upsertPlaybackSession(
                    playbackSessionId = session.playbackSessionId, appSessionId = session.appSessionId,
                    canonicalAnimeKey = session.canonicalAnimeKey, localAnimeId = previous?.local_anime_id,
                    anilistId = session.anilistId?.toLong(), episodeKey = session.episodeKey,
                    localEpisodeId = previous?.local_episode_id, sourceId = session.sourceId, editionKey = session.editionKey,
                    startedAtUtc = session.startedAtUtcMs, endedAtUtc = session.endedAtUtcMs,
                    startedMonotonicMs = session.startedMonotonicMs, endedMonotonicMs = session.endedMonotonicMs,
                    initialPositionMs = session.initialPositionMs, finalPositionMs = session.finalPositionMs,
                    episodeDurationMs = session.episodeDurationMs, activeWatchMs = session.activeWatchMs,
                    mediaConsumedMs = session.mediaConsumedMs, pausedMs = session.pausedMs, bufferingMs = session.bufferingMs,
                    pipMs = session.pipMs, wallClockMs = session.wallClockMs, completionState = session.completionState,
                    interruptionReason = null, errorCategory = session.errorCategory.name, lastSpeed = session.lastSpeed.toDouble(),
                    selectedLanguage = null, selectedQuality = null, seekCount = session.seekCount.toLong(),
                    pauseCount = session.pauseCount.toLong(), bufferCount = session.bufferCount.toLong(),
                    intervalsJson = previous?.intervals_json ?: "[]", pausesJson = previous?.pauses_json ?: "[]",
                    seeksJson = previous?.seeks_json ?: "[]", isImported = 0L,
                    isIncomplete = if (session.isIncomplete) 1L else 0L, incompleteReason = null,
                    activeWindowsJson = json.encodeToString(session.activeViewingWindows),
                )
                rebuild(this, session.episodeKey, session.editionKey, change.scope, batch)
                true
            }
            SyncEntity.TIMELINE.wire -> {
                val (id, edition) = parseTimelineKey(change.key) ?: return@with false
                val session = queries.getPlaybackSessionById(id).executeAsOneOrNull() ?: return@with change.payload == null
                if (session.canonical_anime_key != change.scope || session.edition_key != edition) return@with false
                val payload = change.payload
                if (payload != null && (payload["episodeKey"]?.jsonPrimitive?.content != session.episode_key || payload["editionKey"]?.jsonPrimitive?.content != edition)) return@with false
                val intervals = payload?.get("intervals")?.toString() ?: "[]"
                val pauses = payload?.get("pauses")?.toString() ?: "[]"
                val seeks = payload?.get("seeks")?.toString() ?: "[]"
                queries.syncUpdatePlaybackDetails(intervals, pauses, seeks, id)
                rebuild(this, session.episode_key, edition, change.scope, batch)
                true
            }
            else -> false
        }
    }

    fun erase(db: AnimeDatabase, category: SyncCategory, scope: String, batch: AccountSyncBatch? = null) = with(db) {
        val entity = when (category) {
            SyncCategory.HISTORY -> SyncEntity.SESSION
            SyncCategory.TIMELINE -> SyncEntity.TIMELINE
            else -> return@with
        }
        for (row in account_syncQueries.baselinesByEntity(entity.wire).executeAsList()) {
            if (row.fingerprint.isEmpty() || scope.isNotEmpty() && row.scope != scope) continue
            apply(this, SyncChange(entity.wire, row.entity_key, row.scope, 0, 0, 0, "delete"), batch)
        }
    }

    private fun rebuild(db: AnimeDatabase, episode: String, edition: String, anime: String, batch: AccountSyncBatch?) {
        val effects = batch ?: AccountSyncBatch()
        effects.once(episode to edition) {
            repository.rebuildSyncedTimeline(db.ytie_behaviouralQueries, episode, edition)
        }
        effects.once(anime) {
            repository.rebuildSyncedAnime(db.ytie_behaviouralQueries, anime)
            db.ytie_behavioursenseQueries.deleteProcessingStateForAnime(anime)
        }
        effects.once(this) { db.ytie_tastefusionQueries.deleteProcessingState("default") }
        if (batch == null) effects.finish()
    }

    private fun timelineKey(id: String, edition: String): String = json.encodeToString(listOf(id, edition))
    private fun parseTimelineKey(key: String): Pair<String, String>? = runCatching {
        val parts = json.decodeFromString<List<String>>(key)
        require(parts.size == 2 && parts[1].isNotBlank())
        UUID.fromString(parts[0])
        parts[0] to parts[1]
    }.getOrNull()

    private companion object {
        const val MAX_ITEMS = 512
        val ANIME_KEY = Regex("(?:anilist:[1-9][0-9]*|provider:-?[0-9]+:[0-9a-f]{64})")
        val EPISODE_KEY = Regex("provider:-?[0-9]+:[0-9a-f]{64}")
        val EDITION_KEY = Regex("edition:(?:[0-9a-f]{24}|legacy_imported)")
    }
}
