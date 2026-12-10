package eu.kanade.tachiyomi.data.sync

import eu.kanade.domain.auth.service.AuthManager
import eu.kanade.domain.sync.SyncPreferences
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.domain.ui.model.ThemeMode
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.data.auth.storage.TokenStorage
import eu.kanade.tachiyomi.ui.player.settings.AudioPreferences
import eu.kanade.tachiyomi.ui.player.settings.PlayerPreferences
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.entries.anime.model.AnimeUpdate
import tachiyomi.domain.entries.anime.repository.AnimeRepository
import tachiyomi.domain.items.episode.model.EpisodeUpdate
import tachiyomi.domain.items.episode.repository.EpisodeRepository
import java.time.Instant
import java.util.UUID

sealed class SyncResult {
    data object Disabled : SyncResult()
    data object GuestSkipped : SyncResult()
    data class Success(val uploadedCount: Int, val downloadedCount: Int, val serverVersion: Long) : SyncResult()
    data class Failure(val error: Throwable) : SyncResult()
}

class SyncManager(
    private val syncClient: SyncClient,
    private val syncPreferences: SyncPreferences,
    private val authManager: AuthManager,
    private val tokenStorage: TokenStorage,
    private val animeRepository: AnimeRepository,
    private val episodeRepository: EpisodeRepository,
    private val uiPreferences: UiPreferences,
    private val playerPreferences: PlayerPreferences,
    private val audioPreferences: AudioPreferences,
    private val isAllowed: (String) -> Boolean = { true },
) {
    private val mutex = Mutex()

    suspend fun sync(force: Boolean = false): Result<SyncResult> = mutex.withLock {
        var checkedToken: String? = null
        runCatching {
            if (!syncPreferences.isSyncEnabled().get()) {
                return@runCatching SyncResult.Disabled
            }

            if (authManager.isGuest()) {
                return@runCatching SyncResult.GuestSkipped
            }

            val tokens = tokenStorage.getTokens()
            if (tokens == null || tokens.accessToken.startsWith("firebase_")) {
                return@runCatching SyncResult.GuestSkipped
            }
            if (!isAllowed(tokens.accessToken)) return@runCatching SyncResult.GuestSkipped

            val accessToken = if (tokens.isExpired()) {
                authManager.refreshToken().getOrThrow().accessToken
            } else {
                tokens.accessToken
            }
            checkedToken = accessToken
            check(isAllowed(accessToken)) { "Local profile changed." }

            syncPreferences.lastSyncStatus().set("SYNCING")

            val syncStartedAt = System.currentTimeMillis()
            val deviceId = syncPreferences.getOrCreateDeviceId()
            val lastTimestamp = if (force) 0L else syncPreferences.lastSyncTimestamp().get()
            val lastVersion = if (force) 0L else syncPreferences.lastSyncVersion().get()

            // 1. Collect local modifications
            val libraryAnime = animeRepository.getLibraryAnime()
            val libraryUpdates = mutableListOf<AnimeLibrarySyncItem>()
            val progressUpdates = mutableListOf<WatchProgressSyncItem>()

            for (libItem in libraryAnime) {
                val anime = libItem.anime
                val modified = SyncTimestamp.modifiedSince(anime.lastModifiedAt, lastTimestamp) || SyncTimestamp.modifiedSince(anime.favoriteModifiedAt ?: 0L, lastTimestamp) || force
                if (modified) {
                    libraryUpdates.add(
                        AnimeLibrarySyncItem(
                            animeKey = anime.url,
                            status = mapStatusToString(anime.status),
                            isFavorite = anime.favorite,
                            clientVersion = anime.version,
                            clientUpdatedAt = Instant.ofEpochMilli(SyncTimestamp.epochMillis(anime.lastModifiedAt)).toString(),
                        ),
                    )
                }

                // Check episode progress
                val episodes = episodeRepository.getEpisodeByAnimeId(anime.id)
                for (ep in episodes) {
                    val epModified = SyncTimestamp.modifiedSince(ep.lastModifiedAt, lastTimestamp) || ep.seen || ep.lastSecondSeen > 0 || force
                    if (epModified) {
                        progressUpdates.add(
                            WatchProgressSyncItem(
                                animeKey = anime.url,
                                episodeKey = ep.url,
                                progressSeconds = ep.lastSecondSeen.toDouble(),
                                durationSeconds = ep.totalSeconds.toDouble().takeIf { it > 0 },
                                completed = ep.seen,
                                clientVersion = ep.version,
                                lastWatchedAt = Instant.ofEpochMilli(SyncTimestamp.epochMillis(ep.lastModifiedAt)).toString(),
                            ),
                        )
                    }
                }
            }

            // Collect user preferences
            val prefUpdate = UserPreferencesSyncItem(
                theme = mapThemeToString(uiPreferences.themeMode().get()),
                preferredAudio = mapAudioToString(audioPreferences.preferredAudioLanguages().get()),
                autoplay = playerPreferences.autoplayEnabled().get(),
                clientVersion = 1L,
            )

            // 2. Push local updates if any exist
            var uploadedCount = 0
            if (libraryUpdates.isNotEmpty() || progressUpdates.isNotEmpty() || force) {
                val pushReq = SyncPushRequest(
                    deviceId = deviceId,
                    syncId = UUID.randomUUID().toString(),
                    clientTimestamp = Instant.now().toString(),
                    libraryUpdates = libraryUpdates,
                    progressUpdates = progressUpdates,
                    preferenceUpdates = prefUpdate,
                )
                check(isAllowed(accessToken)) { "Local profile changed." }
                val pushRes = syncClient.push(pushReq, accessToken).getOrThrow()
                uploadedCount = pushRes.acceptedLibraryCount + pushRes.acceptedProgressCount
            }

            // 3. Pull remote updates since lastVersion
            check(isAllowed(accessToken)) { "Local profile changed." }
            val pullRes = syncClient.pull(deviceId, sinceVersion = lastVersion, accessToken = accessToken).getOrThrow()
            check(isAllowed(accessToken)) { "Local profile changed." }
            var downloadedCount = 0

            // Apply remote library updates
            for (item in pullRes.libraryChanges) {
                // Find anime by url
                for (libItem in libraryAnime) {
                    if (libItem.anime.url == item.animeKey) {
                        check(isAllowed(accessToken)) { "Local profile changed." }
                        animeRepository.updateAnime(
                            AnimeUpdate(
                                id = libItem.anime.id,
                                favorite = item.isFavorite,
                                status = mapStringToStatus(item.status),
                                version = item.clientVersion,
                                fromSync = true,
                            ),
                        )
                        downloadedCount++
                        break
                    }
                }
            }

            // Apply remote watch progress updates
            for (prog in pullRes.progressChanges) {
                for (libItem in libraryAnime) {
                    if (libItem.anime.url == prog.animeKey) {
                        val ep = episodeRepository.getEpisodeByUrlAndAnimeId(prog.episodeKey, libItem.anime.id)
                        if (ep != null) {
                            check(isAllowed(accessToken)) { "Local profile changed." }
                            episodeRepository.updateEpisode(
                                EpisodeUpdate(
                                    id = ep.id,
                                    seen = prog.completed,
                                    lastSecondSeen = prog.progressSeconds.toLong(),
                                    totalSeconds = prog.durationSeconds?.toLong() ?: ep.totalSeconds,
                                    version = prog.clientVersion,
                                    fromSync = true,
                                ),
                            )
                            downloadedCount++
                        }
                        break
                    }
                }
            }

            // Apply remote preferences
            check(isAllowed(accessToken)) { "Local profile changed." }
            pullRes.preferenceChanges?.let { pref ->
                pref.theme?.let { uiPreferences.themeMode().set(mapStringToTheme(it)) }
                pref.autoplay?.let { playerPreferences.autoplayEnabled().set(it) }
            }

            // Commit sync markers
            check(isAllowed(accessToken)) { "Local profile changed." }
            syncPreferences.lastSyncVersion().set(pullRes.serverVersion)
            syncPreferences.lastSyncTimestamp().set(syncStartedAt)
            syncPreferences.lastSyncStatus().set("SUCCESS")
            syncPreferences.lastSyncError().set("")

            SyncResult.Success(uploadedCount, downloadedCount, pullRes.serverVersion)
        }.onFailure { e ->
            logcat(LogPriority.ERROR, e) { "Synchronization failed: ${e.message}" }
            if (checkedToken?.let(isAllowed) != false) {
                syncPreferences.lastSyncStatus().set("ERROR")
                syncPreferences.lastSyncError().set(e.message.orEmpty())
            }
        }
    }

    private fun mapStatusToString(status: Long): String = when (status) {
        SAnime.COMPLETED.toLong() -> "completed"
        SAnime.ONGOING.toLong() -> "watching"
        SAnime.ON_HIATUS.toLong() -> "paused"
        SAnime.CANCELLED.toLong() -> "dropped"
        else -> "planned"
    }

    private fun mapStringToStatus(status: String): Long = when (status.lowercase()) {
        "completed" -> SAnime.COMPLETED.toLong()
        "watching" -> SAnime.ONGOING.toLong()
        "paused" -> SAnime.ON_HIATUS.toLong()
        "dropped" -> SAnime.CANCELLED.toLong()
        else -> SAnime.LICENSED.toLong()
    }

    private fun mapThemeToString(theme: ThemeMode): String = when (theme) {
        ThemeMode.LIGHT -> "light"
        ThemeMode.DARK -> "dark"
        ThemeMode.SYSTEM -> "system"
    }

    private fun mapStringToTheme(theme: String): ThemeMode = when (theme.lowercase()) {
        "light" -> ThemeMode.LIGHT
        "dark" -> ThemeMode.DARK
        else -> ThemeMode.SYSTEM
    }

    private fun mapAudioToString(audio: String): String = when {
        audio.contains("dub", ignoreCase = true) -> "dub"
        audio.contains("sub", ignoreCase = true) || audio.contains("ja", ignoreCase = true) -> "sub"
        else -> "both"
    }
}
