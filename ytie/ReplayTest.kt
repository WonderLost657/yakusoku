package tachiyomi.domain.tasterank

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonObject
import org.junit.jupiter.api.Test
import tachiyomi.domain.tasterank.ml.CompactMlpRankerModel
import tachiyomi.domain.tasterank.ml.LinearRankerModel
import tachiyomi.domain.tastefusion.model.TasteFusionProfile
import tachiyomi.domain.tasterank.model.TasteRankCandidateInput
import tachiyomi.domain.tasterank.model.TasteRankRequest
import tachiyomi.domain.tasterank.model.TasteRankResult
import tachiyomi.domain.tasterank.service.ReadingCatalogCandidate
import tachiyomi.domain.tasterank.service.TasteRankEngine
import tachiyomi.domain.tasterank.service.rankReadingCatalog
import tachiyomi.domain.tasterank.service.toReadingCandidateInput
import java.io.File

class ReplayComparisonTest {
    @Test fun metadataReuseIsLocal() {
        val engine = TasteRankEngine()
        val rows = (1..160).map { id ->
            ReadingCatalogCandidate(
                "row$id", id, "冬$id", listOf("Drama", "unknown$id"),
                isInLibrary = id % 7 == 0, isDismissed = id % 17 == 0,
            )
        }
        val changed = rows.mapIndexed { i, row ->
            when (i % 5) {
                0 -> row.copy(genres = rows.first().genres, format = "Manga")
                1 -> row.copy(genres = rows.first().genres, tags = listOf("Action"))
                2 -> row.copy(genres = rows.first().genres, synopsis = "A mystery.")
                3 -> row.copy(genres = emptyList())
                else -> row.copy(genres = rows.first().genres)
            }
        }
        val profile = TasteFusionProfile()
        for ((index, batch) in listOf(rows, changed, changed, rows).withIndex()) {
            val now = index.toLong()
            val expected = engine.rank(
                batch.map { it.toReadingCandidateInput(nowUtcMs = now) }, profile, TasteRankRequest(limit = 20),
            )
            check(engine.rankReadingCatalog(batch, profile, 20, now) == expected)
        }
    }

    @Test fun syntheticResiduals() {
        val data = File(requireNotNull(System.getenv("YTIE_MODELS"))).readText()
        val cases = Json.decodeFromString<List<List<FloatArray>>>(data)
        check(cases.size == 6)
        for ((weights, biases, features, expected) in cases) {
            val model = if (weights.size == 64) {
                LinearRankerModel("test", weights, biases.single())
            } else {
                CompactMlpRankerModel(
                    "test", 64, 32, weights.copyOfRange(0, 2048), biases.copyOf(32),
                    weights.copyOfRange(2048, 2080), biases.last(),
                )
            }
            check(kotlin.math.abs(model.predictResidual(features) - expected.single()) <= 1e-7f)
        }
    }

    @Test fun replay() {
        val original = trial.old.TasteRankEngine()
        val native = trial.rust.TasteRankEngine()
        File(requireNotNull(System.getenv("YTIE_REPLAY"))).useLines { lines ->
            var count = 0
            lines.drop(1).forEach { line ->
                val case = Json.parseToJsonElement(line).jsonObject
                val rows = Json.decodeFromJsonElement<List<TasteRankCandidateInput>>(case.getValue("rows"))
                val profile = Json.decodeFromJsonElement<TasteFusionProfile>(case.getValue("profile"))
                val request = Json.decodeFromJsonElement<TasteRankRequest>(case.getValue("request"))
                val result = Json.decodeFromJsonElement<TasteRankResult>(case.getValue("result"))
                check(original.rank(rows, profile, request) == result) { "Original ${case["id"]}" }
                check(native.rank(rows, profile, request) == result) { "JNI ${case["id"]}" }
                count++
            }
            check(count == 24)
        }
    }
}
