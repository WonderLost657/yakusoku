package eu.kanade.domain.feedback

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.items.episode.model.Episode
import java.security.MessageDigest

class FeedbackIdentityEncodingTest {
    @Test fun `optimized keys remain byte identical to persisted milestone thirty keys`() {
        val urls = listOf("/anime/a", "/帰還者/épisode", "/show?x=1#internal", "/a\nb", "https://example.test/part-2")
        for (url in urls) {
            val anime = Anime.create().copy(id = 3, source = 17, url = url)
            val episode = Episode.create().copy(animeId = 3, url = "$url/episode/13")
            val target = requireNotNull(FeedbackTarget.episode(anime, episode))
            fun legacyHash(input: String) = MessageDigest.getInstance("SHA-256")
                .digest(input.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
            assertEquals("provider:17:${legacyHash("17\n$url")}", target.animeKey)
            assertEquals("provider:17:${legacyHash("17\n$url\n${episode.url}")}", target.episodeKey)
            assertTrue(target.isValid())
        }
    }
}
