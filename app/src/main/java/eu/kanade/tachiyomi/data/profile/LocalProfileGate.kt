package eu.kanade.tachiyomi.data.profile

import eu.kanade.domain.auth.model.AuthState
import eu.kanade.domain.auth.service.AuthPreferences
import eu.kanade.tachiyomi.data.auth.SupabaseConfig

fun canShowLocalProfile(store: LocalProfileStore, state: AuthState, preferences: AuthPreferences): Boolean {
    if (!store.isCurrent()) return false
    if (store.active.ownerKey == null) return state !is AuthState.Authenticated && state !is AuthState.FirebaseAuthenticated
    val principal = when (state) {
        is AuthState.BackendUnavailable, AuthState.RestoringSession -> (if (state is AuthState.BackendUnavailable) state.user else preferences.currentUser())?.let {
            val url = SupabaseConfig.getUrl(preferences).trimEnd('/')
            if (url == SupabaseConfig.PLACEHOLDER_URL || it.id.isBlank()) null else LocalPrincipal("supabase", "$url/auth/v1", it.id)
        }
        is AuthState.Error -> return canShowLocalProfile(store, state.previousState, preferences)
        else -> localPrincipal(state, preferences)
    }
    return principal != null && store.matches(principal)
}
