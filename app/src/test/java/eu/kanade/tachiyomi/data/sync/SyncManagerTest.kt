package eu.kanade.tachiyomi.data.sync

import eu.kanade.domain.auth.model.AuthTokens
import eu.kanade.domain.auth.service.AuthManager
import eu.kanade.domain.auth.service.AuthPreferences
import eu.kanade.domain.sync.SyncPreferences
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.domain.ui.model.ThemeMode
import eu.kanade.tachiyomi.animesource.model.AnimeUpdateStrategy
import eu.kanade.tachiyomi.animesource.model.FetchType
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.data.auth.storage.InMemoryTokenStorage
import eu.kanade.tachiyomi.ui.player.settings.AudioPreferences
import eu.kanade.tachiyomi.ui.player.settings.PlayerPreferences
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.InMemoryPreferenceStore
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.anime.repository.AnimeRepository
import tachiyomi.domain.items.episode.model.Episode
import tachiyomi.domain.items.episode.repository.EpisodeRepository
import tachiyomi.domain.library.anime.LibraryAnime
import java.util.UUID

class SyncManagerTest {

    private lateinit var preferenceStore: InMemoryPreferenceStore
    private lateinit var syncPreferences: SyncPreferences
    private lateinit var authPreferences: AuthPreferences
    private lateinit var tokenStorage: InMemoryTokenStorage
    private lateinit var uiPreferences: UiPreferences
    private lateinit var playerPreferences: PlayerPreferences
    private lateinit var audioPreferences: AudioPreferences

    private lateinit var syncClient: SyncClient
    private lateinit var authManager: AuthManager
    private lateinit var animeRepository: AnimeRepository
    private lateinit var episodeRepository: EpisodeRepository
    private lateinit var syncManager: SyncManager

    @BeforeEach
    fun setup() {
        preferenceStore = InMemoryPreferenceStore()
        syncPreferences = SyncPreferences(preferenceStore)
        authPreferences = AuthPreferences(preferenceStore)
        tokenStorage = InMemoryTokenStorage()
        uiPreferences = UiPreferences(preferenceStore)
        playerPreferences = PlayerPreferences(preferenceStore)
        audioPreferences = AudioPreferences(preferenceStore)

        syncClient = mockk()
        authManager = mockk()
        animeRepository = mockk()
        episodeRepository = mockk()

        syncManager = SyncManager(
            syncClient = syncClient,
            syncPreferences = syncPreferences,
            authManager = authManager,
            tokenStorage = tokenStorage,
            animeRepository = animeRepository,
            episodeRepository = episodeRepository,
            uiPreferences = uiPreferences,
            playerPreferences = playerPreferences,
            audioPreferences = audioPreferences,
        )
    }

    private fun createTestAnime(
        id: Long = 1L,
        title: String = "Jujutsu Kaisen",
        url: String = "/watch/jujutsu-kaisen",
        favorite: Boolean = true,
        lastModifiedAt: Long = 1000L,
    ): Anime = Anime.create().copy(
        id = id,
        source = 100L,
        title = title,
        url = url,
        favorite = favorite,
        status = SAnime.ONGOING.toLong(),
        lastModifiedAt = lastModifiedAt,
        favoriteModifiedAt = lastModifiedAt,
    )

    @Test
    fun `sync in Guest mode returns GuestSkipped without network calls`() = runTest {
        every { authManager.isGuest() } returns true

        val result = syncManager.sync().getOrThrow()
        assertTrue(result is SyncResult.GuestSkipped)
        coVerify(exactly = 0) { syncClient.push(any(), any()) }
        coVerify(exactly = 0) { syncClient.pull(any(), any(), any(), any()) }
    }

    @Test
    fun `profile change prevents uploads and remote application`() = runTest {
        every { authManager.isGuest() } returns false
        tokenStorage.saveTokens(AuthTokens(accessToken = "test_token", expiresAt = System.currentTimeMillis() + 3600000L))
        var allowed = false
        val manager = SyncManager(syncClient, syncPreferences, authManager, tokenStorage, animeRepository, episodeRepository, uiPreferences, playerPreferences, audioPreferences, isAllowed = { allowed })
        uiPreferences.themeMode().set(ThemeMode.LIGHT)
        assertEquals(SyncResult.GuestSkipped, manager.sync().getOrThrow())
        coVerify(exactly = 0) { syncClient.pull(any(), any(), any(), any()) }
        allowed = true
        coEvery { animeRepository.getLibraryAnime() } returns emptyList()
        coEvery { syncClient.pull(any(), any(), any(), any()) } coAnswers {
            allowed = false
            Result.success(SyncPullResponse(serverVersion = 5, serverTimestamp = "2026-11-02T03:00:00Z", hasMore = false, libraryChanges = emptyList(), progressChanges = emptyList(), preferenceChanges = UserPreferencesSyncItem(theme = "dark")))
        }
        assertTrue(manager.sync().isFailure)
        assertEquals(0L, syncPreferences.lastSyncVersion().get())
        assertEquals(ThemeMode.LIGHT, uiPreferences.themeMode().get())
    }

    @Test
    fun `sync when disabled returns Disabled`() = runTest {
        syncPreferences.isSyncEnabled().set(false)

        val result = syncManager.sync().getOrThrow()
        assertTrue(result is SyncResult.Disabled)
        coVerify(exactly = 0) { syncClient.push(any(), any()) }
    }

    @Test
    fun `sync pushes local library modifications and applies remote changes`() = runTest {
        every { authManager.isGuest() } returns false
        tokenStorage.saveTokens(AuthTokens(accessToken = "test_token", refreshToken = "ref_token", expiresAt = System.currentTimeMillis() + 3600000L))

        val anime = createTestAnime(id = 1L, url = "/watch/jujutsu-kaisen", lastModifiedAt = 5000L)
        val libraryAnime = LibraryAnime(anime, 1, 0, 0, 0, 0, 0, 0, 0)
        coEvery { animeRepository.getLibraryAnime() } returns listOf(libraryAnime)
        coEvery { episodeRepository.getEpisodeByAnimeId(1L) } returns emptyList()

        val pushResponse = SyncPushResponse(
            syncId = UUID.randomUUID().toString(),
            serverVersion = 5L,
            serverTimestamp = "2026-11-02T03:00:00Z",
            acceptedLibraryCount = 1,
            acceptedProgressCount = 0,
            acceptedPreferences = true,
            conflicts = emptyList(),
        )
        coEvery { syncClient.push(any(), eq("test_token")) } returns Result.success(pushResponse)

        val pullResponse = SyncPullResponse(
            serverVersion = 5L,
            serverTimestamp = "2026-11-02T03:00:00Z",
            hasMore = false,
            libraryChanges = listOf(
                AnimeLibrarySyncItem(
                    animeKey = "/watch/jujutsu-kaisen",
                    status = "completed",
                    isFavorite = true,
                    clientVersion = 5L,
                ),
            ),
            progressChanges = emptyList(),
            preferenceChanges = UserPreferencesSyncItem(theme = "dark", autoplay = true),
        )
        coEvery { syncClient.pull(any(), eq(0L), eq("test_token"), any()) } returns Result.success(pullResponse)
        coEvery { animeRepository.updateAnime(any()) } returns true

        val result = syncManager.sync().getOrThrow()
        assertTrue(result is SyncResult.Success)
        val success = result as SyncResult.Success
        assertEquals(5L, success.serverVersion)
        assertEquals(1, success.uploadedCount)
        assertEquals(1, success.downloadedCount)

        assertEquals(5L, syncPreferences.lastSyncVersion().get())
        assertTrue(syncPreferences.lastSyncTimestamp().get() > 0L)
        assertEquals("SUCCESS", syncPreferences.lastSyncStatus().get())
        assertEquals(ThemeMode.DARK, uiPreferences.themeMode().get())
    }

    @Test
    fun `sync sets status to ERROR and records message on network exception`() = runTest {
        every { authManager.isGuest() } returns false
        tokenStorage.saveTokens(AuthTokens(accessToken = "test_token", refreshToken = "ref_token", expiresAt = System.currentTimeMillis() + 3600000L))

        coEvery { animeRepository.getLibraryAnime() } returns emptyList()
        coEvery { syncClient.pull(any(), any(), any(), any()) } returns Result.failure(SyncException("Connection refused"))

        val result = syncManager.sync()
        assertTrue(result.isFailure)
        assertEquals("ERROR", syncPreferences.lastSyncStatus().get())
        assertEquals("Connection refused", syncPreferences.lastSyncError().get())
    }

    @Test
    fun `SyncPreferences getOrCreateDeviceId generates stable UUID`() {
        val id1 = syncPreferences.getOrCreateDeviceId()
        assertTrue(id1.isNotBlank())
        val id2 = syncPreferences.getOrCreateDeviceId()
        assertEquals(id1, id2)
    }

    @Test
    fun `SyncPreferences clear wipes cursors and errors`() {
        syncPreferences.lastSyncVersion().set(10L)
        syncPreferences.lastSyncTimestamp().set(12345678L)
        syncPreferences.lastSyncStatus().set("SUCCESS")
        syncPreferences.lastSyncError().set("Some error")

        syncPreferences.clear()

        assertEquals(0L, syncPreferences.lastSyncVersion().get())
        assertEquals(0L, syncPreferences.lastSyncTimestamp().get())
        assertEquals("IDLE", syncPreferences.lastSyncStatus().get())
        assertEquals("", syncPreferences.lastSyncError().get())
    }
}
