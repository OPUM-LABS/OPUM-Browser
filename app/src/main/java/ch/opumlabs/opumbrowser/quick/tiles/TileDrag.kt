package ch.opumlabs.opumbrowser.quick.tiles

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.positionChange

// Moving start-page tiles by hand (owner, 2026-12-03), like the favourites: a long press and a move picks the tile up
// and the others make room as it passes them; let go and the order is kept. A long press without a move still opens
// the tile's menu, a tap still does the tile's action.

/** The tile being moved and the order while it moves (kept in [HomeTiles] only when it is let go: [onOrder]). */
internal class TileDrag(private val onOrder: (List<HomeTile>) -> Unit) {
    /** The tile held, null when none. */
    var id by mutableStateOf<Int?>(null)
        private set

    /** The order shown while a tile is held. */
    var order by mutableStateOf<List<HomeTile>?>(null)
        private set

    /** Where each tile is laid out (in the root, without the moving tile's shift). */
    val bounds = mutableStateMapOf<Int, Rect>()

    private var origin = Offset.Zero
    private var delta by mutableStateOf(Offset.Zero)
    private var before: List<Int> = emptyList()

    fun start(tileId: Int, tiles: List<HomeTile>): Boolean {
        val self = bounds[tileId] ?: return false
        id = tileId
        order = tiles
        before = tiles.map { it.id }
        origin = self.topLeft
        delta = Offset.Zero
        return true
    }

    fun by(change: Offset) {
        val held = id ?: return
        delta += change
        val list = order ?: return
        val self = bounds[held] ?: return
        val cx = origin.x + delta.x + self.width / 2f
        val cy = origin.y + delta.y + self.height / 2f
        val over = list.firstOrNull { it.id != held && bounds[it.id]?.contains(Offset(cx, cy)) == true } ?: return
        val target = bounds[over.id] ?: return
        if (!passed(self, target, cx, cy)) return
        val from = list.indexOfFirst { it.id == held }
        val to = list.indexOfFirst { it.id == over.id }
        if (from < 0 || to < 0) return
        order = list.toMutableList().apply { add(to, removeAt(from)) }
    }

    /** The held tile's centre has passed [over]'s centre coming from its own place ([self]). */
    private fun passed(self: Rect, over: Rect, cx: Float, cy: Float): Boolean =
        if (over.top == self.top) {
            if (over.left > self.left) cx > over.center.x else cx < over.center.x
        } else {
            if (over.top > self.top) cy > over.center.y else cy < over.center.y
        }

    fun end() {
        val list = order
        id = null
        order = null
        delta = Offset.Zero
        if (list != null && list.map { it.id } != before) onOrder(list)
    }

    /** How far [tileId] is drawn from its place: the held tile follows the finger. */
    fun shift(tileId: Int): Offset {
        if (id != tileId) return Offset.Zero
        val self = bounds[tileId] ?: return Offset.Zero
        return origin + delta - self.topLeft
    }
}

/**
 * A tile's touch: a tap does [onTap] (unless a line inside the tile took it); a long press picks it up for [drag] once
 * the finger moves, or opens the menu ([onMenu]) when it is let go first; [onPicked] tells when the long press took
 * effect (true) and when the finger is gone (false). [enabled] false (the page is busy): nothing.
 */
internal suspend fun PointerInputScope.tileTouch(
    tileId: Int, drag: TileDrag, tiles: () -> List<HomeTile>, press: MutableInteractionSource, enabled: () -> Boolean,
    onPicked: (Boolean) -> Unit, onTap: () -> Unit, onMenu: () -> Unit,
) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val pressed = PressInteraction.Press(down.position)
        press.tryEmit(pressed)
        val long = awaitLongPressOrCancellation(down.id)
        if (long == null) {
            val up = currentEvent.changes.firstOrNull { it.id == down.id }
            if (up != null && !up.pressed && !up.isConsumed) {
                press.tryEmit(PressInteraction.Release(pressed))
                up.consume()
                if (enabled()) onTap()
            } else {
                press.tryEmit(PressInteraction.Cancel(pressed))
            }
            return@awaitEachGesture
        }
        press.tryEmit(PressInteraction.Release(pressed))
        if (!enabled()) return@awaitEachGesture
        // from here the tile has the finger: taken before the lines inside it see anything, so none of them opens
        var moved = Offset.Zero
        var dragging = false
        try {
            onPicked(true)
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == long.id } ?: break
                val step = change.positionChange()
                change.consume()
                if (!change.pressed) break
                moved += step
                if (!dragging && moved.getDistance() > viewConfiguration.touchSlop) {
                    dragging = drag.start(tileId, tiles())
                    if (dragging) drag.by(moved)
                } else if (dragging) {
                    drag.by(step)
                }
            }
            if (dragging) drag.end() else onMenu()
        } finally {
            onPicked(false)
        }
    }
}
