package eu.kanade.tachiyomi.data.profile

import eu.kanade.domain.feedback.FeedbackDocument
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Base64
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Thrown when a portable profile file cannot be parsed, validated, or authenticated.
 * Callers must surface this cleanly without mutating any local user data.
 */
class ProfileDecryptionException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Unencrypted envelope metadata inspected before prompting for a passphrase.
 */
@Serializable
data class ProfileHeader(
    val format: String,
    val profileName: String,
    val exportedAt: String,
    val iterations: Int = YakusokuProfileCodec.DEFAULT_ITERATIONS,
)

@Serializable
data class YakusokuProfileEnvelope(
    val format: String = YakusokuProfileCodec.FORMAT_V1,
    val profileName: String,
    val exportedAt: String,
    val kdf: String = YakusokuProfileCodec.KDF_PBKDF2,
    val iterations: Int = YakusokuProfileCodec.DEFAULT_ITERATIONS,
    val salt: String,
    val iv: String,
    val cipher: String = YakusokuProfileCodec.CIPHER_AES_GCM,
    val ciphertext: String,
)

@Serializable
sealed class PortablePrefValue {
    @Serializable
    @SerialName("int")
    data class IntVal(val value: Int) : PortablePrefValue()

    @Serializable
    @SerialName("long")
    data class LongVal(val value: Long) : PortablePrefValue()

    @Serializable
    @SerialName("float")
    data class FloatVal(val value: Float) : PortablePrefValue()

    @Serializable
    @SerialName("boolean")
    data class BooleanVal(val value: Boolean) : PortablePrefValue()

    @Serializable
    @SerialName("string")
    data class StringVal(val value: String) : PortablePrefValue()

    @Serializable
    @SerialName("string_set")
    data class StringSetVal(val value: Set<String>) : PortablePrefValue()
}

@Serializable
data class PortableCategory(
    val name: String,
    val order: Long = 0L,
    val flags: Long = 0L,
    val hidden: Boolean = false,
)

@Serializable
data class PortableEpisode(
    val url: String,
    val name: String,
    val scanlator: String? = null,
    val seen: Boolean = false,
    val bookmark: Boolean = false,
    val fillermark: Boolean = false,
    val lastSecondSeen: Long = 0L,
    val totalSeconds: Long = 0L,
    val episodeNumber: Float = 0f,
    val sourceOrder: Long = 0L,
    val dateFetch: Long = 0L,
    val dateUpload: Long = 0L,
    val version: Long = 0L,
    val summary: String? = null,
    val previewUrl: String? = null,
    val memoJson: String? = null,
)

@Serializable
data class PortableAnimeHistory(
    val episodeUrl: String,
    val lastSeenMs: Long,
)

@Serializable
data class PortableAnimeTrack(
    val trackerId: Long,
    val remoteId: Long,
    val libraryId: Long? = null,
    val title: String,
    val lastEpisodeSeen: Double = 0.0,
    val totalEpisodes: Long = 0L,
    val status: Long = 0L,
    val score: Double = 0.0,
    val remoteUrl: String = "",
    val startDate: Long = 0L,
    val finishDate: Long = 0L,
    val isPrivate: Boolean = false,
)

@Serializable
data class PortableAnime(
    val source: Long,
    val url: String,
    val title: String,
    val artist: String? = null,
    val author: String? = null,
    val description: String? = null,
    val genre: List<String> = emptyList(),
    val status: Long = 0L,
    val thumbnailUrl: String? = null,
    val backgroundUrl: String? = null,
    val favorite: Boolean = true,
    val dateAdded: Long = 0L,
    val viewerFlags: Long = 0L,
    val episodeFlags: Long = 0L,
    val updateStrategy: String = "ALWAYS_UPDATE",
    val lastModifiedAt: Long = 0L,
    val favoriteModifiedAt: Long? = null,
    val version: Long = 0L,
    val fetchType: String = "Episodes",
    val seasonFlags: Long = 0L,
    val seasonNumber: Double = -1.0,
    val seasonSourceOrder: Long = 0L,
    val memoJson: String? = null,
    val categories: List<String> = emptyList(),
    val episodes: List<PortableEpisode> = emptyList(),
    val tracking: List<PortableAnimeTrack> = emptyList(),
    val history: List<PortableAnimeHistory> = emptyList(),
)

@Serializable
data class PortableChapter(
    val url: String,
    val name: String,
    val scanlator: String? = null,
    val read: Boolean = false,
    val bookmark: Boolean = false,
    val lastPageRead: Long = 0L,
    val chapterNumber: Float = 0f,
    val sourceOrder: Long = 0L,
    val dateFetch: Long = 0L,
    val dateUpload: Long = 0L,
    val version: Long = 0L,
    val memoJson: String? = null,
)

@Serializable
data class PortableMangaHistory(
    val chapterUrl: String,
    val lastReadMs: Long,
    val readDuration: Long = 0L,
)

@Serializable
data class PortableMangaTrack(
    val trackerId: Long,
    val remoteId: Long,
    val libraryId: Long? = null,
    val title: String,
    val lastChapterRead: Double = 0.0,
    val totalChapters: Long = 0L,
    val status: Long = 0L,
    val score: Double = 0.0,
    val remoteUrl: String = "",
    val startDate: Long = 0L,
    val finishDate: Long = 0L,
    val isPrivate: Boolean = false,
)

@Serializable
data class PortableManga(
    val source: Long,
    val url: String,
    val title: String,
    val artist: String? = null,
    val author: String? = null,
    val description: String? = null,
    val genre: List<String> = emptyList(),
    val status: Long = 0L,
    val thumbnailUrl: String? = null,
    val favorite: Boolean = true,
    val dateAdded: Long = 0L,
    val viewerFlags: Long = 0L,
    val chapterFlags: Long = 0L,
    val updateStrategy: String = "ALWAYS_UPDATE",
    val lastModifiedAt: Long = 0L,
    val favoriteModifiedAt: Long? = null,
    val version: Long = 0L,
    val memoJson: String? = null,
    val excludedScanlators: List<String> = emptyList(),
    val categories: List<String> = emptyList(),
    val chapters: List<PortableChapter> = emptyList(),
    val tracking: List<PortableMangaTrack> = emptyList(),
    val history: List<PortableMangaHistory> = emptyList(),
)

@Serializable
data class PortableYtieSnapshot(
    val snapshotId: String,
    val profileId: String = "default",
    val profileRevision: Long = 0L,
    val capturedAtUtc: Long = 0L,
    val snapshotJson: String,
)

@Serializable
data class PortableReadingChoice(
    val scope: String,
    val feature: String,
    val choice: String,
)

@Serializable
data class PortableYtieState(
    val profileJson: String? = null,
    val profileSchemaVersion: Long = 1L,
    val profileAlgorithmVersion: String = "1",
    val profileTaxonomyVersion: Long = 1L,
    val profileRevision: Long = 0L,
    val profileGeneratedAtUtc: Long = 0L,
    val profileLastMeaningfulUpdateUtc: Long = 0L,
    val profileIsColdStart: Boolean = true,
    val explicitPreferencesJson: String? = null,
    val explicitUpdatedAtUtc: Long = 0L,
    val snapshots: List<PortableYtieSnapshot> = emptyList(),
    val readingObservationsJson: List<String> = emptyList(),
    val readingChoices: List<PortableReadingChoice> = emptyList(),
    val recordingEnabled: Boolean = false,
    val readingEnabled: Boolean = false,
    val transferEnabled: Boolean = false,
    val rawEventRetentionDays: Int = 90,
    val storeSearchQueryText: Boolean = false,
)

@Serializable
data class YakusokuProfilePayload(
    val profileName: String,
    val exportedAt: String,
    val appVersion: String,
    val animeCategories: List<PortableCategory> = emptyList(),
    val anime: List<PortableAnime> = emptyList(),
    val mangaCategories: List<PortableCategory> = emptyList(),
    val manga: List<PortableManga> = emptyList(),
    val feedbackDocument: FeedbackDocument = FeedbackDocument(),
    val ytie: PortableYtieState = PortableYtieState(),
    val preferredAudioLanguage: String = "NO_PREFERENCE",
    val preferences: Map<String, PortablePrefValue> = emptyMap(),
)

/**
 * Self-contained AES-256-GCM + Gzip + PBKDF2WithHmacSHA256 portable profile codec.
 *
 * All sensitive user data is compressed with Gzip and encrypted under a 256-bit key derived
 * from the user's passphrase (310,000 iterations, random 16-byte salt, random 12-byte IV).
 * Unencrypted envelope metadata is bound as GCM Additional Authenticated Data (AAD) so any
 * tampering with profileName, exportedAt, format, kdf, or iterations fails authentication.
 */
object YakusokuProfileCodec {
    const val FORMAT_V1 = "yakusoku-profile-v1"
    const val KDF_PBKDF2 = "PBKDF2WithHmacSHA256"
    const val CIPHER_AES_GCM = "AES/GCM/NoPadding"
    const val DEFAULT_ITERATIONS = 310_000
    const val MIN_PASSPHRASE_LENGTH = 6
    const val GENERIC_DECRYPT_ERROR = "Incorrect passphrase or corrupted profile file"

    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val KEY_BITS = 256
    private const val GCM_TAG_BITS = 128
    private const val MIN_ITERATIONS = 10_000
    private const val MAX_ITERATIONS = 2_000_000
    private const val MAX_DECOMPRESSED_BYTES = 64 * 1024 * 1024

    private val envelopeJson = Json {
        prettyPrint = true
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    private val payloadJson = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
        explicitNulls = false
    }

    private val secureRandom = SecureRandom()
    private val dateStampFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd")

    fun buildAad(
        format: String,
        profileName: String,
        exportedAt: String,
        kdf: String,
        iterations: Int,
    ): ByteArray = "$format|$profileName|$exportedAt|$kdf|$iterations".toByteArray(Charsets.UTF_8)

    fun defaultFilename(profileName: String, date: LocalDate = LocalDate.now()): String {
        val sanitized = profileName
            .trim()
            .lowercase()
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .take(32)
            .ifBlank { "profile" }
        return "yakusoku_profile_${sanitized}_${date.format(dateStampFormatter)}.txt"
    }

    fun inspectHeader(text: String): ProfileHeader {
        val envelope = parseEnvelope(text)
        return ProfileHeader(
            format = envelope.format,
            profileName = envelope.profileName,
            exportedAt = envelope.exportedAt,
            iterations = envelope.iterations,
        )
    }

    fun encrypt(
        payload: YakusokuProfilePayload,
        passphrase: CharArray,
        exportedAt: String = payload.exportedAt.ifBlank { Instant.now().toString() },
        iterations: Int = DEFAULT_ITERATIONS,
    ): String {
        require(passphrase.size >= MIN_PASSPHRASE_LENGTH) {
            "Passphrase must be at least $MIN_PASSPHRASE_LENGTH characters"
        }
        require(iterations in MIN_ITERATIONS..MAX_ITERATIONS) {
            "Iteration count out of supported range"
        }
        val normalizedName = payload.profileName.trim().ifBlank { LocalProfilePreferences.DEFAULT_PROFILE_NAME }
        val normalizedPayload = payload.copy(
            profileName = normalizedName,
            exportedAt = exportedAt,
        )

        val salt = ByteArray(SALT_BYTES).also(secureRandom::nextBytes)
        val iv = ByteArray(IV_BYTES).also(secureRandom::nextBytes)
        val keyBytes = deriveKey(passphrase, salt, iterations)
        val ciphertextBytes = try {
            val plaintext = payloadJson.encodeToString(normalizedPayload).toByteArray(Charsets.UTF_8)
            val compressed = gzipCompress(plaintext)
            val cipher = Cipher.getInstance(CIPHER_AES_GCM)
            cipher.init(
                Cipher.ENCRYPT_MODE,
                SecretKeySpec(keyBytes, "AES"),
                GCMParameterSpec(GCM_TAG_BITS, iv),
            )
            cipher.updateAAD(buildAad(FORMAT_V1, normalizedName, exportedAt, KDF_PBKDF2, iterations))
            cipher.doFinal(compressed)
        } finally {
            keyBytes.fill(0)
        }

        val encoder = Base64.getEncoder()
        val envelope = YakusokuProfileEnvelope(
            format = FORMAT_V1,
            profileName = normalizedName,
            exportedAt = exportedAt,
            kdf = KDF_PBKDF2,
            iterations = iterations,
            salt = encoder.encodeToString(salt),
            iv = encoder.encodeToString(iv),
            cipher = CIPHER_AES_GCM,
            ciphertext = encoder.encodeToString(ciphertextBytes),
        )
        return envelopeJson.encodeToString(envelope)
    }

    fun decrypt(text: String, passphrase: CharArray): YakusokuProfilePayload {
        if (passphrase.isEmpty()) {
            throw ProfileDecryptionException(GENERIC_DECRYPT_ERROR)
        }
        val envelope = parseEnvelope(text)
        val decoder = Base64.getDecoder()
        val salt = try {
            decoder.decode(envelope.salt)
        } catch (e: IllegalArgumentException) {
            throw ProfileDecryptionException(GENERIC_DECRYPT_ERROR, e)
        }
        val iv = try {
            decoder.decode(envelope.iv)
        } catch (e: IllegalArgumentException) {
            throw ProfileDecryptionException(GENERIC_DECRYPT_ERROR, e)
        }
        val ciphertext = try {
            decoder.decode(envelope.ciphertext)
        } catch (e: IllegalArgumentException) {
            throw ProfileDecryptionException(GENERIC_DECRYPT_ERROR, e)
        }
        if (salt.size != SALT_BYTES || iv.size != IV_BYTES || ciphertext.isEmpty()) {
            throw ProfileDecryptionException(GENERIC_DECRYPT_ERROR)
        }

        val keyBytes = deriveKey(passphrase, salt, envelope.iterations)
        val compressed = try {
            val cipher = Cipher.getInstance(CIPHER_AES_GCM)
            cipher.init(
                Cipher.DECRYPT_MODE,
                SecretKeySpec(keyBytes, "AES"),
                GCMParameterSpec(GCM_TAG_BITS, iv),
            )
            cipher.updateAAD(
                buildAad(
                    format = envelope.format,
                    profileName = envelope.profileName,
                    exportedAt = envelope.exportedAt,
                    kdf = envelope.kdf,
                    iterations = envelope.iterations,
                ),
            )
            cipher.doFinal(ciphertext)
        } catch (e: GeneralSecurityException) {
            throw ProfileDecryptionException(GENERIC_DECRYPT_ERROR, e)
        } finally {
            keyBytes.fill(0)
        }

        val jsonText = try {
            String(gzipDecompress(compressed), Charsets.UTF_8)
        } catch (e: Exception) {
            throw ProfileDecryptionException(GENERIC_DECRYPT_ERROR, e)
        }

        return try {
            payloadJson.decodeFromString<YakusokuProfilePayload>(jsonText)
        } catch (e: Exception) {
            throw ProfileDecryptionException(GENERIC_DECRYPT_ERROR, e)
        }
    }

    private fun parseEnvelope(text: String): YakusokuProfileEnvelope {
        if (text.isBlank()) {
            throw ProfileDecryptionException(GENERIC_DECRYPT_ERROR)
        }
        val envelope = try {
            envelopeJson.decodeFromString<YakusokuProfileEnvelope>(text.trim())
        } catch (e: Exception) {
            throw ProfileDecryptionException(GENERIC_DECRYPT_ERROR, e)
        }
        if (
            envelope.format != FORMAT_V1 ||
            envelope.kdf != KDF_PBKDF2 ||
            envelope.cipher != CIPHER_AES_GCM ||
            envelope.iterations !in MIN_ITERATIONS..MAX_ITERATIONS ||
            envelope.profileName.isBlank() ||
            envelope.exportedAt.isBlank() ||
            envelope.salt.isBlank() ||
            envelope.iv.isBlank() ||
            envelope.ciphertext.isBlank()
        ) {
            throw ProfileDecryptionException(GENERIC_DECRYPT_ERROR)
        }
        return envelope
    }

    private fun deriveKey(passphrase: CharArray, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(passphrase, salt, iterations, KEY_BITS)
        return try {
            val factory = SecretKeyFactory.getInstance(KDF_PBKDF2)
            factory.generateSecret(spec).encoded
        } catch (e: GeneralSecurityException) {
            throw ProfileDecryptionException(GENERIC_DECRYPT_ERROR, e)
        } finally {
            spec.clearPassword()
        }
    }

    private fun gzipCompress(data: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        GZIPOutputStream(out).use { gzip ->
            gzip.write(data)
        }
        return out.toByteArray()
    }

    private fun gzipDecompress(data: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        GZIPInputStream(ByteArrayInputStream(data)).use { gzip ->
            val buffer = ByteArray(8192)
            var total = 0
            while (true) {
                val read = gzip.read(buffer)
                if (read == -1) break
                total += read
                if (total > MAX_DECOMPRESSED_BYTES) {
                    throw ProfileDecryptionException(GENERIC_DECRYPT_ERROR)
                }
                out.write(buffer, 0, read)
            }
        }
        return out.toByteArray()
    }
}
