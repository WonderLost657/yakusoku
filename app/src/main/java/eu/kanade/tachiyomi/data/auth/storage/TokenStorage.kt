package eu.kanade.tachiyomi.data.auth.storage

import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import eu.kanade.domain.auth.model.AuthTokens
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import logcat.LogPriority
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.core.common.util.system.logcat
import java.security.KeyStore
import java.util.concurrent.atomic.AtomicReference
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

interface TokenStorage {
    fun getTokens(): AuthTokens?
    fun saveTokens(tokens: AuthTokens)
    fun clearTokens()
}

class InMemoryTokenStorage(
    initialTokens: AuthTokens? = null,
) : TokenStorage {
    private val tokenRef = AtomicReference<AuthTokens?>(initialTokens)

    override fun getTokens(): AuthTokens? = tokenRef.get()

    override fun saveTokens(tokens: AuthTokens) {
        tokenRef.set(tokens)
    }

    override fun clearTokens() {
        tokenRef.set(null)
    }
}

class AndroidKeystoreTokenStorage(
    private val preferenceStore: PreferenceStore,
    private val json: Json = Json { ignoreUnknownKeys = true },
) : TokenStorage {

    private val pref = preferenceStore.getString("encrypted_auth_tokens_payload", "")
    private val inMemoryFallback = InMemoryTokenStorage()

    override fun getTokens(): AuthTokens? {
        val payload = pref.get()
        if (payload.isBlank()) {
            return inMemoryFallback.getTokens()
        }

        return try {
            val decryptedJson = decrypt(payload)
            json.decodeFromString<AuthTokens>(decryptedJson)
        } catch (e: Throwable) {
            logcat(LogPriority.WARN, e) { "Failed to decrypt auth tokens from secure storage" }
            clearTokens()
            null
        }
    }

    override fun saveTokens(tokens: AuthTokens) {
        inMemoryFallback.saveTokens(tokens)
        try {
            val rawJson = json.encodeToString(tokens)
            val encryptedPayload = encrypt(rawJson)
            pref.set(encryptedPayload)
        } catch (e: Throwable) {
            logcat(LogPriority.WARN, e) { "Failed to encrypt auth tokens with AndroidKeyStore; retained in memory" }
        }
    }

    override fun clearTokens() {
        inMemoryFallback.clearTokens()
        pref.delete()
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existingKey = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existingKey != null) {
            return existingKey
        }

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()

        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    private fun encrypt(plaintext: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(iv.size + ciphertext.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(ciphertext, 0, combined, iv.size, ciphertext.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    private fun decrypt(encryptedBase64: String): String {
        val combined = Base64.decode(encryptedBase64, Base64.NO_WRAP)
        if (combined.size < GCM_IV_LENGTH) {
            throw IllegalArgumentException("Invalid encrypted payload length")
        }
        val iv = ByteArray(GCM_IV_LENGTH)
        val ciphertext = ByteArray(combined.size - GCM_IV_LENGTH)
        System.arraycopy(combined, 0, iv, 0, GCM_IV_LENGTH)
        System.arraycopy(combined, GCM_IV_LENGTH, ciphertext, 0, ciphertext.size)

        val cipher = Cipher.getInstance(TRANSFORMATION)
        val spec = GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), spec)
        val decryptedBytes = cipher.doFinal(ciphertext)
        return String(decryptedBytes, Charsets.UTF_8)
    }

    companion object {
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "yakusoku_auth_tokens_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_IV_LENGTH = 12
        private const val GCM_TAG_LENGTH_BITS = 128
    }
}
