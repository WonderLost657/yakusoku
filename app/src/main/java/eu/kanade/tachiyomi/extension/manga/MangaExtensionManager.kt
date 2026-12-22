// Adapted from Aniyomi 97414446b & PR #2403 (Apache-2.0). Lazy, profile-scoped and Android installer only.
package eu.kanade.tachiyomi.extension.manga

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import eu.kanade.domain.extension.manga.interactor.TrustMangaExtension
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.tachiyomi.extension.manga.api.MangaExtensionApi
import eu.kanade.tachiyomi.extension.manga.api.RepoCatalogDiagnostic
import eu.kanade.tachiyomi.extension.manga.api.approval
import eu.kanade.tachiyomi.extension.manga.model.MangaExtension
import eu.kanade.tachiyomi.extension.manga.model.MangaLoadFailure
import eu.kanade.tachiyomi.extension.manga.model.MangaLoadResult
import eu.kanade.tachiyomi.extension.manga.util.MangaExtensionLoader
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.all
import kotlinx.coroutines.flow.any
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.filterNot
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.scan
import kotlinx.coroutines.flow.singleOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import mihon.domain.extensionrepo.manga.repository.MangaExtensionRepoRepository
import mihon.domain.extensionrepo.model.ExtensionRepo
import tachiyomi.core.common.preference.getAndSet
import tachiyomi.domain.source.manga.model.StubMangaSource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.io.File

internal fun List<MangaExtension.Installed>.withoutConflicts(): List<MangaExtension.Installed> {
    val counts = flatMap { it.sources }.groupingBy { it.id }.eachCount()
    return filter { ext -> ext.sources.all { it.id != 0L && counts[it.id] == 1 } }
}

@Suppress("DEPRECATION")
class MangaExtensionManager(
    private val context: Context,
    private val preferences: SourcePreferences = Injekt.get(),
    private val trustExtension: TrustMangaExtension = Injekt.get(),
    private val createLoader: (String, ClassLoader) -> ClassLoader = MangaExtensionLoader::apkLoader,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val api = MangaExtensionApi()
    private val pm get() = context.packageManager
    private val repos by lazy { Injekt.get<MangaExtensionRepoRepository>() }
    private val ready = MutableStateFlow(false)
    val isInitialized = ready.asStateFlow()
    private val installed = MutableStateFlow(emptyList<MangaExtension.Installed>())
    val installedExtensionsFlow = installed.asStateFlow()
    private val available = MutableStateFlow(emptyList<MangaExtension.Available>())
    val availableExtensionsFlow = available.asStateFlow()
    private val unknown = MutableStateFlow(emptyList<MangaExtension.Untrusted>())
    val untrustedExtensionsFlow = unknown.asStateFlow()
    internal val blockedDiagnostics = MutableStateFlow(emptyMap<String, MangaLoadFailure>())
    internal val blocked = MutableStateFlow(emptyMap<String, String>())
    internal val repoDiagnostics = MutableStateFlow(emptyMap<String, RepoCatalogDiagnostic>())
    internal val versions = MutableStateFlow(emptyMap<String, Long>())
    private var started = false
    private var generation = 0L
    private var scan: Job? = null
    private val scanLock = Mutex()
    private val indexLock = Mutex()

    @Synchronized
    fun start() {
        if (started) return
        started = true
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }
        ContextCompat.registerReceiver(
            context,
            object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    val pkg = intent.data?.schemeSpecificPart ?: return
                    if (pkg in versions.value || !ready.value) {
                        if (intent.action == Intent.ACTION_PACKAGE_REMOVED) trustExtension.revoke(pkg)
                        refresh(pkg)
                    } else if (intent.action != Intent.ACTION_PACKAGE_REMOVED) {
                        scope.launch {
                            if (packageInfo(pkg)?.let(MangaExtensionLoader::isPackageAnExtension) == true) refresh(pkg)
                        }
                    }
                }
            },
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        refresh()
    }

    private fun packageInfo(pkg: String): PackageInfo? = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(MangaExtensionLoader.flags.toLong()))
        } else {
            pm.getPackageInfo(pkg, MangaExtensionLoader.flags)
        }
    } catch (_: PackageManager.NameNotFoundException) {
        null
    }

    private fun installedPackages(): List<PackageInfo> {
        val listFlags = PackageManager.GET_CONFIGURATIONS or PackageManager.MATCH_DISABLED_COMPONENTS
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getInstalledPackages(PackageManager.PackageInfoFlags.of(listFlags.toLong()))
        } else {
            pm.getInstalledPackages(listFlags)
        }
    }

    internal fun trust(extension: MangaExtension.Untrusted) {
        if (extension !in unknown.value) return
        with(extension) {
            trustExtension.trust(MangaExtensionLoader.identity(pkgName, versionCode, signatureHash, installedAt))
            refresh(pkgName)
        }
    }

    internal fun revoke(pkg: String) {
        trustExtension.revoke(pkg)
        refresh(pkg)
    }

    internal fun enable(pkg: String, enabled: Boolean) {
        preferences.disabledMangaExtensions().getAndSet { if (enabled) it - pkg else it + pkg }
        refresh(pkg)
    }

    @Synchronized
    internal fun refresh(changed: String? = null) {
        val ticket = ++generation
        scan?.cancel()
        installed.value = installed.value.filterNot { it.pkgName == changed }
        unknown.value = unknown.value.filterNot { it.pkgName == changed }
        scan = scope.launch {
            scanLock.withLock {
                try {
                    initExtensions(ticket)
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    synchronized(this@MangaExtensionManager) {
                        if (ticket == generation) {
                            installed.value = emptyList()
                            ready.value = true
                            scanError.value = true
                        }
                    }
                }
            }
        }
    }

    internal val scanError = MutableStateFlow(false)

    private suspend fun initExtensions(ticket: Long) {
        val extensions = mutableListOf<MangaLoadResult>()
        val diagnostics = mutableMapOf<String, MangaLoadFailure>()
        val packages = installedPackages().filter(MangaExtensionLoader::isPackageAnExtension)
        for (pkg in packages.map { it.packageName }) {
            currentCoroutineContext().ensureActive()
            try {
                val info = packageInfo(pkg) ?: continue
                when {
                    info.applicationInfo?.enabled != true ->
                        diagnostics[pkg] = MangaLoadFailure.ExtensionDisabled(bySystem = true)
                    pkg in preferences.disabledMangaExtensions().get() ->
                        diagnostics[pkg] = MangaLoadFailure.ExtensionDisabled(bySystem = false)
                    else -> {
                        val result = MangaExtensionLoader.loadMangaExtension(
                            context,
                            info,
                            trustExtension,
                            createLoader,
                        )
                        when (result) {
                            is MangaLoadResult.Error -> diagnostics[pkg] = result.failure
                            is MangaLoadResult.Success, is MangaLoadResult.Untrusted -> {
                                if (packageInfo(pkg)?.lastUpdateTime == info.lastUpdateTime) {
                                    extensions += result
                                }
                            }
                        }
                    }
                }
            } catch (error: Throwable) {
                if (error is CancellationException || error is VirtualMachineError) throw error
                diagnostics[pkg] = MangaLoadFailure.ExtensionInitFailure(
                    "Extension initialization failed (${error.javaClass.simpleName}).",
                )
            }
        }
        val loaded = extensions.filterIsInstance<MangaLoadResult.Success>().map { it.extension }
        val accepted = loaded.withoutConflicts()
        loaded.filterNot { it in accepted }.forEach {
            diagnostics[it.pkgName] = MangaLoadFailure.SourceConflict(
                "Duplicate source ID conflicts with another installed extension.",
            )
        }
        synchronized(this) {
            if (ticket != generation) return
            installed.value = accepted
            unknown.value = extensions.filterIsInstance<MangaLoadResult.Untrusted>().map { it.extension }
            blockedDiagnostics.value = diagnostics
            blocked.value = diagnostics.mapValues { (_, failure) -> failure.userMessage }
            versions.value = packages.associate { it.packageName to PackageInfoCompat.getLongVersionCode(it) }
            scanError.value = false
            ready.value = true
        }
    }

    internal fun approveRepo(repo: ExtensionRepo, approved: Boolean) {
        preferences.approvedMangaRepos().getAndSet { if (approved) it + repo.approval() else it - repo.approval() }
        available.value = available.value.filterNot { it.repoUrl == repo.baseUrl }
        if (!approved) {
            repoDiagnostics.value = repoDiagnostics.value - repo.baseUrl
        }
    }

    internal fun approved(repo: ExtensionRepo) = repo.approval() in preferences.approvedMangaRepos().get()

    suspend fun findAvailableExtensions(): Int = withContext(Dispatchers.IO) {
        indexLock.withLock {
            var failures = 0
            val diagnostics = mutableMapOf<String, RepoCatalogDiagnostic>()
            val extensions = repos.getAll().filter(::approved).flatMap { repo ->
                try {
                    val result = api.getExtensionsWithDiagnostics(repo)
                    if (approved(repo)) {
                        diagnostics[repo.baseUrl] = result.diagnostic
                        result.extensions
                    } else {
                        emptyList()
                    }
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    failures++
                    emptyList()
                }
            }
            available.value = extensions.groupBy { it.pkgName }.values.mapNotNull { it.singleOrNull() }
            repoDiagnostics.value = diagnostics
            failures
        }
    }

    internal suspend fun installer(extension: MangaExtension.Available): Intent = withContext(Dispatchers.IO) {
        val repo = requireNotNull(repos.getRepo(extension.repoUrl))
        require(approved(repo) && extension in available.value)
        val file = File.createTempFile("manga-", ".apk", context.cacheDir)
        try {
            api.download(extension, file)
            val archiveFlags = MangaExtensionLoader.flags
            val archive = requireNotNull(
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageArchiveInfo(file.path, PackageManager.PackageInfoFlags.of(archiveFlags.toLong()))
                } else {
                    pm.getPackageArchiveInfo(file.path, archiveFlags)
                },
            )
            val existing = packageInfo(extension.pkgName)
            require(validArchive(archive, existing, extension, repo))
            require(approved(repo) && repos.getRepo(extension.repoUrl) == repo && extension in available.value)
            Intent(Intent.ACTION_VIEW).apply {
                val uri = FileProvider.getUriForFile(context, context.packageName + ".provider", file)
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } catch (error: Throwable) {
            file.delete()
            throw error
        }
    }

    fun getExtensionPackage(sourceId: Long): String? {
        return installedExtensionsFlow.value.find { extension ->
            extension.sources.any { it.id == sourceId }
        }
            ?.pkgName
    }

    fun getExtensionPackageAsFlow(sourceId: Long): Flow<String?> {
        return installedExtensionsFlow.map { extensions ->
            extensions.find { extension ->
                extension.sources.any { it.id == sourceId }
            }
                ?.pkgName
        }
    }

    fun getAppIconForSource(sourceId: Long): Drawable? =
        installed.value.find { ext -> ext.sources.any { it.id == sourceId } }?.icon

    fun getSourceData(id: Long): StubMangaSource? =
        available.value.flatMap { it.sources }.find { it.id == id }?.toStubSource()
}

internal fun validArchive(
    archive: PackageInfo,
    existing: PackageInfo?,
    extension: MangaExtension.Available,
    repo: ExtensionRepo,
): Boolean {
    val signer = MangaExtensionLoader.signer(archive) ?: return false
    val check =
        MangaExtensionLoader.inspectCompatibility(archive) as? MangaExtensionLoader.CompatibilityCheck.Compatible
            ?: return false
    return check.libVersion == extension.libVersion &&
        archive.packageName == extension.pkgName &&
        archive.versionName == extension.versionName &&
        PackageInfoCompat.getLongVersionCode(archive) == extension.versionCode &&
        repo.baseUrl == extension.repoUrl &&
        signer.equals(repo.signingKeyFingerprint, ignoreCase = true) &&
        (
            existing == null ||
                existing.packageName == archive.packageName &&
                MangaExtensionLoader.isPackageAnExtension(existing) &&
                MangaExtensionLoader.signer(existing) == signer &&
                extension.versionCode > PackageInfoCompat.getLongVersionCode(existing)
            )
}
