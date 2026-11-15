package tachiyomi.presentation.core.components

import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.LazyListState
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class WheelPickerEmptyTest {
    @Test fun `unmeasured or empty picker produces no selection`() {
        val layout = mockk<LazyListLayoutInfo>()
        every { layout.visibleItemsInfo } returns emptyList()
        val state = mockk<LazyListState>()
        every { state.layoutInfo } returns layout
        assertNull(calculateSnappedItemIndex(state))
    }
}
