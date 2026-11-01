/*
 * Copyright 2024-2026 Yuzono / Aniyomi Contributors
 * Copyright 2026 Yakusoku Contributors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package eu.kanade.tachiyomi.animesource.builtin.animekai

import eu.kanade.tachiyomi.animesource.model.ChapterType
import eu.kanade.tachiyomi.animesource.model.Hoster
import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.animesource.model.TimeStamp
import eu.kanade.tachiyomi.animesource.model.Track
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.awaitSuccess
import kotlinx.serialization.json.Json
import okhttp3.Headers
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import org.jsoup.nodes.Document
import java.nio.charset.StandardCharsets
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

class AnimeKaiExtractor(
    private val client: OkHttpClient,
    private val json: Json,
    private val baseUrl: String,
    private val baseHeaders: Headers,
    private val hlsParser: HlsPlaylistParser = HlsPlaylistParser(),
) {

    data class ServerData(
        val type: String,
        val serverId: String,
        val serverName: String,
    )

    fun parseServerListData(document: Document, effectiveHostToggle: Set<String>? = null, effectiveTypeToggle: Set<String>? = null): List<ServerData> {
        val typeElements = document.select("div.servers > div.type")

        return typeElements.flatMap { elem ->
            val label = resolveTypeLabel(elem)
            if (effectiveTypeToggle != null && !effectiveTypeToggle.any { it.equals(label, ignoreCase = true) }) {
                return@flatMap emptyList()
            }

            elem.select("li").mapNotNull { serverElement ->
                if (serverElement.hasClass("download-icon")) return@mapNotNull null

                val serverId = serverElement.attr("data-link-id")
                if (serverId.isEmpty()) return@mapNotNull null

                val serverName = serverElement.text().trim()
                if (effectiveHostToggle != null && !effectiveHostToggle.any { it.equals(serverName, ignoreCase = true) }) {
                    return@mapNotNull null
                }

                ServerData(type = label, serverId = serverId, serverName = serverName)
            }
        }
    }

    private fun resolveTypeLabel(typeElem: org.jsoup.nodes.Element): String {
        val labelText = typeElem.select("label").firstOrNull()?.text().orEmpty()
        val dataType = typeElem.attr("data-type")

        return when (labelText.lowercase()) {
            "sub" -> "Sub"
            "h-sub", "hsub" -> "H-Sub"
            "dub" -> "Dub"
            "a-dub", "adub" -> "A-Dub"
            "s-sub", "softsub" -> "SoftSub"
            else -> when (dataType.lowercase()) {
                "sub" -> "Sub"
                "hsub" -> "H-Sub"
                "dub" -> "Dub"
                "adub" -> "A-Dub"
                "" -> if (labelText.isNotEmpty()) labelText.replaceFirstChar { it.uppercase() } else "Unknown"
                else -> dataType.replaceFirstChar { it.uppercase() }
            }
        }
    }

    suspend fun getEmbedLink(serverId: String, epUrl: String): String {
        val epReferer = if (epUrl.startsWith("http://") || epUrl.startsWith("https://")) {
            epUrl
        } else {
            "$baseUrl${if (epUrl.startsWith("/")) epUrl else "/$epUrl"}"
        }
        val listHeaders = baseHeaders.newBuilder().apply {
            add("Accept", "application/json, text/javascript, */*; q=0.01")
            add("Referer", epReferer)
            add("X-Requested-With", "XMLHttpRequest")
        }.build()

        val response = client.newCall(GET("$baseUrl/ajax/server?get=$serverId", listHeaders)).awaitSuccess()
        val serverResponse = json.decodeFromString<ServerResponseDto>(response.body.string())
        return serverResponse.result.url
    }

    suspend fun extractVideo(server: ServerData, epUrl: String): List<Video> {
        val embedLink = if (server.serverId.startsWith("http")) {
            server.serverId
        } else {
            getEmbedLink(server.serverId, epUrl)
        }

        val videos = when {
            isMegaPlayServer(server.serverName) || isMegaPlayUrl(embedLink) ->
                extractFromMegaPlay(embedLink, server)
            embedLink.contains("mewcdn.online/player/plyr.php") ->
                extractFromMewcdnPlayer(embedLink, server)
            embedLink.endsWith(".m3u8") || (embedLink.contains(".m3u8") && !embedLink.contains("/stream/")) ->
                extractDirectM3u8(embedLink, server)
            else -> {
                emptyList()
            }
        }

        return videos.map { video ->
            video.copy(
                mpvArgs = video.mpvArgs.filterNot { it.first == "demuxer-lavf-o" } +
                    ("demuxer-lavf-o" to "force_mpegts=1"),
                ffmpegStreamArgs = video.ffmpegStreamArgs.filterNot { it.first == "force_mpegts" } +
                    ("force_mpegts" to "1"),
            )
        }
    }

    private fun isMegaPlayServer(serverName: String): Boolean {
        val name = serverName.lowercase().replace(" ", "").replace("-", "")
        return name in setOf("vidstream2", "hd1", "hd2") ||
            name.contains("vidstream") || name.contains("hd1") || name.contains("hd2")
    }

    private fun isMegaPlayUrl(url: String): Boolean = MEGAPLAY_HOST_REGEX.containsMatchIn(url)

    suspend fun extractFromMegaPlay(
        embedUrl: String,
        server: ServerData,
    ): List<Video> {
        val pageHeaders = baseHeaders.newBuilder()
            .set("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .set("X-Requested-With", "XMLHttpRequest")
            .set("Referer", "$baseUrl/")
            .build()

        val pageResponse = client.newCall(GET(embedUrl, pageHeaders)).awaitSuccess()
        val pageBody = pageResponse.body.string()

        val mediaId = parseMegaPlayMediaId(pageBody)
            ?: throw IllegalStateException("Failed to find MegaPlay media ID")

        val getSourcesUrl = buildMegaPlayGetSourcesUrl(embedUrl, mediaId)

        val apiHeaders = baseHeaders.newBuilder()
            .set("Accept", "application/json,*/*")
            .set("X-Requested-With", "XMLHttpRequest")
            .set("Referer", embedUrl)
            .build()

        val sourcesResponse = client.newCall(GET(getSourcesUrl, apiHeaders)).awaitSuccess()
        val sourcesDto = json.decodeFromString<MegaPlaySourcesDto>(sourcesResponse.body.string())

        val m3u8 = processMegaPlaySource(sourcesDto.enc, sourcesDto.sources)
            ?: throw IllegalStateException("Failed to decrypt or find MegaPlay source URL")

        val tracks = sourcesDto.tracks
            ?.filter { it.label.isNotBlank() }
            ?.map { Track(it.file, it.label) }
            .orEmpty()

        val skipTimeStamps = buildList {
            sourcesDto.intro?.takeIf { it.start != 0 || it.end != 0 }?.let {
                add(TimeStamp(it.start.toDouble(), it.end.toDouble(), name = "Intro", type = ChapterType.Opening))
            }
            sourcesDto.outro?.takeIf { it.start != 0 || it.end != 0 }?.let {
                add(TimeStamp(it.start.toDouble(), it.end.toDouble(), name = "Outro", type = ChapterType.Ending))
            }
        }

        val displayName = server.serverName.trimEnd('-', ' ')
        val typeSuffix = server.type.takeIf { it.isNotEmpty() }?.let { " - $it" } ?: ""

        val host = runCatching { embedUrl.toHttpUrl().host }.getOrDefault("megaplay.buzz")

        val vidHeaders = baseHeaders.newBuilder()
            .set("Referer", "https://$host/")
            .set("Origin", "https://$host")
            .build()

        return extractVideosFromHlsUrl(
            masterUrl = m3u8,
            displayName = displayName,
            typeSuffix = typeSuffix,
            vidHeaders = vidHeaders,
            externalSubs = tracks,
            skipTimeStamps = skipTimeStamps,
        )
    }

    private suspend fun extractVideosFromHlsUrl(
        masterUrl: String,
        displayName: String,
        typeSuffix: String,
        vidHeaders: Headers,
        externalSubs: List<Track>,
        skipTimeStamps: List<TimeStamp>,
    ): List<Video> {
        val playlistResponse = client.newCall(GET(masterUrl, vidHeaders)).awaitSuccess()
        val playlistContent = playlistResponse.body.string()

        val variants = hlsParser.parseMasterPlaylist(masterUrl, playlistContent)
        if (variants.isNullOrEmpty()) {
            return listOf(
                Video(
                    videoUrl = masterUrl,
                    videoTitle = "$displayName$typeSuffix",
                    headers = vidHeaders,
                    subtitleTracks = externalSubs,
                    timestamps = skipTimeStamps,
                ),
            )
        }

        return variants.map { variant ->
            val cleanQuality = when {
                variant.resolution != null -> {
                    val height = variant.resolution.substringAfter('x').toIntOrNull()
                    if (height != null) "${height}p" else variant.resolution
                }
                else -> "Video"
            }
            val qualityLabel = "$displayName$typeSuffix - $cleanQuality"
            val videoUrl = variant.url
            Video(
                videoUrl = videoUrl,
                videoTitle = qualityLabel,
                headers = vidHeaders,
                subtitleTracks = (externalSubs + variant.subtitleTracks).distinctBy { it.url },
                audioTracks = variant.audioTracks,
                timestamps = skipTimeStamps,
            )
        }
    }

    private fun parseMegaPlayMediaId(html: String): String? {
        val dataId = DATA_ID_REGEX.find(html)?.groupValues?.get(1)?.trim()
        if (!dataId.isNullOrBlank()) return dataId
        return FILE_ID_REGEX.find(html)?.groupValues?.get(1)
    }

    private fun buildMegaPlayGetSourcesUrl(embedUrl: String, id: String): String {
        val base = runCatching {
            val u = embedUrl.toHttpUrl()
            "${u.scheme}://${u.host}/stream/getSources"
        }.getOrDefault("https://megaplay.buzz/stream/getSources")

        val urlBuilder = base.toHttpUrl().newBuilder()
            .addQueryParameter("id", id)

        runCatching {
            val original = embedUrl.toHttpUrl()
            original.queryParameter("s")?.let { urlBuilder.addQueryParameter("s", it) }
        }

        return urlBuilder.build().toString()
    }

    fun processMegaPlaySource(enc: String?, source: String?): String? {
        var m3u8: String? = null
        var wasDecrypted = false

        if (!enc.isNullOrBlank()) {
            try {
                val keyBytes = ByteArray(32)
                val keySrc = MEGAPLAY_AES_KEY.toByteArray(StandardCharsets.UTF_8)
                System.arraycopy(keySrc, 0, keyBytes, 0, keySrc.size.coerceAtMost(32))

                val iv = MEGAPLAY_AES_IV.toByteArray(StandardCharsets.UTF_8)

                val normalizedEnc = enc.replace('-', '+').replace('_', '/')
                val paddingNeeded = (-normalizedEnc.length) and 3
                val paddedEnc = normalizedEnc + "=".repeat(paddingNeeded)

                val encrypted = Base64.getDecoder().decode(paddedEnc)

                if (encrypted.isNotEmpty() && encrypted.size % 16 == 0) {
                    val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
                    cipher.init(
                        Cipher.DECRYPT_MODE,
                        SecretKeySpec(keyBytes, "AES"),
                        IvParameterSpec(iv),
                    )
                    val decrypted = cipher.doFinal(encrypted)
                    val jsonStr = String(decrypted, StandardCharsets.UTF_8)

                    val fileMatch = FILE_JSON_REGEX.find(jsonStr)
                    if (fileMatch != null) {
                        m3u8 = fileMatch.groupValues[1]
                        wasDecrypted = true
                    }
                }
            } catch (_: Exception) {
            }
        }

        if (m3u8.isNullOrBlank()) {
            m3u8 = source
        }

        if (m3u8.isNullOrBlank()) return null

        if (!wasDecrypted || TOKEN_PARAM_REGEX.containsMatchIn(m3u8)) {
            return m3u8
        }

        val match = PATH_KEY_REGEX.find(m3u8) ?: return m3u8

        val pathKey = "${match.groupValues[1].lowercase()}/${match.groupValues[2].lowercase()}"
        val expiry = (System.currentTimeMillis() / 1000) + 90
        val payload = "$expiry|$pathKey"

        return try {
            val mac = Mac.getInstance("HmacSHA256")
            mac.init(SecretKeySpec(MEGAPLAY_TOKEN_SECRET.toByteArray(StandardCharsets.UTF_8), "HmacSHA256"))
            val signatureBytes = mac.doFinal(payload.toByteArray(StandardCharsets.UTF_8))
            val signature = Base64.getUrlEncoder().withoutPadding().encodeToString(signatureBytes)
            val payloadB64 = Base64.getUrlEncoder().withoutPadding().encodeToString(payload.toByteArray(StandardCharsets.UTF_8))
            val token = "$payloadB64.$signature"

            m3u8.toHttpUrl().newBuilder()
                .setQueryParameter("token", token)
                .build()
                .toString()
        } catch (_: Exception) {
            m3u8
        }
    }

    private suspend fun extractDirectM3u8(
        m3u8Url: String,
        server: ServerData,
        referer: String = "$baseUrl/",
    ): List<Video> {
        val displayName = server.serverName.trimEnd('-', ' ')
        val typeSuffix = server.type.takeIf { it.isNotEmpty() }?.let { " - $it" } ?: ""

        val vidHeaders = baseHeaders.newBuilder()
            .set("Referer", referer)
            .build()

        return extractVideosFromHlsUrl(
            masterUrl = m3u8Url,
            displayName = displayName,
            typeSuffix = typeSuffix,
            vidHeaders = vidHeaders,
            externalSubs = emptyList(),
            skipTimeStamps = emptyList(),
        )
    }

    private suspend fun extractFromMewcdnPlayer(serverUrl: String, server: ServerData): List<Video> {
        val fragment = serverUrl.substringAfter("#").substringBefore("#").takeIf { it.isNotEmpty() }
            ?: throw IllegalStateException("No fragment found in mewcdn player URL")

        val rawM3u8 = String(Base64.getDecoder().decode(fragment), StandardCharsets.UTF_8).trim()
        if (!rawM3u8.startsWith("http")) {
            throw IllegalStateException("Invalid m3u8 URL decoded from mewcdn fragment")
        }

        val pageHeaders = baseHeaders.newBuilder()
            .set("Referer", "$baseUrl/")
            .build()

        val response = client.newCall(GET(serverUrl, pageHeaders)).awaitSuccess()
        val hostMap = parseHostMap(response.body.string())
        val m3u8 = applyHostMap(rawM3u8, hostMap)

        val displayName = server.serverName.trimEnd('-', ' ')
        val typeSuffix = server.type.takeIf { it.isNotEmpty() }?.let { " - $it" } ?: ""

        val vidHeaders = baseHeaders.newBuilder()
            .set("Referer", "https://mewcdn.online/")
            .set("Origin", "https://mewcdn.online")
            .build()

        return extractVideosFromHlsUrl(
            masterUrl = m3u8,
            displayName = displayName,
            typeSuffix = typeSuffix,
            vidHeaders = vidHeaders,
            externalSubs = emptyList(),
            skipTimeStamps = emptyList(),
        )
    }

    private fun parseHostMap(html: String): Map<String, String> {
        val mapMatch = HOST_MAP_REGEX.find(html) ?: return emptyMap()
        return HOST_ENTRY_REGEX.findAll(mapMatch.groupValues[1]).associate {
            it.groupValues[1] to it.groupValues[2]
        }
    }

    private fun applyHostMap(url: String, hostMap: Map<String, String>): String {
        var result = url
        for ((origin, proxy) in hostMap) {
            if (result.contains(origin)) {
                result = result.replace(origin, proxy)
                break
            }
        }
        return result
    }

    companion object {
        const val INTERNAL_DATA_SEPARATOR = "\u0000"

        private const val MEGAPLAY_AES_KEY = "i?LMTAx0Q6,:}50U"
        private const val MEGAPLAY_AES_IV = "W0;27ToaUpl_P%'c"
        private const val MEGAPLAY_TOKEN_SECRET = "MpCdnT0k3n!9f2K#xQ7vL5mR8wN1pY4s"

        private val MEGAPLAY_HOST_REGEX = Regex("""megaplay\.[^/]+/stream/""", RegexOption.IGNORE_CASE)
        private val DATA_ID_REGEX = Regex("""data-id=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
        private val FILE_ID_REGEX = Regex("""File\s+(\d+)""", RegexOption.IGNORE_CASE)
        private val FILE_JSON_REGEX = Regex(""""file"\s*:\s*"([^"]+)"""")
        private val TOKEN_PARAM_REGEX = Regex("""[?&]token=""", RegexOption.IGNORE_CASE)
        private val PATH_KEY_REGEX = Regex("""/([a-f0-9]{32})/([a-f0-9]{32})/""", RegexOption.IGNORE_CASE)

        private val HOST_MAP_REGEX = Regex("""var HOST_MAP\s*=\s*\{([^}]+)\}""")
        private val HOST_ENTRY_REGEX = Regex("""'([^']+)'\s*:\s*'([^']+)'""")


        fun vrfEncrypt(input: String): String {
            var vrf = input
            VRF_ORDER.forEach { item ->
                when (item.second) {
                    "exchange" -> vrf = exchange(vrf, item.third)
                    "rc4" -> vrf = rc4Encrypt(item.third[0], vrf)
                    "reverse" -> vrf = vrf.reversed()
                    "base64" -> vrf = Base64.getUrlEncoder().withoutPadding().encodeToString(vrf.toByteArray(StandardCharsets.UTF_8))
                }
            }
            return java.net.URLEncoder.encode(vrf, "utf-8")
        }

        private fun rc4Encrypt(key: String, input: String): String {
            val output = rc4(key.toByteArray(StandardCharsets.UTF_8), input.toByteArray(StandardCharsets.UTF_8))
            return Base64.getUrlEncoder().withoutPadding().encodeToString(output)
        }

        private fun exchange(input: String, keys: List<String>): String {
            val key1 = keys[0]
            val key2 = keys[1]
            return input.map { i ->
                val idx = key1.indexOf(i)
                if (idx != -1) key2[idx] else i
            }.joinToString("")
        }

        fun rc4(key: ByteArray, input: ByteArray): ByteArray {
            val s = IntArray(256) { it }
            var j = 0
            for (i in 0 until 256) {
                j = (j + s[i] + (key[i % key.size].toInt() and 0xFF)) and 0xFF
                val tmp = s[i]
                s[i] = s[j]
                s[j] = tmp
            }
            var i = 0
            j = 0
            val out = ByteArray(input.size)
            for (k in input.indices) {
                i = (i + 1) and 0xFF
                j = (j + s[i]) and 0xFF
                val tmp = s[i]
                s[i] = s[j]
                s[j] = tmp
                val byteVal = s[(s[i] + s[j]) and 0xFF]
                out[k] = (input[k].toInt() xor byteVal).toByte()
            }
            return out
        }

        private val EXCHANGE_KEY_1 = listOf("AP6GeR8H0lwUz1", "UAz8Gwl10P6ReH")
        private const val KEY_1 = "ItFKjuWokn4ZpB"
        private const val KEY_2 = "fOyt97QWFB3"
        private val EXCHANGE_KEY_2 = listOf("1majSlPQd2M5", "da1l2jSmP5QM")
        private val EXCHANGE_KEY_3 = listOf("CPYvHj09Au3", "0jHA9CPYu3v")
        private const val KEY_3 = "736y1uTJpBLUX"

        private val VRF_ORDER = listOf(
            Triple(1, "exchange", EXCHANGE_KEY_1),
            Triple(2, "rc4", listOf(KEY_1)),
            Triple(3, "rc4", listOf(KEY_2)),
            Triple(4, "exchange", EXCHANGE_KEY_2),
            Triple(5, "exchange", EXCHANGE_KEY_3),
            Triple(6, "reverse", emptyList()),
            Triple(7, "rc4", listOf(KEY_3)),
            Triple(8, "base64", emptyList()),
        )
    }
}
