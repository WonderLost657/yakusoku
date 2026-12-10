package eu.kanade.tachiyomi.data.profile

import android.content.Context
import eu.kanade.tachiyomi.data.cache.AnimeBackgroundCache
import eu.kanade.tachiyomi.data.cache.AnimeCoverCache
import eu.kanade.tachiyomi.data.cache.MangaCoverCache
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class ProfileImageCacheTest {
    @TempDir lateinit var directory: File

    @Test
    fun `custom images with the same database id stay in their profile`() {
        val context = mockk<Context>()
        every { context.getExternalFilesDir(any()) } answers { File(directory, firstArg<String>()).apply { mkdirs() } }
        val legacy = listOf(
            AnimeCoverCache(context).getCustomCoverFile(1),
            AnimeBackgroundCache(context).getCustomBackgroundFile(1),
            MangaCoverCache(context).getCustomCoverFile(1),
        )
        val other = listOf(
            AnimeCoverCache(context, "profile-example").getCustomCoverFile(1),
            AnimeBackgroundCache(context, "profile-example").getCustomBackgroundFile(1),
            MangaCoverCache(context, "profile-example").getCustomCoverFile(1),
        )
        legacy.forEach { it.writeText("private image") }
        assertTrue(legacy.all { it.exists() })
        assertFalse(other.any { it.exists() })
    }
}
