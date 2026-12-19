package tachiyomi.macrobenchmark

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test

class BaselineProfileGenerator {

    @get:Rule
    val baselineProfileRule = BaselineProfileRule()

    @Test
    fun generate() = baselineProfileRule.collect(
        packageName = "xyz.jmir.tachiyomi.mi.benchmark",
        profileBlock = {
            pressHome()
            startActivityAndWait()

            for (label in listOf("Manga", "Anime", "Explore", "Library", "Home")) {
                checkNotNull(device.wait(Until.findObject(By.text(label)), 5000)).click()
                device.waitForIdle()
            }
        },
    )
}
