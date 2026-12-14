package eu.kanade.tachiyomi.extension.manga

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.core.content.pm.PackageInfoCompat
import androidx.core.content.FileProvider
import dalvik.system.PathClassLoader
import eu.kanade.domain.extension.manga.interactor.TrustMangaExtension
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.tachiyomi.BuildConfig
import eu.kanade.tachiyomi.extension.manga.model.MangaExtension
import eu.kanade.tachiyomi.source.MangaSource
import eu.kanade.tachiyomi.source.SourceFactory
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import tachiyomi.domain.source.manga.model.StubMangaSource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.io.File
import java.security.MessageDigest

internal data class MangaInstallation(
    val apk: MangaPackage? = null,
    val status: String = "Checking installation",
    val trusted: Boolean = false,
    val enabled: Boolean = false,
    val canTrust: Boolean = false,
)

@Suppress("DEPRECATION")
class MangaExtensionManager(
    private val context: Context,
    private val preferences: SourcePreferences = Injekt.get(),
    private val trust: TrustMangaExtension = Injekt.get(),
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val ready = MutableStateFlow(false)
    val isInitialized = ready.asStateFlow()
    private val installed = MutableStateFlow(emptyList<MangaExtension.Installed>())
    val installedExtensionsFlow = installed.asStateFlow()
    val availableExtensionsFlow = MutableStateFlow(emptyList<MangaExtension.Available>()).asStateFlow()
    private val unknown = MutableStateFlow(emptyList<MangaExtension.Untrusted>())
    val untrustedExtensionsFlow = unknown.asStateFlow()
    private val state = MutableStateFlow(MangaInstallation())
    internal val installation = state.asStateFlow()
    private val pm get() = context.packageManager
    private val flags = PackageManager.GET_CONFIGURATIONS or PackageManager.GET_META_DATA or
        PackageManager.MATCH_DISABLED_COMPONENTS or if (Build.VERSION.SDK_INT >= 28) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            PackageManager.GET_SIGNATURES
        }
    private val hostSigner by lazy { pm.getPackageInfo(context.packageName, flags).signer() }
    private var started = false
    private var generation = 0L
    private var scan: Job? = null

    @Synchronized
    fun start() {
        if (started) return
        started = true
        if (BuildConfig.DEBUG) {
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_PACKAGE_ADDED)
                addAction(Intent.ACTION_PACKAGE_CHANGED)
                addAction(Intent.ACTION_PACKAGE_REMOVED)
                addAction(Intent.ACTION_PACKAGE_REPLACED)
                addDataScheme("package")
            }
            ContextCompat.registerReceiver(context, object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    if (intent.data?.schemeSpecificPart != FIXTURE) return
                    if (intent.action == Intent.ACTION_PACKAGE_REMOVED) trust.revokeAll()
                    refresh()
                }
            }, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        }
        refresh()
    }

    @Synchronized
    internal fun approve(identity: String) {
        if (!state.value.canTrust || state.value.apk?.identity != identity) return
        trust.trust(identity)
        preferences.mangaExtensionEnabled().set(true)
        refresh()
    }

    @Synchronized
    internal fun revoke() {
        trust.revokeAll()
        refresh()
    }

    @Synchronized
    internal fun enable(enabled: Boolean) {
        preferences.mangaExtensionEnabled().set(enabled)
        refresh()
    }

    @Synchronized
    internal fun refresh() {
        val ticket = ++generation
        scan?.cancel()
        ready.value = false
        installed.value = emptyList()
        unknown.value = emptyList()
        state.value = MangaInstallation()
        scan = scope.launch {
            var extension: MangaExtension.Installed? = null
            var apk: MangaPackage? = null
            val result = try {
                if (!BuildConfig.DEBUG) {
                    MangaInstallation(status = "No approved manga providers")
                } else {
                    val info = pm.getPackageInfo(FIXTURE, flags)
                    val pkg = info.describe()
                    apk = pkg
                    val problem = pkg.problem(BuildConfig.DEBUG, hostSigner)
                    val enabled = preferences.mangaExtensionEnabled().get()
                    when {
                        problem != null -> MangaInstallation(pkg, problem)
                        !trust.isTrusted(pkg.identity) -> MangaInstallation(pkg, "Trust required", canTrust = true)
                        !enabled -> MangaInstallation(pkg, "Disabled", trusted = true)
                        else -> {
                            val sources = load(info)
                            check(pm.getPackageInfo(FIXTURE, flags).describe() == pkg)
                            extension = MangaExtension.Installed(
                                sources.single().name, pkg.name, pkg.version, pkg.code, 1.5, "en", false,
                                null, sources, null, isShared = true,
                            )
                            MangaInstallation(pkg, "Enabled", trusted = true, enabled = true)
                        }
                    }
                }
            } catch (_: PackageManager.NameNotFoundException) {
                MangaInstallation(status = "No approved package installed")
            } catch (error: Throwable) {
                if (error is CancellationException || error is VirtualMachineError) throw error
                MangaInstallation(apk, "Incompatible package", trusted = apk?.let { trust.isTrusted(it.identity) } == true)
            }
            synchronized(this@MangaExtensionManager) {
                if (ticket != generation) return@launch
                if (result.apk == null || (!result.trusted && !result.canTrust)) trust.revokeAll()
                if (result.canTrust) {
                    val pkg = checkNotNull(result.apk)
                    unknown.value = listOf(MangaExtension.Untrusted(pkg.name, pkg.name, pkg.version, pkg.code, 1.5, pkg.signer!!))
                }
                installed.value = listOfNotNull(extension)
                state.value = result
                ready.value = true
            }
        }
    }

    private fun load(info: PackageInfo): List<MangaSource> {
        val loader = PathClassLoader(info.applicationInfo!!.sourceDir, context.classLoader)
        val type = Class.forName(ENTRY, false, loader)
        require(type.classLoader === loader)
        return validateSources(when (val instance = type.getDeclaredConstructor().newInstance()) {
            is SourceFactory -> instance.createSources()
            is MangaSource -> listOf(instance)
            else -> error("Unsupported manga API")
        })
    }

    private fun PackageInfo.signer(): String? {
        val certificates = if (Build.VERSION.SDK_INT >= 28) signingInfo?.apkContentsSigners else signatures
        val certificate = certificates?.singleOrNull() ?: return null
        return MessageDigest.getInstance("SHA-256").digest(certificate.toByteArray()).joinToString("") { "%02x".format(it) }
    }

    private fun PackageInfo.describe() = MangaPackage(
        packageName, versionName.orEmpty(), PackageInfoCompat.getLongVersionCode(this), signer(), lastUpdateTime,
        applicationInfo?.enabled == true && splitNames.isNullOrEmpty(),
        reqFeatures?.any { it.name == "tachiyomi.extension" } == true,
        applicationInfo?.metaData?.getString("tachiyomi.extension.class"),
        applicationInfo?.metaData?.get("tachiyomi.extension.nsfw"),
    )

    internal suspend fun installer(uri: Uri): Intent = withContext(Dispatchers.IO) {
        require(BuildConfig.DEBUG && uri.scheme == "content")
        val file = File.createTempFile("manga-", ".apk", context.cacheDir)
        try {
            context.contentResolver.openInputStream(uri)!!.use { input ->
                file.outputStream().use { output ->
                    val buffer = ByteArray(8192)
                    var size = 0
                    while (true) {
                        ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        size += count
                        require(size <= 16 * 1024 * 1024)
                        output.write(buffer, 0, count)
                    }
                }
            }
            val pkg = pm.getPackageArchiveInfo(file.path, flags)!!.describe()
            require(pkg.problem(BuildConfig.DEBUG, hostSigner) == null)
            state.value.apk?.let { require(it.signer == pkg.signer && pkg.code > it.code) }
            Intent(Intent.ACTION_VIEW).apply {
                val content = FileProvider.getUriForFile(context, context.packageName + ".provider", file)
                setDataAndType(content, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } catch (error: Throwable) {
            file.delete()
            throw error
        }
    }

    fun getExtensionPackage(sourceId: Long) = installed.value.firstOrNull { ext -> ext.sources.any { it.id == sourceId } }?.pkgName
    fun getExtensionPackageAsFlow(sourceId: Long) = installed.map { getExtensionPackage(sourceId) }
    fun getAppIconForSource(sourceId: Long): Drawable? = installed.value.firstOrNull { it.pkgName == getExtensionPackage(sourceId) }?.icon
    fun getSourceData(id: Long): StubMangaSource? = availableExtensionsFlow.value.flatMap { it.sources }.find { it.id == id }?.toStubSource()
}
