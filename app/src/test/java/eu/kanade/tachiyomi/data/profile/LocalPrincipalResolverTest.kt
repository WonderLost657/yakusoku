package eu.kanade.tachiyomi.data.profile

import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import eu.kanade.domain.auth.model.AuthState
import eu.kanade.domain.auth.model.AuthTokens
import eu.kanade.domain.auth.model.AuthUser
import eu.kanade.domain.auth.service.AuthPreferences
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.InMemoryPreferenceStore
import java.util.Base64

class LocalPrincipalResolverTest {
    @Test
    fun `supabase principal requires token subject and issuer to match`() {
        val previous = System.getProperty("supabase.url")
        System.setProperty("supabase.url", "https://example.test")
        try {
            val preferences = AuthPreferences(InMemoryPreferenceStore())
            val user = AuthUser(id = "user-a", username = "a", email = "a@example.test")
            fun state(subject: String, issuer: String): AuthState.Authenticated {
                val payload = """{"sub":"$subject","iss":"$issuer"}"""
                val encoded = Base64.getUrlEncoder().withoutPadding().encodeToString(payload.toByteArray())
                return AuthState.Authenticated(user, AuthTokens("header.$encoded.signature"))
            }
            val issuer = "https://example.test/auth/v1"
            assertEquals(LocalPrincipal("supabase", issuer, "user-a"), localPrincipal(state("user-a", issuer), preferences))
            assertNull(localPrincipal(state("user-b", issuer), preferences))
            assertNull(localPrincipal(state("user-a", "https://other.test/auth/v1"), preferences))
            val storage = object : ProfileStorage {
                val values = mutableMapOf<String, String>()
                override fun get(key: String) = values[key]
                override fun commit(values: Map<String, String>): Boolean { this.values.putAll(values); return true }
            }
            val guest = LocalProfileStore(storage)
            val principal = requireNotNull(localPrincipal(state("user-a", issuer), preferences))
            assertFalse(canShowLocalProfile(guest, state("user-a", issuer), preferences))
            guest.activate(principal)
            val account = LocalProfileStore(storage)
            assertTrue(canShowLocalProfile(account, state("user-a", issuer), preferences))
            assertFalse(canShowLocalProfile(account, AuthState.Guest, preferences))
            assertFalse(canShowLocalProfile(account, state("user-b", issuer), preferences))
            preferences.saveUser(user)
            assertTrue(canShowLocalProfile(account, AuthState.RestoringSession, preferences))
        } finally {
            if (previous == null) System.clearProperty("supabase.url") else System.setProperty("supabase.url", previous)
        }
    }

    @Test
    fun `firebase principal allows cached FirebaseAuthenticated, BackendUnavailable, and RestoringSession without wiping owner`() {
        val options = mockk<FirebaseOptions> {
            every { projectId } returns "yakusoku-test"
        }
        val mockApp = mockk<FirebaseApp> { every { this@mockk.options } returns options }
        mockkStatic(FirebaseApp::class)
        try {
            every { FirebaseApp.getInstance() } returns mockApp
            val preferences = AuthPreferences(InMemoryPreferenceStore())
            val userA = AuthUser(id = "fb-uid-a", username = "alice", email = "alice@example.test")
            val userB = AuthUser(id = "fb-uid-b", username = "bob", email = "bob@example.test")
            val storage = object : ProfileStorage {
                val values = mutableMapOf<String, String>()
                override fun get(key: String) = values[key]
                override fun commit(values: Map<String, String>): Boolean { this.values.putAll(values); return true }
            }
            val guestStore = LocalProfileStore(storage)
            val principalA = requireNotNull(savedFirebasePrincipal(userA))
            guestStore.activate(principalA)
            val store = LocalProfileStore(storage)

            // Cached Firebase user on cold start before FirebaseAuth.currentUser hydrates
            preferences.saveUser(userA)
            assertTrue(canShowLocalProfile(store, AuthState.FirebaseAuthenticated(userA), preferences))
            assertTrue(canShowLocalProfile(store, AuthState.BackendUnavailable(userA), preferences))
            assertTrue(canShowLocalProfile(store, AuthState.RestoringSession, preferences))

            // Different Firebase user or Guest must stay blocked by the profile barrier
            assertFalse(canShowLocalProfile(store, AuthState.FirebaseAuthenticated(userB), preferences))
            assertFalse(canShowLocalProfile(store, AuthState.BackendUnavailable(userB), preferences))
            assertFalse(canShowLocalProfile(store, AuthState.Guest, preferences))
            preferences.clearUser()
            assertFalse(canShowLocalProfile(store, AuthState.RestoringSession, preferences))
        } finally {
            unmockkStatic(FirebaseApp::class)
        }
    }
}
