package eu.kanade.tachiyomi.data.profile

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class LocalProfileStoreTest {
    private val first = LocalPrincipal("firebase", "https://issuer.example", "user-1")
    private val second = LocalPrincipal("supabase", "https://issuer.example", "user-1")

    @Test
    fun `separate profiles survive switches and stale processes fail closed`() {
        val storage = MemoryStorage()
        val guest = LocalProfileStore(storage)
        assertEquals("tachiyomi.animedb", guest.active.animeDatabase)
        assertTrue(guest.activate(first))
        assertFalse(guest.isCurrent())
        val account = LocalProfileStore(storage)
        assertTrue(account.matches(first))
        assertFalse(account.matches(second))
        assertNotEquals(guest.active.slot, account.active.slot)
        account.activate(null)
        val restoredGuest = LocalProfileStore(storage)
        assertEquals(guest.active.slot, restoredGuest.active.slot)
        restoredGuest.activate(first)
        assertEquals(account.active.slot, LocalProfileStore(storage).active.slot)
    }

    @Test
    fun `adoption transfers guest slot and creates a new guest slot`() {
        val storage = MemoryStorage()
        val guest = LocalProfileStore(storage)
        guest.activate(first, adoptGuest = true)
        val account = LocalProfileStore(storage)
        assertEquals(guest.active.slot, account.active.slot)
        account.activate(null)
        val newGuest = LocalProfileStore(storage)
        assertNotEquals(account.active.slot, newGuest.active.slot)
        assertThrows(IllegalArgumentException::class.java) { newGuest.activate(first, adoptGuest = true) }
    }

    @Test
    fun `failed commit does not change activation`() {
        val storage = MemoryStorage()
        val guest = LocalProfileStore(storage)
        storage.fail = true
        assertThrows(IllegalStateException::class.java) { guest.activate(first) }
        assertTrue(guest.isCurrent())
        assertEquals(guest.active, LocalProfileStore(storage).active)
    }

    @Test
    fun `incomplete persisted state fails closed`() {
        val storage = MemoryStorage()
        storage.values["active_slot"] = "legacy"
        assertThrows(IllegalArgumentException::class.java) { LocalProfileStore(storage) }
    }

    private class MemoryStorage : ProfileStorage {
        val values = mutableMapOf<String, String>()
        var fail = false
        override fun get(key: String): String? = values[key]
        override fun commit(values: Map<String, String>): Boolean {
            if (fail) return false
            this.values.putAll(values)
            return true
        }
    }
}
