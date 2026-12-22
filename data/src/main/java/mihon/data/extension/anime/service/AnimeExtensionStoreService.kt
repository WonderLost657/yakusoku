package mihon.data.extension.anime.service

import eu.kanade.tachiyomi.extension.anime.model.AnimeExtension
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.awaitSuccess
import kotlinx.serialization.decodeFromByteArray
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.okio.decodeFromBufferedSource
import kotlinx.serialization.protobuf.ProtoBuf
import logcat.LogPriority
import mihon.data.extension.anime.model.NetworkAnimeExtensionStore
import mihon.data.extension.anime.model.NetworkLegacyAnimeExtension
import mihon.data.extension.anime.model.NetworkLegacyAnimeExtensionRepo
import mihon.data.extension.anime.model.toAvailableExtensions
import mihon.domain.extension.anime.model.AnimeExtensionStore
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okio.BufferedSource
import okio.buffer
import okio.gzip
import tachiyomi.core.common.util.system.logcat
import kotlin.coroutines.cancellation.CancellationException

class AnimeExtensionStoreService(
    private val network: NetworkHelper,
    private val json: Json,
    private val protoBuf: ProtoBuf,
) {
    suspend fun fetch(indexUrl: String): Result<AnimeExtensionStore> {
        if (indexUrl.toHttpUrlOrNull()?.isHttps != true) {
            return Result.failure(IllegalArgumentException("Extension repositories must use HTTPS."))
        }
        var updatedIndexUrl: String = indexUrl
        return try {
            val response = network.client.newCall(GET(updatedIndexUrl)).awaitSuccess()
            require(response.request.url.isHttps) { "Extension repository redirected to an insecure URL." }
            val store = response.body.source().decompressIfGzipped().use { source ->
                val networkStore = when (source.peek().readByte()) {
                    // "[..."
                    0x5B.toByte() -> run {
                        if (!indexUrl.endsWith("/index.min.json")) {
                            throw IllegalArgumentException("Provided legacy store url is not valid")
                        }
                        updatedIndexUrl = indexUrl.replace("/index.min.json", "/repo.json")
                        val repoResponse = network.client.newCall(GET(updatedIndexUrl)).awaitSuccess()
                        require(repoResponse.request.url.isHttps) {
                            "Extension repository redirected to an insecure URL."
                        }
                        repoResponse.body.source().use {
                            json.decodeFromBufferedSource<NetworkLegacyAnimeExtensionRepo>(it)
                        }
                    }
                    // "{..."
                    0x7B.toByte() -> try {
                        json.decodeFromBufferedSource<NetworkLegacyAnimeExtensionRepo>(source.peek())
                    } catch (_: IllegalArgumentException) {
                        json.decodeFromBufferedSource<NetworkAnimeExtensionStore>(source)
                    }
                    else -> protoBuf.decodeFromByteArray<NetworkAnimeExtensionStore>(source.readByteArray())
                }

                if (networkStore is NetworkLegacyAnimeExtensionRepo && networkStore.indexV2 != null) {
                    return fetch(networkStore.indexV2)
                }

                networkStore.toExtensionStore(updatedIndexUrl)
            }
            Result.success(store)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logcat(LogPriority.ERROR, e) {
                "Failed to add extension store '$updatedIndexUrl'"
            }
            Result.failure(e)
        }
    }

    suspend fun getExtensions(store: AnimeExtensionStore): Result<List<AnimeExtension.Available>> {
        return try {
            require(store.indexUrl.toHttpUrlOrNull()?.isHttps == true) {
                "Extension repositories must use HTTPS."
            }
            val extensionListUrl = store.extensionListUrl
            val extensions = if (extensionListUrl != null) {
                require(extensionListUrl.toHttpUrlOrNull()?.isHttps == true) {
                    "Extension catalog URLs must use HTTPS."
                }
                val response = network.client.newCall(GET(extensionListUrl)).awaitSuccess()
                require(response.request.url.isHttps) { "Extension catalog redirected to an insecure URL." }
                response.body.source().decompressIfGzipped().use { source ->
                    when (source.peek().readByte()) {
                        // "{..."
                        0x7B.toByte() -> json.decodeFromBufferedSource<NetworkAnimeExtensionStore.ExtensionList>(source)
                        else -> protoBuf.decodeFromByteArray<NetworkAnimeExtensionStore.ExtensionList>(
                            source.readByteArray(),
                        )
                    }
                        .toAvailableExtensions(store)
                }
            } else if (!store.isLegacy) {
                val response = network.client.newCall(GET(store.indexUrl)).awaitSuccess()
                require(response.request.url.isHttps) { "Extension catalog redirected to an insecure URL." }
                response.body.source().decompressIfGzipped().use { source ->
                    when (source.peek().readByte()) {
                        // "{..."
                        0x7B.toByte() -> json.decodeFromBufferedSource<NetworkAnimeExtensionStore>(source)
                        else -> protoBuf.decodeFromByteArray<NetworkAnimeExtensionStore>(source.readByteArray())
                    }
                        .extensionList!!
                        .toAvailableExtensions(store)
                }
            } else {
                val storeBaseUrl = store.indexUrl.removeSuffix("/repo.json")
                val extensionsUrl = "$storeBaseUrl/index.min.json"
                require(extensionsUrl.toHttpUrlOrNull()?.isHttps == true) {
                    "Extension catalog URLs must use HTTPS."
                }
                val response = network.client.newCall(GET(extensionsUrl)).awaitSuccess()
                require(response.request.url.isHttps) { "Extension catalog redirected to an insecure URL." }
                response.body.source().use { source ->
                    json.decodeFromBufferedSource<List<NetworkLegacyAnimeExtension>>(source)
                        .map { it.toAvailableExtension(store, storeBaseUrl) }
                }
            }
            Result.success(extensions)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun BufferedSource.decompressIfGzipped(): BufferedSource {
        val isGzip = peek().use { peeked ->
            try {
                peeked.readShort().toInt() == 0x1f8b
            } catch (_: Exception) {
                false
            }
        }

        return if (isGzip) gzip().buffer() else this
    }
}
