package eu.kanade.tachiyomi.data.reading

import eu.kanade.domain.base.BasePreferences
import eu.kanade.tachiyomi.data.profile.LocalProfileStore
import eu.kanade.tachiyomi.data.tasterank.TasteRankRecommendationCache
import eu.kanade.tachiyomi.data.ytie.YtiePreferences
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
import tachiyomi.domain.behavioursense.model.readingKey
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.tastefusion.model.TasteFusionProfile
import tachiyomi.domain.tastefusion.repository.TasteFusionRepository
import tachiyomi.domain.tastefusion.service.MediaTaste
import tachiyomi.domain.tastefusion.service.TasteScope
import tachiyomi.domain.tastefusion.service.readingProfile
import tachiyomi.domain.tastefusion.service.withTransfer
import tachiyomi.domain.behavioursense.model.ReadingKind
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicLong

class ReadingStore(
    internal val db: AnimeDatabaseHandler,
    private val owner: LocalProfileStore,
    val prefs: YtiePreferences,
    private val base: BasePreferences,
    private val cache: TasteRankRecommendationCache,
    private val anime: TasteFusionRepository,
    private val incognito: eu.kanade.domain.source.manga.interactor.GetMangaIncognitoState,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private val epoch = AtomicLong()
    val revision = MutableStateFlow(0L)
    fun animeProfiles() = anime.subscribeProfile()

    fun active() = owner.isCurrent() && prefs.reading().get() && !base.incognitoMode().get()

    private fun changed(affectsAnime: Boolean = prefs.transfer().get()) {
        if (affectsAnime) {
            cache.invalidateAll()
            cache.transferChanges.tryEmit(Unit)
        }
        revision.update { it + 1 }
    }

    fun recordWork(manga: Manga, kind: ReadingKind, visit: String = java.util.UUID.randomUUID().toString()) {
        val time = System.currentTimeMillis()
        record { ReadingObservation(manga.readingKey(), manga.source, visit, kind, time) }
    }

    fun record(build: () -> ReadingObservation) {
        val ticket = epoch.get()
        if (!active()) return
        scope.launch {
            runCatching {
                mutex.withLock {
                    if (ticket != epoch.get() || !active()) return@launch
                    val event = build()
                    if (incognito.await(event.source)) return@launch
                    db.await {
                        ytie_readingQueries.recordReading(event.key, event.time, event.work, Json.encodeToString(event))
                    }
                    if (event.kind == ReadingKind.ENGAGED) changed()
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

    suspend fun export(): String = Json.encodeToString(
        ReadingExport(events(-1), choices()),
    )

    suspend fun events(limit: Long = 2048L): List<ReadingObservation> = withContext(Dispatchers.IO) {
        check(owner.isCurrent())
        val days = prefs.rawEventRetentionDays().get()
        val cutoff = if (days > 0) System.currentTimeMillis() - days * 86_400_000L else 0L
        db.awaitList { ytie_readingQueries.readRecent(limit) }
            .map { Json.decodeFromString<ReadingObservation>(it) }.filter { it.time >= cutoff }
    }

    suspend fun choices() = db.awaitList {
        check(owner.isCurrent())
        ytie_readingQueries.choices()
    }.groupBy { TasteScope.valueOf(it.scope) }.mapValues { (_, rows) -> rows.associate { it.feature to it.choice } }

    suspend fun choose(target: TasteScope, id: String, value: String?) {
        check(owner.isCurrent() && target != TasteScope.ANIME)
        db.await {
            if (value == null) ytie_readingQueries.forgetChoice(target.name, id)
            else ytie_readingQueries.choose(target.name, id, value)
        }
        changed()
    }

    fun setRecording(enabled: Boolean) {
        epoch.incrementAndGet()
        prefs.reading().set(enabled)
        changed()
    }

    fun setTransfer(enabled: Boolean) {
        prefs.transfer().set(enabled)
        changed(affectsAnime = true)
    }

    suspend fun project(animeTarget: TasteFusionProfile? = null): MediaTaste = withContext(Dispatchers.Default) {
        val choices = choices()
        val now = System.currentTimeMillis()
        val reading = readingProfile(
            events(), choices[TasteScope.MANGA].orEmpty(), choices[TasteScope.MANGA_REJECTION].orEmpty(), now,
        )
        if (!prefs.transfer().get()) return@withContext MediaTaste(animeTarget ?: reading)
        val common = choices[TasteScope.SHARED].orEmpty()
        if (animeTarget != null) return@withContext animeTarget.withTransfer(reading, common)
        val explicit = anime.getExplicitPreferences()
        val inferred = if (prefs.enabled().get() && anime.getProcessingState() != null) anime.getProfile() else null
        val explicitOnly = tachiyomi.domain.tastefusion.service.TasteFusionEngine().buildProfile(
            tachiyomi.domain.tastefusion.service.TasteFusionInput(
                tachiyomi.domain.behavioursense.service.BehaviourSenseEngine().let {
                    it.assembleLedger(emptyList(), emptyList(), it.computeBaseline(emptyList(), now), now)
                },
                explicit, nowUtcMs = now,
            ),
        )
        val valid = inferred?.featurePreferences.orEmpty().filterValues { it.explicitPolarity == null }
        reading.withTransfer(explicitOnly.copy(featurePreferences = valid + explicitOnly.featurePreferences), common)
    }
}

@kotlinx.serialization.Serializable
private data class ReadingExport(
    val observations: List<ReadingObservation>,
    val choices: Map<TasteScope, Map<String, String>>,
)
