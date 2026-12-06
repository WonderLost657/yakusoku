package eu.kanade.tachiyomi.ui.player

import android.widget.Toast
import eu.kanade.tachiyomi.util.system.toast
import `is`.xyz.mpv.MPVLib
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat

class PlayerObserver(val activity: PlayerActivity) :
    MPVLib.EventObserver,
    MPVLib.LogObserver {

    override fun eventProperty(property: String) {
        activity.runOnUiThread { activity.onObserverEvent(property) }
    }

    override fun eventProperty(property: String, value: Long) {
        activity.runOnUiThread { activity.onObserverEvent(property, value) }
    }

    override fun eventProperty(property: String, value: Boolean) {
        activity.runOnUiThread { activity.onObserverEvent(property, value) }
    }

    override fun eventProperty(property: String, value: String) {
        activity.runOnUiThread { activity.onObserverEvent(property, value) }
    }

    override fun eventProperty(property: String, value: Double) {
        activity.runOnUiThread { activity.onObserverEvent(property, value) }
    }

    override fun event(eventId: Int) {
        activity.runOnUiThread { activity.event(eventId) }
    }

    override fun efEvent(err: String?) {
        val status = httpError
        httpError = null
        val errorMessage = if (status == null) "Playback failed" else "Playback failed (HTTP $status)"
        logcat(LogPriority.ERROR) { "stage=mpv_end_file outcome=${if (status == null) "player_error" else "http_$status"}" }
        activity.runOnUiThread {
            activity.onPlaybackError(status)
            activity.toast(errorMessage, Toast.LENGTH_LONG)
        }
    }

    private var httpError: String? = null
    private val httpStatus = Regex("""HTTP error (\d{3})\b""", RegexOption.IGNORE_CASE)

    override fun logMessage(prefix: String, level: Int, text: String) {
        httpStatus.find(text)?.let { httpError = it.groupValues[1] }
        if (level == MPVLib.mpvLogLevel.MPV_LOG_LEVEL_ERROR || level == MPVLib.mpvLogLevel.MPV_LOG_LEVEL_FATAL) {
            // MPV may include stream URLs and headers in its log messages.
            logcat.logcat("mpv", LogPriority.ERROR) { "stage=mpv_log outcome=${httpError?.let { "http_$it" } ?: "player_error"}" }
        }
    }
}
