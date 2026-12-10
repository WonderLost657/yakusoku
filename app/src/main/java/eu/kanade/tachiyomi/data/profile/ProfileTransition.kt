package eu.kanade.tachiyomi.data.profile

import android.app.ActivityManager
import android.content.Context
import androidx.preference.PreferenceManager
import kotlin.system.exitProcess

/** Complete preference writes, persist the new slot, and discard process-owned objects. */
fun exitForProfileChange(context: Context, store: LocalProfileStore, principal: LocalPrincipal?, adoptGuest: Boolean = false): Nothing {
    try {
        check(PreferenceManager.getDefaultSharedPreferences(context).edit().commit())
        store.active.preferenceName?.let { name ->
            check(context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().commit())
        }
        store.activate(principal, adoptGuest)
    } finally {
        runCatching {
            context.getSystemService(ActivityManager::class.java).appTasks.forEach { it.finishAndRemoveTask() }
        }
        android.os.Process.killProcess(android.os.Process.myPid())
        exitProcess(0)
    }
}
