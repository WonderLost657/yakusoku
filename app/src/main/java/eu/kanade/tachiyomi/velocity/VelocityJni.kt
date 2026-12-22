package eu.kanade.tachiyomi.velocity

import androidx.annotation.Keep

@Keep
internal object VelocityJni {
    @JvmStatic external fun capabilities(): Long

    @JvmStatic external fun execute(input: ByteArray?, output: ByteArray?): Int
}
