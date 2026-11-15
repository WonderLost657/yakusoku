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

package eu.kanade.tachiyomi.network.interceptor

import okhttp3.CacheControl
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Intelligent HTTP Response Cache Interceptor for Public Metadata and Catalog Queries.
 *
 * Requirements:
 * - Only handles idempotent read requests (GET/HEAD).
 * - Strictly avoids caching sensitive endpoints (auth, sync, login, user tokens).
 * - Strictly skips requests with Authorization or Supabase apikey headers.
 * - Injects stale-while-revalidate and stale-if-error semantics for eligible static metadata.
 * - Honors client explicit refresh flags (no-cache / no-store).
 */
class MetadataCacheInterceptor(
    private val defaultMaxAgeMinutes: Int = 10,
    private val defaultStaleDays: Int = 7,
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()

        // 1. Never cache non-idempotent or non-GET requests
        if (request.method != "GET" && request.method != "HEAD") {
            return chain.proceed(request)
        }

        // 2. Strict security gate: never cache sensitive auth or sync requests
        if (isSensitiveRequest(request)) {
            return chain.proceed(request)
        }

        // 3. Honor explicit client bypass / force-refresh
        val clientCacheControl = request.cacheControl
        if (clientCacheControl.noCache || clientCacheControl.noStore) {
            return chain.proceed(request)
        }

        val response = try {
            chain.proceed(request)
        } catch (e: IOException) {
            // If network fails completely and request is an eligible metadata query, attempt stale cache fallback
            if (isEligibleMetadataRequest(request)) {
                val staleRequest = request.newBuilder()
                    .cacheControl(
                        CacheControl.Builder()
                            .onlyIfCached()
                            .maxStale(defaultStaleDays, TimeUnit.DAYS)
                            .build()
                    )
                    .build()
                try {
                    val staleResponse = chain.proceed(staleRequest)
                    if (staleResponse.isSuccessful) {
                        return staleResponse
                    }
                    staleResponse.close()
                } catch (_: Exception) {
                    // Fall back to re-throwing original network exception
                }
            }
            throw e
        }

        // 4. Augment eligible responses with cache hints if upstream omitted them
        if (response.isSuccessful && isEligibleMetadataRequest(request)) {
            val existingCacheControl = response.header("Cache-Control")
            if (existingCacheControl.isNullOrBlank() || existingCacheControl.contains("no-cache")) {
                // If upstream has ETag or Last-Modified or is public metadata, provide safe cache bounds
                return response.newBuilder()
                    .header(
                        "Cache-Control",
                        "public, max-age=${defaultMaxAgeMinutes * 60}, stale-while-revalidate=86400, stale-if-error=${defaultStaleDays * 86400}"
                    )
                    .build()
            }
        }

        return response
    }

    private fun isSensitiveRequest(request: Request): Boolean {
        val url = request.url.encodedPath.lowercase()
        val authHeader = request.header("Authorization")
        val apiKeyHeader = request.header("apikey")

        if (!authHeader.isNullOrBlank() || !apiKeyHeader.isNullOrBlank()) {
            return true
        }

        return url.contains("/auth/") ||
            url.contains("/sync/") ||
            url.contains("/login") ||
            url.contains("/register") ||
            url.contains("/tokens") ||
            url.contains("/password") ||
            url.contains("/feedback")
    }

    private fun isEligibleMetadataRequest(request: Request): Boolean {
        val host = request.url.host.lowercase()
        val path = request.url.encodedPath.lowercase()

        // Catalog, artwork, and public metadata hosts
        return host.contains("anilist") ||
            host.contains("anichart") ||
            host.contains("myanimelist") ||
            host.contains("kitsu") ||
            path.contains("/catalog/") ||
            path.contains("/mobile/") ||
            path.endsWith(".jpg") ||
            path.endsWith(".png") ||
            path.endsWith(".webp")
    }
}
