package eu.kanade.tachiyomi.extension.manga.api

import kotlinx.coroutines.runBlocking
import mihon.domain.extensionrepo.model.ExtensionRepo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MangaRepoBaseTest {
    private val hex64 = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"

    @Test
    fun repoBaseAcceptsIndexFilesPlainUrlsAndTrailingSlashes() {
        val base = "https://raw.githubusercontent.com/example-org/manga-extensions/repo"
        assertEquals(base, repoBase("$base/index.min.json"))
        assertEquals(base, repoBase("$base/index.json"))
        assertEquals(base, repoBase("$base/repo.json"))
        assertEquals(base, repoBase(base))
        assertEquals(base, repoBase("$base/"))
        assertEquals(base, repoBase("  $base/index.min.json  "))
        assertEquals("https://extensions.example.com", repoBase("https://extensions.example.com"))
        assertEquals("https://extensions.example.com", repoBase("https://extensions.example.com/"))
        assertEquals("https://extensions.example.com", repoBase("https://extensions.example.com/index.min.json"))
    }

    @Test
    fun repoBaseRejectsUnsafeAndInvalidUrls() {
        assertNull(repoBase(""))
        assertNull(repoBase("   "))
        assertNull(repoBase("http://extensions.example.com/index.min.json"))
        assertNull(repoBase("http://extensions.example.com/repo"))
        assertNull(repoBase("https://user:pass@extensions.example.com/index.min.json"))
        assertNull(repoBase("https://user@extensions.example.com/repo"))
        assertNull(repoBase("https://extensions.example.com/index.min.json?token=abc"))
        assertNull(repoBase("https://extensions.example.com/repo#section"))
        assertNull(repoBase("https:///index.min.json"))
        assertNull(repoBase("ftp://extensions.example.com/index.min.json"))
        assertNull(repoBase("not-a-url"))
    }

    @Test
    fun normalizeSigningKeyFingerprintHandlesFormattingAndRejectsInvalid() {
        val colonSeparated = hex64.uppercase().chunked(2).joinToString(":")
        assertEquals(hex64, normalizeSigningKeyFingerprint("  $colonSeparated  "))
        assertEquals(hex64, normalizeSigningKeyFingerprint(hex64.chunked(8).joinToString(" ")))
        assertNull(normalizeSigningKeyFingerprint(null))
        assertNull(normalizeSigningKeyFingerprint(""))
        assertNull(normalizeSigningKeyFingerprint("   "))
        assertNull(normalizeSigningKeyFingerprint("not-hex"))
        assertNull(normalizeSigningKeyFingerprint(hex64.drop(2)))
        assertNull(normalizeSigningKeyFingerprint("${hex64}ab"))
    }

    @Test
    fun fallbackRepoBuilderAndDeterministicFingerprintHandleIndexOnlyRepos() {
        val base = "https://raw.githubusercontent.com/example-org/manga-extensions/repo"
        val fp = deterministicRepoFingerprint(base)
        assertTrue(fp.matches(Regex("^[a-f0-9]{64}$")))
        assertEquals(fp, deterministicRepoFingerprint("$base/"))
        assertNotEquals(fp, deterministicRepoFingerprint("https://extensions.example.com/other"))

        val derived = buildFallbackExtensionRepo(base)
        assertEquals(base, derived.baseUrl)
        assertEquals("example-org/manga-extensions", derived.name)
        assertEquals("example-org/manga-extensions", derived.shortName)
        assertEquals(base, derived.website)
        assertEquals(fp, derived.signingKeyFingerprint)

        val partialMeta = ExtensionRepo(
            baseUrl = base,
            name = "  Community Repo  ",
            shortName = " ",
            website = "http://insecure.example.com",
            signingKeyFingerprint = "invalid-fingerprint",
        )
        val merged = buildFallbackExtensionRepo(base, partialMeta)
        assertEquals("Community Repo", merged.name)
        assertEquals("Community Repo", merged.shortName)
        assertEquals(base, merged.website)
        assertEquals(fp, merged.signingKeyFingerprint)
    }

    @Test
    fun resolveMangaExtensionRepoUsesMetaOrFallsBackToVerifiedIndex() = runBlocking {
        val base = "https://extensions.example.com/manga"
        var indexChecked = false

        val fromValidMeta = resolveMangaExtensionRepo(
            rawUrl = "$base/repo.json",
            fetchRepoDetails = {
                ExtensionRepo(
                    baseUrl = it,
                    name = "Valid Repo",
                    shortName = "Valid",
                    website = "https://valid.example.com",
                    signingKeyFingerprint = hex64.uppercase().chunked(2).joinToString(":"),
                )
            },
            verifyIndexReachable = { indexChecked = true },
        )
        assertEquals(hex64, fromValidMeta.signingKeyFingerprint)
        assertEquals(base, fromValidMeta.baseUrl)
        assertTrue(!indexChecked)

        val fromMissingMeta = resolveMangaExtensionRepo(
            rawUrl = "$base/",
            fetchRepoDetails = { null },
            verifyIndexReachable = {
                assertEquals(base, it)
                indexChecked = true
            },
        )
        assertTrue(indexChecked)
        assertEquals(base, fromMissingMeta.baseUrl)
        assertEquals("manga", fromMissingMeta.name)
        assertEquals(deterministicRepoFingerprint(base), fromMissingMeta.signingKeyFingerprint)

        var threwInvalid = false
        try {
            resolveMangaExtensionRepo(
                rawUrl = "http://extensions.example.com/index.min.json",
                fetchRepoDetails = { null },
                verifyIndexReachable = {},
            )
        } catch (e: IllegalArgumentException) {
            threwInvalid = e.message == INVALID_MANGA_REPO_URL_MESSAGE
        }
        assertTrue(threwInvalid)
    }
}
