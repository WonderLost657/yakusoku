package eu.kanade.presentation.more.settings.screen

import eu.kanade.domain.track.model.AutoTrackState
import eu.kanade.tachiyomi.data.track.TrackerManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SettingsTrackingScreenTest {

    private val repoRoot: File
        get() = generateSequence(File(System.getProperty("user.dir"))) { it.parentFile }
            .first { File(it, "app/src/main/AndroidManifest.xml").exists() }

    @Test
    fun `settingsTrackingScreen contains no legacy aniyomi urls or internal theme names`() {
        val source = File(
            repoRoot,
            "app/src/main/java/eu/kanade/presentation/more/settings/screen/SettingsTrackingScreen.kt",
        ).readText()

        assertFalse("SettingsTrackingScreen must not reference aniyomi.org", source.contains("aniyomi.org"))
        assertFalse("SettingsTrackingScreen must not expose Cinematic Noir copy", source.contains("Cinematic Noir"))
    }

    @Test
    fun `trackerMediaCapabilityLabel formats anime and manga support`() {
        assertEquals("Anime & Manga", trackerMediaCapabilityLabel(supportsAnime = true, supportsManga = true))
        assertEquals("Manga only", trackerMediaCapabilityLabel(supportsAnime = false, supportsManga = true))
        assertEquals("Anime only", trackerMediaCapabilityLabel(supportsAnime = true, supportsManga = false))
        assertEquals("Tracking service", trackerMediaCapabilityLabel(supportsAnime = false, supportsManga = false))
    }

    @Test
    fun `buildActiveTrackerStatus reports connected counts and active state`() {
        val emptyStatus = buildActiveTrackerStatus(
            connectedCount = 0,
            activeTrackerId = TrackerManager.TRACKER_ID_NOT_CONFIGURED,
            activeTrackerName = null,
        )
        assertEquals("No accounts linked", emptyStatus.connectedPillText)
        assertEquals("Active tracking paused", emptyStatus.activeStatusLine)
        assertFalse(emptyStatus.hasActiveTracker)

        val pausedWithAccounts = buildActiveTrackerStatus(
            connectedCount = 2,
            activeTrackerId = TrackerManager.TRACKER_ID_DISABLED,
            activeTrackerName = null,
        )
        assertEquals("2 connected", pausedWithAccounts.connectedPillText)
        assertEquals("Active tracking paused", pausedWithAccounts.activeStatusLine)
        assertFalse(pausedWithAccounts.hasActiveTracker)

        val activeStatus = buildActiveTrackerStatus(
            connectedCount = 3,
            activeTrackerId = TrackerManager.ANILIST,
            activeTrackerName = "AniList",
        )
        assertEquals("3 connected", activeStatus.connectedPillText)
        assertEquals("Active tracker: AniList", activeStatus.activeStatusLine)
        assertTrue(activeStatus.hasActiveTracker)
    }

    @Test
    fun `autoTrackStateLabel maps all states to concise labels`() {
        assertEquals("Always", autoTrackStateLabel(AutoTrackState.ALWAYS))
        assertEquals("Ask", autoTrackStateLabel(AutoTrackState.ASK))
        assertEquals("Never", autoTrackStateLabel(AutoTrackState.NEVER))
    }

    @Test
    fun `formatTrackerTasteSyncSummary formats empty unsynced and recency states`() {
        val now = 1_700_000_000_000L

        assertEquals(
            "Connect a tracker to sync taste",
            formatTrackerTasteSyncSummary(
                animeCount = 142,
                mangaCount = 68,
                lastSyncedUtcMs = now,
                nowUtcMs = now,
                connectedCount = 0,
            ),
        )

        assertEquals(
            "Not synced yet",
            formatTrackerTasteSyncSummary(
                animeCount = 0,
                mangaCount = 0,
                lastSyncedUtcMs = 0L,
                nowUtcMs = now,
                connectedCount = 1,
            ),
        )

        assertEquals(
            "142 anime · 68 manga · Synced just now",
            formatTrackerTasteSyncSummary(
                animeCount = 142,
                mangaCount = 68,
                lastSyncedUtcMs = now - 30_000L,
                nowUtcMs = now,
                connectedCount = 2,
            ),
        )

        assertEquals(
            "12 anime · 5 manga · Synced 15m ago",
            formatTrackerTasteSyncSummary(
                animeCount = 12,
                mangaCount = 5,
                lastSyncedUtcMs = now - 15L * 60_000L,
                nowUtcMs = now,
                connectedCount = 1,
            ),
        )

        assertEquals(
            "142 anime · 68 manga · Synced 2h ago",
            formatTrackerTasteSyncSummary(
                animeCount = 142,
                mangaCount = 68,
                lastSyncedUtcMs = now - 2L * 3_600_000L,
                nowUtcMs = now,
                connectedCount = 2,
            ),
        )

        assertEquals(
            "10 anime · 20 manga · Synced 3d ago",
            formatTrackerTasteSyncSummary(
                animeCount = 10,
                mangaCount = 20,
                lastSyncedUtcMs = now - 3L * 86_400_000L,
                nowUtcMs = now,
                connectedCount = 1,
            ),
        )

        assertEquals(
            "5 anime · 1 manga · Synced just now",
            formatTrackerTasteSyncSummary(
                animeCount = 5,
                mangaCount = 1,
                lastSyncedUtcMs = now + 10_000L,
                nowUtcMs = now,
                connectedCount = 1,
            ),
        )
    }

    @Test
    fun `ytieBehaviouralDataControls contains no legacy aniyomi urls or internal theme names`() {
        val source = File(
            repoRoot,
            "app/src/main/java/eu/kanade/presentation/more/settings/screen/data/YtieBehaviouralDataControls.kt",
        ).readText()

        assertFalse("YtieBehaviouralDataControls must not reference aniyomi.org", source.contains("aniyomi.org"))
        assertFalse(
            "YtieBehaviouralDataControls must not expose Cinematic Noir copy",
            source.contains("Cinematic Noir"),
        )
    }
}
