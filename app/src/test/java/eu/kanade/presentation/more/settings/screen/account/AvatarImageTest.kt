package eu.kanade.presentation.more.settings.screen.account

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import eu.kanade.tachiyomi.data.auth.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

import org.robolectric.annotation.ConscryptMode

@ConscryptMode(ConscryptMode.Mode.OFF)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class AvatarImageTest {
    @Test fun cropProducesSquareBoundedThumbnail() {
        val source = Bitmap.createBitmap(1200, 800, Bitmap.Config.ARGB_8888)
        val crop = cropAvatar(source, 1f, .5f)
        assertEquals(512, crop.width); assertEquals(512, crop.height)
    }
    @Test fun smallImagesAreNotUnnecessarilyEnlarged() {
        val source = Bitmap.createBitmap(100, 80, Bitmap.Config.ARGB_8888)
        assertEquals(80, cropAvatar(source, 1f, .5f).width)
    }
    @Test fun jpegOutputIsDecodableAndWithinUploadLimit() = runBlocking {
        val source = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
        val bytes = encodeAvatar(source)
        assertTrue(bytes.size < 1_048_576)
        assertEquals(512, BitmapFactory.decodeByteArray(bytes, 0, bytes.size).width)
    }
    @Test fun boundedInputRejectsOversizeBeforeDecoding() {
        try { ByteArray(11).inputStream().readAccountBytes(10); fail("expected size rejection") }
        catch (_: IllegalArgumentException) { }
    }
}
