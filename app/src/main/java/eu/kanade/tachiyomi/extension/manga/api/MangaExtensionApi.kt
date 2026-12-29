// Adapted from Aniyomi 97414446b & PR #2403 (Apache-2.0). Only explicitly approved HTTPS indexes.
package eu.kanade.tachiyomi.extension.manga.api

import android.annotation.SuppressLint
import eu.kanade.tachiyomi.extension.manga.model.MangaExtension
import eu.kanade.tachiyomi.extension.manga.util.MangaExtensionLoader
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.HttpException
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.awaitSuccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromByteArray
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNames
import kotlinx.serialization.json.okio.decodeFromBufferedSource
import kotlinx.serialization.protobuf.ProtoBuf
import kotlinx.serialization.protobuf.ProtoNumber
import mihon.domain.extensionrepo.model.ExtensionRepo
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okio.BufferedSource
import okio.buffer
import okio.gzip
import uy.kohesive.injekt.injectLazy
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

internal const val INVALID_MANGA_REPO_URL_MESSAGE =
    "Enter a valid HTTPS repository URL (e.g. .../index.min.json)"

private val DIRECT_INDEX_V2_FILES = listOf("index.pb", "index.pb.gz")
private val KNOWN_INDEX_FILES = setOf("index.min.json", "index.json", "repo.json", "index.pb", "index.pb.gz")
private val HEX_64_REGEX = Regex("^[a-fA-F0-9]{64}$")

internal fun repoBase(index: String): String? {
    val trimmed = index.trim()
    if (!trimmed.startsWith("https://", ignoreCase = true) || trimmed.startsWith("https:///", ignoreCase = true)) {
        return null
    }
    val url = trimmed.toHttpUrlOrNull() ?: return null
    if (!url.isHttps ||
        url.host.isBlank() ||
        url.username.isNotEmpty() ||
        url.password.isNotEmpty() ||
        url.query != null ||
        url.fragment != null
    ) {
        return null
    }
    val normalized = url.toString().trimEnd('/')
    val last = url.pathSegments.lastOrNull { it.isNotBlank() }
    val base = if (last != null && last in KNOWN_INDEX_FILES) {
        normalized.removeSuffix("/$last").trimEnd('/')
    } else {
        normalized
    }
    return base.takeIf { it.isNotBlank() && it != "https://" }
}

internal fun normalizeSigningKeyFingerprint(raw: String?): String? {
    val cleaned = raw
        ?.trim()
        ?.replace(":", "")
        ?.replace(Regex("\\s+"), "")
        ?.lowercase()
        ?: return null
    return cleaned.takeIf { HEX_64_REGEX.matches(it) }
}

internal fun deterministicRepoFingerprint(baseUrl: String): String {
    val normalized = baseUrl.trim().trimEnd('/')
    return MessageDigest.getInstance("SHA-256")
        .digest(normalized.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }
}

private fun deriveRepoName(baseUrl: String): String {
    val parsed = baseUrl.toHttpUrlOrNull()
    val segments = parsed?.pathSegments?.filter { it.isNotBlank() }.orEmpty()
    return when {
        parsed?.host == "raw.githubusercontent.com" && segments.size >= 2 ->
            "${segments[0]}/${segments[1]}"
        else -> segments.lastOrNull { !it.equals("repo", ignoreCase = true) }
            ?: segments.getOrNull(segments.size - 2)
            ?: parsed?.host
            ?: baseUrl
    }
}

internal fun buildFallbackExtensionRepo(
    baseUrl: String,
    existingMeta: ExtensionRepo? = null,
): ExtensionRepo {
    val derivedName = deriveRepoName(baseUrl)
    val cleanName = existingMeta?.name?.trim()?.takeIf { it.isNotBlank() } ?: derivedName
    val cleanShortName = existingMeta?.shortName?.trim()?.takeIf { it.isNotBlank() } ?: cleanName
    val cleanWebsite = existingMeta?.website?.trim()?.takeIf { it.startsWith("https://", ignoreCase = true) } ?: baseUrl
    val fingerprint = normalizeSigningKeyFingerprint(existingMeta?.signingKeyFingerprint)
        ?: deterministicRepoFingerprint(baseUrl)
    return ExtensionRepo(
        baseUrl = baseUrl,
        name = cleanName,
        shortName = cleanShortName,
        website = cleanWebsite,
        signingKeyFingerprint = fingerprint,
    )
}

internal fun isDirectIndexV2Url(rawUrl: String): Boolean {
    val url = rawUrl.trim().toHttpUrlOrNull() ?: return false
    val last = url.pathSegments.lastOrNull { it.isNotBlank() }
    return last != null && last in DIRECT_INDEX_V2_FILES
}

internal fun extensionRepoFromStore(
    baseUrl: String,
    store: NetworkMangaExtensionStore,
): ExtensionRepo {
    val fallbackName = deriveRepoName(baseUrl)
    return ExtensionRepo(
        baseUrl = baseUrl,
        name = store.name.trim().ifBlank { fallbackName },
        shortName = store.badgeLabel.trim().ifBlank { null },
        website = store.contact.website.trim().ifBlank { baseUrl },
        signingKeyFingerprint = normalizeSigningKeyFingerprint(store.signingKey)
            ?: deterministicRepoFingerprint(baseUrl),
    )
}

internal suspend fun resolveMangaExtensionRepo(
    rawUrl: String,
    fetchRepoDetails: suspend (String) -> ExtensionRepo?,
    verifyIndexReachable: suspend (String) -> Unit,
    fetchDirectIndexV2Store: suspend (String) -> NetworkMangaExtensionStore? = { null },
): ExtensionRepo {
    val base = repoBase(rawUrl)
        ?: throw IllegalArgumentException(INVALID_MANGA_REPO_URL_MESSAGE)
    if (isDirectIndexV2Url(rawUrl)) {
        val directStore = fetchDirectIndexV2Store(base)
        if (directStore != null) {
            return extensionRepoFromStore(base, directStore)
        }
    }
    val fetched = fetchRepoDetails(base)
    val normalizedFingerprint = normalizeSigningKeyFingerprint(fetched?.signingKeyFingerprint)
    if (fetched != null && normalizedFingerprint != null) {
        val fallbackName = deriveRepoName(base)
        val cleanName = fetched.name.trim().ifBlank { fallbackName }
        return fetched.copy(
            baseUrl = base,
            name = cleanName,
            shortName = fetched.shortName?.trim()?.takeIf { it.isNotBlank() } ?: cleanName,
            website = fetched.website.trim().takeIf { it.startsWith("https://", ignoreCase = true) } ?: base,
            signingKeyFingerprint = normalizedFingerprint,
        )
    }
    val directStore = fetchDirectIndexV2Store(base)
    if (directStore != null) {
        return extensionRepoFromStore(base, directStore)
    }
    verifyIndexReachable(base)
    return buildFallbackExtensionRepo(baseUrl = base, existingMeta = fetched)
}

internal fun ExtensionRepo.approval() = "$baseUrl#${signingKeyFingerprint.lowercase()}"

data class RepoCatalogDiagnostic(
    val totalEntries: Int = 0,
    val acceptedCount: Int = 0,
    val unsupportedApiCount: Int = 0,
    val contentRestrictedCount: Int = 0,
    val malformedCount: Int = 0,
    val format: String = "index.min.json",
)

data class RepoIndexResult(
    val extensions: List<MangaExtension.Available>,
    val diagnostic: RepoCatalogDiagnostic,
)

internal class MangaExtensionApi(
    private val protoBuf: ProtoBuf = ProtoBuf,
) {
    private val networkService: NetworkHelper by injectLazy()
    private val json: Json by injectLazy()
    private val client by lazy {
        // Allow HTTPS-to-HTTPS CDN redirects (e.g. GitHub raw/releases), reject HTTP downgrades.
        networkService.client.newBuilder()
            .followRedirects(true)
            .followSslRedirects(false)
            .callTimeout(60, TimeUnit.SECONDS)
            .build()
    }

    suspend fun verifyIndexReachable(baseUrl: String) = withContext(Dispatchers.IO) {
        val indexUrl = "$baseUrl/index.min.json"
        require(repoBase(indexUrl) == baseUrl) { INVALID_MANGA_REPO_URL_MESSAGE }
        client.newCall(GET(indexUrl)).awaitSuccess().use { response ->
            require(response.request.url.isHttps) { "Repository catalog redirected to an insecure URL." }
            require(response.body.source().request(MAX_INDEX_BYTES).not()) {
                "Repository catalog exceeds maximum size."
            }
            val body = response.body.string().trim()
            val parsed = try {
                json.parseToJsonElement(body)
            } catch (_: Exception) {
                throw IllegalArgumentException("Repository index.min.json is not valid JSON.")
            }
            require(parsed is JsonArray) { "Repository index.min.json must be a JSON array." }
        }
    }

    suspend fun fetchDirectIndexV2Store(repoBaseUrl: String): NetworkMangaExtensionStore? = withContext(
        Dispatchers.IO,
    ) {
        for (candidate in DIRECT_INDEX_V2_FILES) {
            val url = "$repoBaseUrl/$candidate"
            require(repoBase(url) == repoBaseUrl) { INVALID_MANGA_REPO_URL_MESSAGE }
            val store = try {
                decodeStore(readBoundedHttpsBytes(url))
            } catch (e: HttpException) {
                if (e.code == 404) continue else throw e
            }
            return@withContext store
        }
        null
    }

    suspend fun getExtensions(repo: ExtensionRepo): List<MangaExtension.Available> {
        return getExtensionsWithDiagnostics(repo).extensions
    }

    suspend fun getExtensionsWithDiagnostics(repo: ExtensionRepo): RepoIndexResult {
        val repoUrl = "${repo.baseUrl}/index.min.json"
        require(repoBase(repoUrl) == repo.baseUrl)

        val indexV2Url = fetchIndexV2Url(repo.baseUrl)
        if (indexV2Url != null) {
            return fetchIndexV2(repo, indexV2Url)
        }

        val legacyResult = try {
            client.newCall(GET(repoUrl)).awaitSuccess().use {
                require(it.request.url.isHttps) { "Repository catalog redirected to an insecure URL." }
                require(it.body.source().request(MAX_INDEX_BYTES).not()) { "Repository catalog exceeds maximum size." }
                parseIndexWithDiagnostics(json, it.body.string(), repo.baseUrl)
            }
        } catch (e: HttpException) {
            if (e.code != 404) throw e
            null
        }
        if (legacyResult != null) return legacyResult

        var lastNotFound: HttpException? = null
        for (candidate in DIRECT_INDEX_V2_FILES) {
            try {
                return fetchIndexV2(repo, "${repo.baseUrl}/$candidate")
            } catch (e: HttpException) {
                if (e.code != 404) throw e
                lastNotFound = e
            }
        }
        throw lastNotFound ?: HttpException(404)
    }

    private suspend fun fetchIndexV2Url(repoBaseUrl: String): String? {
        return try {
            client.newCall(GET("$repoBaseUrl/repo.json")).awaitSuccess().use { response ->
                require(response.request.url.isHttps)
                require(response.body.source().request(MAX_REPO_META_BYTES).not())
                val meta = json.decodeFromString<RepoJson>(response.body.string())
                meta.indexV2?.takeIf { url ->
                    val parsed = url.toHttpUrlOrNull()
                    parsed != null && parsed.isHttps && parsed.username.isEmpty() && parsed.password.isEmpty()
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun fetchIndexV2(repo: ExtensionRepo, indexUrl: String): RepoIndexResult {
        val storeBytes = readBoundedHttpsBytes(indexUrl)
        val store = decodeStore(storeBytes)
        if (store.signingKey.isNotBlank()) {
            val storeFingerprint = normalizeSigningKeyFingerprint(store.signingKey)
            val repoFingerprint = normalizeSigningKeyFingerprint(repo.signingKeyFingerprint)
            require(storeFingerprint != null && storeFingerprint == repoFingerprint) {
                "Index signing key does not match approved repository fingerprint."
            }
        }
        val extensionList = store.extensionList ?: store.extensionListUrl?.let { listUrl ->
            val parsed = listUrl.toHttpUrlOrNull()
            require(parsed != null && parsed.isHttps && parsed.username.isEmpty() && parsed.password.isEmpty())
            decodeExtensionList(readBoundedHttpsBytes(listUrl))
        } ?: return RepoIndexResult(emptyList(), RepoCatalogDiagnostic(format = "index_v2"))

        return parseStoreExtensionsWithDiagnostics(extensionList, repo.baseUrl)
    }

    private suspend fun readBoundedHttpsBytes(url: String): ByteArray {
        val parsed = url.toHttpUrlOrNull()
        require(parsed != null && parsed.isHttps && parsed.username.isEmpty() && parsed.password.isEmpty())
        return client.newCall(GET(url)).awaitSuccess().use { response ->
            require(response.request.url.isHttps) { "Extension index redirected to an insecure URL." }
            val source = response.body.source()
            require(source.request(MAX_INDEX_BYTES).not()) { "Extension index exceeds maximum size." }
            val raw = source.readByteArray()
            decompressIfGzippedBounded(raw)
        }
    }

    private fun decompressIfGzippedBounded(raw: ByteArray): ByteArray {
        if (raw.size >= 2 && raw[0] == 0x1f.toByte() && raw[1] == 0x8b.toByte()) {
            val gzipSource = okio.GzipSource(okio.Buffer().write(raw)).buffer()
            return gzipSource.use { buf ->
                require(buf.request(MAX_DECOMPRESSED_INDEX_BYTES).not()) {
                    "Decompressed extension index exceeds maximum size."
                }
                buf.readByteArray()
            }
        }
        return raw
    }

    private fun decodeStore(bytes: ByteArray): NetworkMangaExtensionStore {
        val buffer = okio.Buffer().write(bytes)
        return when (bytes.firstOrNull()) {
            0x7B.toByte() -> json.decodeFromBufferedSource<NetworkMangaExtensionStore>(buffer)
            else -> protoBuf.decodeFromByteArray(bytes)
        }
    }

    private fun decodeExtensionList(bytes: ByteArray): NetworkMangaExtensionStore.ExtensionList {
        val buffer = okio.Buffer().write(bytes)
        return when (bytes.firstOrNull()) {
            0x7B.toByte() -> json.decodeFromBufferedSource<NetworkMangaExtensionStore.ExtensionList>(buffer)
            else -> protoBuf.decodeFromByteArray(bytes)
        }
    }

    suspend fun download(extension: MangaExtension.Available, file: File) {
        val apkUrl = getApkUrl(extension)
        val parsed = apkUrl.toHttpUrlOrNull()
        require(parsed != null && parsed.isHttps) { "Extension APK URL must use HTTPS." }
        client.newCall(GET(apkUrl)).awaitSuccess().use { response ->
            require(response.request.url.isHttps) { "Extension APK redirected to an insecure URL." }
            response.body.byteStream().use { input ->
                file.outputStream().use { output ->
                    val bytes = ByteArray(8192)
                    var size = 0
                    while (true) {
                        val count = input.read(bytes)
                        if (count < 0) break
                        size += count
                        require(size <= MAX_APK_BYTES)
                        output.write(bytes, 0, count)
                    }
                }
            }
        }
    }

    fun parseIndex(json: Json, index: String, repoUrl: String): List<MangaExtension.Available> =
        parseIndexWithDiagnostics(json, index, repoUrl).extensions

    fun parseIndexWithDiagnostics(json: Json, index: String, repoUrl: String): RepoIndexResult =
        json.decodeFromString<List<ExtensionJsonObject>>(index).toExtensionsWithDiagnostics(repoUrl)

    internal fun parseStoreV2(bytes: ByteArray, repoUrl: String): RepoIndexResult {
        val decompressed = decompressIfGzippedBounded(bytes)
        val store = decodeStore(decompressed)
        val list =
            store.extensionList ?: return RepoIndexResult(emptyList(), RepoCatalogDiagnostic(format = "index_v2"))
        return parseStoreExtensionsWithDiagnostics(list, repoUrl)
    }

    private fun parseStoreExtensionsWithDiagnostics(
        list: NetworkMangaExtensionStore.ExtensionList,
        repoUrl: String,
    ): RepoIndexResult {
        var unsupportedApi = 0
        var restricted = 0
        var malformed = 0
        val accepted = mutableListOf<MangaExtension.Available>()

        for (ext in list.extensions) {
            val libVersion = MangaExtensionLoader.parseLibrary(ext.extensionLib.trim())
            if (libVersion == null) {
                malformed++
                continue
            }
            if (!MangaExtensionLoader.supportsLibraryVersion(libVersion)) {
                unsupportedApi++
                continue
            }
            if (ext.contentWarning >= NetworkMangaExtensionStore.ContentWarning.MIXED) {
                restricted++
                continue
            }
            val pkgValid = ext.packageName.matches(PKG_NAME_REGEX)
            val apkRef = ext.resources.apkUrl.trim()
            val apkValid = if (apkRef.startsWith("https://")) {
                apkRef.toHttpUrlOrNull()?.isHttps == true
            } else {
                apkRef.matches(APK_NAME_REGEX)
            }
            if (!pkgValid || !apkValid || ext.versionCode <= 0L || ext.versionName.isBlank()) {
                malformed++
                continue
            }
            val languages = ext.sources.map { it.language }.filter { it.isNotBlank() }.toSet()
            val lang = when (languages.size) {
                0 -> "all"
                1 -> languages.first()
                else -> "all"
            }
            val iconUrl = ext.resources.iconUrl.takeIf { it.startsWith("https://") }
                ?: "$repoUrl/icon/${ext.packageName}.png"
            accepted += MangaExtension.Available(
                name = ext.name.substringAfter("Tachiyomi: "),
                pkgName = ext.packageName,
                versionName = ext.versionName,
                versionCode = ext.versionCode,
                libVersion = libVersion,
                lang = lang,
                isNsfw = false,
                sources = ext.sources.map {
                    MangaExtension.Available.MangaSource(
                        id = it.id,
                        lang = it.language,
                        name = it.name,
                        baseUrl = it.homeUrl,
                    )
                },
                apkName = apkRef,
                iconUrl = iconUrl,
                repoUrl = repoUrl,
            )
        }
        return RepoIndexResult(
            extensions = accepted,
            diagnostic = RepoCatalogDiagnostic(
                totalEntries = list.extensions.size,
                acceptedCount = accepted.size,
                unsupportedApiCount = unsupportedApi,
                contentRestrictedCount = restricted,
                malformedCount = malformed,
                format = "index_v2",
            ),
        )
    }

    private fun List<ExtensionJsonObject>.toExtensionsWithDiagnostics(repoUrl: String): RepoIndexResult {
        var unsupportedApi = 0
        var restricted = 0
        var malformed = 0
        val accepted = mutableListOf<MangaExtension.Available>()

        for (item in this) {
            val parsedLib = MangaExtensionLoader.parseVersionNameLib(item.version)
            if (parsedLib == null) {
                malformed++
                continue
            }
            if (!MangaExtensionLoader.supportsLibraryVersion(parsedLib)) {
                unsupportedApi++
                continue
            }
            if (item.nsfw != 0) {
                restricted++
                continue
            }
            if (item.code <= 0L ||
                !item.pkg.matches(PKG_NAME_REGEX) ||
                !item.apk.matches(APK_NAME_REGEX) ||
                item.lang.isBlank()
            ) {
                malformed++
                continue
            }
            accepted += MangaExtension.Available(
                name = item.name.substringAfter("Tachiyomi: "),
                pkgName = item.pkg,
                versionName = item.version,
                versionCode = item.code,
                libVersion = parsedLib,
                lang = item.lang,
                isNsfw = false,
                sources = item.sources?.map(extensionSourceMapper).orEmpty(),
                apkName = item.apk,
                iconUrl = "$repoUrl/icon/${item.pkg}.png",
                repoUrl = repoUrl,
            )
        }
        return RepoIndexResult(
            extensions = accepted,
            diagnostic = RepoCatalogDiagnostic(
                totalEntries = size,
                acceptedCount = accepted.size,
                unsupportedApiCount = unsupportedApi,
                contentRestrictedCount = restricted,
                malformedCount = malformed,
                format = "index.min.json",
            ),
        )
    }

    fun getApkUrl(extension: MangaExtension.Available): String {
        return extension.apkName
            .takeIf { it.startsWith("https://") }
            ?: "${extension.repoUrl}/apk/${extension.apkName}"
    }

    companion object {
        private const val MAX_REPO_META_BYTES = 1L * 1024 * 1024
        private const val MAX_INDEX_BYTES = 8L * 1024 * 1024
        private const val MAX_DECOMPRESSED_INDEX_BYTES = 16L * 1024 * 1024
        private const val MAX_APK_BYTES = 64 * 1024 * 1024
        private val PKG_NAME_REGEX = Regex("""[a-zA-Z_]\w*(\.[a-zA-Z_]\w*)+""")
        private val APK_NAME_REGEX = Regex("""[\w.-]+\.apk""")
    }
}

@Serializable
private data class RepoJson(
    @SerialName("index_v2") val indexV2: String? = null,
)

@SuppressLint("UnsafeOptInUsageError")
@Serializable
internal data class NetworkMangaExtensionStore(
    @ProtoNumber(1) val name: String = "",
    @ProtoNumber(2) val badgeLabel: String = "",
    @ProtoNumber(3) val signingKey: String = "",
    @ProtoNumber(4) val contact: Contact = Contact(),
    @ProtoNumber(101) val extensionList: ExtensionList? = null,
    @ProtoNumber(102) val extensionListUrl: String? = null,
) {
    @Serializable
    data class Contact(
        @ProtoNumber(1) val website: String = "",
        @ProtoNumber(2) val discord: String? = null,
    )

    @Serializable
    data class ExtensionList(@ProtoNumber(1) val extensions: List<Extension> = emptyList())

    @Serializable
    data class Extension(
        @ProtoNumber(1) val name: String,
        @ProtoNumber(2) val packageName: String,
        @ProtoNumber(3) val resources: Resources,
        @ProtoNumber(4) val extensionLib: String,
        @ProtoNumber(5) val versionCode: Long,
        @ProtoNumber(6) val versionName: String,
        @ProtoNumber(7) val contentWarning: ContentWarning = ContentWarning.UNSPECIFIED,
        @ProtoNumber(8) val sources: List<Source> = emptyList(),
    )

    @Serializable
    data class Resources(
        @ProtoNumber(1) val apkUrl: String,
        @ProtoNumber(2) val iconUrl: String = "",
    )

    @Serializable
    data class Source(
        @ProtoNumber(1) val id: Long,
        @ProtoNumber(2) val name: String,
        @ProtoNumber(3) val language: String,
        @ProtoNumber(4) val homeUrl: String = "",
        @ProtoNumber(5) val mirrorUrls: List<String> = emptyList(),
        @ProtoNumber(6) val message: String? = null,
    )

    @Suppress("Unused")
    enum class ContentWarning {
        @ProtoNumber(0)
        @JsonNames("CONTENT_WARNING_UNSPECIFIED")
        UNSPECIFIED,

        @ProtoNumber(1)
        @JsonNames("CONTENT_WARNING_SAFE")
        SAFE,

        @ProtoNumber(2)
        @JsonNames("CONTENT_WARNING_MIXED")
        MIXED,

        @ProtoNumber(3)
        @JsonNames("CONTENT_WARNING_NSFW")
        NSFW,
    }
}

@Serializable
private data class ExtensionJsonObject(
    val name: String,
    val pkg: String,
    val apk: String,
    val lang: String,
    val code: Long,
    val version: String,
    val nsfw: Int,
    val sources: List<ExtensionSourceJsonObject>? = null,
)

@Serializable
private data class ExtensionSourceJsonObject(
    val id: Long,
    val lang: String,
    val name: String,
    val baseUrl: String,
)

private val extensionSourceMapper: (ExtensionSourceJsonObject) -> MangaExtension.Available.MangaSource = {
    MangaExtension.Available.MangaSource(
        id = it.id,
        lang = it.lang,
        name = it.name,
        baseUrl = it.baseUrl,
    )
}
