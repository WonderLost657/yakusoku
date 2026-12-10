package eu.kanade.tachiyomi.ui.stats

import eu.kanade.tachiyomi.data.viewing.ViewingPanel
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import tachiyomi.domain.viewingintelligence.ViewingDateRange
import tachiyomi.domain.viewingintelligence.ViewingMetric
import java.time.Instant
import java.time.ZoneId

class ViewingIntelligenceExportTest {
    private val testTime = Instant.parse("2026-01-02T00:00:00Z")
    private val zone = ZoneId.of("UTC")
    private val report = ViewingPanel(metrics = mapOf(ViewingMetric.ACTIVE to null, ViewingMetric.BUFFER_RATIO to 0.25))

    @Test
    fun `json exports range definitions missing measurements and percent units`() {
        val range = ViewingDateRange(0, 86_400_000)
        val json = Json.parseToJsonElement(viewingExport(report, range, zone, csv = false, testTime)).jsonObject
        assertEquals(testTime.toString(), json.getValue("exportedAt").jsonPrimitive.content)
        assertEquals("1970-01-02T00:00:00Z", json.getValue("selectedEndExclusive").jsonPrimitive.content)
        val rows = json.getValue("metrics").jsonArray.map { it.jsonObject }
        assertEquals(JsonNull, rows[0]["value"])
        assertEquals("25.0", rows[1].getValue("value").jsonPrimitive.content)
        assertEquals("PERCENT", rows[1].getValue("unit").jsonPrimitive.content)
        assertTrue(rows.all { "coverage" in it && "calculation" in it && "missingData" in it })
    }

    @Test
    fun `csv includes definitions and empty selected dates for all time`() {
        val csv = viewingExport(report, null, zone, csv = true, testTime)
        assertEquals(3, csv.lineSequence().filterNot { it.isEmpty() }.count())
        assertTrue(csv.contains("\"UTC\",\"\",\"\",\"ACTIVE\""))
        assertTrue(csv.contains("\"25.0\",\"PERCENT\""))
    }
}
