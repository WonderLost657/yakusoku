package eu.kanade.tachiyomi.data.track

import androidx.annotation.CallSuper
import eu.kanade.domain.track.service.TrackPreferences
import eu.kanade.tachiyomi.data.ytie.tracker.TrackerTasteSyncService
import eu.kanade.tachiyomi.network.NetworkHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import logcat.LogPriority
import okhttp3.OkHttpClient
import tachiyomi.core.common.util.system.logcat
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import uy.kohesive.injekt.injectLazy

abstract class BaseTracker(
    override val id: Long,
    override val name: String,
) : Tracker {

    val trackPreferences: TrackPreferences by injectLazy()
    val networkService: NetworkHelper by injectLazy()

    override val client: OkHttpClient
        get() = networkService.client

    // Application and remote support for reading dates
    override val supportsReadingDates: Boolean = false

    override val supportsPrivateTracking: Boolean = false

    @CallSuper
    override fun logout() {
        trackPreferences.setCredentials(this, "", "")
        scheduleTrackerTasteRemoval()
    }

    override val isLoggedIn: Boolean
        get() = getUsername().isNotEmpty() &&
            getPassword().isNotEmpty()

    override val isLoggedInFlow: Flow<Boolean> by lazy {
        combine(
            trackPreferences.trackUsername(this).changes(),
            trackPreferences.trackPassword(this).changes(),
        ) { username, password ->
            username.isNotEmpty() && password.isNotEmpty()
        }
    }

    override fun getUsername() = trackPreferences.trackUsername(this).get()

    override fun getPassword() = trackPreferences.trackPassword(this).get()

    override fun saveCredentials(username: String, password: String) {
        trackPreferences.setCredentials(this, username, password)
        if (username.isNotEmpty() && password.isNotEmpty()) {
            scheduleTrackerTasteSync()
        }
    }

    private fun scheduleTrackerTasteSync() {
        val service = runCatching { Injekt.get<TrackerTasteSyncService>() }.getOrNull() ?: return
        trackerTasteScope.launch {
            runCatching { service.syncConnectedTrackers(force = true) }
                .onFailure {
                    logcat(LogPriority.WARN, it) { "Failed to sync tracker taste after login for $name" }
                }
        }
    }

    private fun scheduleTrackerTasteRemoval() {
        val service = runCatching { Injekt.get<TrackerTasteSyncService>() }.getOrNull() ?: return
        trackerTasteScope.launch {
            runCatching { service.removeTrackerAndRefresh(id) }
                .onFailure {
                    logcat(LogPriority.WARN, it) { "Failed to purge tracker taste after logout for $name" }
                }
        }
    }

    private companion object {
        val trackerTasteScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
