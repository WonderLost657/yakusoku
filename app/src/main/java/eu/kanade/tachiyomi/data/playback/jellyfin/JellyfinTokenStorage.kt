package eu.kanade.tachiyomi.data.playback.jellyfin

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import tachiyomi.core.common.preference.PreferenceStore
import java.security.KeyStore
import java.util.concurrent.atomic.AtomicReference
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

interface JellyfinTokenStorage {
    fun getToken(): String?
    fun saveToken(token: String)
    fun clearToken()
}

class InMemoryJellyfinTokenStorage(
    initialToken: String? = null,
) : JellyfinTokenStorage {
    private val tokenRef = AtomicReference<String?>(initialToken)

    override fun getToken(): String? = tokenRef.get()

    override fun saveToken(token: String) {
        tokenRef.set(token)
    }

    override fun clearToken() {
        tokenRef.set(null)
    }
}

class AndroidKeystoreJellyfinTokenStorage(
    private val preferenceStore: PreferenceStore,
) : JellyfinTokenStorage {

    private val pref = preferenceStore.getString("playback_jellyfin_enc_token", "")
    private val fallback = InMemoryJellyfinTokenStorage()

    override fun getToken(): String? {
        val payload = pref.get()
        if (payload.isBlank()) return fallback.getToken()
        return try {
            decrypt(payload)
        } catch (e: Throwable) {
            clearToken()
            null
        }
    }

    override fun saveToken(token: String) {
        fallback.saveToken(token)
        try {
            val enc = encrypt(token)
            pref.set(enc)
        } catch (e: Throwable) {
            // Retain in fallback memory
        }
    }

    override fun clearToken() {
        fallback.clearToken()
        pref.delete()
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGen.init(spec)
        return keyGen.generateKey()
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
        if (combined.size < GCM_IV_LENGTH) throw IllegalArgumentException("Invalid encrypted payload length")
        val iv = ByteArray(GCM_IV_LENGTH)
        val ciphertext = ByteArray(combined.size - GCM_IV_LENGTH)
        System.arraycopy(combined, 0, iv, 0, GCM_IV_LENGTH)
        System.arraycopy(combined, GCM_IV_LENGTH, ciphertext, 0, ciphertext.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        val spec = GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), spec)
        return String(cipher.doFinal(ciphertext), Charsets.UTF_8)
    }

    companion object {
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "yakusoku_jellyfin_token_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_IV_LENGTH = 12
        private const val GCM_TAG_LENGTH_BITS = 128
    }
}
