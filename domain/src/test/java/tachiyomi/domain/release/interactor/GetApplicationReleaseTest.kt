package tachiyomi.domain.release.interactor

import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.domain.release.model.Release
import tachiyomi.domain.release.service.ReleaseService
import java.time.Instant

class GetApplicationReleaseTest {

    private lateinit var getApplicationRelease: GetApplicationRelease
    private lateinit var releaseService: ReleaseService
    private lateinit var lastCheckedPref: Preference<Long>
    private lateinit var skippedVersionPref: Preference<String>
    private var storedLastChecked = 0L
    private var storedSkippedVersion = ""

    @BeforeEach
    fun beforeEach() {
        storedLastChecked = 0L
        storedSkippedVersion = ""

        val preferenceStore = mockk<PreferenceStore>()
        lastCheckedPref = mockk()
        skippedVersionPref = mockk()

        every { lastCheckedPref.get() } answers { storedLastChecked }
        every { lastCheckedPref.set(any()) } answers { storedLastChecked = firstArg() }
        every { skippedVersionPref.get() } answers { storedSkippedVersion }
        every { skippedVersionPref.set(any()) } answers { storedSkippedVersion = firstArg() }

        every { preferenceStore.getLong(any(), any()) } returns lastCheckedPref
        every { preferenceStore.getString(any(), any()) } returns skippedVersionPref

        releaseService = mockk()
        getApplicationRelease = GetApplicationRelease(releaseService, preferenceStore)
    }

    @Test
    fun `When has update but is preview expect new update`() = runTest {
        val release = Release(
            "r8528",
            "info",
            "https://github.com/WonderLost657/yakusoku/releases/tag/r8528",
            "https://github.com/WonderLost657/yakusoku/releases/download/r8528/yakusoku.apk",
        )
        coEvery { releaseService.latest(any()) } returns release

        val result = getApplicationRelease.await(
            GetApplicationRelease.Arguments(
                isPreview = true,
                commitCount = 1000,
                versionName = "0.18.2.1-1000",
                repository = "WonderLost657/yakusoku",
            ),
        )

        (result as GetApplicationRelease.Result.NewUpdate).release shouldBe release
    }

    @Test
    fun `When has semver update expect new update`() = runTest {
        val release = Release(
            "v2.0.0",
            "info",
            "https://github.com/WonderLost657/yakusoku/releases/tag/v2.0.0",
            "https://github.com/WonderLost657/yakusoku/releases/download/v2.0.0/yakusoku.apk",
        )
        coEvery { releaseService.latest(any()) } returns release

        val result = getApplicationRelease.await(
            GetApplicationRelease.Arguments(
                isPreview = false,
                commitCount = 0,
                versionName = "v1.0.0",
                repository = "WonderLost657/yakusoku",
            ),
        )

        (result as GetApplicationRelease.Result.NewUpdate).release shouldBe release
    }

    @Test
    fun `When comparing 4-part and 3-part semver tags handles cleanly`() {
        GetApplicationRelease.isNewVersion(false, 0, "0.18.2.1", "v0.18.2.2") shouldBe true
        GetApplicationRelease.isNewVersion(false, 0, "0.18.2.1", "v1.0.0") shouldBe true
        GetApplicationRelease.isNewVersion(false, 0, "0.18.2.1", "1.0.0") shouldBe true
        GetApplicationRelease.isNewVersion(false, 0, "v2.0.0", "v1.2.0") shouldBe false
        GetApplicationRelease.isNewVersion(false, 0, "0.18.2.1", "v0.18.2.1") shouldBe false
    }

    @Test
    fun `When comparing prerelease and non-numeric tags never crashes`() {
        GetApplicationRelease.isNewVersion(false, 0, "0.18.2.1", "v1.0.0-beta.1") shouldBe true
        GetApplicationRelease.isNewVersion(false, 0, "v1.0.0-beta.1", "v1.0.0-beta.2") shouldBe true
        GetApplicationRelease.isNewVersion(false, 0, "v1.0.0-beta.1", "v1.0.0") shouldBe true
        GetApplicationRelease.isNewVersion(false, 0, "v1.0.0", "v1.0.0-beta.1") shouldBe false
        GetApplicationRelease.isNewVersion(true, 132, "0.18.2.1-132", "v1.0.0-beta.1") shouldBe true
        GetApplicationRelease.isNewVersion(true, 8000, "0.18.2.1-8000", "r8528") shouldBe true
        GetApplicationRelease.isNewVersion(true, 8528, "0.18.2.1-8528", "r8528") shouldBe false
        GetApplicationRelease.isNewVersion(false, 0, "0.18.2.1", "latest-nightly") shouldBe false
    }

    @Test
    fun `When comparing beta releases against 0_1_0-beta_1 handles cleanly`() {
        GetApplicationRelease.isNewVersion(false, 0, "0.1.0-beta.1", "v0.1.0-beta.1") shouldBe false
        GetApplicationRelease.isNewVersion(false, 0, "0.1.0-beta.1", "0.1.0-beta.1") shouldBe false
        GetApplicationRelease.isNewVersion(false, 0, "0.1.0-beta.1", "v0.1.0-beta.2") shouldBe true
        GetApplicationRelease.isNewVersion(false, 0, "0.1.0-beta.1", "v0.1.0") shouldBe true
        GetApplicationRelease.isNewVersion(false, 0, "0.1.0-beta.1", "v0.1.0-alpha.9") shouldBe false
        GetApplicationRelease.isNewVersion(false, 0, "0.1.0-beta.1", "v0.0.9") shouldBe false
    }

    @Test
    fun `When has no update expect no new update`() = runTest {
        val release = Release(
            "v1.0.0",
            "info",
            "https://github.com/WonderLost657/yakusoku/releases/tag/v1.0.0",
            "https://github.com/WonderLost657/yakusoku/releases/download/v1.0.0/yakusoku.apk",
        )
        coEvery { releaseService.latest(any()) } returns release

        val result = getApplicationRelease.await(
            GetApplicationRelease.Arguments(
                isPreview = false,
                commitCount = 0,
                versionName = "v2.0.0",
                repository = "WonderLost657/yakusoku",
            ),
        )

        result shouldBe GetApplicationRelease.Result.NoNewUpdate
    }

    @Test
    fun `When service returns null expect NoReleases`() = runTest {
        coEvery { releaseService.latest(any()) } returns null

        val result = getApplicationRelease.await(
            GetApplicationRelease.Arguments(
                isPreview = false,
                commitCount = 0,
                versionName = "0.18.2.1",
                repository = "WonderLost657/yakusoku",
                forceCheck = true,
            ),
        )

        result shouldBe GetApplicationRelease.Result.NoReleases
    }

    @Test
    fun `When version is skipped suppresses non-forced check until newer release arrives`() = runTest {
        val skippedRelease = Release(
            "v1.0.0",
            "info",
            "https://github.com/WonderLost657/yakusoku/releases/tag/v1.0.0",
        )
        val newerRelease = skippedRelease.copy(version = "v1.1.0")
        getApplicationRelease.skipVersion("v1.0.0")

        coEvery { releaseService.latest(any()) } returns skippedRelease
        getApplicationRelease.await(
            GetApplicationRelease.Arguments(false, 0, "0.18.2.1", "WonderLost657/yakusoku", forceCheck = false),
        ) shouldBe GetApplicationRelease.Result.NoNewUpdate

        // Force check still surfaces skipped release for manual checks in About.
        getApplicationRelease.await(
            GetApplicationRelease.Arguments(false, 0, "0.18.2.1", "WonderLost657/yakusoku", forceCheck = true),
        ) shouldBe GetApplicationRelease.Result.NewUpdate(skippedRelease)

        // Reset last check timestamp and publish a newer version.
        storedLastChecked = 0L
        coEvery { releaseService.latest(any()) } returns newerRelease
        getApplicationRelease.await(
            GetApplicationRelease.Arguments(false, 0, "0.18.2.1", "WonderLost657/yakusoku", forceCheck = false),
        ) shouldBe GetApplicationRelease.Result.NewUpdate(newerRelease)
    }

    @Test
    fun `When now is before 24 hours expect no new update`() = runTest {
        storedLastChecked = Instant.now().toEpochMilli()

        val result = getApplicationRelease.await(
            GetApplicationRelease.Arguments(
                isPreview = false,
                commitCount = 0,
                versionName = "0.18.2.1",
                repository = "WonderLost657/yakusoku",
            ),
        )

        coVerify(exactly = 0) { releaseService.latest(any()) }
        result shouldBe GetApplicationRelease.Result.NoNewUpdate
    }
}
