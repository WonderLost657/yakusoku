package eu.kanade.tachiyomi.data.auth

import eu.kanade.domain.auth.model.*
import eu.kanade.domain.auth.service.*
import eu.kanade.tachiyomi.data.auth.storage.InMemoryTokenStorage
import io.mockk.*
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.InMemoryPreferenceStore

class AccountManagerTest {
    private val user = AuthUser("00000000-0000-0000-0000-000000000001", "alice", "old@example.com", displayName = "Alice")
    private val tokens = AuthTokens("token", "refresh", System.currentTimeMillis() + 3600000)
    private val preferences = AuthPreferences(InMemoryPreferenceStore())
    private val storage = InMemoryTokenStorage()
    private val client = mockk<AuthClient>(relaxed = true)
    private suspend fun TestScope.manager(account: AuthUser = user): AuthManager {
        coEvery { client.login(any()) } returns Result.success(AuthResponse(account, tokens))
        coEvery { client.logout(any()) } returns Result.success(Unit)
        coEvery { client.loadProfile(any()) } answers { Result.success(preferences.currentUser() ?: account) }
        return AuthManager(client, storage, preferences, scope = backgroundScope).also {
            it.login(LoginCredentials(account.email, "password" )).getOrThrow()
        }
    }
    @Test fun `confirmed profile changes persist and survive manager recreation`() = runTest {
        val manager = manager()
        coEvery { client.updateProfile(any(), any(), any(), any()) } returns Result.success(user.copy(username = "new_name", displayName = "New Name"))
        manager.updateProfile(user.id, "new_name", "New Name").getOrThrow()
        val restored = AuthManager(client, storage, preferences, scope = backgroundScope)
        assertEquals("new_name", (restored.state.value as AuthState.Authenticated).user.username)
        assertEquals("New Name", preferences.currentUser()?.displayName)
    }
    @Test fun `invalid names never reach the API`() = runTest {
        val manager = manager()
        assertTrue(manager.updateProfile(user.id, "bad name", "Name").isFailure)
        coVerify(exactly = 0) { client.updateProfile(any(), any(), any(), any()) }
    }
    @Test fun `late profile response cannot resurrect signed out account`() = runTest {
        val manager = manager()
        val waiting = CompletableDeferred<Unit>()
        coEvery { client.updateProfile(any(), any(), any(), any()) } coAnswers { waiting.await(); Result.success(user.copy(username = "late")) }
        val edit = async { manager.updateProfile(user.id, "late", "Alice") }
        runCurrent()
        val logout = async { manager.logout() }
        runCurrent()
        // Publishing Guest triggers the profile switch and exits the process after remote logout.
        assertEquals(AuthState.Loading, manager.state.value)
        assertNull(storage.getTokens())
        assertNull(preferences.currentUser())
        waiting.complete(Unit)
        assertTrue(edit.await().isFailure)
        logout.await().getOrThrow()
        coVerify(exactly = 1) { client.logout(tokens.accessToken) }
        assertEquals(AuthState.Guest, manager.state.value)
        assertNull(storage.getTokens())
        assertNull(preferences.currentUser())
    }
    @Test fun `concurrent edits serialize and newest edit remains persisted`() = runTest {
        val manager = manager()
        coEvery { client.updateProfile(any(), any(), any(), any()) } coAnswers {
            delay(100)
            Result.success(user.copy(username = thirdArg()))
        }
        val first = async { manager.updateProfile(user.id, "first", "Alice") }
        runCurrent()
        val second = async { manager.updateProfile(user.id, "second", "Alice") }
        first.await().getOrThrow(); second.await().getOrThrow()
        assertEquals("second", preferences.username().get())
    }
    @Test fun `OAuth only password editor is rejected without an API call`() = runTest {
        val manager = manager(user.copy(passwordAuth = false))
        assertTrue(manager.changePassword(user.id, "old", "NewPassword12345").isFailure)
        coVerify(exactly = 0) { client.changePassword(any(), any(), any(), any()) }
    }
    @Test fun `email remains unchanged while confirmation is pending`() = runTest {
        val manager = manager()
        coEvery { client.changeEmail(any(), any()) } returns Result.success(user)
        manager.changeEmail(user.id, "new@example.com").getOrThrow()
        assertEquals("old@example.com", preferences.currentUser()?.email)
    }
    @Test fun `another account response cannot overwrite current preferences`() = runTest {
        val manager = manager()
        coEvery { client.updateProfile(any(), any(), any(), any()) } returns Result.success(user.copy(id = "wrong"))
        assertTrue(manager.updateProfile(user.id, "alice", "Alice").isFailure)
        assertEquals(user.id, preferences.currentUser()?.id)
    }
    @Test fun `guest cannot edit profile or upload avatar`() = runTest {
        val manager = AuthManager(client, storage, preferences, scope = backgroundScope)
        assertTrue(manager.updateProfile(user.id, "alice", "Alice").isFailure)
        assertTrue(manager.saveAvatar(user.id, byteArrayOf(1)).isFailure)
        assertEquals(AuthState.Guest, manager.state.value)
    }
    @Test fun `failed persistence preserves existing profile`() = runTest {
        val manager = manager()
        coEvery { client.updateProfile(any(), any(), any(), any()) } returns Result.failure(java.io.IOException())
        assertTrue(manager.updateProfile(user.id, "new_name", "Alice").isFailure)
        assertEquals("alice", preferences.username().get())
    }
    @Test fun `expired authentication prevents profile mutation and clears expired identity`() = runTest {
        coEvery { client.login(any()) } returns Result.success(AuthResponse(user, tokens.copy(expiresAt = 1)))
        coEvery { client.loadProfile(any()) } returns Result.success(user)
        coEvery { client.refresh(any()) } returns Result.failure(AuthException(AuthErrorType.SESSION_EXPIRED, "Session expired."))
        val manager = AuthManager(client, storage, preferences, scope = backgroundScope)
        manager.login(LoginCredentials(user.email, "password")).getOrThrow()
        assertTrue(manager.updateProfile(user.id, "alice", "New name").isFailure)
        coVerify(exactly = 0) { client.updateProfile(any(), any(), any(), any()) }
        assertEquals(AuthState.Guest, manager.state.value)
        assertNull(preferences.currentUser())
        assertNull(storage.getTokens())
    }

}
