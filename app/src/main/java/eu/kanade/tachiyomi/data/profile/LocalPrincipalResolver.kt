package eu.kanade.tachiyomi.data.profile

import com.google.firebase.FirebaseApp
import eu.kanade.domain.auth.model.AuthState
import eu.kanade.domain.auth.service.AuthPreferences
import eu.kanade.domain.auth.service.FirebaseAuthService
import eu.kanade.tachiyomi.data.auth.SupabaseConfig
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.Base64

/** Resolve only an active authenticated state; restoring and errors are not cloud authority. */
fun localPrincipal(state: AuthState, preferences: AuthPreferences): LocalPrincipal? = runCatching {
    when (state) {
        is AuthState.FirebaseAuthenticated -> {
            val project = FirebaseApp.getInstance().options.projectId?.takeIf { it.isNotBlank() } ?: return null
            if (FirebaseAuthService.getCurrentFirebaseUser()?.uid != state.user.id) return null
            LocalPrincipal("firebase", "https://securetoken.google.com/$project", state.user.id)
        }
        is AuthState.Authenticated -> {
            val url = SupabaseConfig.getUrl(preferences).trimEnd('/')
            if (url == SupabaseConfig.PLACEHOLDER_URL) return null
            val issuer = "$url/auth/v1"
            val tokenParts = state.tokens.accessToken.split('.')
            if (tokenParts.size != 3) return null
            val payload = Json.parseToJsonElement(String(Base64.getUrlDecoder().decode(tokenParts[1]), Charsets.UTF_8)).jsonObject
            if (payload["sub"]?.jsonPrimitive?.contentOrNull != state.user.id || payload["iss"]?.jsonPrimitive?.contentOrNull != issuer) return null
            LocalPrincipal("supabase", issuer, state.user.id)
        }
        else -> null
    }
}.getOrNull()
