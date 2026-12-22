package eu.kanade.tachiyomi.data.updater

import eu.kanade.tachiyomi.network.NetworkHelper
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import tachiyomi.data.release.GitHubAsset
import tachiyomi.data.release.ReleaseServiceImpl
import tachiyomi.domain.release.interactor.GetApplicationRelease

class AppUpdateCheckerTest {

    @Test
    fun repositoryTargetIsYakusoku() {
        assertEquals("bhaswatpritamk/yakusoku", GITHUB_REPO)
        assertFalse(GITHUB_REPO.contains("aniyomiorg", ignoreCase = true))
        assertEquals("https://github.com/bhaswatpritamk/yakusoku", GITHUB_URL)
        assertTrue(RELEASES_URL.startsWith("https://github.com/bhaswatpritamk/yakusoku/releases"))
        assertTrue(RELEASE_URL.startsWith("https://github.com/bhaswatpritamk/yakusoku/releases/"))
    }

    @Test
    fun selectApkDownloadLinkPrefersPrimaryAbiThenUniversalThenSoleApk() {
        val assets = listOf(
            GitHubAsset("checksums.sha256", "https://example.com/checksums.sha256"),
            GitHubAsset("yakusoku-armeabi-v7a-v1.0.0.apk", "https://example.com/v7a.apk"),
            GitHubAsset("yakusoku-arm64-v8a-v1.0.0.apk", "https://example.com/arm64.apk"),
            GitHubAsset("yakusoku-universal-v1.0.0.apk", "https://example.com/universal.apk"),
        )

        assertEquals(
            "https://example.com/arm64.apk",
            ReleaseServiceImpl.selectApkDownloadLink(assets, "arm64-v8a"),
        )
        assertEquals(
            "https://example.com/v7a.apk",
            ReleaseServiceImpl.selectApkDownloadLink(assets, "armeabi-v7a"),
        )
        assertEquals(
            "https://example.com/universal.apk",
            ReleaseServiceImpl.selectApkDownloadLink(assets, "x86_64"),
        )

        val soleApk = listOf(
            GitHubAsset("notes.txt", "https://example.com/notes.txt"),
            GitHubAsset("yakusoku-release.apk", "https://example.com/sole.apk"),
        )
        assertEquals(
            "https://example.com/sole.apk",
            ReleaseServiceImpl.selectApkDownloadLink(soleApk, "arm64-v8a"),
        )

        val noApk = listOf(GitHubAsset("SHA256SUMS.txt", "https://example.com/sums.txt"))
        assertNull(ReleaseServiceImpl.selectApkDownloadLink(noApk, "arm64-v8a"))
        assertNull(ReleaseServiceImpl.selectApkDownloadLink(emptyList(), "arm64-v8a"))
    }

    @Test
    fun releaseServiceHandles404GracefullyAsNull() = runTest {
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                assertEquals(
                    "https://api.github.com/repos/bhaswatpritamk/yakusoku/releases/latest",
                    chain.request().url.toString(),
                )
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(404)
                    .message("Not Found")
                    .body("{\"message\":\"Not Found\"}".toResponseBody())
                    .build()
            }
            .build()
        val networkHelper = mockk<NetworkHelper> {
            every { this@mockk.client } returns client
        }
        val service = ReleaseServiceImpl(networkHelper, Json { ignoreUnknownKeys = true })

        val result = service.latest(
            GetApplicationRelease.Arguments(
                isPreview = false,
                commitCount = 0,
                versionName = "0.18.2.1",
                repository = GITHUB_REPO,
                forceCheck = true,
            ),
        )

        assertNull(result)
    }

    @Test
    fun releaseServiceReturnsReleaseWithEmptyDownloadLinkWhenNoApkAttached() = runTest {
        val jsonBody = """
            {
              "tag_name": "v1.0.0",
              "body": "Initial release by @bhaswatpritamk",
              "html_url": "https://github.com/bhaswatpritamk/yakusoku/releases/tag/v1.0.0",
              "published_at": "2026-12-22T10:00:00Z",
              "assets": []
            }
        """.trimIndent()
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(jsonBody.toResponseBody())
                    .build()
            }
            .build()
        val networkHelper = mockk<NetworkHelper> {
            every { this@mockk.client } returns client
        }
        val service = ReleaseServiceImpl(networkHelper, Json { ignoreUnknownKeys = true })

        val release = service.latest(
            GetApplicationRelease.Arguments(
                isPreview = false,
                commitCount = 0,
                versionName = "0.18.2.1",
                repository = GITHUB_REPO,
                forceCheck = true,
            ),
        )

        assertEquals("v1.0.0", release?.version)
        assertEquals("", release?.downloadLink)
        assertFalse(release?.hasApk == true)
        assertEquals("https://github.com/bhaswatpritamk/yakusoku/releases/tag/v1.0.0", release?.releaseLink)
        assertEquals("2026-12-22T10:00:00Z", release?.publishedAt)
        assertTrue(release?.info?.contains("[@bhaswatpritamk](https://github.com/bhaswatpritamk)") == true)
    }
}
