// Adapted from Aniyomi 97414446b & PR #2403 (Apache-2.0). Shared APKs only, explicit per-build trust.
package eu.kanade.tachiyomi.extension.manga.util

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.core.content.pm.PackageInfoCompat
import dalvik.system.PathClassLoader
import eu.kanade.domain.extension.manga.interactor.TrustMangaExtension
import eu.kanade.tachiyomi.extension.manga.model.MangaExtension
import eu.kanade.tachiyomi.extension.manga.model.MangaLoadFailure
import eu.kanade.tachiyomi.extension.manga.model.MangaLoadResult
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.MangaSource
import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.source.SourceFactory
import eu.kanade.tachiyomi.source.model.FilterList
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.util.lang.Hash
import eu.kanade.tachiyomi.util.system.ChildFirstPathClassLoader
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat

@Suppress("DEPRECATION")
@SuppressLint("PackageManagerGetSignatures")
internal object MangaExtensionLoader {
    private const val EXTENSION_FEATURE = "tachiyomi.extension"
    private const val METADATA_SOURCE_CLASS = "tachiyomi.extension.class"
    private const val METADATA_SOURCE_FACTORY = "tachiyomi.extension.factory"
    private const val METADATA_NSFW = "tachiyomi.extension.nsfw"
    private const val METADATA_NAME = "tachiyomix.name"
    private const val METADATA_EXTENSION_LIB = "tachiyomix.extensionLib"
    private const val METADATA_CONTENT_WARNING = "tachiyomix.contentWarning"

    const val LIB_VERSION_MIN = 1.4
    const val LIB_VERSION_MAX = 1.6
    private val SUPPORTED_LIB_VERSIONS = setOf(1.4, 1.5, 1.6)
    private val VERSION_NAME_REGEX = Regex("""(\d+\.\d+)\.\d+""")
    private val EXTENSION_LIB_REGEX = Regex("""\d+\.\d+""")

    fun supportsLibraryVersion(libVersion: Double): Boolean = libVersion in SUPPORTED_LIB_VERSIONS

    @Suppress("DEPRECATION")
    private val PACKAGE_FLAGS = PackageManager.GET_CONFIGURATIONS or
        PackageManager.GET_META_DATA or
        PackageManager.GET_SIGNATURES or
        (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) PackageManager.GET_SIGNING_CERTIFICATES else 0)

    val flags = PACKAGE_FLAGS or PackageManager.MATCH_DISABLED_COMPONENTS

    fun isPackageAnExtension(info: PackageInfo): Boolean =
        info.reqFeatures.orEmpty().any { it.name == EXTENSION_FEATURE }

    fun signer(info: PackageInfo): String? {
        val certificates = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = info.signingInfo ?: return null
            if (signingInfo.hasMultipleSigners()) {
                signingInfo.apkContentsSigners
            } else {
                signingInfo.apkContentsSigners ?: signingInfo.signingCertificateHistory
            }
        } else {
            info.signatures
        }
        return certificates?.singleOrNull()?.let { Hash.sha256(it.toByteArray()) }
    }

    /**
     * Parses a versionName like "1.6.7" and returns the library version only when valid and supported.
     */
    fun apiVersion(version: String?): Double? {
        val parsed = parseVersionNameLib(version) ?: return null
        return parsed.takeIf(::supportsLibraryVersion)
    }

    internal fun parseVersionNameLib(version: String?): Double? {
        val raw = version?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val match = VERSION_NAME_REGEX.matchEntire(raw) ?: return null
        return parseLibrary(match.groupValues[1])
    }

    internal fun parseLibrary(raw: String): Double? = EXTENSION_LIB_REGEX.matchEntire(raw)?.value
        ?.toDoubleOrNull()?.takeIf { it.toString() == raw }

    internal fun resolveLibVersion(metadata: Bundle?, versionName: String?): LibVersionCheck {
        val metaRaw = metadata?.get(METADATA_EXTENSION_LIB)?.toString()?.trim()
        if (!metaRaw.isNullOrEmpty()) {
            val parsedMeta = parseLibrary(metaRaw)
                ?: return LibVersionCheck.Malformed("Malformed $METADATA_EXTENSION_LIB metadata")
            return if (supportsLibraryVersion(parsedMeta)) {
                LibVersionCheck.Supported(parsedMeta)
            } else {
                LibVersionCheck.Unsupported(parsedMeta)
            }
        }

        if (versionName.isNullOrBlank()) {
            return LibVersionCheck.Malformed("Missing package versionName.")
        }
        val parsedVersion = parseVersionNameLib(versionName)
            ?: return LibVersionCheck.Malformed("Malformed extension versionName")
        return if (supportsLibraryVersion(parsedVersion)) {
            LibVersionCheck.Supported(parsedVersion)
        } else {
            LibVersionCheck.Unsupported(parsedVersion)
        }
    }

    internal fun evaluateContentDeclaration(metadata: Bundle): MangaLoadFailure? {
        val hasNsfw = metadata.containsKey(METADATA_NSFW)
        val hasContentWarning = metadata.containsKey(METADATA_CONTENT_WARNING)
        if (!hasNsfw && !hasContentWarning) {
            return MangaLoadFailure.MissingRequiredMetadata(
                "Missing required content declaration ($METADATA_NSFW or $METADATA_CONTENT_WARNING).",
            )
        }
        val nsfwValue = if (hasNsfw) {
            when (val raw = metadata.get(METADATA_NSFW)) {
                is Int -> raw
                is String -> raw.trim().toIntOrNull()
                else -> null
            } ?: return MangaLoadFailure.MissingRequiredMetadata("Invalid $METADATA_NSFW metadata format.")
        } else {
            0
        }
        val contentWarningValue = if (hasContentWarning) {
            when (val raw = metadata.get(METADATA_CONTENT_WARNING)) {
                is Int -> raw
                is String -> raw.trim().toIntOrNull()
                else -> null
            } ?: return MangaLoadFailure.MissingRequiredMetadata("Invalid $METADATA_CONTENT_WARNING metadata format.")
        } else {
            0
        }

        if (nsfwValue != 0 || contentWarningValue != 0) {
            return MangaLoadFailure.ContentRestriction(
                "Blocked by content restriction (mature or mixed-content manga extensions are not permitted).",
            )
        }
        return null
    }

    internal fun inspectCompatibility(info: PackageInfo): CompatibilityCheck {
        if (!isPackageAnExtension(info)) {
            return CompatibilityCheck.Incompatible(
                MangaLoadFailure.InvalidPackage("Missing required extension feature ($EXTENSION_FEATURE)."),
            )
        }
        if (info.packageName.isNullOrBlank()) {
            return CompatibilityCheck.Incompatible(
                MangaLoadFailure.InvalidPackage("Extension package name is missing."),
            )
        }
        if (PackageInfoCompat.getLongVersionCode(info) <= 0L) {
            return CompatibilityCheck.Incompatible(
                MangaLoadFailure.InvalidPackage("Extension versionCode must be positive."),
            )
        }
        val appInfo = info.applicationInfo ?: return CompatibilityCheck.Incompatible(
            MangaLoadFailure.InvalidPackage("Missing Android application metadata."),
        )
        val metadata = appInfo.metaData ?: return CompatibilityCheck.Incompatible(
            MangaLoadFailure.MissingRequiredMetadata("Missing AndroidManifest <meta-data> declarations."),
        )
        val libVersion = when (val versionCheck = resolveLibVersion(metadata, info.versionName)) {
            is LibVersionCheck.Supported -> versionCheck.version
            is LibVersionCheck.Unsupported -> return CompatibilityCheck.Incompatible(
                MangaLoadFailure.UnsupportedApiVersion(versionCheck.version),
            )
            is LibVersionCheck.Malformed -> return CompatibilityCheck.Incompatible(
                MangaLoadFailure.InvalidPackage(versionCheck.detail),
            )
        }
        val sourceClasses = parseSourceClasses(metadata, info.packageName)
        if (sourceClasses.isEmpty()) {
            return CompatibilityCheck.Incompatible(
                MangaLoadFailure.MissingRequiredMetadata("Missing or blank $METADATA_SOURCE_CLASS metadata."),
            )
        }
        evaluateContentDeclaration(metadata)?.let { failure ->
            return CompatibilityCheck.Incompatible(failure)
        }
        val signature = signer(info) ?: return CompatibilityCheck.Incompatible(
            MangaLoadFailure.InvalidPackage("Missing or multiple signing certificates."),
        )
        return CompatibilityCheck.Compatible(
            libVersion = libVersion,
            sourceClasses = sourceClasses,
            signatureHash = signature,
        )
    }

    fun compatible(info: PackageInfo): Boolean = inspectCompatibility(info) is CompatibilityCheck.Compatible

    fun identity(pkg: String, code: Long, signer: String, updated: Long) = "$pkg:$code:$signer:$updated"

    fun apkLoader(path: String, parent: ClassLoader) = ChildFirstPathClassLoader(path, null, parent)

    private fun parseSourceClasses(metadata: Bundle, packageName: String): List<String> {
        val raw = metadata.getString(METADATA_SOURCE_CLASS) ?: return emptyList()
        val entries = raw.split(';').map { it.trim() }
        if (entries.isEmpty() || entries.any { it.isEmpty() }) return emptyList()
        return entries.map { sourceClass ->
            if (sourceClass.startsWith(".")) packageName + sourceClass else sourceClass
        }
    }

    private fun instantiate(name: String, loader: ClassLoader): List<CatalogueSource> {
        val type = Class.forName(name, false, loader)
        require(type.classLoader === loader) { "Class $name was not loaded from extension classloader." }
        val isSupportedType = Source::class.java.isAssignableFrom(type) ||
            MangaSource::class.java.isAssignableFrom(type) ||
            SourceFactory::class.java.isAssignableFrom(type)
        if (!isSupportedType) {
            throw UnsupportedInterfaceException(
                "Entry class ${type.simpleName} does not implement Source, MangaSource, or SourceFactory.",
            )
        }
        return when (val obj = type.getDeclaredConstructor().newInstance()) {
            is SourceFactory -> obj.createSources().map(::adaptSource)
            is Source -> listOf(adaptSource(obj))
            else -> throw UnsupportedInterfaceException(
                "Instance of ${obj.javaClass.simpleName} does not implement Source or SourceFactory.",
            )
        }
    }

    private fun adaptSource(source: Source): CatalogueSource {
        return when (source) {
            is CatalogueSource -> source
            is MangaSource -> object : CatalogueSource, MangaSource by source {
                override val lang: String = source.lang.ifBlank { "und" }
                override val supportsLatest: Boolean = false
                override fun getFilterList(): FilterList = FilterList()
            }
            else -> object : CatalogueSource {
                override val id: Long = source.id
                override val name: String = source.name
                override val lang: String = "und"
                override val supportsLatest: Boolean = source.supportsLatest
                override fun getFilterList(): FilterList = source.getFilterList()
                override suspend fun getPopularManga(page: Int) = source.getPopularManga(page)
                override suspend fun getLatestUpdates(page: Int) = source.getLatestUpdates(page)
                override suspend fun getSearchManga(page: Int, query: String, filters: FilterList) =
                    source.getSearchManga(page, query, filters)
                override suspend fun getMangaUpdate(
                    manga: SManga,
                    chapters: List<SChapter>,
                    fetchDetails: Boolean,
                    fetchChapters: Boolean,
                ) = source.getMangaUpdate(manga, chapters, fetchDetails, fetchChapters)
                override suspend fun getMangaDetails(manga: SManga): SManga =
                    source.getMangaUpdate(manga, emptyList(), fetchDetails = true, fetchChapters = false).manga
                override suspend fun getChapterList(manga: SManga): List<SChapter> =
                    source.getMangaUpdate(manga, emptyList(), fetchDetails = false, fetchChapters = true).chapters
                override suspend fun getPageList(chapter: SChapter) = source.getPageList(chapter)
            }
        }
    }

    fun loadMangaExtension(
        context: Context,
        pkgInfo: PackageInfo,
        trust: TrustMangaExtension,
        createLoader: (String, ClassLoader) -> ClassLoader = ::apkLoader,
    ): MangaLoadResult {
        val compatibility = when (val check = inspectCompatibility(pkgInfo)) {
            is CompatibilityCheck.Compatible -> check
            is CompatibilityCheck.Incompatible -> return MangaLoadResult.Error(check.failure)
        }
        val pkgManager = context.packageManager
        val appInfo = pkgInfo.applicationInfo!!
        val pkgName = pkgInfo.packageName
        val metadata = appInfo.metaData!!

        val extName = metadata.getString(METADATA_NAME)?.takeIf { it.isNotBlank() }
            ?: pkgManager.getApplicationLabel(appInfo).toString().substringAfter("Tachiyomi: ")
        val versionName = pkgInfo.versionName!!
        val versionCode = PackageInfoCompat.getLongVersionCode(pkgInfo)
        val libVersion = compatibility.libVersion
        val signature = compatibility.signatureHash

        if (!trust.isTrusted(identity(pkgName, versionCode, signature, pkgInfo.lastUpdateTime))) {
            return MangaLoadResult.Untrusted(
                MangaExtension.Untrusted(
                    name = extName,
                    pkgName = pkgName,
                    versionName = versionName,
                    versionCode = versionCode,
                    libVersion = libVersion,
                    signatureHash = signature,
                    installedAt = pkgInfo.lastUpdateTime,
                ),
            )
        }

        val classLoader = try {
            createLoader(appInfo.sourceDir, context.classLoader)
        } catch (e: Throwable) {
            if (e is VirtualMachineError) throw e
            logcat(LogPriority.ERROR, e) { "Extension classloader error: $extName ($pkgName)" }
            return MangaLoadResult.Error(
                MangaLoadFailure.ExtensionInitFailure(
                    "Failed to initialize extension classloader (${e.javaClass.simpleName}).",
                ),
            )
        }

        val sources = try {
            compatibility.sourceClasses.flatMap { className ->
                try {
                    instantiate(className, classLoader)
                } catch (_: LinkageError) {
                    instantiate(className, PathClassLoader(appInfo.sourceDir, null, context.classLoader))
                }
            }
        } catch (e: UnsupportedInterfaceException) {
            return MangaLoadResult.Error(MangaLoadFailure.UnsupportedSourceInterface(e.message ?: "Unsupported source interface."))
        } catch (e: Throwable) {
            if (e is VirtualMachineError) throw e
            logcat(LogPriority.ERROR, e) { "Extension instantiation error: $extName ($pkgName)" }
            return MangaLoadResult.Error(
                MangaLoadFailure.ExtensionInitFailure(sanitizeFailureMessage(e)),
            )
        }

        if (sources.isEmpty()) {
            return MangaLoadResult.Error(
                MangaLoadFailure.ExtensionInitFailure("Extension registered zero manga sources."),
            )
        }
        if (sources.any { it.id == 0L || it.lang.isBlank() || it.name.isBlank() }) {
            return MangaLoadResult.Error(
                MangaLoadFailure.InvalidPackage("Source entry has invalid ID, blank name, or blank language."),
            )
        }
        if (sources.distinctBy { it.id }.size != sources.size) {
            return MangaLoadResult.Error(
                MangaLoadFailure.SourceConflict("Extension contains duplicate internal source IDs."),
            )
        }

        val langs = sources.map { it.lang }.toSet()
        val lang = when (langs.size) {
            0 -> ""
            1 -> langs.first()
            else -> "all"
        }

        val extension = MangaExtension.Installed(
            name = extName,
            pkgName = pkgName,
            versionName = versionName,
            versionCode = versionCode,
            libVersion = libVersion,
            lang = lang,
            isNsfw = false,
            sources = sources,
            pkgFactory = metadata.getString(METADATA_SOURCE_FACTORY),
            icon = runCatching { appInfo.loadIcon(pkgManager) }.getOrNull(),
            isShared = true,
        )
        return MangaLoadResult.Success(extension)
    }

    private fun sanitizeFailureMessage(error: Throwable): String {
        val root = generateSequence(error) { it.cause }.lastOrNull() ?: error
        val type = root.javaClass.simpleName.ifBlank { "Throwable" }
        val rawMsg = root.message.orEmpty()
            .replace(Regex("""https?://\S+"""), "<url>")
            .replace(Regex("""/\S+"""), "<path>")
            .replace(Regex("""(?i)(token|bearer|key|secret|password)=\S+"""), "$1=<redacted>")
            .trim()
        return if (rawMsg.isNotEmpty()) {
            "Extension initialization failed ($type: ${rawMsg.take(120)})."
        } else {
            "Extension initialization failed ($type)."
        }
    }

    private class UnsupportedInterfaceException(message: String) : IllegalStateException(message)

    internal sealed interface LibVersionCheck {
        data class Supported(val version: Double) : LibVersionCheck
        data class Unsupported(val version: Double) : LibVersionCheck
        data class Malformed(val detail: String) : LibVersionCheck
    }

    internal sealed interface CompatibilityCheck {
        data class Compatible(
            val libVersion: Double,
            val sourceClasses: List<String>,
            val signatureHash: String,
        ) : CompatibilityCheck

        data class Incompatible(val failure: MangaLoadFailure) : CompatibilityCheck
    }
}
