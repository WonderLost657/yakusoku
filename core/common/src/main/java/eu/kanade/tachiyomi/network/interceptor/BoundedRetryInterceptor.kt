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

import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.concurrent.ThreadLocalRandom

/**
 * Production-grade Bounded Retry Interceptor with Exponential Backoff and Jitter.
 *
 * Automatically retries transient network failures and 5xx server errors for idempotent calls
 * (GET, HEAD) with bounded exponential delay and random jitter.
 * Never retries non-retryable errors (e.g. HTTP 400, 401, 403, 404) or cancelled calls.
 */
class BoundedRetryInterceptor(
    private val maxRetries: Int = 2,
    private val baseDelayMs: Long = 300L,
    private val maxDelayMs: Long = 3000L,
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        var response: Response? = null
        var lastException: IOException? = null
        var attempt = 0

        while (attempt <= maxRetries) {
            if (chain.call().isCanceled()) {
                throw IOException("Canceled")
            }

            try {
                response?.close()
                response = chain.proceed(request)

                // Return immediately on success or non-retryable status
                if (response.isSuccessful || !isRetryableStatusCode(response.code) || !isIdempotent(request)) {
                    return response
                }
            } catch (e: IOException) {
                lastException = e
                if (!isRetryableException(e) || !isIdempotent(request) || attempt >= maxRetries) {
                    throw e
                }
            }

            attempt++
            if (attempt <= maxRetries) {
                val retryAfterSeconds = response?.header("Retry-After")?.toLongOrNull()
                val sleepTimeMs = if (retryAfterSeconds != null && retryAfterSeconds in 1..5) {
                    retryAfterSeconds * 1000L
                } else {
                    calculateBackoff(attempt)
                }

                try {
                    Thread.sleep(sleepTimeMs)
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                    response?.let { return it }
                    throw lastException ?: IOException("Retry interrupted")
                }
            }
        }

        return response ?: throw (lastException ?: IOException("Request failed after $attempt attempts"))
    }

    private fun isIdempotent(request: Request): Boolean {
        return request.method in setOf("GET", "HEAD", "OPTIONS")
    }

    private fun isRetryableStatusCode(code: Int): Boolean {
        return code == 502 || code == 503 || code == 504 || code == 408
    }

    private fun isRetryableException(e: IOException): Boolean {
        return e is SocketTimeoutException || e.message?.contains("unexpected end of stream", ignoreCase = true) == true
    }

    private fun calculateBackoff(attempt: Int): Long {
        val exponential = baseDelayMs * (1L shl (attempt - 1))
        val jitter = ThreadLocalRandom.current().nextLong(50L, 200L)
        return (exponential + jitter).coerceAtMost(maxDelayMs)
    }
}
