/*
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

package eu.kanade.tachiyomi.data.bff

import eu.kanade.domain.auth.service.AuthPreferences
import eu.kanade.tachiyomi.network.await
import eu.kanade.tachiyomi.ui.home.HomeMediaItem
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import logcat.LogPriority
import okhttp3.OkHttpClient
import okhttp3.Request
import tachiyomi.core.common.util.system.logcat
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.util.concurrent.TimeUnit

@Serializable
data class BFFMediaItemDto(
    val id: String,
    val title: String,
    val titleNormalized: String? = null,
    val posterUrl: String? = null,
    val bannerUrl: String? = null,
    val synopsis: String? = null,
    val status: String? = null,
    val season: String? = null,
    val year: Int? = null,
    val episodeCount: Int? = null,
    val score: Float? = null,
    val genres: List<String> = emptyList(),
    val providers: List<String> = emptyList(),
)

@Serializable
data class BFFSectionDto(
    val title: String,
    val items: List<BFFMediaItemDto> = emptyList(),
    val freshnessSeconds: Int = 300,
    val error: String? = null,
)

@Serializable
data class BFFHomeResponseDto(
    val schemaVersion: String = "v1",
    val timestamp: Long = 0L,
    val cached: Boolean = false,
    val spotlight: BFFSectionDto = BFFSectionDto("Spotlight"),
    val trending: BFFSectionDto = BFFSectionDto("Trending Now"),
    val popular: BFFSectionDto = BFFSectionDto("Most Popular"),
    val newReleases: BFFSectionDto = BFFSectionDto("New Releases"),
    val recommendations: BFFSectionDto? = null,
)

@Serializable
data class BFFBrowseResponseDto(
    val schemaVersion: String = "v1",
    val timestamp: Long = 0L,
    val cached: Boolean = false,
    val categories: List<String> = emptyList(),
    val genres: List<String> = emptyList(),
    val featured: BFFSectionDto = BFFSectionDto("Featured Collections"),
    val catalog: List<BFFMediaItemDto> = emptyList(),
    val total: Int = 0,
    val offset: Int = 0,
    val limit: Int = 50,
)

fun BFFMediaItemDto.toHomeMediaItem(): HomeMediaItem {
    return HomeMediaItem(
        id = "bff_$id",
        title = title,
        coverUrl = posterUrl,
        bannerUrl = bannerUrl,
        description = synopsis,
        score = score?.let { "${(it * 10).toInt()}%" },
        format = "Anime",
        year = year?.toString(),
        status = status,
        genres = genres,
    )
}

/**
 * Backward-compatible repository adapter for Yakusoku Backend-for-Frontend (BFF) endpoints.
 *
 * Guarantees:
 * - Aggregates Home and Browse payloads to reduce mobile round trips.
 * - Graceful fallback: when the backend is offline, unconfigured, or returns empty sections,
 *   callers fall back to direct source feeds (AnimeKai/AniList) and local database data.
 * - Zero private data leakage: public BFF endpoints never send or cache user library / watch history.
 * - Bounds payload sizes to prevent mobile memory spikes.
 */
class MobileBffRepository(
    private val client: OkHttpClient = Injekt.get(),
    private val authPreferences: AuthPreferences = Injekt.get(),
    private val json: Json = Json { ignoreUnknownKeys = true },
    private val timeProvider: () -> Long = { System.currentTimeMillis() },
) {
    // Short timeout client to prevent blocking Home screen on slow backends
    private val bffClient: OkHttpClient = client.newBuilder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .callTimeout(5, TimeUnit.SECONDS)
        .build()

    @Volatile
    private var lastEmptyCatalogTimestamp: Long = 0L
    private val emptyCatalogCooldownMs: Long = 60_000L // 60 seconds cooldown for empty backend catalog

    fun isEmptyCatalogCooldownActive(): Boolean {
        val now = timeProvider()
        return (now - lastEmptyCatalogTimestamp) < emptyCatalogCooldownMs
    }

    fun getBaseUrl(): String? {
        val host = authPreferences.authApiHost().get().trim().removeSuffix("/")
        return host.takeIf { it.isNotBlank() }
    }

    suspend fun fetchHome(forceRefresh: Boolean = false): BFFHomeResponseDto? {
        val base = getBaseUrl() ?: return null

        val now = timeProvider()
        if (!forceRefresh && (now - lastEmptyCatalogTimestamp) < emptyCatalogCooldownMs) {
            logcat(LogPriority.DEBUG) { "BFF Home catalog known to be empty; skipping to avoid waterfall delay" }
            return null
        }

        val request = Request.Builder()
            .url("$base/api/v1/mobile/home")
            .get()
            .build()

        return try {
            val response = bffClient.newCall(request).await()
            if (!response.isSuccessful) {
                logcat(LogPriority.DEBUG) { "BFF Home returned HTTP ${response.code}, falling back to direct source" }
                return null
            }
            val body = response.body.string()
            val parsed = json.decodeFromString<BFFHomeResponseDto>(body)
            if (parsed.schemaVersion != "v1") {
                logcat(LogPriority.WARN) { "BFF Home unsupported schema version: ${parsed.schemaVersion}" }
                return null
            }

            val isEmpty = parsed.spotlight.items.isEmpty() &&
                parsed.trending.items.isEmpty() &&
                parsed.popular.items.isEmpty() &&
                parsed.newReleases.items.isEmpty()

            if (isEmpty) {
                lastEmptyCatalogTimestamp = now
                logcat(LogPriority.DEBUG) { "BFF Home catalog is reachable but empty; active cooldown for 60s" }
                return null
            } else {
                lastEmptyCatalogTimestamp = 0L
            }

            // Bound payload size: cap each section at max 50 items
            parsed.copy(
                spotlight = parsed.spotlight.copy(items = parsed.spotlight.items.take(50)),
                trending = parsed.trending.copy(items = parsed.trending.items.take(50)),
                popular = parsed.popular.copy(items = parsed.popular.items.take(50)),
                newReleases = parsed.newReleases.copy(items = parsed.newReleases.items.take(50)),
            )
        } catch (e: Exception) {
            logcat(LogPriority.DEBUG, e) { "BFF Home query failed; direct source fallback active" }
            null
        }
    }

    suspend fun fetchBrowse(genre: String? = null, offset: Int = 0, limit: Int = 24): BFFBrowseResponseDto? {
        val base = getBaseUrl() ?: return null
        val safeLimit = limit.coerceIn(1, 50)
        val url = StringBuilder("$base/api/v1/mobile/browse?offset=$offset&limit=$safeLimit")
        if (!genre.isNullOrBlank()) {
            url.append("&genre=").append(genre)
        }

        val request = Request.Builder()
            .url(url.toString())
            .get()
            .build()

        return try {
            val response = bffClient.newCall(request).await()
            if (!response.isSuccessful) return null
            val body = response.body.string()
            val parsed = json.decodeFromString<BFFBrowseResponseDto>(body)
            parsed.copy(
                catalog = parsed.catalog.take(safeLimit),
            )
        } catch (e: Exception) {
            logcat(LogPriority.DEBUG, e) { "BFF Browse query failed" }
            null
        }
    }
}
