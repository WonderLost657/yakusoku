package eu.kanade.tachiyomi.ui.player.loader

import eu.kanade.tachiyomi.data.playback.PlaybackException
import eu.kanade.tachiyomi.network.HttpException
import kotlinx.serialization.SerializationException
import logcat.LogPriority
import logcat.logcat
import java.io.IOException

internal fun logPlaybackResolution(stage: String, sourceId: Long?, outcome: String = "no_stream") {
    logcat("PlaybackResolution", LogPriority.WARN) { "stage=$stage sourceId=$sourceId outcome=$outcome" }
}

internal fun extensionPlaybackFailure(stage: String, sourceId: Long?, failure: Throwable): PlaybackException {
    val (outcome, message) = when (failure) {
        is SerializationException ->
            "unexpected_response_schema" to
                "The playback extension received an unexpected response format."
        is HttpException -> "http_${failure.code}" to "The playback provider returned HTTP ${failure.code}."
        is IOException -> "network_error" to "The playback extension could not reach the provider."
        is LinkageError -> "incompatible_extension" to "The playback extension is incompatible with this app version."
        else -> "extension_exception" to "The playback extension failed while loading video."
    }
    // Extension errors can embed signed URLs, cookies, or response bodies.
    logPlaybackResolution(stage, sourceId, outcome)
    return PlaybackException(message)
}
