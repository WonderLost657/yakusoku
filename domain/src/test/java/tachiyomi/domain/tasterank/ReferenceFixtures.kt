package tachiyomi.domain.tasterank

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.encodeToJsonElement
import tachiyomi.domain.behavioursense.model.ReadingKind
import tachiyomi.domain.behavioursense.model.ReadingObservation
import tachiyomi.domain.contentsense.model.ContentTaxonomyRegistry
import tachiyomi.domain.contentsense.model.TaxonomyDimension
import tachiyomi.domain.tastefusion.model.TasteFusionProfile
import tachiyomi.domain.tastefusion.service.readingProfile
import tachiyomi.domain.tastefusion.service.withTransfer
import tachiyomi.domain.tasterank.ml.TasteRankFeatureSchemaV1
import tachiyomi.domain.tasterank.model.CandidateLanguageMetadata
import tachiyomi.domain.tasterank.model.EligibilityDecision
import tachiyomi.domain.tasterank.model.LanguageCompatibilityMode
import tachiyomi.domain.tasterank.model.RecommendationContext
import tachiyomi.domain.tasterank.model.TasteRankCandidateInput
import tachiyomi.domain.tasterank.model.TasteRankEngineMode
import tachiyomi.domain.tasterank.model.TasteRankRequest
import tachiyomi.domain.tasterank.service.MultiChannelCandidateRetriever
import tachiyomi.domain.tasterank.service.ReadingCatalogCandidate
import tachiyomi.domain.tasterank.service.TasteRankEngine
import tachiyomi.domain.tasterank.service.TasteRankEvalScenario
import tachiyomi.domain.tasterank.service.TasteRankStatisticalScorer
import tachiyomi.domain.tasterank.service.toReadingCandidateInput
import java.io.File

// Only reachable from synthetic JVM tests. No account, database or network input.
internal fun exportReferenceFixtures(path: String, scenarios: List<TasteRankEvalScenario>) {
    val json = Json { encodeDefaults = true }
    val engine = TasteRankEngine()
    File(path).bufferedWriter().use { writer ->
        writer.appendLine(
            buildJsonObject {
                put("schema", json.encodeToJsonElement(TasteRankFeatureSchemaV1.FEATURE_NAMES))
                put("hash", json.encodeToJsonElement(TasteRankFeatureSchemaV1.SCHEMA_HASH))
                put("dimensions", json.encodeToJsonElement(TaxonomyDimension.entries.toList()))
                put("taxonomy", json.encodeToJsonElement(ContentTaxonomyRegistry.allFeatures()))
            }.toString(),
        )
        fun emit(
            id: String,
            rows: List<TasteRankCandidateInput>,
            profile: TasteFusionProfile,
            request: TasteRankRequest,
        ) {
            val result = engine.rank(rows, profile, request)
            val fallback = engine.rank(rows, profile, request, TasteRankEngineMode.TASTERANK_LEARNED)
            check(result.ranked == fallback.ranked && !fallback.mlModelActive)
            val pool = MultiChannelCandidateRetriever().deduplicatePreservingInstallments(rows)
            val retrieved = MultiChannelCandidateRetriever().retrieve(rows, profile, request).candidates
            val roots = rows.filter {
                it.isInLibrary || it.isCompleted || it.isFavorite
            }.map { it.content.franchiseRoot }.toSet()
            val scorer = TasteRankStatisticalScorer()
            writer.appendLine(
                buildJsonObject {
                    put("dedup", json.encodeToJsonElement(pool.map { it.content.candidateId }))
                    put("retrieved", json.encodeToJsonElement(retrieved.map { it.content.candidateId }))
                    put(
                        "eligible",
                        json.encodeToJsonElement(
                            retrieved.filter {
                                scorer.evaluateEligibility(it, profile, request, roots) == EligibilityDecision.ELIGIBLE
                            }.map { it.content.candidateId },
                        ),
                    )
                    put("id", json.encodeToJsonElement(id))
                    put("rows", json.encodeToJsonElement(rows))
                    put("profile", json.encodeToJsonElement(profile))
                    put("request", json.encodeToJsonElement(request))
                    put("result", json.encodeToJsonElement(result))
                    put(
                        "vectors",
                        json.encodeToJsonElement(
                            result.ranked.map {
                                TasteRankFeatureSchemaV1.extract(it.candidate, it.breakdown, profile, request)
                            },
                        ),
                    )
                }.toString(),
            )
        }
        scenarios.forEach { emit(it.id, it.candidates, it.profile, it.request) }
        val now = 1_765_000_000_000L
        val events = List(1000) {
            ReadingObservation(
                "manga:${it % 100}",
                1,
                "s$it",
                ReadingKind.ENGAGED,
                now - it,
                1,
                features = listOf("genre.action"),
            )
        }
        val profile = readingProfile(events, mapOf("genre.drama" to "PREFERRED"), emptyMap(), now)
        val request = TasteRankRequest(limit = 20)
        val rows = (1..5000).map {
            ReadingCatalogCandidate(
                "m$it",
                it,
                "Volume $it",
                listOf(if (it % 3 == 0) "Action" else "Drama", "Fantasy"),
                averageScore = 50 + it % 45,
                isInLibrary = it % 10 == 0,
            ).toReadingCandidateInput(nowUtcMs = now)
        }
        emit("scale", rows, profile, request)
        val edge = rows.take(12) +
            listOf(
                rows.first().copy(isInLibrary = true),
                rows[1].copy(isDismissed = true, content = rows[1].content.copy(anilistId = 101)),
                ReadingCatalogCandidate("missing", 102, "冬🌸", emptyList()).toReadingCandidateInput(),
                ReadingCatalogCandidate("tie", 103, "Été", emptyList()).toReadingCandidateInput(),
                ReadingCatalogCandidate("min", 104, "A", listOf("Drama"), averageScore = 0).toReadingCandidateInput(),
                ReadingCatalogCandidate("max", 105, "B", listOf("Drama"), averageScore = 100).toReadingCandidateInput(),
            )
        val empty = TasteFusionProfile()
        emit("empty", emptyList(), empty, request)
        emit("off", edge, empty, request)
        val varied = edge.mapIndexed { index, row ->
            row.copy(
                isCompleted = index % 2 == 0,
                isRewatched = index % 3 == 0,
                isFavorite = index % 4 == 0,
                userRatingNormalized = if (index == 5) 0f else 1f,
                content = row.content.copy(
                    isAdult = index == 7,
                    year = 2000 + index,
                    languageMetadata = CandidateLanguageMetadata(confirmedDubAvailable = index % 3 == 0),
                ),
            )
        }
        emit("rewatch", varied, profile, request.copy(context = RecommendationContext.REWATCH_SUGGESTIONS))
        emit("strict", varied, profile, request.copy(languageMode = LanguageCompatibilityMode.STRICT_DUB_ONLY))
        for (size in listOf(100, 240, 500, 1000)) emit("scale$size", rows.take(size), profile, request)
        emit("shared", edge, empty.withTransfer(profile, mapOf("genre.fantasy" to "DISLIKED")).profile, request)
        for (context in RecommendationContext.entries) {
            emit(
                context.name,
                edge,
                profile,
                request.copy(context = context),
            )
        }
    }
}
