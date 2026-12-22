package eu.kanade.tachiyomi.ui.stats

import eu.kanade.tachiyomi.data.viewing.ViewingPanel
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import tachiyomi.domain.viewingintelligence.ViewingDateRange
import tachiyomi.domain.viewingintelligence.ViewingUnit
import java.time.Instant
import java.time.ZoneId

internal fun viewingExport(
    report: ViewingPanel,
    range: ViewingDateRange?,
    zone: ZoneId,
    csv: Boolean,
    exportedAt: Instant = Instant.now(),
): String {
    val start = range?.startUtcMs?.let(Instant::ofEpochMilli)?.toString()
    val end = range?.endExclusiveUtcMs?.let(Instant::ofEpochMilli)?.toString()
    if (!csv) {
        return buildJsonObject {
            put("schemaVersion", 1)
            put("exportedAt", exportedAt.toString())
            put("timeZone", zone.id)
            put("selectedStart", start)
            put("selectedEndExclusive", end)
            putJsonArray("metrics") {
                report.metrics.forEach { (metric, measured) ->
                    val value = if (metric.unit == ViewingUnit.PERCENT) measured?.toDouble()?.times(100) else measured
                    add(
                        buildJsonObject {
                            put("id", metric.name)
                            put("label", metric.label)
                            put("value", value?.let(::JsonPrimitive) ?: JsonNull)
                            put("unit", metric.unit.name)
                            put("source", metric.source)
                            put("calculation", metric.calculation)
                            put("scope", metric.scope)
                            put("coverage", metric.coverage)
                            put("missingData", metric.missingTreatment)
                        },
                    )
                }
            }
        }.toString()
    }

    fun row(vararg cells: String?) = cells.joinToString(",") { cell ->
        "\"${cell.orEmpty().replace("\"", "\"\"")}\""
    }
    return buildString {
        appendLine(
            row(
                "exported_at", "timezone", "start", "end_exclusive", "id", "label", "value", "unit", "source",
                "calculation", "scope", "coverage", "missing_data",
            ),
        )
        report.metrics.forEach { (metric, measured) ->
            val value = if (metric.unit == ViewingUnit.PERCENT) measured?.toDouble()?.times(100) else measured
            appendLine(
                row(
                    exportedAt.toString(), zone.id, start, end, metric.name, metric.label, value?.toString(),
                    metric.unit.name, metric.source, metric.calculation, metric.scope, metric.coverage,
                    metric
                        .missingTreatment,
                ),
            )
        }
    }
}
