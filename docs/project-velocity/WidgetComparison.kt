// Host-only replay of the two widget invalidation predicates. Run with Kotlin 2.4 on JDK 17.
import java.lang.management.ManagementFactory
import kotlin.system.measureNanoTime

private data class Row(val id: Long)

fun main() {
    val bean = ManagementFactory.getThreadMXBean() as com.sun.management.ThreadMXBean
    val thread = Thread.currentThread().id
    for (size in listOf(20, 500)) {
        val rows = List(size) { Row(it + 200L) }
        val inputs = listOf(rows, rows.reversed(), rows + rows.first(), rows.drop(1), rows, emptyList())
        fun replay(project: Boolean): Int {
            var previous = emptyList<Row>()
            var ids = emptySet<Long>()
            var changes = 0
            for ((i, next) in inputs.withIndex()) {
                val changed = if (project) {
                    val current = next.mapTo(HashSet()) { it.id }
                    (current != ids).also { ids = current }
                } else {
                    (previous.map { it.id }.toSet() != next.map { it.id }.toSet()).also { previous = next }
                }
                if (changed) changes += 1 shl i
            }
            return changes
        }
        repeat(1200) { check(replay(it % 2 == 0) == 57) }
        repeat(100) { i ->
            val projected = i % 4 in 1..2
            val start = bean.getThreadAllocatedBytes(thread)
            val ns = measureNanoTime { repeat(20) { check(replay(projected) == 57) } }
            val bytes = bean.getThreadAllocatedBytes(thread) - start
            println("$size $projected ${ns / 20} ${bytes / 20}")
        }
    }
}
