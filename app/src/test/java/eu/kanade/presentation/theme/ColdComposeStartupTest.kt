package eu.kanade.presentation.theme

import android.app.Application
import android.os.Looper
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import eu.kanade.tachiyomi.di.PreferenceModule
import eu.kanade.tachiyomi.util.view.setComposeContent
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import uy.kohesive.injekt.Injekt
import java.time.Duration

@ConscryptMode(ConscryptMode.Mode.OFF)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class, qualifiers = "w363dp-h803dp")
class ColdComposeStartupTest {
    @Test fun productionSetComposeContentSurvivesPaletteFirstColdStart() {
        Class.forName("eu.kanade.presentation.theme.TachiyomiThemeKt")
        Injekt.importModule(PreferenceModule(RuntimeEnvironment.getApplication()))
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        try {
            activity.get().setComposeContent { Text("Startup content") }
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
            val root = activity.get().window.decorView
            root.measure(
                View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY),
            )
            root.layout(0, 0, 1080, 1920)
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
        } finally {
            activity.pause().stop().destroy()
        }
    }
}
