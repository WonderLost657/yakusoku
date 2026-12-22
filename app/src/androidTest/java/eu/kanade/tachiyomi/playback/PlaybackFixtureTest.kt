package eu.kanade.tachiyomi.playback

import android.graphics.Bitmap
import android.os.SystemClock
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.model.Hoster
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import eu.kanade.tachiyomi.data.playback.PlaybackManager
import eu.kanade.tachiyomi.data.playback.PlaybackPreferences
import eu.kanade.tachiyomi.ui.player.ExternalIntents
import eu.kanade.tachiyomi.ui.player.PlayerActivity
import eu.kanade.tachiyomi.ui.player.settings.PlayerPreferences
import `is`.xyz.mpv.MPVLib
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import mihon.domain.source.interactor.UpdateAnimeFromRemote
import okhttp3.Response
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.anime.repository.AnimeRepository
import tachiyomi.domain.items.episode.repository.EpisodeRepository
import tachiyomi.domain.source.anime.service.AnimeSourceManager
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.io.File
import java.util.concurrent.ConcurrentHashMap

@RunWith(AndroidJUnit4::class)
class PlaybackFixtureTest {
    @Test
    fun selectedExtensionPlaysStoredEpisodes() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val fixture = FixtureSource()
        val sourceManager = Injekt.get<AnimeSourceManager>()
        val sourcesField = sourceManager.javaClass.getDeclaredField("sourcesMapFlow").apply { isAccessible = true }

        @Suppress("UNCHECKED_CAST")
        val sources = sourcesField.get(sourceManager) as MutableStateFlow<ConcurrentHashMap<Long, AnimeSource>>

        // The source manager rebuilds its map whenever installed extensions emit, which
        // drops directly injected sources. Keep re-registering the fixture so it survives
        // those rebuilds for the lifetime of the test.
        val registrationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        registrationScope.launch {
            sourceManager.sources.collect { sources.value[fixture.id] = fixture }
        }
        sources.value[fixture.id] = fixture

        val playerPreferences = Injekt.get<PlayerPreferences>()
        val selectorWasEnabled = playerPreferences.showStreamSelector().get()
        val hideControlsWasEnabled = playerPreferences.hideControls().get()
        val prevTimeToDisappear = playerPreferences.playerTimeToDisappear().get()
        // The stream selector waits for a tap before any media is loaded, so disable it for
        // this test and let the player auto-select the fixture stream.
        playerPreferences.showStreamSelector().set(false)
        playerPreferences.hideControls().set(false)

        val playbackPreferences = Injekt.get<PlaybackPreferences>()
        val previousProvider = playbackPreferences.activePlaybackProvider().get()
        playbackPreferences.activePlaybackProvider().set(PlaybackManager.PROVIDER_DEFAULT)

        InstrumentationRegistry.getInstrumentation().uiAutomation
            .executeShellCommand("settings put secure immersive_mode_confirmations confirmed")
            .close()

        try {
            val repository = Injekt.get<AnimeRepository>()
            val anime = runBlocking {
                val entry = Anime.create().copy(
                    source = 6000199,
                    title = "Playback Fixture",
                    url = "/fixture-catalog",
                    initialized = true,
                )
                val id = checkNotNull(repository.insertAnime(entry))
                repository.getAnimeById(id)
            }
            val episodes = runBlocking {
                val baseline = InstrumentationRegistry.getArguments().getString("baseline") == "true"
                val providerEntry = anime.copy(
                    url = "/fixture-provider",
                    source = if (baseline) fixture.id else anime.source,
                )
                Injekt.get<UpdateAnimeFromRemote>().awaitEpisodesUpdate(
                    source = fixture,
                    anime = providerEntry,
                    fetchEpisodes = true,
                    manualFetch = true,
                ).getOrThrow()
                assertEquals(6000199L, repository.getAnimeById(anime.id).source)
                Injekt.get<EpisodeRepository>().getEpisodeByAnimeId(anime.id).sortedBy { it.episodeNumber }
            }
            assertEquals(2, episodes.size)
            ActivityScenario.launch<PlayerActivity>(
                PlayerActivity.newIntent(context, anime.id, episodes[0].id),
            ).use { player ->
                awaitPlayback(player, 1) {
                    sourceManager.get(fixture.id)?.let { "resolved=${it.javaClass.simpleName}" } ?: "source=missing"
                }
                capture("player-01-playing")

                // Reveal the transport controls and capture the redesigned timeline.
                val vmField = PlayerActivity::class.java.getDeclaredField("viewModel\$delegate").apply {
                    isAccessible =
                        true
                }
                playerPreferences.playerTimeToDisappear().set(15_000)
                var diag = ""
                var controlsShownAfter = false
                player.onActivity { activity ->
                    @Suppress("UNCHECKED_CAST")
                    val vm = (vmField.get(activity) as Lazy<eu.kanade.tachiyomi.ui.player.PlayerViewModel>).value
                    if (vm.controlsShown.value) vm.hideControls()
                    val decor = activity.window.decorView
                    diag = "before=${vm.controlsShown.value}, locked=${vm.areControlsLocked.value}, " +
                        "sheet=${vm.sheetShown.value}, panel=${vm.panelShown.value}, dialog=${vm.dialogShown.value}, " +
                        "focus=${activity.hasWindowFocus()}, decor=${decor.width}x${decor.height}"
                }
                SystemClock.sleep(300)
                tapCenter(player)
                val waitStart = SystemClock.elapsedRealtime()
                while (SystemClock.elapsedRealtime() - waitStart < 5_000) {
                    player.onActivity { activity ->
                        @Suppress("UNCHECKED_CAST")
                        val vm = (vmField.get(activity) as Lazy<eu.kanade.tachiyomi.ui.player.PlayerViewModel>).value
                        controlsShownAfter = vm.controlsShown.value
                    }
                    if (controlsShownAfter) break
                    SystemClock.sleep(150)
                }
                if (!controlsShownAfter) {
                    val focusOut = InstrumentationRegistry.getInstrumentation().uiAutomation
                        .executeShellCommand("dumpsys window")
                    val focusStr = android.os.ParcelFileDescriptor.AutoCloseInputStream(focusOut)
                        .bufferedReader().readLines()
                        .filter { "mCurrentFocus" in it || "mFocusedApp" in it }
                        .joinToString("; ")
                    assertTrue("Tap did not show controls ($diag, after=$controlsShownAfter, win=$focusStr)", false)
                }
                // Wait for Compose frame + fade-in animation on SwiftShader.
                val frameLatch = java.util.concurrent.CountDownLatch(1)
                player.onActivity { activity ->
                    activity.window.decorView.postOnAnimationDelayed({ frameLatch.countDown() }, 800)
                }
                frameLatch.await(5, java.util.concurrent.TimeUnit.SECONDS)
                SystemClock.sleep(500)
                capture("player-02-controls")
                player.onActivity { activity ->
                    @Suppress("UNCHECKED_CAST")
                    val vm = (vmField.get(activity) as Lazy<eu.kanade.tachiyomi.ui.player.PlayerViewModel>).value
                    assertTrue("Controls hid before capture!", vm.controlsShown.value)
                }

                player.onActivity { it.changeEpisode(episodes[1].id) }
                awaitPlayback(player, 2) {
                    sourceManager.get(fixture.id)?.let { "resolved=${it.javaClass.simpleName}" } ?: "source=missing"
                }
                capture("player-03-episode2")
            }
            val external = runBlocking { ExternalIntents.newIntent(context, anime.id, episodes[0].id, null) }
            assertEquals(fixture.stream(1), external?.dataString)
        } finally {
            playbackPreferences.activePlaybackProvider().set(previousProvider)
            playerPreferences.playerTimeToDisappear().set(prevTimeToDisappear)
            playerPreferences.hideControls().set(hideControlsWasEnabled)
            playerPreferences.showStreamSelector().set(selectorWasEnabled)
            registrationScope.cancel()
        }
    }

    private fun awaitPlayback(player: ActivityScenario<PlayerActivity>, episode: Int, debug: () -> String = { "" }) {
        val started = SystemClock.elapsedRealtime()
        while (SystemClock.elapsedRealtime() - started < 20_000 && player.state != Lifecycle.State.DESTROYED) {
            var playing = false
            player.onActivity {
                playing = MPVLib.getPropertyString("path")?.endsWith("?episode=$episode") == true &&
                    (MPVLib.getPropertyDouble("time-pos") ?: 0.0) > 0.5 &&
                    (MPVLib.getPropertyDouble("video-params/w") ?: 0.0) > 0.0
            }
            if (playing) return
            SystemClock.sleep(250)
        }
        assertTrue(
            "Episode $episode never played decoded frames (activity state: ${player.state}, ${debug()})",
            false,
        )
    }

    private fun capture(name: String) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val bitmap: Bitmap = instrumentation.uiAutomation.takeScreenshot() ?: return
        val root = instrumentation.targetContext.getExternalFilesDir(null) ?: return
        val dir = File(root, "yakusoku-player").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun tapCenter(player: ActivityScenario<PlayerActivity>) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        var x = 0
        var y = 0
        player.onActivity { activity ->
            val decor = activity.window.decorView
            val location = IntArray(2)
            decor.getLocationOnScreen(location)
            x = (location[0] + decor.width / 2f).toInt()
            y = (location[1] + decor.height / 2f).toInt()
        }
        val pfd = instrumentation.uiAutomation.executeShellCommand("input tap $x $y")
        android.os.ParcelFileDescriptor.AutoCloseInputStream(pfd).use { it.readBytes() }
    }

    private class FixtureSource : AnimeHttpSource() {
        override val name = "Authorized fixture"
        override val lang = "en"
        override val supportsLatest = false
        override val id = 6000200L
        override val baseUrl = "http://10.0.2.2:18765"

        fun stream(index: Int) = "$baseUrl/fixture.mp4?episode=$index"

        override suspend fun getEpisodeList(anime: SAnime) = (1..2).map { index ->
            SEpisode.create().apply {
                url = "/episode/$index"
                name = "Episode $index"
                episode_number = index.toFloat()
            }
        }

        override suspend fun getHosterList(episode: SEpisode) = listOf(
            Hoster(hosterUrl = stream(episode.episode_number.toInt()), hosterName = "Fixture"),
        )

        override suspend fun getVideoList(hoster: Hoster) = listOf(Video(hoster.hosterUrl, "Fixture MP4"))
        override fun popularAnimeParse(response: Response) = error("Unused")
        override fun latestUpdatesParse(response: Response) = error("Unused")
        override fun searchAnimeParse(response: Response) = error("Unused")
        override fun animeDetailsParse(response: Response) = error("Unused")
        override fun episodeListParse(response: Response) = error("Unused")
    }
}
