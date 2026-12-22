package eu.kanade.domain.feedback

import eu.kanade.tachiyomi.metadata.anilist.AnilistMedia
import eu.kanade.tachiyomi.ui.home.HomeMediaItem
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.anime.model.getAnilistId
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.items.episode.model.Episode
import java.security.MessageDigest
import eu.kanade.tachiyomi.metadata.anilist.getAnilistId as memoAnilistId

@Serializable
enum class Reaction {
    LIKE,
    DISLIKE,
    NEUTRAL,
    ;

    fun toggle(selected: Reaction) = if (this == selected) NEUTRAL else selected
}

@Serializable
data class FeedbackTarget(
    @SerialName("anime_key") val animeKey: String,
    @SerialName("episode_key") val episodeKey: String? = null,
    @SerialName("anilist_id") val anilistId: Int? = null,
    @SerialName("provider_id") val providerId: Long? = null,
    @SerialName("catalog_entry") val catalogEntry: String? = null,
    @SerialName("episode_entry") val episodeEntry: String? = null,
    val features: Map<String, List<String>> = emptyMap(),
) {
    val isManga: Boolean get() = animeKey.startsWith("manga:")
    val key: String get() = when {
        isManga -> animeKey
        episodeKey == null -> "anime|$animeKey"
        else -> "episode|$animeKey|$episodeKey"
    }
    fun isValid(): Boolean {
        if (catalogEntry.orEmpty().length > 4096 ||
            episodeEntry.orEmpty().length > 4096 ||
            features.any { (dimension, labels) ->
                dimension !in setOf("genres", "tags", "themes", "formats", "studios") ||
                    labels.size > 50 ||
                    labels.any { it.length > 120 }
            }
        ) {
            return false
        }
        val scoped = providerId != null && !catalogEntry.isNullOrBlank()
        if (isManga) {
            val expectedManga = anilistId?.takeIf { it > 0 }?.let { "manga:anilist:$it" }
                ?: if (scoped) "manga:provider:$providerId:${digest("$providerId\n$catalogEntry")}" else return false
            return animeKey == expectedManga && episodeKey == null && episodeEntry == null
        }
        val expected = anilistId?.takeIf { it > 0 }?.let { "anilist:$it" }
            ?: if (scoped) "provider:$providerId:${digest("$providerId\n$catalogEntry")}" else return false
        return animeKey == expected &&
            (
                episodeKey == null &&
                    episodeEntry == null ||
                    scoped &&
                    !episodeEntry.isNullOrBlank() &&
                    episodeKey == "provider:$providerId:${digest("$providerId\n$catalogEntry\n$episodeEntry")}"
                )
    }
    companion object {
        fun anime(anime: Anime): FeedbackTarget? = create(
            anime.getAnilistId(),
            anime.source,
            anime.url,
            mapOf("genres" to anime.genre.orEmpty()),
        )
        fun anime(item: HomeMediaItem): FeedbackTarget? {
            val installment = item.seriesGroup?.defaultInstallment
            val id = installment?.canonicalAnilistId ?: item.anilistId ?: item.id.removePrefix("anilist_").toIntOrNull()
            val direct = item.id.startsWith("animekai_") || item.id.startsWith("anidb_")
            return create(
                id,
                if (direct) 1571236147208399860L else null,
                if (direct) item.id.removePrefix("animekai_").removePrefix("anidb_") else null,
                mapOf(
                    "genres" to item.genres,
                    "formats" to listOfNotNull(item.format),
                    "studios" to listOfNotNull(item.studio),
                ),
            )
        }
        fun manga(manga: Manga, anilistId: Int? = null): FeedbackTarget? {
            val resolvedId = anilistId?.takeIf { it > 0 } ?: runCatching { manga.memo.memoAnilistId() }.getOrNull()
            return create(
                id = resolvedId,
                source = manga.source.takeIf { it != 0L },
                url = manga.url.takeIf { it.isNotBlank() },
                features = mapOf("genres" to manga.genre.orEmpty()),
                prefix = "manga:",
            )
        }
        fun manga(media: AnilistMedia): FeedbackTarget? = create(
            id = media.id.takeIf { it > 0 },
            source = null,
            url = null,
            features = mapOf(
                "genres" to media.genres,
                "formats" to listOfNotNull(media.format),
                "tags" to
                    media.tags.filter { !it.isMediaSpoiler && !it.isGeneralSpoiler && !it.isAdult }.map { it.name },
            ),
            prefix = "manga:",
        )
        fun episode(anime: Anime, episode: Episode): FeedbackTarget? {
            if (episode.animeId != anime.id || episode.url.isBlank()) return null
            val target = anime(anime) ?: return null
            return target.copy(
                episodeKey = "provider:${anime.source}:${digest("${anime.source}\n${anime.url}\n${episode.url}")}",
                episodeEntry = episode.url,
            ).takeIf { it.isValid() }
        }
        private fun create(
            id: Int?,
            source: Long?,
            url: String?,
            features: Map<String, List<String>>,
            prefix: String = "",
        ): FeedbackTarget? {
            val canonical = id?.takeIf { it > 0 }
            val key = canonical?.let { "${prefix}anilist:$it" } ?: if (source != null && !url.isNullOrBlank()) {
                "${prefix}provider:$source:${digest("$source\n$url")}"
            } else {
                return null
            }
            return FeedbackTarget(
                key,
                anilistId = canonical,
                providerId = source,
                catalogEntry = url,
                features = features.mapValues { (_, values) ->
                    values.map { it.trim().lowercase() }.filter {
                        it.isNotBlank() &&
                            it.length <= 120
                    }.distinct().take(50)
                },
            )
        }
        private fun digest(value: String): String {
            val bytes = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
            val hex = "0123456789abcdef"
            val output = CharArray(bytes.size * 2)
            bytes.forEachIndexed { index, byte ->
                val unsigned = byte.toInt() and 0xff
                output[index * 2] = hex[unsigned ushr 4]
                output[index * 2 + 1] = hex[unsigned and 0xf]
            }
            return output.concatToString()
        }
    }
}

@Serializable
data class FeedbackRecord(
    @SerialName("target_key") val targetKey: String,
    val target: FeedbackTarget,
    val reaction: Reaction,
    val version: Long,
    @SerialName("device_id") val deviceId: String,
    val pending: Boolean = false,
) {
    fun newerThan(other: FeedbackRecord) =
        version > other.version || version == other.version && deviceId > other.deviceId
}

@Serializable
data class TasteSnapshot(
    val version: Long = 0,
    val positiveGenres: Map<String, Double> = emptyMap(),
    val negativeGenres: Map<String, Double> = emptyMap(),
    val formats: Map<String, Double> = emptyMap(),
)

@Serializable
data class FeedbackDocument(
    val clock: Long = 0,
    val records: Map<String, FeedbackRecord> = emptyMap(),
    val snapshot: TasteSnapshot? = null,
    val snapshotPending: Boolean = false,
    val remoteModels: Map<String, TasteSnapshot> = emptyMap(),
)

data class FeedbackState(
    val account: String = "guest",
    val document: FeedbackDocument = FeedbackDocument(),
    val syncError: Boolean = false,
    val lastError: String? = null,
)

@Serializable
data class FeedbackSyncResponse(
    val records: List<FeedbackRecord> = emptyList(),
    val models: Map<String, TasteSnapshot> = emptyMap(),
)
