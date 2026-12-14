package eu.kanade.tachiyomi.data.ytie

import eu.kanade.domain.base.BasePreferences
import eu.kanade.tachiyomi.data.profile.LocalProfileStore
import eu.kanade.tachiyomi.data.tasterank.TasteRankRecommendationCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import tachiyomi.data.handlers.anime.AnimeDatabaseHandler
import tachiyomi.domain.behavioursense.model.ReadingObservation
import java.util.concurrent.atomic.AtomicLong

class ReadingStore(
    internal val db: AnimeDatabaseHandler,
    private val owner: LocalProfileStore,
    val prefs: YtiePreferences,
    private val base: BasePreferences,
    private val cache: TasteRankRecommendationCache,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private val epoch = AtomicLong()
    val revision = MutableStateFlow(0L)

    fun active() = owner.isCurrent() && prefs.reading().get() && !base.incognitoMode().get()

    fun changed() {
        cache.invalidateAll()
        revision.update { it + 1 }
    }

    fun record(build: () -> ReadingObservation) {
        val ticket = epoch.get()
        if (!active()) return
        scope.launch {
            runCatching {
                mutex.withLock {
                    if (ticket != epoch.get() || !active()) return@launch
                    val event = build()
                    db.await {
                        ytie_readingQueries.recordReading(event.key, event.time, event.work, Json.encodeToString(event))
                    }
                    changed()
                }
            }.onFailure { android.util.Log.w("YTIE", "Reading observation unavailable") }
        }
    }

    suspend fun delete(work: String? = null, reset: Boolean = false) {
        epoch.incrementAndGet()
        mutex.withLock {
            check(owner.isCurrent())
            db.await(inTransaction = true) {
                ytie_readingQueries.deleteReading(work)
                if (reset) ytie_readingQueries.resetChoices()
            }
            changed()
        }
    }
}
