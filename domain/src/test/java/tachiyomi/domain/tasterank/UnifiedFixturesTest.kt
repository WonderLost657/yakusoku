package tachiyomi.domain.tasterank

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.encodeToJsonElement
import org.junit.jupiter.api.Test
import tachiyomi.domain.behavioursense.model.EvidenceDirection
import tachiyomi.domain.behavioursense.model.ReadingKind
import tachiyomi.domain.behavioursense.model.ReadingObservation
import tachiyomi.domain.behavioursense.service.BehaviourSenseEngine
import tachiyomi.domain.behavioursense.service.TechnicalConfounderAnalyzer
import tachiyomi.domain.behavioursense.service.readingLedger
import tachiyomi.domain.contentsense.model.ContentTaxonomyRegistry
import tachiyomi.domain.contentsense.service.RawStructuredTag
import tachiyomi.domain.contentsense.service.SemanticFeatureExtractor
import tachiyomi.domain.tastefusion.model.ExplicitTastePreferences
import tachiyomi.domain.tastefusion.service.TasteFusionEngine
import tachiyomi.domain.tastefusion.service.TasteFusionInput
import tachiyomi.domain.tastefusion.service.readingProfile
import tachiyomi.domain.tastefusion.service.withTransfer
import tachiyomi.domain.ytie.model.TechnicalErrorCategory
import tachiyomi.domain.ytie.model.YtieEventEnvelope
import tachiyomi.domain.ytie.model.YtieEventPayload
import tachiyomi.domain.ytie.model.YtieEventType
import java.io.File
import kotlin.random.Random

internal fun failures(n: Int) = List(n) {
    YtieEventEnvelope(
        eventId = "fixture-$it", eventType = YtieEventType.STREAM_RESOLUTION_FAILED,
        occurredAtUtcMs = 1000L - it, timezoneOffsetMinutes = 0, timezoneId = "UTC",
        elapsedRealtimeMs = it.toLong(), appSessionId = "a", originScreen = "player",
        payload = YtieEventPayload.Playback(
            "failed",
            errorCategory = if (it % 2 == 0) {
                TechnicalErrorCategory.DECODER_ERROR
            } else {
                TechnicalErrorCategory.SOURCE_UNAVAILABLE
            },
        ),
    )
}

class UnifiedFixturesTest {
    @Test fun replay() {
        val json = Json { encodeDefaults = true }
        val random = Random(8443)
        val now = 1_765_000_000_000L
        val extractor = SemanticFeatureExtractor { now }
        val sense = BehaviourSenseEngine()
        val lines = mutableListOf(json.encodeToJsonElement(ContentTaxonomyRegistry.allFeatures()).toString())
        repeat(40) { i ->
            val labels = listOf(
                " Action ",
                "Drama",
                "SCI-Fi",
                "action",
                "???",
                "",
                "Medieval",
            ).shuffled(random).take(i % 8)
            val tags = labels.map { RawStructuredTag(it, random.nextInt(0, 101)) }
            val observations = List(i * 2) {
                ReadingObservation(
                    "manga:${it % 5}",
                    1,
                    "s$it",
                    if (it % 7 ==
                        0
                    ) {
                        ReadingKind.VISIBLE
                    } else {
                        ReadingKind.ENGAGED
                    },
                    now - random.nextLong(500) * 86400000L,
                    1,
                    features = listOf("genre.action", "setting.medieval_fantasy", "genre.action"),
                )
            }.shuffled(random)
            val rows = observations + observations.take(3)
            val ledger = sense.readingLedger(rows, now)
            val choices = if (i % 3 == 0) mapOf("genre.action" to "DISLIKED") else emptyMap()
            val reject = if (i % 4 == 0) mapOf("genre.action" to "${now - 200 * 86400000L}") else emptyMap()
            val profile = readingProfile(rows, choices, reject, now)
            val signed = ledger.evidences.mapIndexed { j, e ->
                e.copy(
                    canonicalAnimeKey = "anime:$j",
                    direction = if (j % 3 ==
                        0
                    ) {
                        EvidenceDirection.NEGATIVE
                    } else {
                        e.direction
                    },
                )
            }
            val anime = TasteFusionEngine().buildProfile(
                TasteFusionInput(
                    ledger.copy(evidences = signed),
                    ExplicitTastePreferences(preferredFeatureIds = setOf("genre.drama")),
                    nowUtcMs = now,
                ),
            )
            val shared = if (i % 2 == 0) mapOf("genre.drama" to "PREFERRED") else emptyMap()
            val media = profile.withTransfer(anime, shared)
            val viewing = failures(i % 5)
            val report = TechnicalConfounderAnalyzer().analyze("anime", viewing, emptyList(), emptyList())
            check(ledger.evidences.all { it.sourceObservationIds.size in 2..4 })
            lines += buildJsonObject {
                put("now", json.encodeToJsonElement(now))
                put("labels", json.encodeToJsonElement(labels))
                put("tags", json.encodeToJsonElement(tags))
                put("genres", json.encodeToJsonElement(extractor.extractFromStructuredGenres(labels, "manga")))
                put("mapped", json.encodeToJsonElement(extractor.extractFromStructuredTags(tags, "anime")))
                put("viewing", json.encodeToJsonElement(viewing))
                put("report", json.encodeToJsonElement(report))
                put("rows", json.encodeToJsonElement(rows))
                put("evidence", json.encodeToJsonElement(ledger.evidences))
                put("choices", json.encodeToJsonElement(choices))
                put("reject", json.encodeToJsonElement(reject))
                put("profile", json.encodeToJsonElement(profile))
                put("signed", json.encodeToJsonElement(signed))
                put("anime", json.encodeToJsonElement(anime))
                put("shared", json.encodeToJsonElement(shared))
                put("transfer", json.encodeToJsonElement(media.transferred))
                put("projected", json.encodeToJsonElement(media.profile.featurePreferences))
            }.toString()
        }
        System.getenv("YTIE_UNIFIED")?.let { File(it).writeText(lines.joinToString("\n")) }
    }
}
