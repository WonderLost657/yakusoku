// Adapted from Aniyomi 97414446b (Apache-2.0). Shared APKs only, explicit per-build trust.
package eu.kanade.tachiyomi.extension.manga.util

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.pm.PackageInfoCompat
import dalvik.system.PathClassLoader
import eu.kanade.domain.extension.manga.interactor.TrustMangaExtension
import eu.kanade.tachiyomi.extension.manga.model.MangaExtension
import eu.kanade.tachiyomi.extension.manga.model.MangaLoadResult
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.MangaSource
import eu.kanade.tachiyomi.source.SourceFactory
import eu.kanade.tachiyomi.util.lang.Hash
import eu.kanade.tachiyomi.util.system.ChildFirstPathClassLoader
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat

@Suppress("DEPRECATION")
internal object MangaExtensionLoader {
    private const val EXTENSION_FEATURE = "tachiyomi.extension"
    private const val METADATA_SOURCE_CLASS = "tachiyomi.extension.class"
    private const val METADATA_SOURCE_FACTORY = "tachiyomi.extension.factory"
    private const val METADATA_NSFW = "tachiyomi.extension.nsfw"
    const val LIB_VERSION_MIN = 1.4
    const val LIB_VERSION_MAX = 1.5

    fun supportsLibraryVersion(libVersion: Double): Boolean = libVersion in LIB_VERSION_MIN..LIB_VERSION_MAX

    @Suppress("DEPRECATION")
    private val PACKAGE_FLAGS = PackageManager.GET_CONFIGURATIONS or
        PackageManager.GET_META_DATA or
        PackageManager.GET_SIGNATURES or
        (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) PackageManager.GET_SIGNING_CERTIFICATES else 0)

    val flags = PACKAGE_FLAGS or PackageManager.MATCH_DISABLED_COMPONENTS
    fun isPackageAnExtension(info: PackageInfo) = info.reqFeatures.orEmpty().any { it.name == EXTENSION_FEATURE }

    fun signer(info: PackageInfo): String? {
        val certificates = if (Build.VERSION.SDK_INT >= 28) info.signingInfo?.apkContentsSigners else info.signatures
        return certificates?.singleOrNull()?.let { Hash.sha256(it.toByteArray()) }
    }

    fun apiVersion(version: String?): Double? = version?.takeIf { it.matches(Regex("""1\.[45]\.\d+""")) }
        ?.substringBeforeLast('.')?.toDoubleOrNull()

    fun compatible(info: PackageInfo): Boolean {
        val metadata = info.applicationInfo?.metaData ?: return false
        return isPackageAnExtension(info) && apiVersion(info.versionName) != null &&
            PackageInfoCompat.getLongVersionCode(info) > 0 && info.packageName.isNotBlank() &&
            metadata.get(METADATA_NSFW) == 0 &&
            metadata.getString(METADATA_SOURCE_CLASS)?.split(';')?.all { it.isNotBlank() } == true
    }

    fun identity(pkg: String, code: Long, signer: String, updated: Long) = "$pkg:$code:$signer:$updated"

    fun apkLoader(path: String, parent: ClassLoader) = ChildFirstPathClassLoader(path, null, parent)

    private fun instantiate(name: String, loader: ClassLoader): List<MangaSource> {
        val type = Class.forName(name, false, loader)
        require(type.classLoader === loader)
        require(MangaSource::class.java.isAssignableFrom(type) || SourceFactory::class.java.isAssignableFrom(type))
        return when (val obj = type.getDeclaredConstructor().newInstance()) {
            is MangaSource -> listOf(obj)
            is SourceFactory -> obj.createSources()
            else -> error("Unknown source class type: ${obj.javaClass}")
        }
    }

    fun loadMangaExtension(
        context: Context,
        pkgInfo: PackageInfo,
        trust: TrustMangaExtension,
        createLoader: (String, ClassLoader) -> ClassLoader = ::apkLoader,
    ): MangaLoadResult {
        if (!compatible(pkgInfo)) return MangaLoadResult.Error
        val pkgManager = context.packageManager
        val appInfo = pkgInfo.applicationInfo!!
        val pkgName = pkgInfo.packageName

        val extName = pkgManager.getApplicationLabel(appInfo).toString().substringAfter(
            "Tachiyomi: ",
        )
        val versionName = pkgInfo.versionName
        val versionCode = PackageInfoCompat.getLongVersionCode(pkgInfo)
        val libVersion = apiVersion(versionName) ?: return MangaLoadResult.Error
        val signature = signer(pkgInfo) ?: return MangaLoadResult.Error
        if (!trust.isTrusted(identity(pkgName, versionCode, signature, pkgInfo.lastUpdateTime))) {
            return MangaLoadResult.Untrusted(
                MangaExtension.Untrusted(extName, pkgName, versionName!!, versionCode, libVersion, signature, pkgInfo.lastUpdateTime),
            )
        }
        val classLoader = try {
            createLoader(appInfo.sourceDir, context.classLoader)
        } catch (e: Exception) {
            logcat(LogPriority.ERROR, e) { "Extension load error: $extName ($pkgName)" }
            return MangaLoadResult.Error
        }

        val sources = appInfo.metaData.getString(METADATA_SOURCE_CLASS)!!
            .split(";")
            .map {
                val sourceClass = it.trim()
                if (sourceClass.startsWith(".")) {
                    pkgInfo.packageName + sourceClass
                } else {
                    sourceClass
                }
            }
            .flatMap {
                try {
                    instantiate(it, classLoader)
                } catch (e: LinkageError) {
                    instantiate(it, PathClassLoader(appInfo.sourceDir, null, context.classLoader))
                }
            }

        if (sources.isEmpty() || sources.any {
                it !is CatalogueSource || it.id == 0L || it.lang.isBlank() || it.name.isBlank()
            } || sources.distinctBy { it.id }.size != sources.size
        ) return MangaLoadResult.Error
        val langs = sources.filterIsInstance<CatalogueSource>()
            .map { it.lang }
            .toSet()
        val lang = when (langs.size) {
            0 -> ""
            1 -> langs.first()
            else -> "all"
        }

        val extension = MangaExtension.Installed(
            name = extName,
            pkgName = pkgName,
            versionName = versionName!!,
            versionCode = versionCode,
            libVersion = libVersion,
            lang = lang,
            isNsfw = false,
            sources = sources,
            pkgFactory = appInfo.metaData.getString(METADATA_SOURCE_FACTORY),
            icon = runCatching { appInfo.loadIcon(pkgManager) }.getOrNull(),
            isShared = true,
        )
        return MangaLoadResult.Success(extension)
    }

}
