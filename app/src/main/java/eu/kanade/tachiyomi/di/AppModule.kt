package eu.kanade.tachiyomi.di

import android.app.Application
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import aniyomi.core.common.torrent.TorrentServerApi
import aniyomi.core.common.torrent.TorrentServerUtils
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import data.History
import data.Mangas
import dataanime.Animehistory
import dataanime.Animes
import dataanime.Episodes
import eu.kanade.domain.track.anime.store.DelayedAnimeTrackingStore
import eu.kanade.domain.track.manga.store.DelayedMangaTrackingStore
import eu.kanade.tachiyomi.BuildConfig
import eu.kanade.tachiyomi.data.cache.AnimeBackgroundCache
import eu.kanade.tachiyomi.data.cache.AnimeCoverCache
import eu.kanade.tachiyomi.data.cache.ChapterCache
import eu.kanade.tachiyomi.data.cache.MangaCoverCache
import eu.kanade.tachiyomi.data.download.anime.AnimeDownloadCache
import eu.kanade.tachiyomi.data.download.anime.AnimeDownloadManager
import eu.kanade.tachiyomi.data.download.anime.AnimeDownloadProvider
import eu.kanade.tachiyomi.data.download.manga.MangaDownloadCache
import eu.kanade.tachiyomi.data.download.manga.MangaDownloadManager
import eu.kanade.tachiyomi.data.download.manga.MangaDownloadProvider
import eu.kanade.tachiyomi.data.saver.ImageSaver
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.extension.anime.AnimeExtensionManager
import eu.kanade.tachiyomi.extension.manga.MangaExtensionManager
import eu.kanade.tachiyomi.metadata.anilist.AnilistMetadataService
import eu.kanade.tachiyomi.network.JavaScriptEngine
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.source.anime.AndroidAnimeSourceManager
import eu.kanade.tachiyomi.source.manga.AndroidMangaSourceManager
import eu.kanade.tachiyomi.ui.player.ExternalIntents
import io.requery.android.database.sqlite.RequerySQLiteOpenHelperFactory
import kotlinx.serialization.json.Json
import kotlinx.serialization.protobuf.ProtoBuf
import nl.adaptivity.xmlutil.XmlDeclMode.Charset
import nl.adaptivity.xmlutil.core.XmlVersion
import nl.adaptivity.xmlutil.serialization.XML
import tachiyomi.core.common.storage.AndroidStorageFolderProvider
import tachiyomi.data.AnimeUpdateStrategyColumnAdapter
import tachiyomi.data.Database
import tachiyomi.data.DateColumnAdapter
import tachiyomi.data.FetchTypeColumnAdapter
import tachiyomi.data.MangaUpdateStrategyColumnAdapter
import tachiyomi.data.MemoColumnAdapter
import tachiyomi.data.StringListColumnAdapter
import tachiyomi.data.handlers.anime.AndroidAnimeDatabaseHandler
import tachiyomi.data.handlers.anime.AnimeDatabaseHandler
import tachiyomi.data.handlers.manga.AndroidMangaDatabaseHandler
import tachiyomi.data.handlers.manga.MangaDatabaseHandler
import tachiyomi.domain.source.anime.service.AnimeSourceManager
import tachiyomi.domain.source.manga.service.MangaSourceManager
import tachiyomi.domain.storage.service.StorageManager
import tachiyomi.mi.data.AnimeDatabase
import tachiyomi.source.local.entries.anime.LocalAnimeFetchTypeManager
import tachiyomi.source.local.image.anime.LocalAnimeBackgroundManager
import tachiyomi.source.local.image.anime.LocalAnimeCoverManager
import tachiyomi.source.local.image.anime.LocalEpisodeThumbnailManager
import tachiyomi.source.local.image.manga.LocalMangaCoverManager
import tachiyomi.source.local.io.anime.LocalAnimeSourceFileSystem
import tachiyomi.source.local.io.manga.LocalMangaSourceFileSystem
import uy.kohesive.injekt.api.InjektModule
import uy.kohesive.injekt.api.InjektRegistrar
import uy.kohesive.injekt.api.addSingleton
import uy.kohesive.injekt.api.addSingletonFactory
import uy.kohesive.injekt.api.get

class AppModule(
    val app: Application,
    private val profile: eu.kanade.tachiyomi.data.profile.LocalProfileStore =
        eu.kanade.tachiyomi.data.profile.LocalProfileStore(app),
) : InjektModule {

    override fun InjektRegistrar.registerInjectables() {
        addSingleton(app)
        addSingleton(profile)
        addSingletonFactory {
            eu.kanade.tachiyomi.data.reading.ReadingStore(
                get(),
                profile,
                get(),
                get(),
                get(),
                get(),
                get(),
                feedbackRepositoryProvider =
                { runCatching { get<eu.kanade.domain.feedback.FeedbackRepository>() }.getOrNull() },
                trackerTasteSnapshotStore = get(),
            )
        }

        val sqlDriverManga = AndroidSqliteDriver(
            schema = Database.Schema,
            context = app,
            name = profile.active.mangaDatabase,
            factory = if (BuildConfig.DEBUG && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                // Support database inspector in Android Studio
                FrameworkSQLiteOpenHelperFactory()
            } else {
                RequerySQLiteOpenHelperFactory()
            },
            callback = object : AndroidSqliteDriver.Callback(Database.Schema) {
                override fun onOpen(db: SupportSQLiteDatabase) {
                    super.onOpen(db)
                    setPragma(db, "foreign_keys = ON")
                    setPragma(db, "journal_mode = WAL")
                    setPragma(db, "synchronous = NORMAL")
                }
                private fun setPragma(db: SupportSQLiteDatabase, pragma: String) {
                    val cursor = db.query("PRAGMA $pragma")
                    cursor.moveToFirst()
                    cursor.close()
                }
            },
        )

        val sqlDriverAnime = AndroidSqliteDriver(
            schema = AnimeDatabase.Schema,
            context = app,
            name = profile.active.animeDatabase,
            factory = if (BuildConfig.DEBUG && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                // Support database inspector in Android Studio
                FrameworkSQLiteOpenHelperFactory()
            } else {
                RequerySQLiteOpenHelperFactory()
            },
            callback = object : AndroidSqliteDriver.Callback(AnimeDatabase.Schema) {
                override fun onOpen(db: SupportSQLiteDatabase) {
                    super.onOpen(db)
                    setPragma(db, "foreign_keys = ON")
                    setPragma(db, "journal_mode = WAL")
                    setPragma(db, "synchronous = NORMAL")
                }
                private fun setPragma(db: SupportSQLiteDatabase, pragma: String) {
                    val cursor = db.query("PRAGMA $pragma")
                    cursor.moveToFirst()
                    cursor.close()
                }
            },
        )

        addSingletonFactory {
            Database(
                driver = sqlDriverManga,
                historyAdapter = History.Adapter(
                    last_readAdapter = DateColumnAdapter,
                ),
                mangasAdapter = Mangas.Adapter(
                    genreAdapter = StringListColumnAdapter,
                    update_strategyAdapter = MangaUpdateStrategyColumnAdapter,
                    memoAdapter = MemoColumnAdapter,
                ),
                chaptersAdapter = data.Chapters.Adapter(
                    memoAdapter = MemoColumnAdapter,
                ),
            )
        }

        addSingletonFactory {
            AnimeDatabase(
                driver = sqlDriverAnime,
                animehistoryAdapter = Animehistory.Adapter(
                    last_seenAdapter = DateColumnAdapter,
                ),
                animesAdapter = Animes.Adapter(
                    genreAdapter = StringListColumnAdapter,
                    update_strategyAdapter = AnimeUpdateStrategyColumnAdapter,
                    fetch_typeAdapter = FetchTypeColumnAdapter,
                    memoAdapter = MemoColumnAdapter,
                ),
                episodesAdapter = Episodes.Adapter(
                    memoAdapter = MemoColumnAdapter,
                ),
            )
        }

        addSingletonFactory<MangaDatabaseHandler> {
            AndroidMangaDatabaseHandler(
                get(),
                sqlDriverManga,
            )
        }

        addSingletonFactory<AnimeDatabaseHandler> {
            AndroidAnimeDatabaseHandler(
                get(),
                sqlDriverAnime,
            )
        }

        addSingletonFactory {
            Json {
                ignoreUnknownKeys = true
                explicitNulls = false
            }
        }
        addSingletonFactory {
            XML {
                defaultPolicy {
                    ignoreUnknownChildren()
                }
                autoPolymorphic = true
                xmlDeclMode = Charset
                indent = 2
                xmlVersion = XmlVersion.XML10
            }
        }
        addSingletonFactory<ProtoBuf> {
            ProtoBuf
        }

        addSingletonFactory { ChapterCache(app, get(), profile.active.slot) }

        addSingletonFactory { MangaCoverCache(app, profile.active.preferenceName) }
        addSingletonFactory { AnimeCoverCache(app, profile.active.preferenceName) }
        addSingletonFactory { AnimeBackgroundCache(app, profile.active.preferenceName) }

        addSingletonFactory { NetworkHelper(app, get()) }
        addSingletonFactory { AnilistMetadataService(client = get<NetworkHelper>().client, json = get()) }
        addSingletonFactory {
            eu.kanade.tachiyomi.metadata.anizip.AniZipEpisodeService(
                client =
                get<NetworkHelper>().client,
                json = get(),
            )
        }
        addSingletonFactory {
            eu.kanade.tachiyomi.metadata.kitsu.KitsuEpisodeService(
                client =
                get<NetworkHelper>().client,
                json = get(),
            )
        }
        addSingletonFactory { JavaScriptEngine(app) }

        addSingletonFactory<MangaSourceManager> { AndroidMangaSourceManager(app, get(), get()) }
        addSingletonFactory<AnimeSourceManager> { AndroidAnimeSourceManager(app, get(), get()) }

        addSingletonFactory { MangaExtensionManager(app) }
        addSingletonFactory { AnimeExtensionManager(app) }

        addSingletonFactory { MangaDownloadProvider(app) }
        addSingletonFactory { MangaDownloadManager(app) }
        addSingletonFactory { MangaDownloadCache(app) }

        addSingletonFactory { AnimeDownloadProvider(app) }
        addSingletonFactory { AnimeDownloadManager(app) }
        addSingletonFactory { AnimeDownloadCache(app) }

        addSingletonFactory { TrackerManager(app) }
        addSingletonFactory { DelayedAnimeTrackingStore(app) }
        addSingletonFactory { DelayedMangaTrackingStore(app) }

        addSingletonFactory { ImageSaver(app) }

        addSingletonFactory { AndroidStorageFolderProvider(app) }

        addSingletonFactory { LocalMangaSourceFileSystem(get()) }
        addSingletonFactory { LocalMangaCoverManager(app, get()) }

        addSingletonFactory { LocalAnimeSourceFileSystem(get()) }
        addSingletonFactory { LocalAnimeBackgroundManager(app, get()) }
        addSingletonFactory { LocalAnimeCoverManager(app, get()) }
        addSingletonFactory { LocalAnimeFetchTypeManager(app, get()) }
        addSingletonFactory { LocalEpisodeThumbnailManager(app, get()) }

        addSingletonFactory { StorageManager(app, get(), profile.active.preferenceName) }

        addSingletonFactory { ExternalIntents() }

        addSingletonFactory { TorrentServerApi(get(), get()) }
        addSingletonFactory { TorrentServerUtils(get(), get()) }

        addSingletonFactory {
            eu.kanade.domain.feedback.FeedbackRepository(
                get(),
                onFeedbackToggled = { target, previous, updated ->
                    runCatching {
                        if (target.isManga) {
                            get<eu.kanade.tachiyomi.data.reading.ReadingStore>().onFeedbackChanged(target)
                        } else {
                            get<eu.kanade.tachiyomi.data.ytie.YtieBehaviouralEngine>().recordExplicitFeedback(
                                canonicalAnimeKey = target.animeKey,
                                anilistId = target.anilistId,
                                sourceId = target.providerId,
                                episodeKey = target.episodeKey,
                                previousReaction = previous.name,
                                newReaction = updated.name,
                            )
                            get<eu.kanade.tachiyomi.data.tasterank.TasteRankRecommendationCache>()
                                .invalidateForAnime(target.animeKey)
                            eu.kanade.tachiyomi.data.behavioursense.BehaviourSenseWorker.enqueue(
                                context = app,
                                delaySeconds = 2L,
                                replace = true,
                            )
                        }
                    }
                },
            )
        }
        addSingletonFactory {
            eu.kanade.tachiyomi.data.profile.ProfileTransferManager(
                animeDb = get(),
                mangaDb = get(),
                preferenceStore = get(),
                profilePreferences = get(),
                feedbackRepository = get(),
                ytiePreferences = get(),
                playerPreferences = get(),
                onRestored = {
                    runCatching {
                        get<eu.kanade.tachiyomi.data.tasterank.TasteRankRecommendationCache>()
                            .invalidateAll()
                    }
                    runCatching { get<eu.kanade.tachiyomi.data.reading.ReadingStore>().revision.value++ }
                    runCatching {
                        eu.kanade.tachiyomi.data.behavioursense.BehaviourSenseWorker.enqueue(
                            context = app,
                            delaySeconds = 1L,
                            replace = true,
                        )
                    }
                },
            )
        }
        addSingletonFactory {
            eu.kanade.tachiyomi.data.prefetch.PrefetchManager(app)
        }

        addSingletonFactory<eu.kanade.tachiyomi.data.playback.jellyfin.JellyfinTokenStorage> {
            eu.kanade.tachiyomi.data.playback.jellyfin.AndroidKeystoreJellyfinTokenStorage(
                preferenceStore = get(),
            )
        }
        addSingletonFactory {
            eu.kanade.tachiyomi.data.playback.jellyfin.JellyfinApiClient(
                client = get<NetworkHelper>().client,
                json = get(),
            )
        }
        addSingletonFactory {
            eu.kanade.tachiyomi.data.playback.jellyfin.JellyfinPlaybackResolver(
                apiClient = get(),
                preferences = get(),
                tokenStorage = get(),
                json = get(),
            )
        }
        addSingletonFactory {
            eu.kanade.tachiyomi.data.playback.PlaybackManager(
                playbackPreferences = get(),
                resolvers = listOf(get<eu.kanade.tachiyomi.data.playback.jellyfin.JellyfinPlaybackResolver>()),
            )
        }
        addSingletonFactory {
            eu.kanade.tachiyomi.data.ytie.YtieBehaviouralEngine(
                ownerCurrent = profile::isCurrent,
                repository = get(),
                preferences = get(),
                isIncognito = { get<eu.kanade.domain.base.BasePreferences>().incognitoMode().get() },
                onDataCleared = {
                    get<eu.kanade.tachiyomi.data.reading.ReadingStore>().delete()
                    runCatching {
                        get<eu.kanade.tachiyomi.data.tasterank.TasteRankModelStore>().clear()
                    }
                    runCatching {
                        get<eu.kanade.tachiyomi.data.tasterank.TasteRankCoordinator>()
                            .setOptionalModelArtifact(null)
                    }
                    runCatching {
                        get<eu.kanade.tachiyomi.data.tasterank.TasteRankRecommendationCache>()
                            .invalidateAll()
                    }
                },
                onAnimeDataDeleted = { key ->
                    runCatching {
                        get<eu.kanade.tachiyomi.data.tasterank.TasteRankRecommendationCache>()
                            .invalidateForAnime(key)
                    }
                    runCatching {
                        eu.kanade.tachiyomi.data.behavioursense.BehaviourSenseWorker.enqueue(
                            context = app,
                            delaySeconds = 0L,
                            replace = true,
                        )
                    }
                },
                onPlaybackEnded = {
                    runCatching {
                        eu.kanade.tachiyomi.data.behavioursense.BehaviourSenseWorker.enqueue(
                            context = app,
                            delaySeconds = 2L,
                            replace = true,
                        )
                    }
                },
            )
        }
        addSingletonFactory {
            eu.kanade.tachiyomi.data.contentsense.ContentEnrichmentPipeline(
                animeRepository = get(),
                episodeRepository = get(),
                contentSenseRepository = get(),
                ytieRepository = get(),
                ytiePreferences = get(),
                anilistMetadataService = get(),
                aniZipEpisodeService = get(),
                kitsuEpisodeService = get(),
                featureExtractor = get(),
                attachmentService = get(),
                allowAdultContent = { get<eu.kanade.domain.source.service.SourcePreferences>().showNsfwSource().get() },
            )
        }
        addSingletonFactory {
            eu.kanade.tachiyomi.data.behavioursense.BehaviourSensePipeline(
                ytieRepository = get(),
                contentSenseRepository = get(),
                behaviourSenseRepository = get(),
                animeRepository = get(),
                episodeRepository = get(),
                ytiePreferences = get(),
                ytieEngine = get(),
                feedbackRepository = get(),
                engine = get(),
                scoringEngine = get(),
            )
        }
        addSingletonFactory {
            eu.kanade.tachiyomi.data.tastefusion.TasteFusionPipeline(
                ytieRepository = get(),
                contentSenseRepository = get(),
                behaviourSenseRepository = get(),
                tasteFusionRepository = get(),
                animeRepository = get(),
                ytiePreferences = get(),
                playerPreferences = get(),
                audioPreferences = get(),
                subtitlePreferences = get(),
                feedbackRepository = get(),
                recommendationPreferences = get(),
                ytieEngine = get(),
                engine = get(),
                onProfileUpdated =
                {
                    runCatching {
                        get<eu.kanade.tachiyomi.data.tasterank.TasteRankRecommendationCache>()
                            .invalidateAll()
                    }
                },
                trackerTasteSnapshotStore = get(),
            )
        }
        addSingletonFactory { eu.kanade.tachiyomi.data.tasterank.TasteRankRecommendationCache() }
        addSingletonFactory { eu.kanade.tachiyomi.data.tasterank.TasteRankModelStore(app) }
        addSingletonFactory {
            eu.kanade.tachiyomi.data.tasterank.TasteRankCoordinator(
                readingStore = { get() },
                tasteRankEngine = get(),
                candidateNormalizer = get(),
                tasteFusionEngine = get(),
                tasteFusionRepository = get(),
                contentSenseRepository = get(),
                recommendationPreferences = get(),
                ytiePreferences = get(),
                playerPreferences = get(),
                sourcePreferences = get(),
                feedbackRepository = get(),
                cache = get(),
                trackerTasteSnapshotStore = get(),
            ).also { coordinator ->
                runCatching {
                    get<eu.kanade.tachiyomi.data.tasterank.TasteRankModelStore>().load()
                }.getOrNull()?.let { artifact ->
                    coordinator.setOptionalModelArtifact(artifact)
                }
            }
        }
        addSingletonFactory {
            eu.kanade.tachiyomi.data.tasterank.TasteRankOnDeviceTrainerService(
                tasteFusionRepository = get(),
                contentSenseRepository = get(),
                behaviourSenseRepository = get(),
                feedbackRepository = get(),
                readingStore = { get() },
                modelStore = get(),
                tasteRankCoordinator = get(),
                ytiePreferences = get(),
            )
        }
        addSingletonFactory {
            eu.kanade.tachiyomi.data.tasterank.RecommendationQualityReporter(
                repository = get(),
            )
        }
        addSingletonFactory {
            eu.kanade.tachiyomi.data.ytie.tracker.TrackerTasteSnapshotStore(
                context = app,
                json = get(),
            )
        }
        addSingletonFactory {
            eu.kanade.tachiyomi.data.ytie.tracker.TrackerTasteSyncService(
                trackerManager = get(),
                ytiePreferences = get(),
                snapshotStore = get(),
                getLibraryAnime = get(),
                getLibraryManga = get(),
                getAnimeTracks = get(),
                getMangaTracks = get(),
                onPostSyncRefresh = {
                    try {
                        get<eu.kanade.tachiyomi.data.tastefusion.TasteFusionPipeline>()
                            .runIncrementalUpdate(forceRebuild = true)
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (_: Throwable) {
                    }
                    runCatching {
                        get<eu.kanade.tachiyomi.data.reading.ReadingStore>()
                            .invalidateTrackerTaste()
                    }
                    runCatching {
                        get<eu.kanade.tachiyomi.data.tasterank.TasteRankRecommendationCache>()
                            .invalidateAll()
                    }
                },
            )
        }

        // Keep source discovery and download restoration ordered. Repository handlers own DB resolution.
        ContextCompat.getMainExecutor(app).execute {
            get<NetworkHelper>()
            get<AnimeSourceManager>()
            get<AnimeDownloadManager>()
        }
    }
}
