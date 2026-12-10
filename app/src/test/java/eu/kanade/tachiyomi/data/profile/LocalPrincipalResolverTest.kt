package eu.kanade.tachiyomi.data.profile

import eu.kanade.domain.auth.model.AuthState
import eu.kanade.domain.auth.model.AuthTokens
import eu.kanade.domain.auth.model.AuthUser
import eu.kanade.domain.auth.service.AuthPreferences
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
}
