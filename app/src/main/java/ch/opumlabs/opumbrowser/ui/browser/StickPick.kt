package ch.opumlabs.opumbrowser.ui.browser

import android.os.SystemClock
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs

/** A card on the screen, in px from the top left of the cards' view; [index] is its place in the list. */
data class StickSlot(val key: Any, val index: Int, val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val x: Float get() = (left + right) / 2f
    val y: Float get() = (top + bottom) / 2f
}

/**
 * The tab the scroll stick has picked in the overview's grid, lists and group popup (owner, 2026-12-12): highlighted,
 * and opened by a tap on the stick. A push moves the pick through the cards; the view scrolls along so that it stays near
 * the middle, and at either end the pick goes on to the first or last card. A short nudge is one card.
 */
class StickPick(
    private val lane: Lane,
    private val scope: CoroutineScope,
    /** The card to start with (the current tab's), if there is one. */
    private val first: () -> Any?,
    /** The pick moved on while the stick is pushed. */
    private val onStep: () -> Unit,
) {
    /** The cards' view, top down and as on the screen, whichever end the tabs start at. */
    interface Lane {
        fun slots(): List<StickSlot>
        val height: Int
        val width: Int
        val count: Int
        /** Tabs stack upwards from the bottom edge. */
        val upwards: Boolean
        val scrolling: Boolean
        /** Scrolls down by [by] px (up when negative) and returns how far it went. */
        fun scroll(by: Float): Float
        suspend fun glide(by: Float)
        suspend fun glideTo(index: Int)
    }

    /** The picked card's key in its list. */
    var key: Any? by mutableStateOf(null)
        private set

    // the point the pick follows; < 0: not set yet
    private var x = -1f
    private var y = -1f
    private var pushing = false
    private var from: Any? = null
    private var wayX = 0
    private var wayY = 0
    private var lastStep = 0L
    private var settling: Job? = null

    fun scroll(dx: Int, dy: Int) {
        val slots = lane.slots()
        if (slots.isEmpty()) return
        if (!pushing) {
            pushing = true
            settling?.cancel()
            from = key
            wayX = 0
            wayY = 0
            val start = slots.firstOrNull { it.key == key }
            x = start?.x ?: (lane.width / 2f)
            y = start?.y ?: (lane.height / 2f)
        }
        wayX += dx
        wayY += dy
        x = (x + dx).coerceIn(0f, lane.width.toFloat())
        if (dy != 0) {
            val step = StickMath.steer(y, dy.toFloat(), lane.height.toFloat())
            val went = if (step.second != 0f) lane.scroll(step.second) else 0f
            // the view is at its end: the pick goes the rest of the way
            y = (step.first + step.second - went).coerceIn(0f, lane.height.toFloat())
        }
        pick(StickMath.nearest(lane.slots(), x, y))
    }

    private fun pick(slot: StickSlot?) {
        if (slot == null || slot.key == key) return
        key = slot.key
        val now = SystemClock.uptimeMillis()
        // a fast run through many tabs would be one long buzz
        if (now - lastStep > 70) onStep()
        lastStep = now
    }

    /** The push is over: a nudge too short to reach the next card still goes there; then the pick is shown whole. */
    fun settle() {
        if (!pushing) return
        pushing = false
        val nudge = key == from
        // a nudge is one card, however slanted: the stronger way counts
        if (abs(wayX) > abs(wayY)) wayY = 0 else wayX = 0
        settling = scope.launch {
            if (nudge) {
                val slots = lane.slots()
                val now = slots.firstOrNull { it.key == key }
                val next = now?.let { StickMath.neighbour(slots, it, wayX, wayY) }
                if (next != null) {
                    pick(next)
                } else if (now != null && wayY != 0) {
                    // the next row is not laid out yet
                    val row = slots.count { abs(it.top - now.top) < 1f }
                    val index = now.index + if ((wayY > 0) != lane.upwards) row else -row
                    if (index in 0 until lane.count) {
                        lane.glideTo(index)
                        pick(lane.slots().firstOrNull { it.index == index })
                    }
                }
            }
            val slot = lane.slots().firstOrNull { it.key == key } ?: return@launch
            val over = StickMath.overhang(slot.top, slot.bottom, lane.height.toFloat())
            if (over != 0f) lane.glide(over)
            lane.slots().firstOrNull { it.key == key }?.let { x = it.x; y = it.y }
        }
    }

    /** Keeps a pick among the cards showing: at first the current tab, later what is where the last one was. */
    suspend fun watch() {
        snapshotFlow { if (lane.scrolling) null else lane.slots().map { it.key } }.collect { keys ->
            if (keys.isNullOrEmpty() || pushing || settling?.isActive == true || key in keys) return@collect
            key = if (x < 0f) first().takeIf { it in keys } ?: keys.first() else StickMath.nearest(lane.slots(), x, y)?.key
        }
    }
}

/** The highlight of the card [key] while the stick has it picked. */
@Composable
fun Modifier.stickPicked(pick: StickPick?, key: Any): Modifier {
    if (pick == null) return this
    val shown by animateFloatAsState(if (pick.key == key) 1f else 0f, tween(120), label = "picked")
    val color = MaterialTheme.colorScheme.primary
    return drawWithContent {
        drawContent()
        if (shown > 0f) {
            val wide = 4.dp.toPx()
            val corner = CornerRadius(14.dp.toPx())
            drawRoundRect(color.copy(alpha = 0.16f * shown), cornerRadius = corner)
            drawRoundRect(
                color.copy(alpha = shown), Offset(wide / 2, wide / 2), Size(size.width - wide, size.height - wide),
                CornerRadius(corner.x - wide / 2), style = Stroke(wide),
            )
        }
    }
}

class GridLane(private val state: LazyGridState, override val upwards: Boolean) : StickPick.Lane {
    override val height get() = state.layoutInfo.viewportSize.height
    override val width get() = state.layoutInfo.viewportSize.width
    override val count get() = state.layoutInfo.totalItemsCount
    override val scrolling get() = state.isScrollInProgress
    override fun slots(): List<StickSlot> {
        val info = state.layoutInfo
        return info.visibleItemsInfo.map {
            val along = it.offset.y - info.viewportStartOffset
            val top = if (upwards) info.viewportSize.height - along - it.size.height else along
            StickSlot(it.key, it.index, it.offset.x.toFloat(), top.toFloat(), (it.offset.x + it.size.width).toFloat(), (top + it.size.height).toFloat())
        }
    }
    override fun scroll(by: Float) = if (upwards) -state.dispatchRawDelta(-by) else state.dispatchRawDelta(by)
    override suspend fun glide(by: Float) { state.animateScrollBy(if (upwards) -by else by) }
    override suspend fun glideTo(index: Int) = state.animateScrollToItem(index)
}

class ListLane(private val state: LazyListState, override val upwards: Boolean) : StickPick.Lane {
    override val height get() = state.layoutInfo.viewportSize.height
    override val width get() = state.layoutInfo.viewportSize.width
    override val count get() = state.layoutInfo.totalItemsCount
    override val scrolling get() = state.isScrollInProgress
    override fun slots(): List<StickSlot> {
        val info = state.layoutInfo
        return info.visibleItemsInfo.map {
            val along = it.offset - info.viewportStartOffset
            val top = if (upwards) info.viewportSize.height - along - it.size else along
            StickSlot(it.key, it.index, 0f, top.toFloat(), info.viewportSize.width.toFloat(), (top + it.size).toFloat())
        }
    }
    override fun scroll(by: Float) = if (upwards) -state.dispatchRawDelta(-by) else state.dispatchRawDelta(by)
    override suspend fun glide(by: Float) { state.animateScrollBy(if (upwards) -by else by) }
    override suspend fun glideTo(index: Int) = state.animateScrollToItem(index)
}
