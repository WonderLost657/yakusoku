package eu.kanade.tachiyomi.ui.setting.track

import android.app.Application
import android.net.Uri
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

@ConscryptMode(ConscryptMode.Mode.OFF)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class TrackerLoginSessionTest {
    @Test fun onlyExpectedHostSchemeAndOneTimeStateCanBeConsumed() {
        val context = RuntimeEnvironment.getApplication()
        val url = TrackerLoginSession.begin(context, Uri.parse("https://example.invalid/oauth"), "anilist-auth")
        val state = url.getQueryParameter("state")
        assertFalse(TrackerLoginSession.consume(context, Uri.parse("aniyomi:anilist-auth?state=$state")))
        assertFalse(TrackerLoginSession.consume(context, Uri.parse("aniyomi://anilist-auth#access_token=bad")))
        assertFalse(TrackerLoginSession.consume(context, Uri.parse("other://anilist-auth#state=$state")))
        assertFalse(TrackerLoginSession.consume(context, Uri.parse("aniyomi://simkl-auth?state=$state")))
        assertFalse(TrackerLoginSession.consume(context, Uri.parse("aniyomi://anilist-auth#state=wrong")))
        val callback = Uri.parse("aniyomi://anilist-auth#access_token=test&state=$state")
        assertTrue(TrackerLoginSession.consume(context, callback))
        assertFalse(TrackerLoginSession.consume(context, callback))
    }

    @Test fun newerLoginInvalidatesOlderPendingSession() {
        val context = RuntimeEnvironment.getApplication()
        val old = TrackerLoginSession.begin(
            context,
            Uri.parse("https://example.invalid/oauth"),
            "simkl-auth",
        ).getQueryParameter("state")
        val current = TrackerLoginSession.begin(
            context,
            Uri.parse("https://example.invalid/oauth"),
            "simkl-auth",
        ).getQueryParameter("state")
        assertFalse(TrackerLoginSession.consume(context, Uri.parse("aniyomi://simkl-auth?state=$old")))
        assertTrue(TrackerLoginSession.consume(context, Uri.parse("aniyomi://simkl-auth?state=$current")))
    }
}
