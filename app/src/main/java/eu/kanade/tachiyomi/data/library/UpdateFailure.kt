package eu.kanade.tachiyomi.data.library

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

// A stopped transport can report an IOException instead of cancellation.
internal suspend fun Throwable.checkUpdateCancellation() {
    currentCoroutineContext().ensureActive()
    if (this is CancellationException) throw this
}
