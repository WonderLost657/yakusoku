package eu.kanade.tachiyomi.data.profile

import android.content.Context
import android.content.SharedPreferences
import java.security.MessageDigest
import java.util.UUID

data class LocalPrincipal(val provider: String, val issuer: String, val subject: String) {
    init {
        require(provider.isNotBlank() && issuer.isNotBlank() && subject.isNotBlank())
    }

    internal fun key(): String {
        val encoded = listOf(provider, issuer, subject).joinToString("") { "${it.length}:$it" }
        return MessageDigest.getInstance("SHA-256").digest(encoded.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
    }
}

data class LocalProfile(val ownerKey: String?, val slot: String, val generation: Long) {
    val mangaDatabase: String get() = if (slot == LEGACY_SLOT) "tachiyomi.db" else "profile_$slot.db"
    val animeDatabase: String get() = if (slot == LEGACY_SLOT) "tachiyomi.animedb" else "profile_$slot.animedb"
    val preferenceName: String? get() = if (slot == LEGACY_SLOT) null else "profile_$slot"
}

private const val LEGACY_SLOT = "legacy"

/** One instance is frozen for the lifetime of the process. */
class LocalProfileStore internal constructor(private val storage: ProfileStorage) {
    constructor(
        context: Context,
    ) : this(AndroidProfileStorage(context.getSharedPreferences("local_profiles", Context.MODE_PRIVATE)))

    val active: LocalProfile = readActive()

    /** False during a pending restart, on corrupt state, and for mismatched credentials. */
    fun matches(principal: LocalPrincipal): Boolean =
        active.ownerKey == principal.key() && runCatching { readActive() == active }.getOrDefault(false)

    fun isCurrent(): Boolean = runCatching { readActive() == active }.getOrDefault(false)

    fun hasProfile(principal: LocalPrincipal): Boolean = storage.get("account_${principal.key()}") != null

    /** Persist a new activation before the process is restarted. */
    @Synchronized
    fun activate(principal: LocalPrincipal?, adoptGuest: Boolean = false): Boolean {
        check(readActive() == active) { "Profile activation already pending." }
        val owner = principal?.key()
        if (owner == active.ownerKey) return false
        require(!adoptGuest || (owner != null && active.ownerKey == null))

        val mapping = if (owner == null) GUEST_SLOT else "account_$owner"
        val existing = storage.get(mapping)
        require(!adoptGuest || existing == null) { "Account already has a local profile." }
        val slot = existing ?: if (adoptGuest) active.slot else UUID.randomUUID().toString()
        val values = mutableMapOf(
            ACTIVE_OWNER to owner.orEmpty(),
            ACTIVE_SLOT to slot,
            GENERATION to (active.generation + 1).toString(),
            mapping to slot,
        )
        if (active.ownerKey == null && storage.get(GUEST_SLOT) == null) values[GUEST_SLOT] = active.slot
        if (adoptGuest) values[GUEST_SLOT] = UUID.randomUUID().toString()
        check(storage.commit(values)) { "Could not persist profile activation." }
        return true
    }

    private fun readActive(): LocalProfile {
        val storedSlot = storage.get(ACTIVE_SLOT)
        val storedOwner = storage.get(ACTIVE_OWNER)
        val storedGeneration = storage.get(GENERATION)
        if (storedSlot == null && storedOwner == null && storedGeneration == null) {
            return LocalProfile(null, LEGACY_SLOT, 0)
        }
        require(storedSlot != null && storedOwner != null && storedGeneration != null)
        val slot = storedSlot
        require(slot == LEGACY_SLOT || runCatching { UUID.fromString(slot).toString() == slot }.getOrDefault(false))
        val owner = storedOwner.ifEmpty { null }
        require(owner == null || owner.matches(Regex("[0-9a-f]{64}")))
        require(storage.get(if (owner == null) GUEST_SLOT else "account_$owner") == slot)
        val generation = storedGeneration.toLong()
        require(generation >= 0)
        return LocalProfile(owner, slot, generation)
    }

    private companion object {
        const val ACTIVE_OWNER = "active_owner"
        const val ACTIVE_SLOT = "active_slot"
        const val GENERATION = "generation"
        const val GUEST_SLOT = "guest_slot"
    }
}

internal interface ProfileStorage {
    fun get(key: String): String?
    fun commit(values: Map<String, String>): Boolean
}

private class AndroidProfileStorage(private val preferences: SharedPreferences) : ProfileStorage {
    override fun get(key: String): String? = preferences.getString(key, null)
    override fun commit(values: Map<String, String>): Boolean {
        val editor = preferences.edit()
        values.forEach { (key, value) -> editor.putString(key, value) }
        return editor.commit()
    }
}
