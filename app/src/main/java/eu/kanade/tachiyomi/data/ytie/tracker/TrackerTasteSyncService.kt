package eu.kanade.tachiyomi.data.ytie.tracker

import eu.kanade.tachiyomi.data.track.AnimeTracker
import eu.kanade.tachiyomi.data.track.MangaTracker
import eu.kanade.tachiyomi.data.track.Tracker
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.data.track.anilist.Anilist
import eu.kanade.tachiyomi.data.track.bangumi.Bangumi
import eu.kanade.tachiyomi.data.track.jellyfin.Jellyfin
import eu.kanade.tachiyomi.data.track.kavita.Kavita
import eu.kanade.tachiyomi.data.track.kitsu.Kitsu
import eu.kanade.tachiyomi.data.track.komga.Komga
import eu.kanade.tachiyomi.data.track.mangaupdates.MangaUpdates
import eu.kanade.tachiyomi.data.track.myanimelist.MyAnimeList
import eu.kanade.tachiyomi.data.track.shikimori.Shikimori
import eu.kanade.tachiyomi.data.track.simkl.Simkl
import eu.kanade.tachiyomi.data.track.suwayomi.Suwayomi
import eu.kanade.tachiyomi.data.ytie.YtiePreferences
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.entries.anime.interactor.GetLibraryAnime
import tachiyomi.domain.entries.anime.model.getAnilistId
import tachiyomi.domain.entries.manga.interactor.GetLibraryManga
import tachiyomi.domain.library.anime.LibraryAnime
import tachiyomi.domain.library.manga.LibraryManga
import tachiyomi.domain.track.anime.interactor.GetAnimeTracks
import tachiyomi.domain.track.manga.interactor.GetMangaTracks
import kotlin.time.Duration.Companion.hours

sealed interface TrackerTasteSyncResult {
    data object Skipped : TrackerTasteSyncResult

    data class Success(
        val snapshot: TrackerTasteSnapshot,
        val syncedTrackerIds: List<Long>,
        val failedTrackerIds: List<Long>,
    ) : TrackerTasteSyncResult
}

/**
 * Fetches and normalizes Anime & Manga lists from all connected trackers into a local-only
 * [TrackerTasteSnapshotStore]. Zero cloud upload; 1:1 Anime & Manga parity.
 */
class TrackerTasteSyncService(
    private val trackerManager: TrackerManager,
    private val ytiePreferences: YtiePreferences,
    private val snapshotStore: TrackerTasteSnapshotStore,
    private val getLibraryAnime: GetLibraryAnime,
    private val getLibraryManga: GetLibraryManga,
    private val getAnimeTracks: GetAnimeTracks,
    private val getMangaTracks: GetMangaTracks,
    private val nowUtcMs: () -> Long = System::currentTimeMillis,
    private val onPostSyncRefresh: (suspend () -> Unit)? = null,
) {
    private val syncMutex = Mutex()

    suspend fun syncConnectedTrackers(
        force: Boolean = false,
        nowUtcMs: Long = this.nowUtcMs(),
    ): TrackerTasteSyncResult {
        if (!ytiePreferences.useTrackerTaste().get()) {
            return TrackerTasteSyncResult.Skipped
        }

        val outcome: TrackerTasteSyncResult = syncMutex.withLock {
            val loggedInTrackers = trackerManager.loggedInTrackers()
            val loggedInIds = loggedInTrackers.map { it.id }.toSet()
            val lastSync = ytiePreferences.lastTrackerTasteSyncUtcMs().get()
            val existing = snapshotStore.load()

            if (loggedInTrackers.isEmpty()) {
                if (!force && existing == null && lastSync == 0L) {
                    return@withLock TrackerTasteSyncResult.Skipped
                }
                snapshotStore.clear()
                ytiePreferences.lastTrackerTasteSyncUtcMs().set(0L)
                return@withLock TrackerTasteSyncResult.Success(
                    snapshot = TrackerTasteSnapshot(
                        syncedAtUtcMs = 0L,
                        connectedTrackerIds = emptyList(),
                        animeEntries = emptyList(),
                        mangaEntries = emptyList(),
                    ),
                    syncedTrackerIds = emptyList(),
                    failedTrackerIds = emptyList(),
                )
            }

            if (!force &&
                lastSync > 0L &&
                (nowUtcMs - lastSync) in 0L until SYNC_TTL_MS &&
                existing?.connectedTrackerIds?.toSet() == loggedInIds
            ) {
                return@withLock TrackerTasteSyncResult.Skipped
            }

            val animeCollected = mutableListOf<TrackerTasteEntry>()
            val mangaCollected = mutableListOf<TrackerTasteEntry>()
            val syncedTrackerIds = mutableListOf<Long>()
            val failedTrackerIds = mutableListOf<Long>()

            var cachedLibraryAnime: List<LibraryAnime>? = null
            var cachedLibraryManga: List<LibraryManga>? = null

            suspend fun loadLocalAnime(): List<LibraryAnime> {
                return cachedLibraryAnime ?: getLibraryAnime.await().also { cachedLibraryAnime = it }
            }

            suspend fun loadLocalManga(): List<LibraryManga> {
                return cachedLibraryManga ?: getLibraryManga.await().also { cachedLibraryManga = it }
            }

            suspend fun appendLocalFallback(tracker: Tracker) {
                if (tracker is AnimeTracker) {
                    animeCollected += extractLocalAnimeEntries(tracker, loadLocalAnime())
                }
                if (tracker is MangaTracker) {
                    mangaCollected += extractLocalMangaEntries(tracker, loadLocalManga())
                }
            }

            for (tracker in loggedInTrackers) {
                when (tracker) {
                    is Anilist -> {
                        try {
                            val (anime, manga) = tracker.fetchTasteEntries()
                            animeCollected += anime
                            mangaCollected += manga
                            syncedTrackerIds += tracker.id
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Throwable) {
                            logcat(LogPriority.WARN, e) {
                                "Failed remote taste sync for AniList; falling back to local tracks"
                            }
                            failedTrackerIds += tracker.id
                            appendLocalFallback(tracker)
                        }
                    }
                    is MyAnimeList -> {
                        try {
                            val (anime, manga) = tracker.fetchTasteEntries()
                            animeCollected += anime
                            mangaCollected += manga
                            syncedTrackerIds += tracker.id
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Throwable) {
                            logcat(LogPriority.WARN, e) {
                                "Failed remote taste sync for MyAnimeList; falling back to local tracks"
                            }
                            failedTrackerIds += tracker.id
                            appendLocalFallback(tracker)
                        }
                    }
                    else -> {
                        try {
                            appendLocalFallback(tracker)
                            syncedTrackerIds += tracker.id
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Throwable) {
                            logcat(LogPriority.WARN, e) {
                                "Failed local taste extraction for ${tracker.name} (id=${tracker.id})"
                            }
                            failedTrackerIds += tracker.id
                        }
                    }
                }
            }

            val snapshot = TrackerTasteSnapshot(
                syncedAtUtcMs = nowUtcMs,
                connectedTrackerIds = loggedInTrackers.map { it.id }.distinct(),
                animeEntries = deduplicateEntries(animeCollected),
                mangaEntries = deduplicateEntries(mangaCollected),
            )
            snapshotStore.save(snapshot)
            ytiePreferences.lastTrackerTasteSyncUtcMs().set(nowUtcMs)

            TrackerTasteSyncResult.Success(
                snapshot = snapshot,
                syncedTrackerIds = syncedTrackerIds.distinct(),
                failedTrackerIds = failedTrackerIds.distinct(),
            )
        }

        if (outcome is TrackerTasteSyncResult.Success) {
            refreshYtie()
        }
        return outcome
    }

    suspend fun removeTrackerAndRefresh(trackerId: Long) {
        val updated = syncMutex.withLock {
            val afterRemove = snapshotStore.removeTracker(trackerId)
            if (afterRemove != null) {
                val hasEntries = afterRemove.animeEntries.isNotEmpty() || afterRemove.mangaEntries.isNotEmpty()
                if (!hasEntries) {
                    ytiePreferences.lastTrackerTasteSyncUtcMs().set(0L)
                    if (afterRemove.connectedTrackerIds.isEmpty()) {
                        snapshotStore.clear()
                    }
                }
            }
            afterRemove
        }
        if (updated != null) {
            refreshYtie()
        }
    }

    suspend fun refreshYtie() {
        onPostSyncRefresh?.invoke()
    }

    private suspend fun extractLocalAnimeEntries(
        tracker: Tracker,
        libraryAnime: List<LibraryAnime>,
    ): List<TrackerTasteEntry> {
        val animeTracker = tracker as? AnimeTracker ?: return emptyList()
        val results = mutableListOf<TrackerTasteEntry>()
        for (item in libraryAnime) {
            val tracks = getAnimeTracks.await(item.id).filter { it.trackerId == tracker.id }
            for (track in tracks) {
                val status = mapLocalTrackStatus(tracker, track.status)
                val normalizedScore = normalizeScore100(animeTracker.get10PointScore(track))
                val anilistId = when (tracker) {
                    is Anilist -> track.remoteId
                    else -> item.anime.getAnilistId()?.toLong()?.takeIf { it > 0L }
                }
                val malId = if (tracker is MyAnimeList) track.remoteId else null
                val creators = listOfNotNull(
                    item.anime.author?.trim()?.takeIf { it.isNotBlank() },
                    item.anime.artist?.trim()?.takeIf { it.isNotBlank() },
                ).distinct()
                results += TrackerTasteEntry(
                    trackerId = tracker.id,
                    trackerName = tracker.name,
                    mediaType = TrackerMediaType.ANIME,
                    remoteId = track.remoteId,
                    anilistId = anilistId,
                    malId = malId,
                    title = track.title.ifBlank { item.anime.title },
                    status = status,
                    normalizedScore = normalizedScore,
                    progress = track.lastEpisodeSeen.toInt().coerceAtLeast(0),
                    totalUnits = track.totalEpisodes.toInt().coerceAtLeast(0),
                    repeatCount = if (status == TrackerTasteStatus.REPEATING) 1 else 0,
                    genres = item.anime.genre.orEmpty().map { it.trim() }.filter { it.isNotBlank() }.distinct(),
                    tags = emptyList(),
                    studiosOrAuthors = creators,
                    format = null,
                    updatedAtUtcMs = item.lastSeen.takeIf { it > 0L },
                )
            }
        }
        return results
    }

    private suspend fun extractLocalMangaEntries(
        tracker: Tracker,
        libraryManga: List<LibraryManga>,
    ): List<TrackerTasteEntry> {
        val mangaTracker = tracker as? MangaTracker ?: return emptyList()
        val results = mutableListOf<TrackerTasteEntry>()
        for (item in libraryManga) {
            val tracks = getMangaTracks.await(item.id).filter { it.trackerId == tracker.id }
            for (track in tracks) {
                val status = mapLocalTrackStatus(tracker, track.status)
                val normalizedScore = normalizeScore100(mangaTracker.get10PointScore(track))
                val anilistId = if (tracker is Anilist) track.remoteId else null
                val malId = if (tracker is MyAnimeList) track.remoteId else null
                val creators = listOfNotNull(
                    item.manga.author?.trim()?.takeIf { it.isNotBlank() },
                    item.manga.artist?.trim()?.takeIf { it.isNotBlank() },
                ).distinct()
                results += TrackerTasteEntry(
                    trackerId = tracker.id,
                    trackerName = tracker.name,
                    mediaType = TrackerMediaType.MANGA,
                    remoteId = track.remoteId,
                    anilistId = anilistId,
                    malId = malId,
                    title = track.title.ifBlank { item.manga.title },
                    status = status,
                    normalizedScore = normalizedScore,
                    progress = track.lastChapterRead.toInt().coerceAtLeast(0),
                    totalUnits = track.totalChapters.toInt().coerceAtLeast(0),
                    repeatCount = if (status == TrackerTasteStatus.REPEATING) 1 else 0,
                    genres = item.manga.genre.orEmpty().map { it.trim() }.filter { it.isNotBlank() }.distinct(),
                    tags = emptyList(),
                    studiosOrAuthors = creators,
                    format = null,
                    updatedAtUtcMs = item.lastRead.takeIf { it > 0L },
                )
            }
        }
        return results
    }

    internal companion object {
        val SYNC_TTL_MS: Long = 24.hours.inWholeMilliseconds

        fun normalizeScore100(tenPointScore: Double): Double? {
            if (!tenPointScore.isFinite() || tenPointScore <= 0.0) return null
            return (tenPointScore * 10.0).coerceIn(0.0, 100.0)
        }

        fun mapLocalTrackStatus(tracker: Tracker, status: Long): TrackerTasteStatus = when (tracker) {
            is Anilist -> when (status) {
                Anilist.READING, Anilist.WATCHING -> TrackerTasteStatus.CURRENT
                Anilist.COMPLETED -> TrackerTasteStatus.COMPLETED
                Anilist.ON_HOLD -> TrackerTasteStatus.PAUSED
                Anilist.DROPPED -> TrackerTasteStatus.DROPPED
                Anilist.PLAN_TO_READ, Anilist.PLAN_TO_WATCH -> TrackerTasteStatus.PLANNING
                Anilist.REREADING, Anilist.REWATCHING -> TrackerTasteStatus.REPEATING
                else -> TrackerTasteStatus.CURRENT
            }
            is MyAnimeList -> when (status) {
                MyAnimeList.READING, MyAnimeList.WATCHING -> TrackerTasteStatus.CURRENT
                MyAnimeList.COMPLETED -> TrackerTasteStatus.COMPLETED
                MyAnimeList.ON_HOLD -> TrackerTasteStatus.PAUSED
                MyAnimeList.DROPPED -> TrackerTasteStatus.DROPPED
                MyAnimeList.PLAN_TO_READ, MyAnimeList.PLAN_TO_WATCH -> TrackerTasteStatus.PLANNING
                MyAnimeList.REREADING, MyAnimeList.REWATCHING -> TrackerTasteStatus.REPEATING
                else -> TrackerTasteStatus.CURRENT
            }
            is Kitsu -> when (status) {
                Kitsu.READING, Kitsu.WATCHING -> TrackerTasteStatus.CURRENT
                Kitsu.COMPLETED -> TrackerTasteStatus.COMPLETED
                Kitsu.ON_HOLD -> TrackerTasteStatus.PAUSED
                Kitsu.DROPPED -> TrackerTasteStatus.DROPPED
                Kitsu.PLAN_TO_READ, Kitsu.PLAN_TO_WATCH -> TrackerTasteStatus.PLANNING
                else -> TrackerTasteStatus.CURRENT
            }
            is Shikimori -> when (status) {
                Shikimori.READING -> TrackerTasteStatus.CURRENT
                Shikimori.COMPLETED -> TrackerTasteStatus.COMPLETED
                Shikimori.ON_HOLD -> TrackerTasteStatus.PAUSED
                Shikimori.DROPPED -> TrackerTasteStatus.DROPPED
                Shikimori.PLAN_TO_READ -> TrackerTasteStatus.PLANNING
                Shikimori.REREADING -> TrackerTasteStatus.REPEATING
                else -> TrackerTasteStatus.CURRENT
            }
            is Bangumi -> when (status) {
                Bangumi.READING -> TrackerTasteStatus.CURRENT
                Bangumi.COMPLETED -> TrackerTasteStatus.COMPLETED
                Bangumi.ON_HOLD -> TrackerTasteStatus.PAUSED
                Bangumi.DROPPED -> TrackerTasteStatus.DROPPED
                Bangumi.PLAN_TO_READ -> TrackerTasteStatus.PLANNING
                else -> TrackerTasteStatus.CURRENT
            }
            is MangaUpdates -> when (status) {
                MangaUpdates.READING_LIST -> TrackerTasteStatus.CURRENT
                MangaUpdates.COMPLETE_LIST -> TrackerTasteStatus.COMPLETED
                MangaUpdates.ON_HOLD_LIST -> TrackerTasteStatus.PAUSED
                MangaUpdates.UNFINISHED_LIST -> TrackerTasteStatus.DROPPED
                MangaUpdates.WISH_LIST -> TrackerTasteStatus.PLANNING
                else -> TrackerTasteStatus.CURRENT
            }
            is Simkl -> when (status) {
                Simkl.WATCHING -> TrackerTasteStatus.CURRENT
                Simkl.COMPLETED -> TrackerTasteStatus.COMPLETED
                Simkl.ON_HOLD -> TrackerTasteStatus.PAUSED
                Simkl.NOT_INTERESTING -> TrackerTasteStatus.DROPPED
                Simkl.PLAN_TO_WATCH -> TrackerTasteStatus.PLANNING
                else -> TrackerTasteStatus.CURRENT
            }
            is Komga -> when (status) {
                Komga.UNREAD -> TrackerTasteStatus.PLANNING
                Komga.READING -> TrackerTasteStatus.CURRENT
                Komga.COMPLETED -> TrackerTasteStatus.COMPLETED
                else -> TrackerTasteStatus.CURRENT
            }
            is Kavita -> when (status) {
                Kavita.UNREAD -> TrackerTasteStatus.PLANNING
                Kavita.READING -> TrackerTasteStatus.CURRENT
                Kavita.COMPLETED -> TrackerTasteStatus.COMPLETED
                else -> TrackerTasteStatus.CURRENT
            }
            is Suwayomi -> when (status) {
                Suwayomi.UNREAD -> TrackerTasteStatus.PLANNING
                Suwayomi.READING -> TrackerTasteStatus.CURRENT
                Suwayomi.COMPLETED -> TrackerTasteStatus.COMPLETED
                else -> TrackerTasteStatus.CURRENT
            }
            is Jellyfin -> when (status) {
                Jellyfin.UNSEEN -> TrackerTasteStatus.PLANNING
                Jellyfin.WATCHING -> TrackerTasteStatus.CURRENT
                Jellyfin.COMPLETED -> TrackerTasteStatus.COMPLETED
                else -> TrackerTasteStatus.CURRENT
            }
            else -> TrackerTasteStatus.CURRENT
        }

        fun deduplicateEntries(entries: List<TrackerTasteEntry>): List<TrackerTasteEntry> {
            if (entries.size <= 1) return entries
            val slots = mutableListOf<TrackerTasteEntry?>()
            val byAnilistId = mutableMapOf<Long, Int>()
            val byMalId = mutableMapOf<Long, Int>()
            val byTrackerRemote = mutableMapOf<Pair<Long, Long>, Int>()

            fun registerKeys(entry: TrackerTasteEntry, index: Int) {
                entry.anilistId?.takeIf { it > 0L }?.let { byAnilistId[it] = index }
                entry.malId?.takeIf { it > 0L }?.let { byMalId[it] = index }
                byTrackerRemote[entry.trackerId to entry.remoteId] = index
            }

            fun remapSlot(oldIndex: Int, newIndex: Int) {
                byAnilistId.entries.forEach { if (it.value == oldIndex) it.setValue(newIndex) }
                byMalId.entries.forEach { if (it.value == oldIndex) it.setValue(newIndex) }
                byTrackerRemote.entries.forEach { if (it.value == oldIndex) it.setValue(newIndex) }
            }

            for (incoming in entries) {
                val matches = linkedSetOf<Int>()
                incoming.anilistId?.takeIf { it > 0L }?.let { byAnilistId[it]?.let(matches::add) }
                incoming.malId?.takeIf { it > 0L }?.let { byMalId[it]?.let(matches::add) }
                byTrackerRemote[incoming.trackerId to incoming.remoteId]?.let(matches::add)

                if (matches.isEmpty()) {
                    val idx = slots.size
                    slots += incoming
                    registerKeys(incoming, idx)
                } else {
                    val targetIdx = matches.first()
                    var merged = slots[targetIdx]!!
                    for (otherIdx in matches.drop(1)) {
                        val other = slots[otherIdx] ?: continue
                        merged = mergeEntries(merged, other)
                        slots[otherIdx] = null
                        remapSlot(otherIdx, targetIdx)
                    }
                    merged = mergeEntries(merged, incoming)
                    slots[targetIdx] = merged
                    registerKeys(incoming, targetIdx)
                    registerKeys(merged, targetIdx)
                }
            }
            return slots.filterNotNull()
        }

        private fun mergeEntries(first: TrackerTasteEntry, second: TrackerTasteEntry): TrackerTasteEntry {
            val (primary, secondary) = if (compareEntryPriority(first, second) >= 0) {
                first to second
            } else {
                second to first
            }
            return primary.copy(
                anilistId = primary.anilistId ?: secondary.anilistId,
                malId = primary.malId ?: secondary.malId,
                title = primary.title.ifBlank { secondary.title },
                normalizedScore = primary.normalizedScore ?: secondary.normalizedScore,
                progress = maxOf(primary.progress, secondary.progress),
                totalUnits = maxOf(primary.totalUnits, secondary.totalUnits),
                repeatCount = maxOf(primary.repeatCount, secondary.repeatCount),
                genres = mergeDistinctIgnoreCase(primary.genres, secondary.genres),
                tags = mergeDistinctIgnoreCase(primary.tags, secondary.tags),
                studiosOrAuthors = mergeDistinctIgnoreCase(primary.studiosOrAuthors, secondary.studiosOrAuthors),
                format = primary.format ?: secondary.format,
                updatedAtUtcMs = listOfNotNull(primary.updatedAtUtcMs, secondary.updatedAtUtcMs).maxOrNull(),
                releaseYear = primary.releaseYear ?: secondary.releaseYear,
                countryOfOrigin = primary.countryOfOrigin ?: secondary.countryOfOrigin,
            )
        }

        private fun compareEntryPriority(a: TrackerTasteEntry, b: TrackerTasteEntry): Int {
            val metaDiff = metadataRichness(a) - metadataRichness(b)
            if (metaDiff != 0) return metaDiff
            val updatedDiff = (a.updatedAtUtcMs ?: 0L).compareTo(b.updatedAtUtcMs ?: 0L)
            if (updatedDiff != 0) return updatedDiff
            return (if (a.trackerId == TrackerManager.ANILIST) 1 else 0) -
                (if (b.trackerId == TrackerManager.ANILIST) 1 else 0)
        }

        private fun metadataRichness(entry: TrackerTasteEntry): Int {
            var score = 0
            if (entry.normalizedScore != null) score += 2
            if (entry.tags.isNotEmpty()) score += 3
            if (entry.studiosOrAuthors.isNotEmpty()) score += 2
            if (entry.genres.isNotEmpty()) score += 1
            if (!entry.format.isNullOrBlank()) score += 1
            if (entry.anilistId != null && entry.malId != null) score += 1
            return score
        }

        private fun mergeDistinctIgnoreCase(primary: List<String>, secondary: List<String>): List<String> {
            val map = linkedMapOf<String, String>()
            for (value in primary + secondary) {
                val trimmed = value.trim()
                if (trimmed.isNotEmpty()) {
                    map.putIfAbsent(trimmed.lowercase(), trimmed)
                }
            }
            return map.values.toList()
        }
    }
}
