package eu.kanade.tachiyomi.velocity

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import tachiyomi.domain.contentsense.model.ContentFeatureObservation
import tachiyomi.domain.contentsense.service.SemanticFeatureExtractor

internal typealias Observations = List<List<ContentFeatureObservation>>
internal typealias Vectors = List<Map<String, Float>>

internal fun interface VectorKernel {
    fun normalize(batch: Observations): Vectors?
}

internal val reference = VectorKernel { batch -> batch.map(SemanticFeatureExtractor()::buildSparseVector) }

internal enum class Status { DISABLED, MISSING, INCOMPATIBLE, FAILED, BUSY, REJECTED, MATCH, MISMATCH }

internal class NativeSession(
    private val load: () -> Long,
    private val kernel: VectorKernel,
) {
    private val initial by lazy {
        try {
            if (load() == 0x0101_0001_0001_0001L) Status.MATCH else Status.INCOMPATIBLE
        } catch (_: UnsatisfiedLinkError) {
            Status.MISSING
        } catch (_: SecurityException) {
            Status.FAILED
        }
    }
    private var disabled: Status? = null

    fun compare(batch: Observations, expected: Vectors): Status {
        disabled?.let { return it }
        if (initial != Status.MATCH) return initial
        val actual = try {
            kernel.normalize(batch)
        } catch (_: UnsatisfiedLinkError) {
            disabled = Status.MISSING
            return Status.MISSING
        } ?: return Status.REJECTED
        if (actual.size != expected.size || actual.indices.any { actual[it].entries.toList() != expected[it].entries.toList() }) {
            disabled = Status.MISMATCH
            return Status.MISMATCH
        }
        return Status.MATCH
    }
}

private val active = Mutex()

// Synthetic differential runs only. The owner checks its captured slot, generation,
// request and privacy epochs again at publication. This function publishes nothing.
internal suspend fun compareVectors(
    batch: Observations,
    session: NativeSession? = null,
    current: () -> Boolean,
): Pair<Vectors, Status> = withContext(Dispatchers.Default) {
    val job = currentCoroutineContext()
    fun checkCurrent() {
        job.ensureActive()
        if (!current()) throw CancellationException("Obsolete batch")
    }
    checkCurrent()
    val expected = checkNotNull(reference.normalize(batch))
    checkCurrent()
    val status = when {
        session == null || batch.size > 5000 || batch.any { it.size > 24 } -> Status.DISABLED
        !active.tryLock() -> Status.BUSY
        else -> try {
            session.compare(batch, expected)
        } finally {
            active.unlock()
        }
    }
    checkCurrent()
    expected to status
}
