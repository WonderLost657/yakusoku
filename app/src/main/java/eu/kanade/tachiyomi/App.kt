package eu.kanade.tachiyomi

import android.annotation.SuppressLint
import android.app.Application
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.SystemClock
import android.webkit.WebView
import androidx.core.content.ContextCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.coroutineScope
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.allowRgb565
import coil3.request.crossfade
import coil3.util.DebugLogger
import dev.mihon.injekt.patchInjekt
import eu.kanade.domain.DomainModule
import eu.kanade.domain.SYDomainModule
import eu.kanade.domain.base.BasePreferences
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.domain.ui.model.setAppCompatDelegateThemeMode
import eu.kanade.tachiyomi.crash.CrashActivity
import eu.kanade.tachiyomi.crash.GlobalExceptionHandler
import eu.kanade.tachiyomi.data.coil.AnimeCoverKeyer
import eu.kanade.tachiyomi.data.coil.AnimeImageFetcher
import eu.kanade.tachiyomi.data.coil.AnimeKeyer
import eu.kanade.tachiyomi.data.coil.BufferedSourceFetcher
import eu.kanade.tachiyomi.data.coil.MangaCoverFetcher
import eu.kanade.tachiyomi.data.coil.MangaCoverKeyer
import eu.kanade.tachiyomi.data.coil.MangaKeyer
import eu.kanade.tachiyomi.data.coil.TachiyomiImageDecoder
import eu.kanade.tachiyomi.data.notification.Notifications
import eu.kanade.tachiyomi.di.AppModule
import eu.kanade.tachiyomi.di.PreferenceModule
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.NetworkPreferences
import eu.kanade.tachiyomi.ui.base.delegate.SecureActivityDelegate
import eu.kanade.tachiyomi.util.system.DeviceUtil
import eu.kanade.tachiyomi.util.system.GLUtil
import eu.kanade.tachiyomi.util.system.WebViewUtil
import eu.kanade.tachiyomi.util.system.animatorDurationScale
import eu.kanade.tachiyomi.util.system.cancelNotification
import eu.kanade.tachiyomi.util.system.notify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import logcat.AndroidLogcatLogger
import logcat.LogPriority
import logcat.LogcatLogger
import mihon.core.migration.Migrator
import mihon.core.migration.migrations.migrations
import org.conscrypt.Conscrypt
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.core.common.util.system.ImageUtil
import tachiyomi.core.common.util.system.logcat
import tachiyomi.i18n.MR
import tachiyomi.presentation.widget.entries.anime.AnimeWidgetManager
import tachiyomi.presentation.widget.entries.manga.MangaWidgetManager
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import uy.kohesive.injekt.injectLazy
import java.security.Security

class App : Application(), DefaultLifecycleObserver, SingletonImageLoader.Factory {

    private val basePreferences: BasePreferences by injectLazy()
    private val networkPreferences: NetworkPreferences by injectLazy()

    private val disableIncognitoReceiver = DisableIncognitoReceiver()

    @Volatile
    private var imageLoaderInstance: ImageLoader? = null

    @Volatile
    private var lastWorkerEnqueueMonoMs: Long = -1L

    @SuppressLint("LaunchActivityFromNotification")
    override fun onCreate() {
        super<Application>.onCreate()
        patchInjekt()

        GlobalExceptionHandler.initialize(applicationContext, CrashActivity::class.java)

        // TLS 1.3 support for Android < 10
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            Security.insertProviderAt(Conscrypt.newProvider(), 1)
        }

        val processName = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            Application.getProcessName()
        } else {
            packageName
        }

        // Avoid potential crashes
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            if (packageName != processName) WebView.setDataDirectorySuffix(processName)
        }

        val profile = eu.kanade.tachiyomi.data.profile.LocalProfileStore(this)
        Injekt.importModule(PreferenceModule(this, profile))
        eu.kanade.tachiyomi.ui.more.prepareIntroduction(
            Injekt.get(),
            profile.active.preferenceName == null,
        )
        Injekt.importModule(AppModule(this, profile))
        Injekt.importModule(DomainModule())
        // SY -->
        Injekt.importModule(SYDomainModule())
        // SY <--

        setupNotificationChannels()

        val lifecycle = ProcessLifecycleOwner.get().lifecycle
        lifecycle.addObserver(this)

        val scope = lifecycle.coroutineScope
        if (packageName == processName) {
            scope.launch(Dispatchers.IO) {
                val cleanedPref = Injekt.get<PreferenceStore>()
                    .getBoolean(Preference.appStateKey("legacy_cloud_jobs_cleaned_v1"), false)
                if (cleanedPref.get()) return@launch
                runCatching {
                    val wm = androidx.work.WorkManager.getInstance(this@App)
                    listOf(
                        "AccountJournalPeriodic",
                        "AccountJournalImmediate",
                        "AccountJournalErase",
                        "feedback_sync",
                        "feedback_periodic",
                        "SyncJobPeriodic",
                        "SyncJobImmediate",
                        "SmartNotificationPollWorker",
                    ).forEach { wm.cancelUniqueWork(it) }
                    cleanedPref.set(true)
                }.onFailure {
                    logcat(LogPriority.WARN, it) { "Failed to cancel legacy cloud sync jobs during startup" }
                }
            }
        }

        // Show notification to disable Incognito Mode when it's enabled
        basePreferences.incognitoMode().changes()
            .onEach { enabled ->
                if (enabled) {
                    disableIncognitoReceiver.register()
                    notify(
                        Notifications.ID_INCOGNITO_MODE,
                        Notifications.CHANNEL_INCOGNITO_MODE,
                    ) {
                        setContentTitle(stringResource(MR.strings.pref_incognito_mode))
                        setContentText(stringResource(MR.strings.notification_incognito_text))
                        setSmallIcon(R.drawable.ic_glasses_24dp)
                        setOngoing(true)

                        val pendingIntent = PendingIntent.getBroadcast(
                            this@App,
                            0,
                            Intent(ACTION_DISABLE_INCOGNITO_MODE),
                            PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_IMMUTABLE,
                        )
                        setContentIntent(pendingIntent)
                    }
                } else {
                    disableIncognitoReceiver.unregister()
                    cancelNotification(Notifications.ID_INCOGNITO_MODE)
                }
            }
            .launchIn(scope)

        scope.launch(Dispatchers.Default) {
            basePreferences.hardwareBitmapThreshold().let { preference ->
                if (!preference.isSet()) preference.set(GLUtil.DEVICE_TEXTURE_LIMIT)
            }
        }

        basePreferences.hardwareBitmapThreshold().changes()
            .onEach { ImageUtil.hardwareBitmapThreshold = it }
            .launchIn(scope)

        setAppCompatDelegateThemeMode(Injekt.get<UiPreferences>().themeMode().get())

        // Widget subscriptions do not gate the first activity or migrations.
        scope.launch(Dispatchers.Default) {
            with(MangaWidgetManager(Injekt.get(), Injekt.get())) { init(scope) }
            with(AnimeWidgetManager(Injekt.get(), Injekt.get())) { init(scope) }
        }

        scope.launch(Dispatchers.IO) {
            runCatching {
                eu.kanade.tachiyomi.data.notification.airing.EpisodeAiringNotificationJob.setupTask(this@App)
                eu.kanade.tachiyomi.data.updater.AppUpdateJob.setupTask(this@App)
                eu.kanade.tachiyomi.data.library.anime.AnimeLibraryUpdateJob.setupTask(this@App, forceUpdate = false)
                eu.kanade.tachiyomi.data.library.manga.MangaLibraryUpdateJob.setupTask(this@App, forceUpdate = false)
            }.onFailure {
                logcat(LogPriority.WARN, it) { "Skipping WorkManager notification job scheduling in secondary process" }
            }
        }

        if (!LogcatLogger.isInstalled && networkPreferences.verboseLogging().get()) {
            LogcatLogger.install(AndroidLogcatLogger(LogPriority.VERBOSE))
        }

        initializeMigrator()
    }

    private fun initializeMigrator() {
        val preferenceStore = Injekt.get<PreferenceStore>()
        val lastVersionPref = preferenceStore.getInt(Preference.appStateKey("last_version_code"), 0)
        val oldVersion = lastVersionPref.get()

        logcat { "Migration from $oldVersion to ${BuildConfig.VERSION_CODE}" }
        Migrator.initialize(
            old = oldVersion,
            new = BuildConfig.VERSION_CODE,
            migrations = migrations,
            onMigrationComplete = {
                logcat { "Updating last version to ${BuildConfig.VERSION_CODE}" }
                lastVersionPref.set(BuildConfig.VERSION_CODE)
            },
        )
    }

    override fun newImageLoader(context: Context): ImageLoader {
        val lowRam = DeviceUtil.isLowRamDevice(this@App)
        return ImageLoader.Builder(this).apply {
            memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(this@App, if (lowRam) 0.15 else 0.22)
                    .build()
            }
            diskCache {
                DiskCache.Builder()
                    .directory(
                        cacheDir.resolve(
                            Injekt.get<eu.kanade.tachiyomi.data.profile.LocalProfileStore>().active.slot
                                .let { if (it == "legacy") "image_cache" else "image_cache_$it" },
                        ),
                    )
                    .maxSizeBytes(if (lowRam) 96L * 1024 * 1024 else 150L * 1024 * 1024)
                    .build()
            }

            val callFactoryLazy = lazy { Injekt.get<NetworkHelper>().client }
            components {
                // NetworkFetcher.Factory
                add(OkHttpNetworkFetcherFactory(callFactoryLazy::value))
                // Decoder.Factory
                add(TachiyomiImageDecoder.Factory())
                // Fetcher.Factory
                add(BufferedSourceFetcher.Factory())
                add(MangaCoverFetcher.MangaFactory(callFactoryLazy))
                add(MangaCoverFetcher.MangaCoverFactory(callFactoryLazy))
                add(AnimeImageFetcher.AnimeFactory(callFactoryLazy))
                add(AnimeImageFetcher.AnimeCoverFactory(callFactoryLazy))
                // Keyer
                add(AnimeKeyer())
                add(MangaKeyer())
                add(AnimeCoverKeyer())
                add(MangaCoverKeyer())
            }

            crossfade((300 * this@App.animatorDurationScale).toInt())
            allowRgb565(lowRam)
            if (networkPreferences.verboseLogging().get()) logger(DebugLogger())

            // Coil spawns a new thread for every image load by default
            fetcherCoroutineContext(Dispatchers.IO.limitedParallelism(if (lowRam) 4 else 6))
            decoderCoroutineContext(Dispatchers.IO.limitedParallelism(if (lowRam) 2 else 3))
        }
            .build()
            .also { imageLoaderInstance = it }
    }

    override fun onStart(owner: LifecycleOwner) {
        SecureActivityDelegate.onApplicationStart()
        runCatching {
            Injekt.get<eu.kanade.tachiyomi.data.ytie.YtieBehaviouralEngine>().onAppStartOrForeground()
        }
        val now = SystemClock.elapsedRealtime()
        val lastEnqueue = lastWorkerEnqueueMonoMs
        if (lastEnqueue >= 0L && now - lastEnqueue < WORKER_ENQUEUE_THROTTLE_MS) {
            return
        }
        lastWorkerEnqueueMonoMs = now
        owner.lifecycle.coroutineScope.launch(Dispatchers.IO) {
            runCatching {
                eu.kanade.tachiyomi.data.contentsense.ContentEnrichmentWorker.enqueue(this@App)
            }
            runCatching {
                eu.kanade.tachiyomi.data.behavioursense.BehaviourSenseWorker.enqueue(this@App)
            }
            runCatching {
                eu.kanade.tachiyomi.data.tastefusion.TasteFusionWorker.enqueue(this@App)
            }.onFailure {
                logcat(LogPriority.ERROR, it) { "Failed to enqueue TasteFusionWorker on foreground" }
            }
            delay(1_500L)
            runCatching {
                val ytiePrefs = Injekt.get<eu.kanade.tachiyomi.data.ytie.YtiePreferences>()
                val trackerManager = Injekt.get<eu.kanade.tachiyomi.data.track.TrackerManager>()
                if (ytiePrefs.useTrackerTaste().get() && trackerManager.loggedInTrackers().isNotEmpty()) {
                    Injekt.get<eu.kanade.tachiyomi.data.ytie.tracker.TrackerTasteSyncService>()
                        .syncConnectedTrackers(force = false)
                }
            }.onFailure {
                logcat(LogPriority.WARN, it) { "Failed to sync tracker taste on foreground" }
            }
        }
    }

    override fun onStop(owner: LifecycleOwner) {
        SecureActivityDelegate.onApplicationStopped()
        runCatching {
            Injekt.get<eu.kanade.tachiyomi.data.ytie.YtieBehaviouralEngine>().onAppBackground()
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        when (level) {
            ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN,
            ComponentCallbacks2.TRIM_MEMORY_BACKGROUND,
            -> {
                runCatching { Injekt.get<eu.kanade.tachiyomi.data.prefetch.PrefetchManager>().cancelAll() }
                runCatching { imageLoaderInstance?.memoryCache?.let { it.trimToSize(it.maxSize / 2) } }
            }
            ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW,
            ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL,
            -> clearCachesOnMemoryPressure()
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        clearCachesOnMemoryPressure()
    }

    private fun clearCachesOnMemoryPressure() {
        runCatching { imageLoaderInstance?.memoryCache?.clear() }
        runCatching { Injekt.get<eu.kanade.tachiyomi.data.prefetch.PrefetchManager>().clearMemoryCaches() }
        runCatching { Injekt.get<eu.kanade.tachiyomi.data.tasterank.TasteRankCoordinator>().invalidateCache() }
        runCatching {
            Injekt.get<eu.kanade.tachiyomi.data.ytie.tracker.TrackerTasteSnapshotStore>().invalidateMemoryCache()
        }
    }

    override fun getPackageName(): String {
        try {
            // Override the value passed as X-Requested-With in WebView requests
            val stackTrace = Thread.currentThread().stackTrace
            val isChromiumCall = stackTrace.any { trace ->
                trace.className == "org.chromium.base.BuildInfo" &&
                    trace.methodName in CHROMIUM_BUILD_INFO_METHODS
            }

            if (isChromiumCall) return WebViewUtil.spoofedPackageName(applicationContext)
        } catch (_: Exception) {
        }

        return super.getPackageName()
    }

    private fun setupNotificationChannels() {
        try {
            Notifications.createChannels(this)
        } catch (e: Exception) {
            logcat(LogPriority.ERROR, e) { "Failed to modify notification channels" }
        }
    }

    private inner class DisableIncognitoReceiver : BroadcastReceiver() {
        private var registered = false

        override fun onReceive(context: Context, intent: Intent) {
            basePreferences.incognitoMode().set(false)
        }

        fun register() {
            if (!registered) {
                ContextCompat.registerReceiver(
                    this@App,
                    this,
                    IntentFilter(ACTION_DISABLE_INCOGNITO_MODE),
                    ContextCompat.RECEIVER_NOT_EXPORTED,
                )
                registered = true
            }
        }

        fun unregister() {
            if (registered) {
                unregisterReceiver(this)
                registered = false
            }
        }
    }

    companion object {
        private const val WORKER_ENQUEUE_THROTTLE_MS = 600_000L
        private val CHROMIUM_BUILD_INFO_METHODS = setOf("getAll", "getPackageName", "<init>")
    }
}

private const val ACTION_DISABLE_INCOGNITO_MODE = "tachi.action.DISABLE_INCOGNITO_MODE"
