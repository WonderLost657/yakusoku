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
 * Requirements & Guarantees:
 * 1. Only handles idempotent read requests (GET/HEAD). Non-GET requests (e.g. POST/PUT/DELETE) are never cached.
 * 2. Strict security gate: requests with Authorization, apikey, or targeting auth/sync/feedback endpoints
 *    bypass caching and are never cached in public namespaces.
 * 3. Strictly respects upstream `no-store` and `private` response directives; never overrides them with public.
 * 4. Augments eligible public responses omitting cache bounds with safe max-age and stale bounds.
 * 5. Supports offline fallback with .onlyIfCached() for eligible metadata when network fails.
 * 6. Honors client explicit refresh flags (no-cache / no-store).
 * 7. Note: AniList GraphQL requests are HTTP POSTs and are explicitly NOT cached by OkHttp's HTTP response cache;
 *    they are handled by AnilistMetadataService's in-memory LRU cache.
 */
class MetadataCacheInterceptor(
    val defaultMaxAgeMinutes: Int = 10,
    val defaultStaleDays: Int = 7,
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()

        // 1. Never cache non-idempotent or non-GET requests
        if (request.method != "GET" && request.method != "HEAD") {
            return chain.proceed(request)
        }

        // 2. Strict security gate: never cache sensitive auth, tokens, sync, or user records
        if (isSensitiveRequest(request)) {
            return chain.proceed(request)
        }

        // 3. Honor explicit client bypass / force-refresh
        val clientCacheControl = request.cacheControl
        if (clientCacheControl.noCache || clientCacheControl.noStore) {
            return chain.proceed(request)
        }

        // 4. Proceed with request; on network failure, attempt offline stale cache retrieval
        val response = try {
            chain.proceed(request)
        } catch (e: IOException) {
            if (isEligibleMetadataRequest(request)) {
                val staleRequest = request.newBuilder()
                    .cacheControl(
                        CacheControl.Builder()
                            .onlyIfCached()
                            .maxStale(defaultStaleDays, TimeUnit.DAYS)
                            .build(),
                    )
                    .build()
                try {
                    val staleResponse = chain.proceed(staleRequest)
                    if (staleResponse.isSuccessful) {
                        return staleResponse
                    }
                    staleResponse.close()
                } catch (_: IOException) {
                    // Re-throw original IOException
                }
            }
            throw e
        }

        return response
    }

    /**
     * Network-level interceptor to rewrite upstream response headers for public metadata
     * before OkHttp's internal CacheInterceptor decides whether to store the response to disk.
     */
    fun asNetworkInterceptor(): Interceptor = Interceptor { chain ->
        val request = chain.request()
        val response = chain.proceed(request)

        if (request.method != "GET" && request.method != "HEAD") {
            return@Interceptor response
        }
        if (isSensitiveRequest(request)) {
            return@Interceptor response
        }

        val upstreamCc = response.cacheControl
        // Strictly preserve and respect private or no-store directives
        if (upstreamCc.noStore || upstreamCc.isPrivate) {
            return@Interceptor response
        }

        // Augment eligible responses with cache hints if upstream omitted them
        if (response.isSuccessful && isEligibleMetadataRequest(request)) {
            val existingCacheControl = response.header("Cache-Control")
            if (existingCacheControl.isNullOrBlank() ||
                (!upstreamCc.noStore && !upstreamCc.isPrivate && upstreamCc.noCache)
            ) {
                return@Interceptor response.newBuilder()
                    .header(
                        "Cache-Control",
                        "public, max-age=${defaultMaxAgeMinutes * 60}, stale-while-revalidate=86400, stale-if-error=${defaultStaleDays * 86400}",
                    )
                    .build()
            }
        }

        response
    }

    fun isSensitiveRequest(request: Request): Boolean {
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
            url.contains("/feedback") ||
            url.contains("/supabase")
    }

    fun isEligibleMetadataRequest(request: Request): Boolean {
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
