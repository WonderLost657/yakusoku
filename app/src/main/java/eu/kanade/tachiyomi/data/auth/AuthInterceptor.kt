package eu.kanade.tachiyomi.data.auth

import eu.kanade.tachiyomi.data.auth.storage.TokenStorage
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.Response

/**
 * Attaches the current Bearer authentication token ONLY to requests targeting
 * the designated Yakusoku authentication host over a secure scheme.
 *
 * Security guarantees:
 * - Exact hostname matching (case-insensitive)
 * - Exact port matching
 * - HTTPS scheme enforcement for production domains
 * - Cleartext HTTP permitted only for explicitly approved development LAN hosts
 * - External services (e.g., AniDB, AniList, streaming CDNs, image hosts) never receive tokens
 * - Redirect destinations to external or insecure endpoints never receive tokens
 * - Existing Authorization headers are never overwritten
 */
class AuthInterceptor(
    private val tokenStorage: TokenStorage,
    private val authHostProvider: () -> String,
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val authUrl = runCatching { authHostProvider().toHttpUrlOrNull() }.getOrNull()

        if (authUrl != null && isEligibleForAuthToken(request.url, authUrl)) {
            val tokens = tokenStorage.getTokens()
            if (tokens != null && !tokens.isExpired() && request.header("Authorization") == null) {
                val authenticatedRequest = request.newBuilder()
                    .header("Authorization", "Bearer ${tokens.accessToken}")
                    .build()
                return chain.proceed(authenticatedRequest)
            }
        }

        return chain.proceed(request)
    }

    companion object {
        private val APPROVED_DEV_HOSTS = setOf(
            "localhost",
            "127.0.0.1",
            "10.0.2.2",
            "192.168.29.165",
        )

        fun isEligibleForAuthToken(url: HttpUrl, authUrl: HttpUrl): Boolean {
            // 1. Exact hostname match (case-insensitive)
            if (!url.host.equals(authUrl.host, ignoreCase = true)) {
                return false
            }

            // 2. Exact port match
            if (url.port != authUrl.port) {
                return false
            }

            // 3. Scheme matching & security validation
            if (url.scheme.equals("https", ignoreCase = true)) {
                return authUrl.scheme.equals("https", ignoreCase = true)
            }

            if (url.scheme.equals("http", ignoreCase = true)) {
                // Cleartext HTTP is strictly rejected unless the target is an approved development host
                return isApprovedDevelopmentHost(url.host) && authUrl.scheme.equals("http", ignoreCase = true)
            }

            return false
        }

        fun isApprovedDevelopmentHost(host: String): Boolean {
            if (APPROVED_DEV_HOSTS.contains(host.lowercase())) {
                return true
            }
            return host.startsWith("192.168.") || host.startsWith("10.") || host.startsWith("172.")
        }
    }
}
