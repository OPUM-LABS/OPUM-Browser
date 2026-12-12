package ch.opumlabs.opumbrowser.ui.browser

import android.graphics.Rect
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import ch.opumlabs.opumbrowser.main.ScreenUtil
import ch.opumlabs.opumbrowser.pref.store.FloatSettings

/**
 * [stick] over a whole window drawn in Compose (the tab overview, SSH), at the place it has on a page (between the
 * browser's bars), but inside [area] (window pixels) once that is known.
 */
@Composable
fun StickLayer(stick: StickView, area: () -> IntRect) {
    val place = remember(stick) { mutableIntStateOf(0).also { tick -> stick.onMoved = { tick.intValue++ } } }
    val size = FloatSettings.stickSize.flow.collectAsState()
    val density = LocalDensity.current
    val bars = WindowInsets.safeDrawing
    val direction = LocalLayoutDirection.current
    // a layout around it, not a modifier on it: the view is then no bigger than the stick for touches and TalkBack
    Layout(content = { AndroidView(factory = { stick }) }) { measurables, constraints ->
        place.intValue
        size.value
        val side = stick.side
        val placeable = measurables.first().measure(Constraints.fixed(side, side))
        val gap = 4.dp.roundToPx()
        val inside = area()
        stick.keep = if (inside.width <= side || inside.height <= side) null
            else Rect(inside.left + gap, inside.top + gap, inside.right - gap, inside.bottom - gap)
        val (x, y) = stick.placeIn(
            bars.getLeft(density, direction) + gap, bars.getTop(density) + ScreenUtil.topBarHeight() + gap,
            constraints.maxWidth - bars.getRight(density, direction) - gap, constraints.maxHeight - ScreenUtil.bottomInsetTotal() - gap,
        )
        layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(x, y) }
    }
}
