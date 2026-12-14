package eu.kanade.tachiyomi.data.profile

import com.google.firebase.FirebaseApp
import eu.kanade.domain.auth.model.AuthState
import eu.kanade.domain.auth.model.AuthUser
import eu.kanade.domain.auth.service.AuthPreferences
import eu.kanade.tachiyomi.data.auth.SupabaseConfig

internal fun savedFirebasePrincipal(user: AuthUser?): LocalPrincipal? = runCatching {
    val uid = user?.id?.takeIf { it.isNotBlank() } ?: return null
    val project = FirebaseApp.getInstance().options.projectId?.takeIf { it.isNotBlank() } ?: return null
    LocalPrincipal("firebase", "https://securetoken.google.com/$project", uid)
}.getOrNull()

fun canShowLocalProfile(store: LocalProfileStore, state: AuthState, preferences: AuthPreferences): Boolean {
    if (!store.isCurrent()) return false
    if (store.active.ownerKey == null) return state !is AuthState.Authenticated && state !is AuthState.FirebaseAuthenticated
    val principal = when (state) {
        is AuthState.FirebaseAuthenticated -> localPrincipal(state, preferences) ?: savedFirebasePrincipal(state.user)
        is AuthState.BackendUnavailable, AuthState.RestoringSession -> {
            val user = if (state is AuthState.BackendUnavailable) state.user else preferences.currentUser()
            user?.let {
                val url = SupabaseConfig.getUrl(preferences).trimEnd('/')
                val supabase = if (url == SupabaseConfig.PLACEHOLDER_URL || it.id.isBlank()) null else LocalPrincipal("supabase", "$url/auth/v1", it.id)
                supabase?.takeIf(store::matches) ?: savedFirebasePrincipal(it)
            }
        }
        is AuthState.Error -> return canShowLocalProfile(store, state.previousState, preferences)
        else -> localPrincipal(state, preferences)
    }
    return principal != null && store.matches(principal)
}
