package eu.kanade.tachiyomi.data.auth

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream
import kotlin.math.roundToInt

internal fun InputStream.readAccountBytes(limit: Int): ByteArray {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(8192)
    while (true) {
        val n = read(buffer)
        if (n < 0) break
        require(out.size() + n <= limit) { "Image or account response exceeds the size limit." }
        out.write(buffer, 0, n)
    }
    return out.toByteArray()
}

/** System picker URI only; no library permission or persistent URI grant is needed. */
internal suspend fun prepareAvatar(context: Context, uri: Uri): Bitmap = withContext(Dispatchers.IO) {
    require(context.contentResolver.getType(uri) in setOf("image/jpeg", "image/png", "image/webp", "image/heic", "image/heif")) {
        "Choose a JPEG, PNG, WebP or HEIF photo."
    }
    val bytes = requireNotNull(context.contentResolver.openInputStream(uri)).use { it.readAccountBytes(10 * 1024 * 1024) }
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    require(bounds.outWidth > 0 && bounds.outHeight > 0) { "This image could not be decoded." }
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 1536) sample *= 2
    val bitmap = requireNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample }))
    val orientation = runCatching { bytes.inputStream().use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1) } }.getOrDefault(1)
    val matrix = Matrix().apply {
        when (orientation) {
            2 -> setScale(-1f, 1f)
            3 -> setRotate(180f)
            4 -> setScale(1f, -1f)
            5 -> { setRotate(90f); postScale(-1f, 1f) }
            6 -> setRotate(90f)
            7 -> { setRotate(270f); postScale(-1f, 1f) }
            8 -> setRotate(270f)
        }
    }
    Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true).also { if (it !== bitmap) bitmap.recycle() }
}

internal fun cropAvatar(bitmap: Bitmap, zoom: Float, vertical: Float, horizontal: Float = 0.5f): Bitmap {
    val side = (minOf(bitmap.width, bitmap.height) / zoom.coerceIn(1f, 2f)).roundToInt().coerceAtLeast(1)
    val x = ((bitmap.width - side) * horizontal.coerceIn(0f, 1f)).roundToInt()
    val y = ((bitmap.height - side) * vertical.coerceIn(0f, 1f)).roundToInt()
    val crop = Bitmap.createBitmap(bitmap, x, y, side, side)
    return Bitmap.createScaledBitmap(crop, minOf(512, side), minOf(512, side), true).also {
        if (crop !== bitmap && crop !== it) crop.recycle()
    }
}
internal suspend fun encodeAvatar(bitmap: Bitmap): ByteArray = withContext(Dispatchers.Default) {
    ByteArrayOutputStream().use { out ->
        require(bitmap.compress(Bitmap.CompressFormat.JPEG, 88, out)) { "Could not prepare profile image." }
        out.toByteArray().also { require(it.size <= 1_048_576) { "Profile image exceeds 1 MB." } }
    }
}

/** Bound downloads as well as picker input; another client may have uploaded a large image. */
internal fun decodeAvatar(bytes: ByteArray): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 512) sample *= 2
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
}
