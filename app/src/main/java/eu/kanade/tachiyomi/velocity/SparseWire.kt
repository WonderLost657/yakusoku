package eu.kanade.tachiyomi.velocity

import tachiyomi.domain.contentsense.model.ContentTaxonomyRegistry
import tachiyomi.domain.contentsense.model.FeaturePresenceState
import java.nio.ByteBuffer
import java.nio.ByteOrder

internal const val HEADER = 52
internal const val INPUT = 196
internal const val OUTPUT = 100

private fun header(rows: Int, stride: Int, kind: Int) =
    intArrayOf(0x314b4159, 1, 1, 0, rows * stride, rows, 1, 1, 1, kind, HEADER, stride, rows)

// Match the pre-normalization portion of SemanticFeatureExtractor.buildSparseVector.
// Keys and encounter order stay on the JVM.
internal fun prepare(batch: Observations): List<Map<String, Double>> {
    require(batch.size <= 5000)
    return batch.map { observations ->
        require(observations.size <= 24)
        val raw = mutableMapOf<String, Double>()
        for (obs in observations) {
            if (obs.presenceState != FeaturePresenceState.PRESENT) continue
            val spec = ContentTaxonomyRegistry.getById(obs.featureId)?.specificity ?: 0.6f
            val weight = obs.relevance.toDouble() * obs.confidence.toDouble() * (0.5 + 0.5 * spec)
            if (weight > 0.0) raw[obs.featureId] = maxOf(raw[obs.featureId] ?: 0.0, weight)
        }
        raw
    }
}

internal fun pack(rows: List<Map<String, Double>>): ByteArray {
    require(rows.size <= 5000)
    val buffer = ByteBuffer.allocate(HEADER + INPUT * rows.size).order(ByteOrder.LITTLE_ENDIAN)
    header(rows.size, INPUT, 1).forEach { buffer.putInt(it) }
    rows.forEachIndexed { index, row ->
        require(row.size <= 24)
        buffer.position(HEADER + index * INPUT)
        buffer.putInt(row.size)
        for (weight in row.values) {
            require(weight > 0.0 && weight <= 1.0)
            buffer.putDouble(weight)
        }
    }
    return buffer.array()
}

internal fun unpack(rows: List<Map<String, Double>>, bytes: ByteArray): Vectors? {
    if (rows.size > 5000 || bytes.size != HEADER + OUTPUT * rows.size) return null
    val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
    if (header(rows.size, OUTPUT, 2).any { it != buffer.int }) return null
    return rows.map { row ->
        if (row.size > 24 || buffer.int != row.size) return null
        val result = row.mapValues {
            val value = buffer.float
            if (value !in 0f..1f) return null
            value
        }
        repeat(24 - row.size) { if (buffer.int != 0) return null }
        result
    }
}

internal val nativeSession = NativeSession(
    load = {
        System.loadLibrary("yakusoku_core")
        VelocityJni.capabilities()
    },
    kernel = VectorKernel { batch, checkCurrent ->
        val rows = prepare(batch)
        val input = pack(rows)
        val output = ByteArray(HEADER + OUTPUT * rows.size)
        checkCurrent()
        val size = VelocityJni.execute(input, output)
        checkCurrent()
        when (size) {
            -3 -> null
            output.size -> unpack(rows, output) ?: throw NativeFailure(Status.INVALID_OUTPUT)
            -1 -> throw NativeFailure(Status.INCOMPATIBLE)
            -2 -> throw NativeFailure(Status.INVALID_INPUT)
            -4 -> throw kotlinx.coroutines.CancellationException("Native call cancelled")
            -5 -> throw NativeFailure(Status.MISSING)
            else -> throw NativeFailure(Status.FAILED)
        }
    },
)
