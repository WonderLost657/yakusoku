package eu.kanade.presentation.home

import android.app.Application
import android.graphics.BitmapFactory
import android.graphics.drawable.AdaptiveIconDrawable
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import eu.kanade.presentation.more.settings.screen.about.AboutHeroCard
import eu.kanade.tachiyomi.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import org.w3c.dom.Document
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.hypot

@ConscryptMode(ConscryptMode.Mode.OFF)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class BrandResourcesTest {
    @get:Rule val compose = createComposeRule()
    private val context get() = org.robolectric.RuntimeEnvironment.getApplication()
    private val root get() = generateSequence(File(System.getProperty("user.dir"))) { it.parentFile }
        .first { File(it, "app/src/main/AndroidManifest.xml").exists() }
    private fun resource(path: String) = File(root, "app/src/main/res/$path")
    private fun xml(path: String) = parse(resource(path))
    private fun parse(file: File): Document =
        DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)

    private fun pathElements(doc: Document): List<Element> {
        val nodes = doc.getElementsByTagName("path")
        return (0 until nodes.length).map { nodes.item(it) as Element }
    }

    private fun pngBounds(file: File): Pair<Int, Int> {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, options)
        return options.outWidth to options.outHeight
    }

    private fun attr(element: Element, name: String): String = element.getAttribute(name)

    private fun points(pathData: String): List<Pair<Double, Double>> {
        val numbers = Regex("""-?\d+(?:\.\d+)?""").findAll(pathData)
            .map { it.value.toDouble() }.toList()
        assertEquals("Path data must contain x/y coordinate pairs: $pathData", 0, numbers.size % 2)
        return numbers.chunked(2).map { it[0] to it[1] }
    }

    private fun assertStrokeMark(
        doc: Document,
        expectedColor: String,
        expectedStrokeWidth: Double,
        centerX: Double,
        centerY: Double,
        maxOuterRadius: Double,
    ) {
        val paths = pathElements(doc)
        assertEquals("Promise mark uses three ribbon strokes", 3, paths.size)
        for (path in paths) {
            val data = attr(path, "android:pathData")
            assertTrue("Ribbon path must not be empty", data.isNotBlank())
            assertEquals(
                "Ribbons are stroke-only; no solid fill",
                "#00000000",
                attr(path, "android:fillColor"),
            )
            assertEquals(expectedColor, attr(path, "android:strokeColor"))
            val strokeWidth = attr(path, "android:strokeWidth").toDouble()
            assertEquals(expectedStrokeWidth, strokeWidth, 0.0001)
            assertEquals("round", attr(path, "android:strokeLineCap"))
            assertEquals("round", attr(path, "android:strokeLineJoin"))
            val halfStroke = strokeWidth / 2.0
            val outerMax = points(data).maxOf { (x, y) -> hypot(x - centerX, y - centerY) } + halfStroke
            assertTrue(
                "Stroke must stay inside safe radius $maxOuterRadius (was $outerMax)",
                outerMax <= maxOuterRadius + 0.0001,
            )
        }
    }

    @Test fun homeAndAboutExposeTheSameCanonicalLockup() {
        compose.setContent {
            MaterialTheme {
                Column {
                    HomeHeader({})
                    AboutHeroCard(versionText = "Test 1.0", onCopyDebugInfo = {})
                }
            }
        }
        compose.onAllNodesWithContentDescription("Yakusoku").assertCountEquals(2)
        compose.onAllNodesWithText("Yakusoku", useUnmergedTree = true).assertCountEquals(2)
    }

    @Test fun canonicalHomeVectorStillInflatesAndLegacyNamesResolveToIt() {
        val canonical = context.getDrawable(R.drawable.yakusoku_home_mark)!!
        assertTrue(canonical.intrinsicWidth > 0)
        assertEquals(canonical.intrinsicWidth, canonical.intrinsicHeight)
        for (id in listOf(R.drawable.ic_yakusoku_logo, R.drawable.ic_yakusoku_emblem)) {
            val value = android.util.TypedValue()
            context.resources.getValue(id, value, true)
            assertTrue(value.string.toString().endsWith("yakusoku_home_mark.xml"))
        }
    }

    @Test fun adaptiveForegroundAndMonochromeUseIdenticalPromiseMarkSilhouette() {
        val fgDoc = xml("drawable/ic_launcher_foreground.xml")
        val monoDoc = xml("drawable/ic_launcher_monochrome.xml")
        val fgPaths = pathElements(fgDoc)
        val monoPaths = pathElements(monoDoc)
        assertEquals(fgPaths.size, monoPaths.size)
        assertEquals(
            fgPaths.map { attr(it, "android:pathData") },
            monoPaths.map { attr(it, "android:pathData") },
        )

        assertStrokeMark(fgDoc, "#FFF5F4F0", 8.4, 54.0, 54.0, 30.0)
        assertStrokeMark(monoDoc, "#FFFFFFFF", 8.4, 54.0, 54.0, 30.0)
        assertEquals("108dp", attr(fgDoc.documentElement, "android:width"))
        assertEquals("108dp", attr(fgDoc.documentElement, "android:height"))
        assertEquals("108", attr(fgDoc.documentElement, "android:viewportWidth"))
        assertEquals("108", attr(fgDoc.documentElement, "android:viewportHeight"))

        val homeDoc = xml("drawable/yakusoku_home_mark.xml")
        val homeMonoDoc = xml("drawable/yakusoku_brand_monochrome.xml")
        val homePaths = pathElements(homeDoc)
        val homeMonoPaths = pathElements(homeMonoDoc)
        assertEquals(
            fgPaths.map { attr(it, "android:pathData") },
            homePaths.map { attr(it, "android:pathData") },
        )
        assertEquals(
            homePaths.map { attr(it, "android:pathData") },
            homeMonoPaths.map { attr(it, "android:pathData") },
        )
        assertEquals("#FFF5F4F0", attr(homePaths.first(), "android:strokeColor"))
        assertEquals("#FFFFFFFF", attr(homeMonoPaths.first(), "android:strokeColor"))
        assertEquals("48dp", attr(homeDoc.documentElement, "android:width"))
        assertEquals("48dp", attr(homeDoc.documentElement, "android:height"))
        assertEquals("48dp", attr(homeMonoDoc.documentElement, "android:width"))
        assertEquals("48dp", attr(homeMonoDoc.documentElement, "android:height"))
    }

    @Test fun inAppAndSplashMarkFitsItsSquareViewport() {
        val homeDoc = xml("drawable/yakusoku_home_mark.xml")
        val viewport = attr(homeDoc.documentElement, "android:viewportWidth").toDouble()
        assertEquals(viewport, attr(homeDoc.documentElement, "android:viewportHeight").toDouble(), 0.0)
        val group = homeDoc.getElementsByTagName("group").item(0) as Element
        val tx = attr(group, "android:translateX").toDouble()
        val ty = attr(group, "android:translateY").toDouble()
        val halfStroke = pathElements(homeDoc).first().let { attr(it, "android:strokeWidth").toDouble() / 2.0 }
        val transformed = pathElements(homeDoc).flatMap { points(attr(it, "android:pathData")) }
            .map { (x, y) -> (x + tx) to (y + ty) }
        val minX = transformed.minOf { it.first } - halfStroke
        val maxX = transformed.maxOf { it.first } + halfStroke
        val minY = transformed.minOf { it.second } - halfStroke
        val maxY = transformed.maxOf { it.second } + halfStroke
        assertTrue("Mark must fit horizontally in its viewport", minX >= 0.0 && maxX <= viewport)
        assertTrue("Mark must fit vertically in its viewport", minY >= 0.0 && maxY <= viewport)
        assertEquals("Mark is centered horizontally", viewport / 2, (minX + maxX) / 2, 0.01)
        assertEquals("Mark is centered vertically", viewport / 2, (minY + maxY) / 2, 0.01)
    }

    @Test fun launcherBackgroundsUseNeutralMatteCharcoalAndAlabasterPalette() {
        for (path in listOf(
            "drawable/ic_launcher_background.xml",
            "drawable/ic_launcher_background_round.xml",
        )) {
            val doc = xml(path)
            val paths = pathElements(doc)
            assertEquals("$path has one background shape", 1, paths.size)
            val outline = attr(paths[0], "android:pathData")
            if (path.endsWith("_round.xml")) {
                assertTrue("Round background keeps its circular outline", outline.contains("A54,54"))
            } else {
                assertTrue("Square background covers the full adaptive layer", outline.contains("M0,0h108v108h-108z"))
            }
            val gradient = doc.getElementsByTagName("gradient").item(0) as Element
            assertEquals("radial", attr(gradient, "android:type"))
            assertEquals("54", attr(gradient, "android:centerX"))
            assertEquals("54", attr(gradient, "android:centerY"))
            val stops = doc.getElementsByTagName("item")
            assertEquals(2, stops.length)
            val inner = stops.item(0) as Element
            val outer = stops.item(1) as Element
            assertEquals("#FF1A1C22", attr(inner, "android:color"))
            assertEquals(0.0, attr(inner, "android:offset").toDouble(), 0.0)
            assertEquals("#FF121317", attr(outer, "android:color"))
            assertEquals(1.0, attr(outer, "android:offset").toDouble(), 0.0)
        }

        for (relative in listOf(
            "presentation-core/src/main/res/values/colors.xml",
            "presentation-core/src/main/res/values-night/colors.xml",
        )) {
            val colors = File(root, relative).readText()
            assertTrue(
                "$relative must define splash as #121317",
                colors.contains("""<color name="splash">#121317</color>"""),
            )
            assertFalse("$relative must not keep legacy #0B0B0D splash", colors.contains("#0B0B0D"))
        }

        val themes = resource("values/themes.xml").readText()
        assertTrue(themes.contains("@drawable/ic_tachi_splash"))
        assertTrue(themes.contains("@color/splash"))
    }

    @Test fun splashAndAdaptiveIconsPointAtThePromiseMark() {
        assertEquals(
            "@drawable/ic_yakusoku_emblem",
            xml("drawable/ic_tachi_splash.xml").getElementsByTagName("item").item(0)
                .attributes.getNamedItem("android:drawable").nodeValue,
        )
        val aliases = xml("values/yakusoku_brand.xml").getElementsByTagName("item")
        assertEquals(2, aliases.length)
        for (i in 0 until aliases.length) {
            assertEquals("@drawable/yakusoku_home_mark", aliases.item(i).textContent.trim())
        }
        // The legacy alias resolves to the redesigned 48dp square mark rather than a wide lockup.
        val splashItem = xml("drawable/ic_tachi_splash.xml").getElementsByTagName("item").item(0) as Element
        assertEquals("160dp", attr(splashItem, "android:width"))
        assertEquals("160dp", attr(splashItem, "android:height"))
    }

    @Test fun notificationIconIsCrispMonochromaticPromiseMarkAt24dp() {
        val doc = xml("drawable/ic_ani.xml")
        assertEquals("24dp", attr(doc.documentElement, "android:width"))
        assertEquals("24dp", attr(doc.documentElement, "android:height"))
        assertEquals("24", attr(doc.documentElement, "android:viewportWidth"))
        assertEquals("24", attr(doc.documentElement, "android:viewportHeight"))
        assertStrokeMark(doc, "#FFFFFFFF", 2.6, 12.0, 12.0, 12.0)
        val paths = pathElements(doc).map { attr(it, "android:pathData") }
        assertTrue(
            "Notification ribbons should be simplified rather than scaled from the 108dp raster",
            paths.any { it.contains("5.2,4.4") },
        )
    }

    @Test fun legacyMasterArtworkIsRemovedAndExportsStayCurrent() {
        assertFalse(
            File(root, "app/src/main/res/drawable-nodpi/ic_yakusoku_emblem_transparent.png").exists(),
        )
        assertFalse(
            File(root, "app/src/main/res/drawable-nodpi/yakusoku_logo_master.jpg").exists(),
        )
        for (relative in listOf(
            "app/src/main/ic_launcher-playstore.png",
            "app/src/debug/ic_launcher-playstore.png",
        )) {
            val (width, height) = pngBounds(File(root, relative))
            assertEquals("$relative width", 512, width)
            assertEquals("$relative height", 512, height)
        }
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

        val expectedSizes = mapOf(
            "mdpi" to 48,
            "hdpi" to 72,
            "xhdpi" to 96,
            "xxhdpi" to 144,
            "xxxhdpi" to 192,
        )
        for ((density, expectedSize) in expectedSizes) {
            val dir = resource("mipmap-$density")
            val defaultIcon = File(dir, "ic_launcher.png")
            val roundIcon = File(dir, "ic_launcher_round.png")
            assertTrue("Expected $defaultIcon to exist", defaultIcon.exists())
            assertTrue("Expected $roundIcon to exist", roundIcon.exists())
            for (file in listOf(defaultIcon, roundIcon)) {
                val (width, height) = pngBounds(file)
                assertEquals("$file width", expectedSize, width)
                assertEquals("$file height", expectedSize, height)
            }
        }

        val playStoreMain = File(root, "app/src/main/ic_launcher-playstore.png")
        val playStoreDebug = File(root, "app/src/debug/ic_launcher-playstore.png")
        assertTrue("Main playstore icon must exist", playStoreMain.exists())
        assertTrue("Debug playstore icon must exist", playStoreDebug.exists())
    }
}
