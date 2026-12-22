package mihon.core.archive

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import java.io.IOException

class ArchiveMemoryTest {
    @Test fun `reader close defers unmap until every stream closes`() {
        var frees = 0
        val memory = ArchiveMemory { frees++ }
        val first = memory.acquire()
        val second = memory.acquire()
        memory.close()
        memory.close()
        assertEquals(0, frees)
        assertThrows(IOException::class.java) { memory.acquire() }
        first.close()
        first.close()
        assertEquals(0, frees)
        second.close()
        second.close()
        memory.close()
        assertEquals(1, frees)
    }

    @Test fun `unopened reader frees mapping once and rejects new streams`() {
        var frees = 0
        val memory = ArchiveMemory { frees++ }
        memory.close()
        memory.close()
        assertEquals(1, frees)
        assertThrows(IOException::class.java) { memory.acquire() }
    }
}
