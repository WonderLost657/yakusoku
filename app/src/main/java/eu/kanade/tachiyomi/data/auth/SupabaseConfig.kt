package eu.kanade.tachiyomi.data.auth

import eu.kanade.domain.auth.service.AuthPreferences
import eu.kanade.tachiyomi.BuildConfig

object SupabaseConfig {
    const val PLACEHOLDER_URL = "https://your-project.supabase.co"
    const val PLACEHOLDER_ANON_KEY = "your-anon-key"

    fun getUrl(authPreferences: AuthPreferences? = null): String {
        val sysProp = System.getProperty("supabase.url")
        if (sysProp != null) {
            return sysProp.ifBlank { PLACEHOLDER_URL }.trimEnd('/')
        }
        val prefHost = authPreferences?.authApiHost()?.get()
        if (prefHost != null && prefHost.isEmpty()) {
            return PLACEHOLDER_URL
        }
        val buildConfigUrl = try {
            BuildConfig.SUPABASE_URL.trim().trimEnd('/')
        } catch (_: Throwable) {
            ""
        }
        if (buildConfigUrl.isNotBlank() && buildConfigUrl != PLACEHOLDER_URL) {
            return buildConfigUrl
        }
        val prefUrl = prefHost?.trim()
        if (!prefUrl.isNullOrBlank() &&
            prefUrl != PLACEHOLDER_URL &&
            prefUrl != AuthPreferences.DEFAULT_DEV_HOST &&
            prefUrl != AuthPreferences.DEFAULT_PROD_HOST &&
            prefUrl.startsWith("http")
        ) {
            return prefUrl.trimEnd('/')
        }
        return PLACEHOLDER_URL
    }

    fun getAnonKey(): String {
        val sysProp = System.getProperty("supabase.anon_key")
        if (sysProp != null) {
            return sysProp.ifBlank { PLACEHOLDER_ANON_KEY }
        }
        val buildConfigKey = try {
            BuildConfig.SUPABASE_ANON_KEY.trim()
        } catch (_: Throwable) {
            ""
        }
        if (buildConfigKey.isNotBlank() && buildConfigKey != PLACEHOLDER_ANON_KEY) {
            return buildConfigKey
        }
        return PLACEHOLDER_ANON_KEY
    }

    fun isConfigured(authPreferences: AuthPreferences? = null): Boolean {
        val url = getUrl(authPreferences)
        val key = getAnonKey()
        return url.isNotBlank() && url != PLACEHOLDER_URL && key.isNotBlank() && key != PLACEHOLDER_ANON_KEY
    }
}
