// Adapted from Aniyomi 97414446b (Apache-2.0). Only explicitly approved HTTPS indexes.
package eu.kanade.tachiyomi.extension.manga.api

import eu.kanade.tachiyomi.extension.manga.model.MangaExtension
import eu.kanade.tachiyomi.extension.manga.util.MangaExtensionLoader
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.awaitSuccess
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import mihon.domain.extensionrepo.model.ExtensionRepo
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import uy.kohesive.injekt.injectLazy
import java.io.File
import java.util.concurrent.TimeUnit

internal fun repoBase(index: String): String? {
    val url = index.trim().toHttpUrlOrNull() ?: return null
    if (!url.isHttps || url.username.isNotEmpty() || url.password.isNotEmpty() ||
        url.query != null || url.fragment != null || url.pathSegments.last() != "index.min.json"
    ) return null
    return url.toString().removeSuffix("/index.min.json")
}

internal fun ExtensionRepo.approval() = "$baseUrl#${signingKeyFingerprint.lowercase()}"

internal class MangaExtensionApi {
    private val networkService: NetworkHelper by injectLazy()
    private val json: Json by injectLazy()
    private val client by lazy {
        networkService.client.newBuilder().followRedirects(false).followSslRedirects(false)
            .callTimeout(60, TimeUnit.SECONDS).build()
    }

    suspend fun getExtensions(repo: ExtensionRepo): List<MangaExtension.Available> {
        val url = "${repo.baseUrl}/index.min.json"
        require(repoBase(url) == repo.baseUrl)
        return client.newCall(GET(url)).awaitSuccess().use {
            require(it.body.source().request(8L * 1024 * 1024).not())
            parseIndex(json, it.body.string(), repo.baseUrl)
        }
    }

    suspend fun download(extension: MangaExtension.Available, file: File) {
        client.newCall(GET(getApkUrl(extension))).awaitSuccess().use { response ->
            response.body.byteStream().use { input ->
                file.outputStream().use { output ->
                    val bytes = ByteArray(8192)
                    var size = 0
                    while (true) {
                        val count = input.read(bytes)
                        if (count < 0) break
                        size += count
                        require(size <= 64 * 1024 * 1024)
                        output.write(bytes, 0, count)
                    }
                }
            }
        }
    }

    fun parseIndex(json: Json, index: String, repoUrl: String) =
        json.decodeFromString<List<ExtensionJsonObject>>(index).toExtensions(repoUrl)

    private fun List<ExtensionJsonObject>.toExtensions(repoUrl: String): List<MangaExtension.Available> {
        return this
            .filter {
                MangaExtensionLoader.apiVersion(it.version) != null && it.nsfw == 0 && it.code > 0 &&
                    it.pkg.matches(Regex("""[a-zA-Z]\w*(\.[a-zA-Z]\w*)+""")) &&
                    it.apk.matches(Regex("""[\w.-]+\.apk""")) && it.lang.isNotBlank()
            }
            .map {
                MangaExtension.Available(
                    name = it.name.substringAfter("Tachiyomi: "),
                    pkgName = it.pkg,
                    versionName = it.version,
                    versionCode = it.code,
                    libVersion = it.extractLibVersion(),
                    lang = it.lang,
                    isNsfw = it.nsfw == 1,
                    sources = it.sources?.map(extensionSourceMapper).orEmpty(),
                    apkName = it.apk,
                    iconUrl = "$repoUrl/icon/${it.pkg}.png",
                    repoUrl = repoUrl,
                )
            }
    }

    fun getApkUrl(extension: MangaExtension.Available): String {
        return "${extension.repoUrl}/apk/${extension.apkName}"
    }

    private fun ExtensionJsonObject.extractLibVersion(): Double {
        return version.substringBeforeLast('.').toDouble()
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
