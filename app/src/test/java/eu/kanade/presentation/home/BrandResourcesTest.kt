package eu.kanade.presentation.home

import android.app.Application
import android.graphics.drawable.AdaptiveIconDrawable
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import eu.kanade.presentation.more.LogoHeader
import eu.kanade.tachiyomi.R
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

@ConscryptMode(ConscryptMode.Mode.OFF)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class BrandResourcesTest {
    @get:Rule val compose = createComposeRule()
    private val context get() = org.robolectric.RuntimeEnvironment.getApplication()
    private val root get() = generateSequence(File(System.getProperty("user.dir"))) { it.parentFile }
        .first { File(it, "app/src/main/AndroidManifest.xml").exists() }
    private fun resource(path: String) = File(root, "app/src/main/res/$path")
    private fun xml(path: String) = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(resource(path))

    @Test fun homeAndAboutExposeTheSameCanonicalLockup() {
        compose.setContent { MaterialTheme { Column { HomeHeader({}); LogoHeader() } } }
        compose.onAllNodesWithContentDescription("Yakusoku").assertCountEquals(2)
        compose.onAllNodesWithText("Yakusoku", useUnmergedTree = true).assertCountEquals(2)
    }

    @Test fun canonicalHomeVectorStillInflatesAndLegacyNamesResolveToIt() {
        val canonical = context.getDrawable(R.drawable.yakusoku_home_mark)!!
        assertTrue(canonical.intrinsicWidth > 0)
        assertTrue(canonical.intrinsicWidth > canonical.intrinsicHeight)
        for (id in listOf(R.drawable.ic_yakusoku_logo, R.drawable.ic_yakusoku_emblem)) {
            val value = android.util.TypedValue()
            context.resources.getValue(id, value, true)
            assertTrue(value.string.toString().endsWith("yakusoku_home_mark.xml"))
        }
    }

    @Test fun adaptiveForegroundAndMonochromeUseIdenticalInfinitySilhouette() {
        val fgDoc = xml("drawable/ic_launcher_foreground.xml")
        val monoDoc = xml("drawable/ic_launcher_monochrome.xml")
        val fgClipPath = fgDoc.getElementsByTagName("clip-path").item(0)
            .attributes.getNamedItem("android:pathData").nodeValue
        val monoPath = monoDoc.getElementsByTagName("path").item(0)
        assertEquals(fgClipPath, monoPath.attributes.getNamedItem("android:pathData").nodeValue)
        assertEquals("#FFFFFFFF", monoPath.attributes.getNamedItem("android:fillColor").nodeValue)

        val homeDoc = xml("drawable/yakusoku_home_mark.xml")
        val homeMonoDoc = xml("drawable/yakusoku_brand_monochrome.xml")
        assertEquals(
            homeDoc.getElementsByTagName("clip-path").item(0)
                .attributes.getNamedItem("android:pathData").nodeValue,
            homeMonoDoc.getElementsByTagName("path").item(0)
                .attributes.getNamedItem("android:pathData").nodeValue,
        )
        assertEquals(
            "#FFFFFFFF",
            homeMonoDoc.getElementsByTagName("path").item(0)
                .attributes.getNamedItem("android:fillColor").nodeValue,
        )
    }

    @Test fun adaptiveAndRoundIconsInflateOnSupportedAndroid() {
        assertTrue(context.getDrawable(R.mipmap.ic_launcher) is AdaptiveIconDrawable)
        assertTrue(context.getDrawable(R.mipmap.ic_launcher_round) is AdaptiveIconDrawable)
    }

    @Test fun adaptiveAndThemedConfigurationsReferenceCanonicalLayers() {
        for (name in listOf("ic_launcher", "ic_launcher_round")) {
            val adaptive = xml("mipmap-anydpi-v26/$name.xml")
            assertEquals("adaptive-icon", adaptive.documentElement.tagName)
            assertEquals(0, adaptive.getElementsByTagName("monochrome").length)
            assertEquals(
                "@drawable/ic_launcher_background",
                adaptive.getElementsByTagName("background").item(0)
                    .attributes.getNamedItem("android:drawable").nodeValue,
            )
            assertEquals(
                "@drawable/ic_launcher_foreground",
                adaptive.getElementsByTagName("foreground").item(0)
                    .attributes.getNamedItem("android:drawable").nodeValue,
            )
            val themed = xml("mipmap-anydpi-v33/$name.xml")
            assertEquals(
                "@drawable/ic_launcher_monochrome",
                themed.getElementsByTagName("monochrome").item(0)
                    .attributes.getNamedItem("android:drawable").nodeValue,
            )
            assertEquals(
                "@drawable/ic_launcher_foreground",
                themed.getElementsByTagName("foreground").item(0)
                    .attributes.getNamedItem("android:drawable").nodeValue,
            )
        }
        assertEquals(
            "@drawable/ic_yakusoku_emblem",
            xml("drawable/ic_tachi_splash.xml").getElementsByTagName("item").item(0)
                .attributes.getNamedItem("android:drawable").nodeValue,
        )
    }

    @Test fun manifestPreservesLauncherReferencesAndAllDensitiesContainConsistentAssets() {
        val manifest = File(root, "app/src/main/AndroidManifest.xml").readText()
        assertTrue(manifest.contains("android:icon=\"@mipmap/ic_launcher\""))
        assertTrue(manifest.contains("android:roundIcon=\"@mipmap/ic_launcher_round\""))

        val expectedDensities = listOf("mdpi", "hdpi", "xhdpi", "xxhdpi", "xxxhdpi")
        for (density in expectedDensities) {
            val dir = resource("mipmap-$density")
            val defaultIcon = File(dir, "ic_launcher.png")
            val roundIcon = File(dir, "ic_launcher_round.png")
            assertTrue("Expected $defaultIcon to exist", defaultIcon.exists())
            assertTrue("Expected $roundIcon to exist", roundIcon.exists())
        }

        val playStoreMain = File(root, "app/src/main/ic_launcher-playstore.png")
        val playStoreDebug = File(root, "app/src/debug/ic_launcher-playstore.png")
        assertTrue("Main playstore icon must exist", playStoreMain.exists())
        assertTrue("Debug playstore icon must exist", playStoreDebug.exists())
    }
}
