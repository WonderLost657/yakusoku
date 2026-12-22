package eu.kanade.tachiyomi.data.profile

import eu.kanade.domain.feedback.FeedbackDocument
import eu.kanade.domain.feedback.FeedbackRecord
import eu.kanade.domain.feedback.FeedbackTarget
import eu.kanade.domain.feedback.Reaction
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class YakusokuProfileCodecTest {

    private fun samplePayload(): YakusokuProfilePayload {
        val animeTarget = FeedbackTarget(animeKey = "anilist:101", anilistId = 101)
        val mangaTarget = FeedbackTarget(animeKey = "manga:anilist:202", anilistId = 202)
        return YakusokuProfilePayload(
            profileName = "Akira",
            exportedAt = "2026-12-22T09:30:00Z",
            appVersion = "0.18.2.1",
            animeCategories = listOf(PortableCategory("Watching", order = 0L, flags = 1L)),
            anime = listOf(
                PortableAnime(
                    source = 17L,
                    url = "/anime/frieren",
                    title = "Frieren",
                    genre = listOf("Fantasy", "Drama"),
                    categories = listOf("Watching"),
                    episodes = listOf(
                        PortableEpisode(
                            url = "/anime/frieren/ep-1",
                            name = "Episode 1",
                            seen = true,
                            bookmark = true,
                            lastSecondSeen = 1420_000L,
                            totalSeconds = 1450_000L,
                            episodeNumber = 1f,
                        ),
                    ),
                    tracking = listOf(
                        PortableAnimeTrack(
                            trackerId = 2L,
                            remoteId = 154587L,
                            title = "Frieren",
                            lastEpisodeSeen = 1.0,
                            totalEpisodes = 28L,
                        ),
                    ),
                    history = listOf(PortableAnimeHistory("/anime/frieren/ep-1", 1700000000000L)),
                ),
            ),
            mangaCategories = listOf(PortableCategory("Reading", order = 0L, flags = 0L)),
            manga = listOf(
                PortableManga(
                    source = 42L,
                    url = "/manga/dungeon-meshi",
                    title = "Dungeon Meshi",
                    categories = listOf("Reading"),
                    chapters = listOf(
                        PortableChapter(
                            url = "/manga/dungeon-meshi/ch-5",
                            name = "Chapter 5",
                            read = true,
                            bookmark = true,
                            lastPageRead = 24L,
                            chapterNumber = 5f,
                        ),
                    ),
                    history = listOf(PortableMangaHistory("/manga/dungeon-meshi/ch-5", 1700000005000L, 600_000L)),
                ),
            ),
            feedbackDocument = FeedbackDocument(
                clock = 10L,
                records = mapOf(
                    animeTarget.key to FeedbackRecord(animeTarget.key, animeTarget, Reaction.LIKE, 9L, "dev-1"),
                    mangaTarget.key to FeedbackRecord(mangaTarget.key, mangaTarget, Reaction.DISLIKE, 10L, "dev-1"),
                ),
            ),
            ytie = PortableYtieState(
                profileJson = """{"profileId":"default","confidence":0.8}""",
                explicitPreferencesJson = """{"preferredFeatureIds":["genre.fantasy"]}""",
                snapshots = listOf(PortableYtieSnapshot("snap-1", "default", 3L, 1700000001000L, """{"rev":3}""")),
                readingObservationsJson = listOf("""{"key":"k1","time":1700000002000}"""),
                readingChoices = listOf(PortableReadingChoice("MANGA", "genre.fantasy", "PREFERRED")),
                recordingEnabled = true,
                readingEnabled = true,
                transferEnabled = false,
                rawEventRetentionDays = 60,
            ),
            preferredAudioLanguage = "SUB",
            preferences = mapOf(
                "pref_cinematic_accent" to PortablePrefValue.StringVal("EMERALD_JADE"),
                "pref_cinematic_surface_style" to PortablePrefValue.StringVal("AMOLED_BLACK"),
                "pref_cinematic_corner_style" to PortablePrefValue.StringVal("SHARP"),
                "pref_cinematic_motion_style" to PortablePrefValue.StringVal("REDUCED"),
            ),
        )
    }

    @Test
    fun roundTripPreservesAllLibraryTasteAndAppearanceDataWithoutPlaintextLeak() {
        val payload = samplePayload()
        val passphrase = "correct horse battery".toCharArray()

        val encrypted = YakusokuProfileCodec.encrypt(payload, passphrase, exportedAt = payload.exportedAt)

        // Envelope contains required metadata only — never plaintext library titles.
        assertFalse(encrypted.contains("Frieren"))
        assertFalse(encrypted.contains("Dungeon Meshi"))
        assertFalse(encrypted.contains("EMERALD_JADE"))

        val header = YakusokuProfileCodec.inspectHeader(encrypted)
        assertEquals(YakusokuProfileCodec.FORMAT_V1, header.format)
        assertEquals("Akira", header.profileName)
        assertEquals("2026-12-22T09:30:00Z", header.exportedAt)
        assertEquals(310_000, header.iterations)

        val jsonObj = Json.parseToJsonElement(encrypted).jsonObject
        assertEquals(YakusokuProfileCodec.KDF_PBKDF2, jsonObj["kdf"]?.jsonPrimitive?.content)
        assertEquals(YakusokuProfileCodec.CIPHER_AES_GCM, jsonObj["cipher"]?.jsonPrimitive?.content)

        val decoded = YakusokuProfileCodec.decrypt(encrypted, passphrase)
        assertEquals(payload, decoded)
    }

    @Test
    fun wrongPassphraseThrowsProfileDecryptionException() {
        val encrypted = YakusokuProfileCodec.encrypt(samplePayload(), "right-pass-123".toCharArray())
        val error = runCatching {
            YakusokuProfileCodec.decrypt(encrypted, "wrong-pass-456".toCharArray())
        }.exceptionOrNull()
        assertTrue("Expected ProfileDecryptionException, got $error", error is ProfileDecryptionException)
        assertEquals(YakusokuProfileCodec.GENERIC_DECRYPT_ERROR, error?.message)
    }

    @Test
    fun tamperingWithProfileNameFailsAadAuthentication() {
        val encrypted = YakusokuProfileCodec.encrypt(samplePayload(), "secure-pass-123".toCharArray())
        val tampered = encrypted.replace("\"profileName\": \"Akira\"", "\"profileName\": \"Mallory\"")
        assertNotEquals(encrypted, tampered)

        val error = runCatching {
            YakusokuProfileCodec.decrypt(tampered, "secure-pass-123".toCharArray())
        }.exceptionOrNull()
        assertTrue("Expected ProfileDecryptionException, got $error", error is ProfileDecryptionException)
    }

    @Test
    fun tamperingWithCiphertextFailsGcmAuthentication() {
        val encrypted = YakusokuProfileCodec.encrypt(samplePayload(), "secure-pass-123".toCharArray())
        val envelope = Json.decodeFromString<YakusokuProfileEnvelope>(encrypted)
        val flipped = envelope.ciphertext.toCharArray().also { chars ->
            val idx = chars.size / 2
            chars[idx] = if (chars[idx] == 'A') 'B' else 'A'
        }.concatToString()
        val tampered = Json.encodeToString(YakusokuProfileEnvelope.serializer(), envelope.copy(ciphertext = flipped))

        val error = runCatching {
            YakusokuProfileCodec.decrypt(tampered, "secure-pass-123".toCharArray())
        }.exceptionOrNull()
        assertTrue("Expected ProfileDecryptionException, got $error", error is ProfileDecryptionException)
    }

    @Test
    fun defaultFilenameSanitizesProfileNameAndFormatsDate() {
        val name = YakusokuProfileCodec.defaultFilename("Akira / 2026!", LocalDate.of(2026, 12, 22))
        assertEquals("yakusoku_profile_akira_2026_20261222.txt", name)

        val blank = YakusokuProfileCodec.defaultFilename("   ", LocalDate.of(2026, 12, 22))
        assertEquals("yakusoku_profile_profile_20261222.txt", blank)
    }

    @Test
    fun randomSaltAndIvProduceDifferentCiphertextsForIdenticalInput() {
        val payload = samplePayload()
        val pass = "same-passphrase".toCharArray()
        val first = YakusokuProfileCodec.encrypt(payload, pass, exportedAt = payload.exportedAt)
        val second = YakusokuProfileCodec.encrypt(payload, pass, exportedAt = payload.exportedAt)
        assertNotEquals(first, second)
    }
}
