package mihon.core.designsystem.utils

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Dp.Companion.Unspecified
import androidx.compose.ui.unit.dp

@Composable
@ReadOnlyComposable
fun isMediumWidthWindow(): Boolean {
    val configuration = LocalConfiguration.current
    return configuration.screenWidthDp > MediumWidthWindowSize.value
}

@Composable
@ReadOnlyComposable
fun isExpandedWidthWindow(): Boolean {
    val configuration = LocalConfiguration.current
    return configuration.screenWidthDp > ExpandedWidthWindowSize.value
}

val MediumWidthWindowSize = 600.dp
val ExpandedWidthWindowSize = 840.dp

/** Recommended content width for expanded windows; compact windows use available width. */
@Composable
@ReadOnlyComposable
fun recommendedContentMaxWidth(): Dp {
    val width = LocalConfiguration.current.screenWidthDp.dp
    return when {
        width > ExpandedWidthWindowSize -> 1200.dp
        width > MediumWidthWindowSize -> 960.dp
        else -> Unspecified
    }
}
