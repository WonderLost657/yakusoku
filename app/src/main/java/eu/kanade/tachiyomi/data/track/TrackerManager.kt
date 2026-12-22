package eu.kanade.tachiyomi.data.track

import android.content.Context
import eu.kanade.domain.track.service.TrackPreferences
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
import kotlinx.coroutines.flow.combine
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

class TrackerManager(context: Context, private val trackPreferences: TrackPreferences = Injekt.get()) {

    companion object {
        const val ANILIST = 2L
        const val KITSU = 3L
        const val KAVITA = 8L
        const val SIMKL = 101L
        const val JELLYFIN = 102L

        const val TRACKER_ID_DISABLED = 0L
        const val TRACKER_ID_NOT_CONFIGURED = -1L
    }

    val myAnimeList = MyAnimeList(1L)
    val aniList = Anilist(ANILIST)
    val kitsu = Kitsu(KITSU)
    val shikimori = Shikimori(4L)
    val bangumi = Bangumi(5L)
    val komga = Komga(6L)
    val mangaUpdates = MangaUpdates(7L)
    val kavita = Kavita(KAVITA)
    val suwayomi = Suwayomi(9L)
    val simkl = Simkl(SIMKL)
    val jellyfin = Jellyfin(JELLYFIN)

    val trackers = listOf(
        myAnimeList, aniList, kitsu, shikimori, bangumi,
        komga, mangaUpdates, kavita, suwayomi, simkl, jellyfin,
    )

    fun activeTracker(): Tracker? {
        val id = trackPreferences.activeTrackerId().get()
        if (id == TRACKER_ID_DISABLED) return null
        if (id != TRACKER_ID_NOT_CONFIGURED) return get(id)
        // Fallback for legacy users
        return loggedInTrackers().firstOrNull()
    }

    fun activeTrackerFlow() = combine(trackPreferences.activeTrackerId().changes(), loggedInTrackersFlow()) {
            id,
            loggedIn,
        ->
        if (id == TRACKER_ID_DISABLED) {
            null
        } else if (id != TRACKER_ID_NOT_CONFIGURED) {
            get(id)
        } else {
            loggedIn.firstOrNull()
        }
    }

    fun loggedInTrackers() = trackers.filter { it.isLoggedIn }

    fun loggedInTrackersFlow() = combine(trackers.map { it.isLoggedInFlow }) {
        it.mapIndexedNotNull { index, isLoggedIn ->
            if (isLoggedIn) trackers[index] else null
        }
    }

    fun get(id: Long) = trackers.find { it.id == id }

    fun getAll(ids: Set<Long>) = trackers.filter { it.id in ids }
}
