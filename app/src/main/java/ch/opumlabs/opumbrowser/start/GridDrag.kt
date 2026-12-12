package ch.opumlabs.opumbrowser.start

import android.animation.ValueAnimator
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.StartOffsetType
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.grid.LazyGridItemInfo
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.delay

/**
 * A favourite's cell: follows the finger while dragged, grows while another one is held over it, and wiggles while the
 * favourites are edited ([editing]; owner, 2026-12-12), so it is plain to see that they can be moved now.
 */
@Composable
internal fun Cell(key: String, drag: GridDrag, editing: Boolean, content: @Composable (MutableInteractionSource) -> Unit) {
    val press = remember { MutableInteractionSource() }
    val dragged = drag.key == key
    // the held one is lifted and still, so it is easy to place
    val size by animateFloatAsState(if (drag.hoverKey == key) 1.2f else if (dragged) 1.1f else 1f, label = "size")
    val wiggle = if (editing && !dragged && ValueAnimator.areAnimatorsEnabled()) rememberWiggle(key) else null
    Box(
        Modifier.zIndex(if (dragged) 1f else 0f).graphicsLayer {
            if (dragged) {
                drag.selfInfo()?.let { self ->
                    translationX = drag.start.x + drag.delta.x - self.offset.x
                    translationY = drag.start.y + drag.delta.y - self.offset.y
                }
            } else {
                translationX = 0f
                translationY = 0f
            }
            scaleX = size
            scaleY = size
            rotationZ = wiggle?.value ?: 0f
        },
    ) { content(press) }
}

/** The angle of a wiggling cell in degrees; each [key] has its own pace and start, so they don't swing in step. */
@Composable
private fun rememberWiggle(key: String): State<Float> {
    val seed = remember(key) { (key.hashCode() and 0x7fffffff) % 100 }
    val half = WIGGLE_MS + seed % 5 * 8
    return rememberInfiniteTransition(label = "wiggle").animateFloat(
        -WIGGLE_DEGREES, WIGGLE_DEGREES,
        infiniteRepeatable(tween(half, easing = FastOutSlowInEasing), RepeatMode.Reverse, StartOffset(half * 2 * seed / 100, StartOffsetType.FastForward)),
        label = "wiggle",
    )
}

private const val WIGGLE_MS = 130
private const val WIGGLE_DEGREES = 1.6f

/**
 * A tap clicks; a long press starts editing with the favourite selected and the same finger then drags it ([drag]
 * null: the long press does nothing). A scroll of the grid cancels both.
 */
internal suspend fun PointerInputScope.tileGestures(press: MutableInteractionSource, drag: GridDrag?, key: String?, onTap: () -> Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val pressed = PressInteraction.Press(down.position)
        press.tryEmit(pressed)
        val long = awaitLongPressOrCancellation(down.id)
        if (long == null) {
            val up = currentEvent.changes.firstOrNull { it.id == down.id }
            // the lift may already be consumed by a parent that swallows taps (the folder pop-up's panel): the long
            // press wait reads it after everyone else, so it counts anyway; a scroll ended the wait while still down
            if (up != null && !up.pressed) {
                press.tryEmit(PressInteraction.Release(pressed))
                onTap()
            } else {
                press.tryEmit(PressInteraction.Cancel(pressed))
            }
            return@awaitEachGesture
        }
        press.tryEmit(PressInteraction.Release(pressed))
        if (drag == null || key == null) return@awaitEachGesture
        if (!drag.start(key)) return@awaitEachGesture
        try {
            drag(long.id) { change ->
                drag.by(change.positionChange())
                change.consume()
            }
        } finally {
            drag.end()
        }
    }
}

/**
 * Dragging a favourite in a grid of [items]: it moves past the others ([move]), or is dropped on one ([merge], null:
 * no drops) or outside the grid ([outside], null: not possible).
 */
internal class GridDrag(
    private val state: LazyGridState,
    private val items: () -> List<Favourite>,
    private val canStart: () -> Boolean,
    private val started: (String) -> Unit,
    private val move: (Int, Int) -> Boolean,
    private val merge: ((Int, Int) -> Unit)?,
    private val ended: () -> Unit,
    private val outside: ((String) -> Unit)? = null,
) {
    var key by mutableStateOf<String?>(null)
        private set
    var hoverKey by mutableStateOf<String?>(null)
        private set
    var start = Offset.Zero
        private set
    var delta by mutableStateOf(Offset.Zero)
        private set

    fun selfInfo(): LazyGridItemInfo? = state.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key }

    /** The dragged favourite is outside the grid (released there it leaves it). */
    var out by mutableStateOf(false)
        private set

    private fun indexOf(path: Any?): Int = items().indexOfFirst { it.path == path }

    /** The dragged favourite. */
    fun dragged(): Favourite? = key?.let { k -> items().firstOrNull { it.path == k } }

    /** A long press on [path]: editing starts with it selected and it follows the finger. */
    fun start(path: String): Boolean {
        if (!canStart()) return false
        started(path)
        out = false
        val info = state.layoutInfo.visibleItemsInfo.firstOrNull { it.key == path } ?: return false
        key = path
        start = Offset(info.offset.x.toFloat(), info.offset.y.toFloat())
        delta = Offset.Zero
        hoverKey = null
        return true
    }

    fun by(change: Offset) {
        val dragged = key ?: return
        delta += change
        val items = state.layoutInfo.visibleItemsInfo
        val self = items.firstOrNull { it.key == dragged } ?: return
        val cx = start.x + delta.x + self.size.width / 2f
        val cy = start.y + delta.y + self.size.height / 2f
        if (outside != null) {
            val info = state.layoutInfo
            out = cx < 0 || cx > info.viewportSize.width || cy < info.viewportStartOffset || cy > info.viewportEndOffset
            if (out) {
                hoverKey = null
                return
            }
        }
        val over = items.firstOrNull {
            it.key != dragged && indexOf(it.key) >= 0 && cx > it.offset.x && cx < it.offset.x + it.size.width &&
                cy > it.offset.y && cy < it.offset.y + it.size.height
        }
        if (over == null) {
            hoverKey = null
            return
        }
        if (passed(self, over, cx, cy) && move(indexOf(dragged), indexOf(over.key))) {
            hoverKey = null
            return
        }
        // held over another favourite: dropping it there makes a folder
        hoverKey = if (merge != null) over.key as? String else null
    }

    /** The centre has passed [over]'s centre coming from [self]'s slot. */
    private fun passed(self: LazyGridItemInfo, over: LazyGridItemInfo, cx: Float, cy: Float): Boolean {
        val ox = over.offset.x + over.size.width / 2f
        val oy = over.offset.y + over.size.height / 2f
        return if (over.offset.y == self.offset.y) {
            if (over.offset.x > self.offset.x) cx > ox else cx < ox
        } else {
            if (over.offset.y > self.offset.y) cy > oy else cy < oy
        }
    }

    fun end() {
        val dragged = key ?: return
        val target = hoverKey
        val wasOut = out
        key = null
        hoverKey = null
        out = false
        val drop = merge
        when {
            wasOut && outside != null -> outside.invoke(dragged)
            target != null && target != dragged && drop != null -> drop(indexOf(dragged), indexOf(target))
            else -> ended()
        }
    }

    /** Scrolls while a favourite is held near the top or bottom. */
    @Composable
    fun AutoScroll() {
        val density = LocalDensity.current
        LaunchedEffect(key) {
            if (key == null) return@LaunchedEffect
            val edge = with(density) { 56.dp.toPx() }
            val step = with(density) { 10.dp.toPx() }
            while (true) {
                delay(16)
                val info = state.layoutInfo
                val self = info.visibleItemsInfo.firstOrNull { it.key == key } ?: continue
                val top = start.y + delta.y
                val move = when {
                    top < info.viewportStartOffset + edge -> -step
                    top + self.size.height > info.viewportEndOffset - edge -> step
                    else -> 0f
                }
                // the favourite stays under the finger; the content moves below it
                if (move != 0f && state.scrollBy(move) != 0f) by(Offset.Zero)
            }
        }
    }
}
