package eu.kanade.tachiyomi.data.reading

import eu.kanade.domain.base.BasePreferences
import eu.kanade.domain.feedback.FeedbackRecord
import eu.kanade.domain.feedback.FeedbackRepository
import eu.kanade.domain.feedback.FeedbackTarget
import eu.kanade.domain.feedback.Reaction
import eu.kanade.domain.feedback.tasteWeights
import eu.kanade.tachiyomi.data.profile.LocalProfileStore
import eu.kanade.tachiyomi.data.tasterank.TasteRankRecommendationCache
import eu.kanade.tachiyomi.data.ytie.YtiePreferences
import eu.kanade.tachiyomi.data.ytie.tracker.TrackerTasteMapper
import eu.kanade.tachiyomi.data.ytie.tracker.TrackerTasteSnapshotStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import tachiyomi.data.handlers.anime.AnimeDatabaseHandler
import tachiyomi.domain.behavioursense.model.ReadingKind
import tachiyomi.domain.behavioursense.model.ReadingObservation
import tachiyomi.domain.behavioursense.model.readingKey
import tachiyomi.domain.contentsense.model.ContentLevel
import tachiyomi.domain.contentsense.model.ContentTaxonomyRegistry
import tachiyomi.domain.contentsense.service.SemanticFeatureExtractor
import tachiyomi.domain.contentsense.service.workFeatures
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.tastefusion.model.TasteFusionProfile
import tachiyomi.domain.tastefusion.repository.TasteFusionRepository
import tachiyomi.domain.tastefusion.service.MediaTaste
import tachiyomi.domain.tastefusion.service.TasteScope
import tachiyomi.domain.tastefusion.service.readingProfile
import tachiyomi.domain.tastefusion.service.withTransfer
import java.util.concurrent.atomic.AtomicLong

class ReadingStore(
    internal val db: AnimeDatabaseHandler,
    private val owner: LocalProfileStore,
    val prefs: YtiePreferences,
    private val base: BasePreferences,
    private val cache: TasteRankRecommendationCache,
    private val anime: TasteFusionRepository,
    private val incognito: eu.kanade.domain.source.manga.interactor.GetMangaIncognitoState,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val feedbackRepositoryProvider: () -> FeedbackRepository? = { null },
    private val trackerTasteSnapshotStore: TrackerTasteSnapshotStore? = null,
) {
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val mutex = Mutex()
    private val epoch = AtomicLong()
    val revision = MutableStateFlow(0L)

    @Volatile
    private var cachedUsageStats: Triple<Long, Int, List<tachiyomi.domain.ytie.model.SourceUsageStat>>? = null
    fun animeProfiles() = anime.subscribeProfile()

    fun hasCurrentOwner(): Boolean = owner.isCurrent()

    fun active() = owner.isCurrent() && prefs.reading().get() && !base.incognitoMode().get()

    fun onFeedbackChanged(target: FeedbackTarget) {
        if (!target.isManga || !active()) return
        changed()
    }

    fun invalidateTrackerTaste() {
        changed(affectsAnime = true)
    }

    private fun changed(affectsAnime: Boolean = prefs.transfer().get()) {
        cachedUsageStats = null
        if (affectsAnime) {
            cache.invalidateAll()
            cache.transferChanges.tryEmit(Unit)
        }
        revision.update { it + 1 }
    }

    fun recordWork(manga: Manga, kind: ReadingKind, visit: String = java.util.UUID.randomUUID().toString()) {
        val time = System.currentTimeMillis()
        record {
            ReadingObservation(
                work = manga.readingKey(),
                source = manga.source,
                session = visit,
                kind = kind,
                time = time,
                features = manga.workFeatures().map { it.featureId },
            )
        }
    }

    fun recordCatalogueWork(
        anilistId: Int,
        title: String,
        genres: List<String>,
        tags: List<String> = emptyList(),
        format: String? = null,
        kind: ReadingKind,
        visit: String = java.util.UUID.randomUUID().toString(),
    ) {
        if (anilistId <= 0 || !active()) return
        val time = System.currentTimeMillis()
        record {
            val extractor = SemanticFeatureExtractor()
            val rawFeatures = buildList {
                if (genres.isNotEmpty()) {
                    addAll(
                        extractor.extractFromStructuredGenres(
                            genres = genres,
                            sourceId = "anilist_manga_genres",
                            level = ContentLevel.MANGA,
                            refreshedAtUtcMs = time,
                        ),
                    )
                }
                if (tags.isNotEmpty()) {
                    addAll(
                        extractor.extractFromStructuredGenres(
                            genres = tags.take(12),
                            sourceId = "anilist_manga_tags",
                            level = ContentLevel.MANGA,
                            refreshedAtUtcMs = time,
                        ),
                    )
                }
                if (!format.isNullOrBlank()) {
                    addAll(
                        extractor.extractFromStructuredGenres(
                            genres = listOf(format),
                            sourceId = "anilist_manga_format",
                            level = ContentLevel.MANGA,
                            refreshedAtUtcMs = time,
                        ),
                    )
                }
            }
            val features = rawFeatures
                .filterNot { it.isSpoilerSensitive }
                .map { it.featureId }
                .distinct()
            ReadingObservation(
                work = "anilist_manga:$anilistId",
                source = 0L,
                session = visit,
                kind = kind,
                time = time,
                features = features,
            )
        }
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
                    if (event.kind == ReadingKind.ENGAGED || event.kind == ReadingKind.LIBRARY_ADD) changed()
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

    suspend fun events(limit: Long = 2048L): List<ReadingObservation> = withContext(ioDispatcher) {
        check(owner.isCurrent())
        val days = prefs.rawEventRetentionDays().get()
        val cutoff = if (days > 0) System.currentTimeMillis() - days * 86_400_000L else 0L
        db.awaitList { ytie_readingQueries.readRecent(limit) }
            .map { Json.decodeFromString<ReadingObservation>(it) }.filter { it.time >= cutoff }
    }

    /**
     * Counts distinct qualifying ENGAGED reading sessions per valid manga source within the
     * bounded recent observation window, respecting profile ownership, retention and deletion.
     */
    suspend fun successfulSourceUsageStats(): List<tachiyomi.domain.ytie.model.SourceUsageStat> {
        if (!owner.isCurrent()) return emptyList()
        val currentRevision = revision.value
        val retentionDays = prefs.rawEventRetentionDays().get()
        cachedUsageStats?.let { (rev, days, stats) ->
            if (rev == currentRevision && days == retentionDays) return stats
        }
        val stats = events(2048L)
            .asSequence()
            .filter {
                it.kind == ReadingKind.ENGAGED &&
                    it.source != 0L &&
                    it.source != -1L &&
                    it.work.startsWith("manga:") &&
                    (it.chapter ?: 0L) > 0L &&
                    it.session.isNotBlank() &&
                    it.context != "imported" &&
                    it.algorithm != "imported"
            }
            .groupBy { it.source }
            .map { (sourceId, group) ->
                val distinctSessions = group.distinctBy { it.session }
                tachiyomi.domain.ytie.model.SourceUsageStat(
                    sourceId = sourceId,
                    sessionCount = distinctSessions.size.toLong(),
                    lastLoadedUtcMs = group.maxOf { it.time },
                )
            }
            .sortedWith(
                compareByDescending<tachiyomi.domain.ytie.model.SourceUsageStat> { it.sessionCount }
                    .thenByDescending { it.lastLoadedUtcMs }
                    .thenBy { it.sourceId },
            )
        cachedUsageStats = Triple(currentRevision, retentionDays, stats)
        return stats
    }

    suspend fun choices() = db.awaitList {
        check(owner.isCurrent())
        ytie_readingQueries.choices()
    }.groupBy { TasteScope.valueOf(it.scope) }.mapValues { (_, rows) -> rows.associate { it.feature to it.choice } }

    suspend fun choose(target: TasteScope, id: String, value: String?) {
        check(owner.isCurrent() && target != TasteScope.ANIME)
        db.await {
            if (value == null) {
                ytie_readingQueries.forgetChoice(target.name, id)
            } else {
                ytie_readingQueries.choose(target.name, id, value)
            }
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
            events(),
            choices[TasteScope.MANGA].orEmpty(),
            choices[TasteScope.MANGA_REJECTION].orEmpty(),
            now,
        ).let { baseProfile ->
            if (!active()) {
                baseProfile
            } else {
                val trackerMangaEntries = if (prefs.useTrackerTaste().get()) {
                    withContext(ioDispatcher) { trackerTasteSnapshotStore?.load() }?.mangaEntries.orEmpty()
                } else {
                    emptyList()
                }
                val withTracker = if (trackerMangaEntries.isNotEmpty()) {
                    val trackerSignals = TrackerTasteMapper.extractExplicitSignals(
                        trackerMangaEntries,
                        TrackerTasteMapper::canonicalMangaKey,
                    )
                    val emptyLedger = tachiyomi.domain.behavioursense.service.BehaviourSenseEngine().let {
                        it.assembleLedger(emptyList(), emptyList(), it.computeBaseline(emptyList(), now), now)
                    }
                    val trackerProfile = tachiyomi.domain.tastefusion.service.TasteFusionEngine().buildProfile(
                        tachiyomi.domain.tastefusion.service.TasteFusionInput(
                            ledger = emptyLedger,
                            explicitPreferences = tachiyomi.domain.tastefusion.model.ExplicitTastePreferences(
                                favoriteAnimeKeys = trackerSignals.favoriteKeys,
                                explicitAnimeReactions = buildMap {
                                    trackerSignals.likes.forEach { put(it, "LIKE") }
                                    trackerSignals.dislikes.forEach { if (it !in this) put(it, "DISLIKE") }
                                },
                            ),
                            coldStartAnime = TrackerTasteMapper.toMangaColdStartRecords(trackerMangaEntries),
                            nowUtcMs = now,
                        ),
                    )
                    baseProfile.withTrackerTaste(trackerProfile)
                } else {
                    baseProfile
                }
                val mangaFeedback = feedbackRepositoryProvider()
                    ?.state
                    ?.value
                    ?.document
                    ?.records
                    ?.values
                    ?.filter { it.target.isManga && it.reaction != Reaction.NEUTRAL && it.target.isValid() }
                    .orEmpty()
                withTracker.withMangaFeedback(mangaFeedback)
            }
        }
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
                explicit,
                nowUtcMs = now,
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

internal fun TasteFusionProfile.withTrackerTaste(tracker: TasteFusionProfile): TasteFusionProfile {
    val direct = explicitPreferences
    val mergedFeatures = tracker.featurePreferences.filterKeys { id ->
        id !in featurePreferences &&
            id !in direct.rejectedInferredFeatures &&
            direct.polarityForFeature(id) == null
    } +
        featurePreferences

    val localFavorites = direct.favoriteAnimeKeys
    val localNotInterested = direct.notInterestedAnimeKeys
    val localReactions = direct.explicitAnimeReactions
    val favoriteKeys = localFavorites.toMutableSet()
    val reactions = localReactions.toMutableMap()

    tracker.explicitPreferences.favoriteAnimeKeys.forEach { key ->
        if (key !in localReactions && key !in localNotInterested) {
            favoriteKeys += key
        }
    }
    tracker.explicitPreferences.explicitAnimeReactions.forEach { (key, reaction) ->
        if (key !in localReactions && key !in localNotInterested) {
            if (reaction != "DISLIKE" || key !in localFavorites) {
                reactions[key] = reaction
            }
        }
    }

    return copy(
        featurePreferences = mergedFeatures,
        explicitPreferences = direct.copy(
            favoriteAnimeKeys = favoriteKeys,
            explicitAnimeReactions = reactions,
        ),
    )
}

internal fun TasteFusionProfile.withMangaFeedback(records: Collection<FeedbackRecord>): TasteFusionProfile {
    if (records.isEmpty()) return this
    val valid = records.filter { it.target.isManga && it.reaction != Reaction.NEUTRAL && it.target.isValid() }
    if (valid.isEmpty()) return this
    val direct = explicitPreferences
    val likedIds = mutableSetOf<String>()
    val dislikedIds = mutableSetOf<String>()
    val favoriteKeys = direct.favoriteAnimeKeys.toMutableSet()
    val notInterestedKeys = direct.notInterestedAnimeKeys.toMutableSet()
    val reactions = direct.explicitAnimeReactions.toMutableMap()

    valid.forEach { record ->
        val canonicalKey = record.target.anilistId?.takeIf { it > 0 }?.let { "anilist_manga:$it" } ?: return@forEach
        when (record.reaction) {
            Reaction.LIKE -> {
                favoriteKeys += canonicalKey
                notInterestedKeys -= canonicalKey
                reactions[canonicalKey] = "LIKE"
            }
            Reaction.DISLIKE -> {
                notInterestedKeys += canonicalKey
                favoriteKeys -= canonicalKey
                reactions[canonicalKey] = "DISLIKE"
            }
            Reaction.NEUTRAL -> Unit
        }
    }

    val netWeightsByFeature = mutableMapOf<String, Double>()
    valid.tasteWeights().values.forEach { weights ->
        weights.forEach { (label, weight) ->
            val featureId = ContentTaxonomyRegistry.resolveTag(label)?.id ?: return@forEach
            if (direct.polarityForFeature(featureId) != null) return@forEach
            netWeightsByFeature[featureId] = (netWeightsByFeature[featureId] ?: 0.0) + weight
        }
    }
    netWeightsByFeature.forEach { (featureId, weight) ->
        when {
            weight > 0.0 -> likedIds += featureId
            weight < 0.0 -> dislikedIds += featureId
        }
    }

    return copy(
        explicitPreferences = direct.copy(
            preferredFeatureIds = direct.preferredFeatureIds + likedIds,
            dislikedFeatureIds = direct.dislikedFeatureIds + dislikedIds,
            favoriteAnimeKeys = favoriteKeys,
            notInterestedAnimeKeys = notInterestedKeys,
            explicitAnimeReactions = reactions,
        ),
    )
}
