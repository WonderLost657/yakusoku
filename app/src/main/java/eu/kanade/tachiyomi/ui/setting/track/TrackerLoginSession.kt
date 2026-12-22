package eu.kanade.tachiyomi.ui.setting.track

import android.content.Context
import android.net.Uri
import java.util.UUID

/** One pending browser login, shared across recreation but consumed at most once. */
internal object TrackerLoginSession {
    private const val STORE = "tracker_pending_login"
    private const val TTL = 10 * 60 * 1000L

    @Synchronized
    fun begin(context: Context, url: Uri, host: String): Uri {
        val state = UUID.randomUUID().toString()
        check(
            context.getSharedPreferences(STORE, Context.MODE_PRIVATE).edit()
                .putString("host", host).putString("state", state)
                .putLong("started", System.currentTimeMillis()).commit(),
        )
        return url.buildUpon().appendQueryParameter("state", state).build()
    }

    @Synchronized
    fun consume(context: Context, callback: Uri): Boolean {
        if (callback.scheme != "aniyomi" || !callback.isHierarchical || callback.host.isNullOrBlank()) return false
        val prefs = context.getSharedPreferences(STORE, Context.MODE_PRIVATE)
        val params = if (callback.fragment !=
            null
        ) {
            Uri.parse("https://callback.invalid/?${callback.fragment}")
        } else {
            callback
        }
        val state = callback.getQueryParameter("state") ?: params.getQueryParameter("state") ?: return false
        val elapsed = System.currentTimeMillis() - prefs.getLong("started", 0L)
        if (elapsed !in 0..TTL ||
            callback.host != prefs.getString("host", null) ||
            state != prefs.getString("state", null)
        ) {
            return false
        }
        return prefs.edit().clear().commit()
    }
}
