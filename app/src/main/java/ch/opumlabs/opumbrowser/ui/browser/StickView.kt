package ch.opumlabs.opumbrowser.ui.browser

import android.content.Context
import android.graphics.Rect
import android.os.Bundle
import android.view.Choreographer
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewTreeObserver
import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.pref.ButtonTint
import ch.opumlabs.opumbrowser.pref.store.FloatSettings
import ch.opumlabs.opumbrowser.ui.components.Haptics
import ch.opumlabs.opumbrowser.ui.state.AppState
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sign

/**
 * The scroll stick (owner's idea, 2026-12-12): a floating button that works like a small joystick. Pushing its knob
 * scrolls what [target] shows, faster the further it is pushed, until the finger lifts; holding it still first moves the
 * stick; a tap is [Target.tap]. Where the target zooms, a quick tap and then a push zooms (up: larger) and two taps go
 * back to the normal size. One view for the page ([ch.opumlabs.opumbrowser.web.PageStick]) and the tab overview (its
 * own window), with one stored place ([FloatSettings.stickX] / [FloatSettings.stickY], 0–1 of the free way), so it sits at
 * the same spot in both. Whoever hosts it places it with [placeIn], again whenever [onMoved] runs.
 */
@android.annotation.SuppressLint("ViewConstructor")
class StickView(context: Context, private val target: Target) : ComposeOverlay(context) {
    interface Target {
        /** Scrolls by so many px; + = down / right, as the page's scroll position counts. */
        fun scroll(dx: Int, dy: Int)
        /** The finger lifted after a push. */
        fun settle() {}
        fun tap()
        /** A tap and then a push zooms; a tap alone then waits for a moment whether a second one follows. */
        fun zooms(): Boolean = false
        /** Makes what it shows larger (above 1) or smaller. */
        fun zoom(factor: Float) {}
        /** Back to the normal size. */
        fun zoomBack() {}
        /** The ways a push may go now. */
        fun ways(): Ways = Ways.UP_DOWN
        /** Whether the stick may show now; asked before each frame. */
        fun wanted(): Boolean = true
        /** One screenful, for TalkBack's scroll actions. */
        fun page(): Int = resourcesHeight() * 3 / 4
        private fun resourcesHeight(): Int = android.content.res.Resources.getSystem().displayMetrics.heightPixels
    }

    enum class Ways {
        UP_DOWN,
        /** Up and down or sideways, one at a time (cards in a row). */
        STRAIGHT,
        /** Every direction (owner, 2026-12-12). */
        ALL,
    }

    /** A finger is on the stick (the browser keeps its page gestures away then). */
    var touching = false

    /** The stick was moved: place it again. */
    var onMoved: () -> Unit = {}

    private val dp = resources.displayMetrics.density
    private val slop = 8f * dp
    /** The way to a full push; longer on a large stick. */
    private val reach: Float get() = StickMath.REACH * dp * (side / (BASE_DP * dp)).coerceAtLeast(1f)

    val side: Int get() = (sideDp(FloatSettings.stickSize.value) * dp).roundToInt()

    /** A finger is down, for the stick itself ([touching] may be cleared by the browser). */
    private var down = false
    private var downX = 0f
    private var downY = 0f
    private var lastX = 0f
    private var lastY = 0f
    private var pushX = 0f
    private var pushY = 0f
    private var wasSideways: Boolean? = null
    private var lastFrame = 0L
    private var restX = 0f
    private var restY = 0f

    // where it may go, from the last [placeIn]
    private var left = 0
    private var top = 0
    private var right = 0
    private var bottom = 0

    private var pushing by mutableStateOf(false)
    private var moving by mutableStateOf(false)
    private var held by mutableStateOf(false)
    /** The finger came down right after a tap: this push zooms. */
    private var zooming by mutableStateOf(false)
    /** The arrows to the sides show: what is under the stick goes that way too. */
    private var sides by mutableStateOf(false)
    private var knobX by mutableFloatStateOf(0f)
    private var knobY by mutableFloatStateOf(0f)
    /** Bumped when a setting it is drawn from may have changed. */
    private var look by mutableIntStateOf(0)

    private val exclusion = Rect()

    private val hold = Runnable {
        if (!down || pushing) return@Runnable
        moving = true
        Haptics.longPress(this)
    }

    /** When the last tap was lifted, 0 = none to follow up on. */
    private var tappedAt = 0L
    private val tap = Runnable { tappedAt = 0L; performClick() }

    private val frames = object : Choreographer.FrameCallback {
        override fun doFrame(now: Long) {
            if (!pushing) return
            // the first frame has no length yet; a stalled one must not jump the page
            val seconds = if (lastFrame == 0L) 0f else ((now - lastFrame) / 1e9f).coerceIn(0f, 0.05f)
            lastFrame = now
            step(seconds)
            Choreographer.getInstance().postFrameCallback(this)
        }
    }

    private val shownCheck = ViewTreeObserver.OnPreDrawListener {
        val now = if (target.wanted()) View.VISIBLE else View.GONE
        if (visibility != now) {
            if (now != View.VISIBLE) letGo()
            visibility = now
        }
        true
    }
    private var watched: ViewTreeObserver? = null

    init {
        contentDescription = context.getString(R.string.scroll_stick)
        isClickable = true
        focusable = NOT_FOCUSABLE
        setPage({ AppState.darkUi }) { Face() }
        // TalkBack reads the stick as one button, not the drawing inside it
        getChildAt(0).importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
    }

    /** Settings may have changed: colours and size. */
    fun refresh() {
        look++
        onMoved()
    }

    /** The stick's top left corner in an area whose free part is [left], [top], [right], [bottom]. */
    fun placeIn(left: Int, top: Int, right: Int, bottom: Int): Pair<Int, Int> {
        this.left = left; this.top = top; this.right = right; this.bottom = bottom
        val s = side
        return StickMath.place(kept(FloatSettings.stickX.value, true), left, right, s) to StickMath.place(kept(FloatSettings.stickY.value, false), top, bottom, s)
    }

    /** A smaller area the stick has to stay in (the overview's cards), in the same pixels as [placeIn]; null: all of it. */
    var keep: Rect? = null

    private fun kept(part: Float, across: Boolean): Float {
        val area = keep ?: return part
        return if (across) StickMath.kept(part, left, right, area.left, area.right, side) else StickMath.kept(part, top, bottom, area.top, area.bottom, side)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        watched = viewTreeObserver.also { it.addOnPreDrawListener(shownCheck) }
    }

    override fun onDetachedFromWindow() {
        watched?.takeIf { it.isAlive }?.removeOnPreDrawListener(shownCheck)
        if (viewTreeObserver.isAlive) viewTreeObserver.removeOnPreDrawListener(shownCheck)
        watched = null
        letGo()
        super.onDetachedFromWindow()
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(changed, l, t, r, b)
        // at the screen's edge the system's back gesture would take the push
        exclusion.set(0, 0, r - l, b - t)
        systemGestureExclusionRects = listOf(exclusion)
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean = true

    override fun onTouchEvent(event: MotionEvent): Boolean {
        // screen coordinates: the stick moves under the finger
        val x = event.rawX
        val y = event.rawY
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                touching = true
                down = true
                held = true
                sides = target.ways() != Ways.UP_DOWN
                downX = x; downY = y; lastX = x; lastY = y
                zooming = tappedAt != 0L && event.eventTime - tappedAt < SECOND_TAP_MS && target.zooms()
                tappedAt = 0L
                removeCallbacks(tap)
                if (zooming) Haptics.tick(this) else postDelayed(hold, ViewConfiguration.getLongPressTimeout().toLong())
            }
            MotionEvent.ACTION_MOVE -> {
                if (!down) return true
                if (moving) {
                    move(x - lastX, y - lastY)
                } else {
                    pushX = x - downX
                    pushY = y - downY
                    val far = hypot(pushX, pushY)
                    if (!pushing && far > slop) startPush()
                    if (pushing) {
                        val out = min(far / (slop + reach), 1f) / far.coerceAtLeast(1f)
                        knobX = pushX * out
                        knobY = pushY * out
                    }
                }
                lastX = x; lastY = y
            }
            MotionEvent.ACTION_UP -> {
                val tapped = down && !pushing && !moving
                val second = zooming
                val short = event.eventTime - event.downTime < ViewConfiguration.getLongPressTimeout()
                letGo()
                when {
                    !tapped -> Unit
                    second -> if (short) target.zoomBack()
                    target.zooms() -> { tappedAt = event.eventTime; postDelayed(tap, SECOND_TAP_MS) }
                    else -> performClick()
                }
            }
            MotionEvent.ACTION_CANCEL -> letGo()
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        target.tap()
        return true
    }

    private fun startPush() {
        removeCallbacks(hold)
        pushing = true
        wasSideways = null
        lastFrame = 0L
        restX = 0f; restY = 0f
        Choreographer.getInstance().postFrameCallback(frames)
    }

    /** Scrolls for a frame of [seconds]. */
    private fun step(seconds: Float) {
        if (zooming) {
            val factor = StickMath.zoom(StickMath.strength(pushY, slop, reach), pushY, seconds)
            if (factor != 1f) target.zoom(factor)
            return
        }
        val ways = target.ways()
        fun way(push: Float) = StickMath.speed(StickMath.strength(push, slop, reach), FloatSettings.stickSpeed.value) * dp * seconds
        // whole pixels now, the rest with the next frame: a slow push stays even
        if (ways == Ways.ALL) {
            val (x, y) = StickMath.direction(pushX, pushY)
            val way = way(hypot(pushX, pushY))
            restX = if (x == 0f) 0f else restX + x * way
            restY = if (y == 0f) 0f else restY + y * way
        } else {
            val sideways = StickMath.sideways(pushX, pushY, wasSideways, ways == Ways.STRAIGHT)
            wasSideways = sideways
            if (sideways) { restX += way(pushX) * pushX.sign; restY = 0f } else { restY += way(pushY) * pushY.sign; restX = 0f }
        }
        val dx = restX.toInt()
        val dy = restY.toInt()
        if (dx == 0 && dy == 0) return
        restX -= dx
        restY -= dy
        target.scroll(dx, dy)
    }

    private fun move(dx: Float, dy: Float) {
        val s = side
        FloatSettings.editLocal {
            set(FloatSettings.stickX, StickMath.moved(kept(FloatSettings.stickX.value, true), dx, left, right, s))
            set(FloatSettings.stickY, StickMath.moved(kept(FloatSettings.stickY.value, false), dy, top, bottom, s))
        }
        onMoved()
    }

    /** The finger is gone (lifted, or the stick went away under it). */
    private fun letGo() {
        removeCallbacks(hold)
        removeCallbacks(tap)
        tappedAt = 0L
        val pushed = pushing
        val moved = moving
        val zoomed = zooming
        touching = false
        down = false
        pushing = false
        moving = false
        held = false
        zooming = false
        knobX = 0f
        knobY = 0f
        Choreographer.getInstance().removeFrameCallback(frames)
        if (pushed && !zoomed) target.settle()
        if (moved) FloatSettings.edit(context) {
            set(FloatSettings.stickX, FloatSettings.stickX.value)
            set(FloatSettings.stickY, FloatSettings.stickY.value)
        }
    }

    override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
        super.onInitializeAccessibilityNodeInfo(info)
        info.className = "android.widget.Button"
        info.addAction(AccessibilityNodeInfo.AccessibilityAction(R.id.stick_scroll_up, context.getString(R.string.scroll_up)))
        info.addAction(AccessibilityNodeInfo.AccessibilityAction(R.id.stick_scroll_down, context.getString(R.string.scroll_down)))
        if (target.zooms()) {
            info.addAction(AccessibilityNodeInfo.AccessibilityAction(R.id.stick_zoom_in, context.getString(R.string.stick_zoom_in)))
            info.addAction(AccessibilityNodeInfo.AccessibilityAction(R.id.stick_zoom_out, context.getString(R.string.stick_zoom_out)))
        }
    }

    override fun performAccessibilityAction(action: Int, arguments: Bundle?): Boolean {
        if (action == R.id.stick_zoom_in) { target.zoom(1.25f); return true }
        if (action == R.id.stick_zoom_out) { target.zoom(0.8f); return true }
        val way = when (action) { R.id.stick_scroll_up -> -1; R.id.stick_scroll_down -> 1; else -> return super.performAccessibilityAction(action, arguments) }
        target.scroll(0, way * target.page())
        target.settle()
        return true
    }

    @androidx.compose.runtime.Composable
    private fun Face() {
        @Suppress("UNUSED_VARIABLE") val now = look
        val x by animateFloatAsState(knobX, if (pushing) snap() else spring(0.45f, 700f), label = "knobX")
        val y by animateFloatAsState(knobY, if (pushing) snap() else spring(0.45f, 700f), label = "knobY")
        // quiet while nobody uses it
        val shown by animateFloatAsState(if (held) 1f else 0.55f, tween(if (held) 80 else 400), label = "shown")
        val size by animateFloatAsState(if (moving) 1.0f else 0.9f, spring(0.5f, 600f), label = "size")
        val accent = Color(ButtonTint.accent or (0xFF shl 24))
        val ring = ButtonTint.ringFor(ButtonTint.accent, false)
        Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = shown; scaleX = size; scaleY = size }) {
            stick(Offset(x, y), accent, ring, zooming, pushing, sides)
        }
    }

    companion object {
        /** How soon a second tap (or a push) has to follow a tap. */
        private const val SECOND_TAP_MS = 280L

        /** The stick's side at 100 %. */
        private const val BASE_DP = 70f

        /** The stick's side in dp at a size setting of [percent]. */
        fun sideDp(percent: Int): Float = BASE_DP * percent.coerceIn(FloatSettings.STICK_SIZE_MIN, FloatSettings.STICK_SIZE_MAX) / 100f
    }
}

/** The stick as it stands on the page, [percent] large, for its settings page. */
@androidx.compose.runtime.Composable
fun StickPicture(percent: Int, modifier: Modifier = Modifier) {
    val accent = Color(ButtonTint.accent or (0xFF shl 24))
    val ring = ButtonTint.ringFor(ButtonTint.accent, false)
    // 0.9: as small as the stick is drawn while it is not being moved
    Canvas(modifier.size(StickView.sideDp(percent).dp).graphicsLayer { scaleX = 0.9f; scaleY = 0.9f }) {
        stick(Offset.Zero, accent, ring, zooming = false, pushing = false, sides = true)
    }
}

/** Draws the stick, its knob at [knobAt] (-1 to 1 both ways). */
private fun DrawScope.stick(knobAt: Offset, accent: Color, ring: Int, zooming: Boolean, pushing: Boolean, sides: Boolean) {
    val r = size.minDimension / 2f - 1.5f * density
    drawCircle(accent.copy(alpha = 0.34f), r)
    drawCircle(Color.White.copy(alpha = 0.5f), r, style = Stroke(1.25f * density))
    drawCircle(accent.copy(alpha = 0.7f), r - 1.25f * density, style = Stroke(1.25f * density))
    val knob = r * 0.52f
    val at = center + knobAt * (r - knob)
    marks(r, at - center, accent, zooming, sides)
    drawCircle(accent, knob, at)
    if (ring != 0) drawCircle(Color(ring), knob, at, style = Stroke(1f * density))
    // the grip
    val grip = Color.White.copy(alpha = 0.85f)
    if (zooming && pushing) {
        // the knob covers the sign it is pushed onto, so it carries it
        val arm = knob * 0.4f
        drawLine(grip, at - Offset(arm, 0f), at + Offset(arm, 0f), 2f * density, StrokeCap.Round)
        if (knobAt.y < 0f) drawLine(grip, at - Offset(0f, arm), at + Offset(0f, arm), 2f * density, StrokeCap.Round)
    } else {
        drawCircle(grip, knob * 0.2f, at)
    }
}

/** Small arrows at the edge, up and down and with [sides] left and right (while zooming a plus and a minus), the pushed ones brighter. */
private fun DrawScope.marks(r: Float, push: Offset, accent: Color, zooming: Boolean, sides: Boolean) {
    val w = r * 0.13f
    for (way in WAYS) {
        if (way.x != 0f && (zooming || !sides)) continue
        // how far the knob is pushed this way; a slanted push lights two
        val lit = push.x * way.x + push.y * way.y > maxOf(r * 0.05f, push.getDistance() * 0.35f)
        val tip = center + way * (r * 0.86f)
        val side = Offset(way.y, way.x) * w
        // a light rim around the theme colour: seen on light and dark pages
        for ((color, wide) in listOf(Color.White.copy(alpha = if (lit) 1f else 0.6f) to 3.4f, accent.copy(alpha = if (lit) 1f else 0.85f) to 1.6f)) {
            if (zooming) {
                // plus above, minus below, a little further in than the arrows' tips
                val middle = tip - way * (w * 0.5f)
                drawLine(color, middle - Offset(w, 0f), middle + Offset(w, 0f), wide * density, StrokeCap.Round)
                if (way.y < 0f) drawLine(color, middle - Offset(0f, w), middle + Offset(0f, w), wide * density, StrokeCap.Round)
                continue
            }
            drawLine(color, tip, tip - way * w + side, wide * density, StrokeCap.Round)
            drawLine(color, tip, tip - way * w - side, wide * density, StrokeCap.Round)
        }
    }
}

private val WAYS = listOf(Offset(0f, -1f), Offset(0f, 1f), Offset(-1f, 0f), Offset(1f, 0f))
