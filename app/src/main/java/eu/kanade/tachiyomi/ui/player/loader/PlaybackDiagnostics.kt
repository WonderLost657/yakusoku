package eu.kanade.tachiyomi.ui.player.loader

import eu.kanade.tachiyomi.network.HttpException
import logcat.LogPriority
import logcat.logcat
import java.io.IOException

internal fun logPlaybackResolution(stage: String, sourceId: Long?, failure: Throwable? = null) {
    val outcome = when (failure) {
        null -> "no_stream"
        is HttpException -> "http_${failure.code}"
        is IOException -> "network_error"
        is LinkageError -> "incompatible_extension"
        else -> "extension_exception"
    }
    // Extension errors can embed signed URLs, cookies, or response bodies.
    logcat("PlaybackResolution", LogPriority.WARN) { "stage=$stage sourceId=$sourceId outcome=$outcome" }
}
