package eu.kanade.presentation.more.settings.screen.about

import eu.kanade.tachiyomi.data.updater.GITHUB_URL
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

class AboutScreenTest {

    private val repoRoot: File
        get() = generateSequence(File(System.getProperty("user.dir"))) { it.parentFile }
            .first { File(it, "app/src/main/AndroidManifest.xml").exists() }

    private fun parseQuery(url: String): Map<String, String> {
        val query = url.substringAfter("?", missingDelimiterValue = "")
        if (query.isEmpty()) return emptyMap()
        return query.split("&").associate { pair ->
            val key = pair.substringBefore("=")
            val value = pair.substringAfter("=", "")
            key to URLDecoder.decode(value, StandardCharsets.UTF_8.name())
        }
    }

    @Test
    fun `buildGitHubIssueUrl targets repo issues page with encoded fields`() {
        val url = buildGitHubIssueUrl(
            category = IssueCategory.BUG,
            title = "Player crash on seek & scrub",
            description = "Steps:\n1. Open video\n2. Seek +10s",
            deviceInfo = "- App version: 1.0.0\n- Android version: 14",
        )

        assertTrue(url.startsWith("$GITHUB_URL/issues/new?"))
        assertTrue(url.startsWith("https://github.com/WonderLost657/yakusoku/issues/new?"))
        // Spaces must be encoded as %20, not +.
        assertFalse(url.substringAfter("?").contains("+"))

        val params = parseQuery(url)
        assertEquals("bug", params["labels"])
        assertEquals("[Bug] Player crash on seek & scrub", params["title"])
        assertEquals(
            "Steps:\n1. Open video\n2. Seek +10s\n\n### Environment\n- App version: 1.0.0\n- Android version: 14",
            params["body"],
        )
    }

    @Test
    fun `buildGitHubIssueUrl maps feature and contribute labels`() {
        val featureParams = parseQuery(
            buildGitHubIssueUrl(IssueCategory.FEATURE, "Add filter", "Details", null),
        )
        assertEquals("enhancement", featureParams["labels"])
        assertEquals("[Feature] Add filter", featureParams["title"])

        val contributeParams = parseQuery(
            buildGitHubIssueUrl(IssueCategory.CONTRIBUTE, "[Docs] Improve guide", "Details", null),
        )
        assertEquals("help wanted", contributeParams["labels"])
        assertEquals("[Docs] Improve guide", contributeParams["title"])
    }

    @Test
    fun `buildGitHubIssueUrl omits device info when null or blank`() {
        val nullEnv = parseQuery(
            buildGitHubIssueUrl(IssueCategory.BUG, "Title", "Description only", null),
        )
        assertFalse(nullEnv.getValue("body").contains("### Environment"))
        assertEquals("Description only", nullEnv["body"])

        val blankEnv = parseQuery(
            buildGitHubIssueUrl(IssueCategory.BUG, "Title", "Description only", "   \n  "),
        )
        assertFalse(blankEnv.getValue("body").contains("### Environment"))
    }

    @Test
    fun `buildGitHubIssueUrl omits blank title parameter`() {
        val params = parseQuery(
            buildGitHubIssueUrl(IssueCategory.FEATURE, "   ", "Need offline queue", null),
        )
        assertFalse(params.containsKey("title"))
        assertEquals("Need offline queue", params["body"])
    }

    @Test
    fun `buildGitHubIssueUrl safely bounds very long bodies and preserves environment`() {
        val hugeDescription = "a".repeat(6_000)
        val env = "- App version: 1.0.0\n- Device: Pixel 8"
        val params = parseQuery(
            buildGitHubIssueUrl(IssueCategory.BUG, "Long report", hugeDescription, env),
        )

        val body = params.getValue("body")
        assertTrue(
            "Expected body length <= $MAX_ISSUE_BODY_LENGTH, was ${body.length}",
            body.length <= MAX_ISSUE_BODY_LENGTH,
        )
        assertTrue(body.contains("### Environment"))
        assertTrue(body.contains("Pixel 8"))
        assertTrue(body.contains("...(truncated)"))
    }

    @Test
    fun `aboutScreen contains no legacy aniyomi or discord urls`() {
        val source = File(
            repoRoot,
            "app/src/main/java/eu/kanade/presentation/more/settings/screen/about/AboutScreen.kt",
        ).readText()

        assertFalse("AboutScreen must not reference aniyomi.org", source.contains("aniyomi.org"))
        assertFalse("AboutScreen must not reference discord.gg", source.contains("discord.gg"))
        assertTrue("AboutScreen must include Yakusoku website", source.contains(WEBSITE_URL))
    }
}
