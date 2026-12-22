package eu.kanade.tachiyomi.data.profile

import eu.kanade.domain.feedback.FeedbackRepository
import eu.kanade.tachiyomi.BuildConfig
import eu.kanade.tachiyomi.animesource.model.AnimeUpdateStrategy
import eu.kanade.tachiyomi.animesource.model.FetchType
import eu.kanade.tachiyomi.data.ytie.YtiePreferences
import eu.kanade.tachiyomi.source.model.UpdateStrategy
import eu.kanade.tachiyomi.ui.player.PreferredAudioLanguage
import eu.kanade.tachiyomi.ui.player.settings.PlayerPreferences
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.data.AnimeUpdateStrategyColumnAdapter
import tachiyomi.data.FetchTypeColumnAdapter
import tachiyomi.data.MangaUpdateStrategyColumnAdapter
import tachiyomi.data.MemoColumnAdapter
import tachiyomi.data.handlers.anime.AnimeDatabaseHandler
import tachiyomi.data.handlers.manga.MangaDatabaseHandler
import java.time.Instant
import java.util.Date

data class ProfileImportSummary(
    val profileName: String,
    val animeCount: Int,
    val mangaCount: Int,
    val feedbackCount: Int,
    val preferencesCount: Int,
) {
    fun formatMessage(): String =
        "Restored $profileName: $animeCount anime, $mangaCount manga, taste profile & settings"
}

/**
 * Coordinates exporting and restoring encrypted portable profile `.txt` files.
 * Decryption always happens completely before any local database or preference mutation.
 */
class ProfileTransferManager(
    private val animeDb: AnimeDatabaseHandler,
    private val mangaDb: MangaDatabaseHandler,
    private val preferenceStore: PreferenceStore,
    private val profilePreferences: LocalProfilePreferences,
    private val feedbackRepository: FeedbackRepository,
    private val ytiePreferences: YtiePreferences,
    private val playerPreferences: PlayerPreferences,
    private val appVersion: String = BuildConfig.VERSION_NAME,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val onRestored: suspend () -> Unit = {},
) {
    private val memoJson = Json { ignoreUnknownKeys = true }

    fun inspectProfile(text: String): ProfileHeader = YakusokuProfileCodec.inspectHeader(text)

    suspend fun buildPayload(exportedAt: String = Instant.now().toString()): YakusokuProfilePayload =
        withContext(ioDispatcher) {
            val name = profilePreferences.effectiveProfileName()
            val (animeCats, animeItems) = exportAnimeLibrary()
            val (mangaCats, mangaItems) = exportMangaLibrary()
            val ytieState = exportYtieState()
            val feedbackDoc = feedbackRepository.state.value.document
            val safePrefs = exportPreferences(preferenceStore.getAll())
            val preferredAudio = playerPreferences.preferredAudioLanguage().get().name

            YakusokuProfilePayload(
                profileName = name,
                exportedAt = exportedAt,
                appVersion = appVersion,
                animeCategories = animeCats,
                anime = animeItems,
                mangaCategories = mangaCats,
                manga = mangaItems,
                feedbackDocument = feedbackDoc,
                ytie = ytieState,
                preferredAudioLanguage = preferredAudio,
                preferences = safePrefs,
            )
        }

    suspend fun exportProfile(passphrase: CharArray): String = withContext(ioDispatcher) {
        val exportedAt = Instant.now().toString()
        val payload = buildPayload(exportedAt)
        val encrypted = YakusokuProfileCodec.encrypt(
            payload = payload,
            passphrase = passphrase,
            exportedAt = exportedAt,
        )
        profilePreferences.recordExport(System.currentTimeMillis())
        encrypted
    }

    suspend fun importProfile(text: String, passphrase: CharArray): ProfileImportSummary =
        withContext(ioDispatcher) {
            // Verify passphrase, GCM tag, and AAD BEFORE touching any local data.
            val payload = YakusokuProfileCodec.decrypt(text, passphrase)

            restoreAnimeLibrary(payload.animeCategories, payload.anime)
            restoreMangaLibrary(payload.mangaCategories, payload.manga)
            feedbackRepository.replaceDocument(payload.feedbackDocument)
            restoreYtieState(payload.ytie)
            val restoredPrefsCount = restorePreferences(payload.preferences)
            runCatching { PreferredAudioLanguage.valueOf(payload.preferredAudioLanguage) }
                .onSuccess { playerPreferences.preferredAudioLanguage().set(it) }
            profilePreferences.setProfileName(payload.profileName)

            onRestored()

            ProfileImportSummary(
                profileName = payload.profileName,
                animeCount = payload.anime.size,
                mangaCount = payload.manga.size,
                feedbackCount = payload.feedbackDocument.records.size,
                preferencesCount = restoredPrefsCount,
            )
        }

    private suspend fun exportAnimeLibrary(): Pair<List<PortableCategory>, List<PortableAnime>> {
        val categories = animeDb.awaitList { categoriesQueries.getCategories() }
            .filter { it.id > 0L }
            .map { PortableCategory(name = it.name, order = it.order, flags = it.flags, hidden = it.hidden != 0L) }
        val categoryNameById = animeDb.awaitList { categoriesQueries.getCategories() }
            .filter { it.id > 0L }
            .associate { it.id to it.name }

        val favorites = animeDb.awaitList { animesQueries.getFavorites() }
        val items = favorites.map { anime ->
            val catNames = animeDb.awaitList { categoriesQueries.getCategoriesByAnimeId(anime._id) }
                .filter { it.id > 0L }
                .mapNotNull { categoryNameById[it.id] }
            val episodes = animeDb.awaitList { episodesQueries.getEpisodesByAnimeId(anime._id) }
                .map { ep ->
                    PortableEpisode(
                        url = ep.url,
                        name = ep.name,
                        scanlator = ep.scanlator,
                        seen = ep.seen,
                        bookmark = ep.bookmark,
                        fillermark = ep.fillermark,
                        lastSecondSeen = ep.last_second_seen,
                        totalSeconds = ep.total_seconds,
                        episodeNumber = ep.episode_number.toFloat(),
                        sourceOrder = ep.source_order,
                        dateFetch = ep.date_fetch,
                        dateUpload = ep.date_upload,
                        version = ep.version,
                        summary = ep.summary,
                        previewUrl = ep.preview_url,
                        memoJson = ep.memo.takeIf { it.isNotEmpty() }?.let { memoJson.encodeToString(it) },
                    )
                }
            val tracks = animeDb.awaitList { anime_syncQueries.getTracksByAnimeId(anime._id) }
                .map { t ->
                    PortableAnimeTrack(
                        trackerId = t.sync_id,
                        remoteId = t.remote_id,
                        libraryId = t.library_id,
                        title = t.title,
                        lastEpisodeSeen = t.last_episode_seen,
                        totalEpisodes = t.total_episodes,
                        status = t.status,
                        score = t.score,
                        remoteUrl = t.remote_url,
                        startDate = t.start_date,
                        finishDate = t.finish_date,
                        isPrivate = t.private_,
                    )
                }
            val episodeUrlById = animeDb.awaitList { episodesQueries.getEpisodesByAnimeId(anime._id) }
                .associate { it._id to it.url }
            val history = animeDb.awaitList { animehistoryQueries.getHistoryByAnimeId(anime._id) }
                .mapNotNull { h ->
                    val url = episodeUrlById[h.episode_id] ?: return@mapNotNull null
                    val ts = h.last_seen?.time ?: return@mapNotNull null
                    PortableAnimeHistory(episodeUrl = url, lastSeenMs = ts)
                }

            PortableAnime(
                source = anime.source,
                url = anime.url,
                title = anime.title,
                artist = anime.artist,
                author = anime.author,
                description = anime.description,
                genre = anime.genre.orEmpty(),
                status = anime.status,
                thumbnailUrl = anime.thumbnail_url,
                backgroundUrl = anime.background_url,
                favorite = anime.favorite,
                dateAdded = anime.date_added,
                viewerFlags = anime.viewer,
                episodeFlags = anime.episode_flags,
                updateStrategy = anime.update_strategy.name,
                lastModifiedAt = anime.last_modified_at,
                favoriteModifiedAt = anime.favorite_modified_at,
                version = anime.version,
                fetchType = anime.fetch_type.name,
                seasonFlags = anime.season_flags,
                seasonNumber = anime.season_number,
                seasonSourceOrder = anime.season_source_order,
                memoJson = anime.memo.takeIf { it.isNotEmpty() }?.let { memoJson.encodeToString(it) },
                categories = catNames,
                episodes = episodes,
                tracking = tracks,
                history = history,
            )
        }
        return categories to items
    }

    private suspend fun exportMangaLibrary(): Pair<List<PortableCategory>, List<PortableManga>> {
        val categories = mangaDb.awaitList { categoriesQueries.getCategories() }
            .filter { it.id > 0L }
            .map { PortableCategory(name = it.name, order = it.order, flags = it.flags, hidden = it.hidden != 0L) }
        val categoryNameById = mangaDb.awaitList { categoriesQueries.getCategories() }
            .filter { it.id > 0L }
            .associate { it.id to it.name }

        val favorites = mangaDb.awaitList { mangasQueries.getFavorites() }
        val items = favorites.map { manga ->
            val catNames = mangaDb.awaitList { categoriesQueries.getCategoriesByMangaId(manga._id) }
                .filter { it.id > 0L }
                .mapNotNull { categoryNameById[it.id] }
            val excluded = mangaDb.awaitList { excluded_scanlatorsQueries.getExcludedScanlatorsByMangaId(manga._id) }
            val rawChapters = mangaDb.awaitList { chaptersQueries.getChaptersByMangaId(manga._id, 0L) }
            val chapters = rawChapters.map { ch ->
                PortableChapter(
                    url = ch.url,
                    name = ch.name,
                    scanlator = ch.scanlator,
                    read = ch.read,
                    bookmark = ch.bookmark,
                    lastPageRead = ch.last_page_read,
                    chapterNumber = ch.chapter_number.toFloat(),
                    sourceOrder = ch.source_order,
                    dateFetch = ch.date_fetch,
                    dateUpload = ch.date_upload,
                    version = ch.version,
                    memoJson = ch.memo.takeIf { it.isNotEmpty() }?.let { memoJson.encodeToString(it) },
                )
            }
            val tracks = mangaDb.awaitList { manga_syncQueries.getTracksByMangaId(manga._id) }
                .map { t ->
                    PortableMangaTrack(
                        trackerId = t.sync_id,
                        remoteId = t.remote_id,
                        libraryId = t.library_id,
                        title = t.title,
                        lastChapterRead = t.last_chapter_read,
                        totalChapters = t.total_chapters,
                        status = t.status,
                        score = t.score,
                        remoteUrl = t.remote_url,
                        startDate = t.start_date,
                        finishDate = t.finish_date,
                        isPrivate = t.private_,
                    )
                }
            val chapterUrlById = rawChapters.associate { it._id to it.url }
            val history = mangaDb.awaitList { historyQueries.getHistoryByMangaId(manga._id) }
                .mapNotNull { h ->
                    val url = chapterUrlById[h.chapter_id] ?: return@mapNotNull null
                    val ts = h.last_read?.time ?: return@mapNotNull null
                    PortableMangaHistory(chapterUrl = url, lastReadMs = ts, readDuration = h.time_read)
                }

            PortableManga(
                source = manga.source,
                url = manga.url,
                title = manga.title,
                artist = manga.artist,
                author = manga.author,
                description = manga.description,
                genre = manga.genre.orEmpty(),
                status = manga.status,
                thumbnailUrl = manga.thumbnail_url,
                favorite = manga.favorite,
                dateAdded = manga.date_added,
                viewerFlags = manga.viewer,
                chapterFlags = manga.chapter_flags,
                updateStrategy = manga.update_strategy.name,
                lastModifiedAt = manga.last_modified_at,
                favoriteModifiedAt = manga.favorite_modified_at,
                version = manga.version,
                memoJson = manga.memo.takeIf { it.isNotEmpty() }?.let { memoJson.encodeToString(it) },
                excludedScanlators = excluded,
                categories = catNames,
                chapters = chapters,
                tracking = tracks,
                history = history,
            )
        }
        return categories to items
    }

    private suspend fun restoreAnimeLibrary(categories: List<PortableCategory>, items: List<PortableAnime>) {
        animeDb.await(inTransaction = true) {
            val existingCats = categoriesQueries.getCategories().executeAsList().associateBy { it.name }.toMutableMap()
            val catIdByName = mutableMapOf<String, Long>()
            for (cat in categories.sortedBy { it.order }) {
                val existing = existingCats[cat.name]
                if (existing != null) {
                    catIdByName[cat.name] = existing.id
                } else {
                    categoriesQueries.insert(cat.name, cat.order, cat.flags)
                    val newId = categoriesQueries.selectLastInsertedRowId().executeAsOne()
                    if (cat.hidden) {
                        categoriesQueries.update(cat.name, cat.order, cat.flags, 1L, newId)
                    }
                    catIdByName[cat.name] = newId
                }
            }

            for (item in items) {
                val strategy = runCatching { AnimeUpdateStrategy.valueOf(item.updateStrategy) }
                    .getOrDefault(AnimeUpdateStrategy.ALWAYS_UPDATE)
                val fetchType = runCatching { FetchType.valueOf(item.fetchType) }
                    .getOrDefault(FetchType.Episodes)
                val memo = item.memoJson?.let { runCatching { memoJson.decodeFromString<JsonObject>(it) }.getOrNull() }
                    ?: JsonObject(emptyMap())
                val existing = animesQueries.getAnimeByUrlAndSource(item.url, item.source).executeAsOneOrNull()
                val animeId = if (existing == null) {
                    animesQueries.insert(
                        source = item.source,
                        url = item.url,
                        artist = item.artist,
                        author = item.author,
                        description = item.description,
                        genre = item.genre,
                        title = item.title,
                        status = item.status,
                        thumbnailUrl = item.thumbnailUrl,
                        favorite = item.favorite,
                        lastUpdate = 0L,
                        nextUpdate = 0L,
                        calculateInterval = 0L,
                        initialized = item.description != null,
                        viewerFlags = item.viewerFlags,
                        episodeFlags = item.episodeFlags,
                        coverLastModified = 0L,
                        dateAdded = item.dateAdded,
                        updateStrategy = strategy,
                        version = item.version,
                        fetchType = fetchType,
                        parentId = null,
                        seasonFlags = item.seasonFlags,
                        seasonNumber = item.seasonNumber,
                        seasonSourceOrder = item.seasonSourceOrder,
                        backgroundUrl = item.backgroundUrl,
                        backgroundLastModified = 0L,
                        memo = memo,
                    )
                    animesQueries.selectLastInsertedRowId().executeAsOne()
                } else {
                    animesQueries.update(
                        source = item.source,
                        url = item.url,
                        artist = item.artist,
                        author = item.author,
                        description = item.description,
                        genre = item.genre.joinToString(", "),
                        title = item.title,
                        status = item.status,
                        thumbnailUrl = item.thumbnailUrl,
                        favorite = existing.favorite || item.favorite,
                        lastUpdate = existing.last_update,
                        nextUpdate = null,
                        calculateInterval = null,
                        initialized = existing.initialized || item.description != null,
                        viewer = item.viewerFlags,
                        episodeFlags = item.episodeFlags,
                        coverLastModified = existing.cover_last_modified,
                        dateAdded = item.dateAdded,
                        animeId = existing._id,
                        updateStrategy = AnimeUpdateStrategyColumnAdapter.encode(strategy),
                        version = maxOf(existing.version, item.version),
                        isSyncing = 1L,
                        fetchType = FetchTypeColumnAdapter.encode(fetchType),
                        parentId = existing.parent_id,
                        seasonFlags = item.seasonFlags,
                        seasonNumber = item.seasonNumber,
                        seasonSourceOrder = item.seasonSourceOrder,
                        backgroundUrl = item.backgroundUrl,
                        backgroundLastModified = existing.background_last_modified,
                        memo = MemoColumnAdapter.encode(memo),
                    )
                    existing._id
                }

                if (item.categories.isNotEmpty()) {
                    animes_categoriesQueries.deleteAnimeCategoryByAnimeId(animeId)
                    item.categories.mapNotNull { catIdByName[it] }.distinct().forEach { catId ->
                        animes_categoriesQueries.insert(animeId, catId)
                    }
                }

                val existingEpisodes = episodesQueries.getEpisodesByAnimeId(animeId).executeAsList()
                    .associateBy { it.url }
                val episodeIdByUrl = existingEpisodes.mapValues { it.value._id }.toMutableMap()
                for (ep in item.episodes) {
                    val epMemo =
                        ep.memoJson?.let { runCatching { memoJson.decodeFromString<JsonObject>(it) }.getOrNull() }
                            ?: JsonObject(emptyMap())
                    val current = existingEpisodes[ep.url]
                    if (current == null) {
                        episodesQueries.insert(
                            animeId = animeId,
                            url = ep.url,
                            name = ep.name,
                            scanlator = ep.scanlator,
                            seen = ep.seen,
                            bookmark = ep.bookmark,
                            lastSecondSeen = ep.lastSecondSeen,
                            totalSeconds = ep.totalSeconds,
                            episodeNumber = ep.episodeNumber.toDouble(),
                            sourceOrder = ep.sourceOrder,
                            dateFetch = ep.dateFetch,
                            dateUpload = ep.dateUpload,
                            version = ep.version,
                            summary = ep.summary,
                            previewUrl = ep.previewUrl,
                            fillermark = ep.fillermark,
                            memo = epMemo,
                        )
                        episodesQueries.getEpisodeByUrlAndAnimeId(ep.url, animeId).executeAsOneOrNull()?.let {
                            episodeIdByUrl[ep.url] = it._id
                        }
                    } else {
                        episodesQueries.update(
                            animeId = null,
                            url = null,
                            name = null,
                            scanlator = null,
                            summary = null,
                            previewUrl = null,
                            seen = current.seen || ep.seen,
                            bookmark = current.bookmark || ep.bookmark,
                            fillermark = current.fillermark || ep.fillermark,
                            lastSecondSeen = maxOf(current.last_second_seen, ep.lastSecondSeen),
                            totalSeconds = maxOf(current.total_seconds, ep.totalSeconds),
                            episodeNumber = null,
                            sourceOrder = null,
                            dateFetch = null,
                            dateUpload = null,
                            episodeId = current._id,
                            version = maxOf(current.version, ep.version),
                            isSyncing = 1L,
                            memo = MemoColumnAdapter.encode(epMemo),
                        )
                    }
                }

                val existingTracks = anime_syncQueries.getTracksByAnimeId(animeId).executeAsList()
                    .associateBy { it.sync_id }
                for (tr in item.tracking) {
                    val current = existingTracks[tr.trackerId]
                    if (current == null) {
                        anime_syncQueries.insert(
                            animeId = animeId,
                            syncId = tr.trackerId,
                            remoteId = tr.remoteId,
                            libraryId = tr.libraryId,
                            title = tr.title,
                            lastEpisodeSeen = tr.lastEpisodeSeen,
                            totalEpisodes = tr.totalEpisodes,
                            status = tr.status,
                            score = tr.score,
                            remoteUrl = tr.remoteUrl,
                            startDate = tr.startDate,
                            finishDate = tr.finishDate,
                            private = tr.isPrivate,
                        )
                    } else {
                        anime_syncQueries.update(
                            animeId = animeId,
                            syncId = tr.trackerId,
                            mediaId = tr.remoteId,
                            libraryId = tr.libraryId,
                            title = tr.title,
                            lastEpisodeSeen = maxOf(current.last_episode_seen, tr.lastEpisodeSeen),
                            totalEpisodes = tr.totalEpisodes,
                            status = tr.status,
                            score = tr.score,
                            trackingUrl = tr.remoteUrl,
                            startDate = tr.startDate,
                            finishDate = tr.finishDate,
                            private = tr.isPrivate,
                            id = current._id,
                        )
                    }
                }

                for (h in item.history) {
                    val epId = episodeIdByUrl[h.episodeUrl] ?: continue
                    if (h.lastSeenMs > 0L) {
                        animehistoryQueries.upsert(epId, Date(h.lastSeenMs))
                    }
                }
            }
        }
    }

    private suspend fun restoreMangaLibrary(categories: List<PortableCategory>, items: List<PortableManga>) {
        mangaDb.await(inTransaction = true) {
            val existingCats = categoriesQueries.getCategories().executeAsList().associateBy { it.name }.toMutableMap()
            val catIdByName = mutableMapOf<String, Long>()
            for (cat in categories.sortedBy { it.order }) {
                val existing = existingCats[cat.name]
                if (existing != null) {
                    catIdByName[cat.name] = existing.id
                } else {
                    categoriesQueries.insert(cat.name, cat.order, cat.flags)
                    val newId = categoriesQueries.selectLastInsertedRowId().executeAsOne()
                    if (cat.hidden) {
                        categoriesQueries.update(cat.name, cat.order, cat.flags, 1L, newId)
                    }
                    catIdByName[cat.name] = newId
                }
            }

            for (item in items) {
                val strategy = runCatching { UpdateStrategy.valueOf(item.updateStrategy) }
                    .getOrDefault(UpdateStrategy.ALWAYS_UPDATE)
                val memo = item.memoJson?.let { runCatching { memoJson.decodeFromString<JsonObject>(it) }.getOrNull() }
                    ?: JsonObject(emptyMap())
                val existing = mangasQueries.getMangaByUrlAndSource(item.url, item.source).executeAsOneOrNull()
                val mangaId = if (existing == null) {
                    mangasQueries.insert(
                        source = item.source,
                        url = item.url,
                        artist = item.artist,
                        author = item.author,
                        description = item.description,
                        genre = item.genre,
                        title = item.title,
                        status = item.status,
                        thumbnailUrl = item.thumbnailUrl,
                        favorite = item.favorite,
                        lastUpdate = 0L,
                        nextUpdate = 0L,
                        calculateInterval = 0L,
                        initialized = item.description != null,
                        viewerFlags = item.viewerFlags,
                        chapterFlags = item.chapterFlags,
                        coverLastModified = 0L,
                        dateAdded = item.dateAdded,
                        updateStrategy = strategy,
                        version = item.version,
                        memo = memo,
                    )
                    mangasQueries.selectLastInsertedRowId().executeAsOne()
                } else {
                    mangasQueries.update(
                        source = item.source,
                        url = item.url,
                        artist = item.artist,
                        author = item.author,
                        description = item.description,
                        genre = item.genre.joinToString(", "),
                        title = item.title,
                        status = item.status,
                        thumbnailUrl = item.thumbnailUrl,
                        favorite = existing.favorite || item.favorite,
                        lastUpdate = existing.last_update,
                        nextUpdate = null,
                        calculateInterval = null,
                        initialized = existing.initialized || item.description != null,
                        viewer = item.viewerFlags,
                        chapterFlags = item.chapterFlags,
                        coverLastModified = existing.cover_last_modified,
                        dateAdded = item.dateAdded,
                        mangaId = existing._id,
                        updateStrategy = MangaUpdateStrategyColumnAdapter.encode(strategy),
                        version = maxOf(existing.version, item.version),
                        isSyncing = 1L,
                        memo = MemoColumnAdapter.encode(memo),
                    )
                    existing._id
                }

                if (item.categories.isNotEmpty()) {
                    mangas_categoriesQueries.deleteMangaCategoryByMangaId(mangaId)
                    item.categories.mapNotNull { catIdByName[it] }.distinct().forEach { catId ->
                        mangas_categoriesQueries.insert(mangaId, catId)
                    }
                }

                val existingExcluded = excluded_scanlatorsQueries.getExcludedScanlatorsByMangaId(
                    mangaId,
                ).executeAsList()
                item.excludedScanlators.filter { it !in existingExcluded }.forEach { scanlator ->
                    excluded_scanlatorsQueries.insert(mangaId, scanlator)
                }

                val existingChapters = chaptersQueries.getChaptersByMangaId(mangaId, 0L).executeAsList()
                    .associateBy { it.url }
                val chapterIdByUrl = existingChapters.mapValues { it.value._id }.toMutableMap()
                for (ch in item.chapters) {
                    val chMemo =
                        ch.memoJson?.let { runCatching { memoJson.decodeFromString<JsonObject>(it) }.getOrNull() }
                            ?: JsonObject(emptyMap())
                    val current = existingChapters[ch.url]
                    if (current == null) {
                        chaptersQueries.insert(
                            mangaId = mangaId,
                            url = ch.url,
                            name = ch.name,
                            scanlator = ch.scanlator,
                            read = ch.read,
                            bookmark = ch.bookmark,
                            lastPageRead = ch.lastPageRead,
                            chapterNumber = ch.chapterNumber.toDouble(),
                            sourceOrder = ch.sourceOrder,
                            dateFetch = ch.dateFetch,
                            dateUpload = ch.dateUpload,
                            version = ch.version,
                            memo = chMemo,
                        )
                        chaptersQueries.getChapterByUrlAndMangaId(ch.url, mangaId).executeAsOneOrNull()?.let {
                            chapterIdByUrl[ch.url] = it._id
                        }
                    } else {
                        chaptersQueries.update(
                            mangaId = null,
                            url = null,
                            name = null,
                            scanlator = null,
                            read = current.read || ch.read,
                            bookmark = current.bookmark || ch.bookmark,
                            lastPageRead = maxOf(current.last_page_read, ch.lastPageRead),
                            chapterNumber = null,
                            sourceOrder = null,
                            dateFetch = null,
                            dateUpload = null,
                            chapterId = current._id,
                            version = maxOf(current.version, ch.version),
                            memo = MemoColumnAdapter.encode(chMemo),
                            isSyncing = 1L,
                        )
                    }
                }

                val existingTracks = manga_syncQueries.getTracksByMangaId(mangaId).executeAsList()
                    .associateBy { it.sync_id }
                for (tr in item.tracking) {
                    val current = existingTracks[tr.trackerId]
                    if (current == null) {
                        manga_syncQueries.insert(
                            mangaId = mangaId,
                            syncId = tr.trackerId,
                            remoteId = tr.remoteId,
                            libraryId = tr.libraryId,
                            title = tr.title,
                            lastChapterRead = tr.lastChapterRead,
                            totalChapters = tr.totalChapters,
                            status = tr.status,
                            score = tr.score,
                            remoteUrl = tr.remoteUrl,
                            startDate = tr.startDate,
                            finishDate = tr.finishDate,
                            private = tr.isPrivate,
                        )
                    } else {
                        manga_syncQueries.update(
                            mangaId = mangaId,
                            syncId = tr.trackerId,
                            mediaId = tr.remoteId,
                            libraryId = tr.libraryId,
                            title = tr.title,
                            lastChapterRead = maxOf(current.last_chapter_read, tr.lastChapterRead),
                            totalChapter = tr.totalChapters,
                            status = tr.status,
                            score = tr.score,
                            trackingUrl = tr.remoteUrl,
                            startDate = tr.startDate,
                            finishDate = tr.finishDate,
                            private = tr.isPrivate,
                            id = current._id,
                        )
                    }
                }

                for (h in item.history) {
                    val chId = chapterIdByUrl[h.chapterUrl] ?: continue
                    if (h.lastReadMs > 0L) {
                        historyQueries.upsert(chId, Date(h.lastReadMs), h.readDuration)
                    }
                }
            }
        }
    }

    private suspend fun exportYtieState(): PortableYtieState = animeDb.await {
        val profileRow = ytie_tastefusionQueries.getProfile("default").executeAsOneOrNull()
        val explicitRow = ytie_tastefusionQueries.getExplicitPreferences("default").executeAsOneOrNull()
        val snapshots = ytie_tastefusionQueries.getSnapshots("default", 50L).executeAsList()
            .map {
                PortableYtieSnapshot(
                    snapshotId = it.snapshot_id,
                    profileId = it.profile_id,
                    profileRevision = it.profile_revision,
                    capturedAtUtc = it.captured_at_utc,
                    snapshotJson = it.snapshot_json,
                )
            }
        val readingEvents = ytie_readingQueries.readRecent(4096L).executeAsList()
        val readingChoices = ytie_readingQueries.choices().executeAsList()
            .map { PortableReadingChoice(scope = it.scope, feature = it.feature, choice = it.choice) }

        PortableYtieState(
            profileJson = profileRow?.profile_json,
            profileSchemaVersion = profileRow?.schema_version ?: 1L,
            profileAlgorithmVersion = profileRow?.algorithm_version ?: "1",
            profileTaxonomyVersion = profileRow?.taxonomy_version ?: 1L,
            profileRevision = profileRow?.profile_revision ?: 0L,
            profileGeneratedAtUtc = profileRow?.generated_at_utc ?: 0L,
            profileLastMeaningfulUpdateUtc = profileRow?.last_meaningful_update_utc ?: 0L,
            profileIsColdStart = profileRow?.is_cold_start != 0L,
            explicitPreferencesJson = explicitRow?.explicit_json,
            explicitUpdatedAtUtc = explicitRow?.updated_at_utc ?: 0L,
            snapshots = snapshots,
            readingObservationsJson = readingEvents,
            readingChoices = readingChoices,
            recordingEnabled = ytiePreferences.enabled().get(),
            readingEnabled = ytiePreferences.reading().get(),
            transferEnabled = ytiePreferences.transfer().get(),
            rawEventRetentionDays = ytiePreferences.rawEventRetentionDays().get(),
            storeSearchQueryText = ytiePreferences.storeSearchQueryText().get(),
        )
    }

    private suspend fun restoreYtieState(state: PortableYtieState) {
        animeDb.await(inTransaction = true) {
            state.profileJson?.takeIf { it.isNotBlank() }?.let { json ->
                ytie_tastefusionQueries.upsertProfile(
                    profileId = "default",
                    schemaVersion = state.profileSchemaVersion,
                    algorithmVersion = state.profileAlgorithmVersion,
                    taxonomyVersion = state.profileTaxonomyVersion,
                    profileRevision = state.profileRevision,
                    generatedAtUtc = state.profileGeneratedAtUtc,
                    lastMeaningfulUpdateUtc = state.profileLastMeaningfulUpdateUtc,
                    isColdStart = if (state.profileIsColdStart) 1L else 0L,
                    profileJson = json,
                )
            }
            state.explicitPreferencesJson?.takeIf { it.isNotBlank() }?.let { json ->
                ytie_tastefusionQueries.upsertExplicitPreferences(
                    profileId = "default",
                    updatedAtUtc = state.explicitUpdatedAtUtc,
                    explicitJson = json,
                )
            }
            for (snapshot in state.snapshots) {
                ytie_tastefusionQueries.upsertSnapshot(
                    snapshotId = snapshot.snapshotId,
                    profileId = snapshot.profileId,
                    profileRevision = snapshot.profileRevision,
                    capturedAtUtc = snapshot.capturedAtUtc,
                    snapshotJson = snapshot.snapshotJson,
                )
            }
            ytie_readingQueries.resetChoices()
            for (choice in state.readingChoices) {
                ytie_readingQueries.choose(choice.scope, choice.feature, choice.choice)
            }
            for (rawEvent in state.readingObservationsJson) {
                runCatching {
                    val event = memoJson.decodeFromString<tachiyomi.domain.behavioursense.model.ReadingObservation>(
                        rawEvent,
                    )
                    ytie_readingQueries.recordReading(event.key, event.time, event.work, rawEvent)
                }
            }
        }
        ytiePreferences.enabled().set(state.recordingEnabled)
        ytiePreferences.reading().set(state.readingEnabled)
        ytiePreferences.transfer().set(state.transferEnabled)
        ytiePreferences.rawEventRetentionDays().set(state.rawEventRetentionDays)
        ytiePreferences.storeSearchQueryText().set(state.storeSearchQueryText)
    }

    private fun restorePreferences(prefs: Map<String, PortablePrefValue>): Int {
        var count = 0
        for ((key, value) in prefs) {
            if (!isPortablePreferenceKey(key)) continue
            when (value) {
                is PortablePrefValue.IntVal -> preferenceStore.getInt(key).set(value.value)
                is PortablePrefValue.LongVal -> preferenceStore.getLong(key).set(value.value)
                is PortablePrefValue.FloatVal -> preferenceStore.getFloat(key).set(value.value)
                is PortablePrefValue.BooleanVal -> preferenceStore.getBoolean(key).set(value.value)
                is PortablePrefValue.StringVal -> preferenceStore.getString(key).set(value.value)
                is PortablePrefValue.StringSetVal -> preferenceStore.getStringSet(key).set(value.value)
            }
            count++
        }
        return count
    }

    companion object {
        private val EXCLUDED_PREFIXES = listOf(
            "auth_",
            "supabase_",
            "firebase_",
            "account_sync_",
            "sync_",
            "feedback_",
            "local_profile_",
            "downloads_dir",
            "download_dir",
            "backup_directory",
            "storage_dir",
            "last_auto_backup",
            "ytie_device_id",
            "ytie_last_retention",
            "pref_tracker_",
            "track_credentials_",
        )

        private val EXCLUDED_CONTAINS = listOf(
            "token",
            "password",
            "secret",
            "api_key",
            "apikey",
            "credential",
            "session_id",
            "storage_dir",
            "backup_uri",
            "download_uri",
            "directory_uri",
        )

        internal fun isPortablePreferenceKey(key: String): Boolean {
            if (key.isBlank()) return false
            if (Preference.isAppState(key) || Preference.isPrivate(key)) return false
            val lower = key.lowercase()
            if (EXCLUDED_PREFIXES.any { lower.startsWith(it) }) return false
            if (EXCLUDED_CONTAINS.any { lower.contains(it) }) return false
            return true
        }

        @Suppress("UNCHECKED_CAST")
        internal fun exportPreferences(all: Map<String, *>): Map<String, PortablePrefValue> {
            val result = linkedMapOf<String, PortablePrefValue>()
            for ((key, value) in all) {
                if (!isPortablePreferenceKey(key)) continue
                val encoded = when (value) {
                    is Int -> PortablePrefValue.IntVal(value)
                    is Long -> PortablePrefValue.LongVal(value)
                    is Float -> PortablePrefValue.FloatVal(value)
                    is Boolean -> PortablePrefValue.BooleanVal(value)
                    is String -> PortablePrefValue.StringVal(value)
                    is Set<*> -> (value as? Set<String>)?.let { PortablePrefValue.StringSetVal(it) }
                    else -> null
                } ?: continue
                result[key] = encoded
            }
            return result
        }
    }
}
