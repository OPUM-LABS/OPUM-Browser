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
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.pref.ButtonTint
import ch.opumlabs.opumbrowser.pref.store.FloatSettings
import ch.opumlabs.opumbrowser.ui.components.Haptics
import ch.opumlabs.opumbrowser.ui.state.AppState
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The scroll stick (owner's idea, 2026-12-12): a floating button that works like a small joystick. Pushing its knob
 * scrolls what [target] shows, faster the further it is pushed, until the finger lifts; holding it still first moves the
 * stick; a tap is [Target.tap]. One view for the page ([ch.opumlabs.opumbrowser.web.PageStick]) and the tab overview (its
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
        /** A push to the side scrolls too (else only up and down count). */
        fun sideways(): Boolean = false
        /** Whether the stick may show now; asked before each frame. */
        fun wanted(): Boolean = true
        /** One screenful, for TalkBack's scroll actions. */
        fun page(): Int = resourcesHeight() * 3 / 4
        private fun resourcesHeight(): Int = android.content.res.Resources.getSystem().displayMetrics.heightPixels
    }

    /** A finger is on the stick (the browser keeps its page gestures away then). */
    var touching = false

    /** The stick was moved: place it again. */
    var onMoved: () -> Unit = {}

    private val dp = resources.displayMetrics.density
    private val slop = 8f * dp
    private val reach = 46f * dp

    val side: Int get() = sidePx(context)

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
                downX = x; downY = y; lastX = x; lastY = y
                postDelayed(hold, ViewConfiguration.getLongPressTimeout().toLong())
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
                letGo()
                if (tapped) performClick()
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
        val sideways = StickMath.sideways(pushX, pushY, wasSideways, target.sideways())
        wasSideways = sideways
        val push = if (sideways) pushX else pushY
        val speed = StickMath.speed(StickMath.strength(push, slop, reach), FloatSettings.stickSpeed.value) * dp
        val way = (if (push < 0f) -speed else speed) * seconds
        // whole pixels now, the rest with the next frame: a slow push stays even
        if (sideways) { restX += way; restY = 0f } else { restY += way; restX = 0f }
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
        val pushed = pushing
        val moved = moving
        touching = false
        down = false
        pushing = false
        moving = false
        held = false
        knobX = 0f
        knobY = 0f
        Choreographer.getInstance().removeFrameCallback(frames)
        if (pushed) target.settle()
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
    }

    override fun performAccessibilityAction(action: Int, arguments: Bundle?): Boolean {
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
            val r = this.size.minDimension / 2f - 1.5f * density
            drawCircle(accent.copy(alpha = 0.34f), r)
            drawCircle(Color.White.copy(alpha = 0.5f), r, style = Stroke(1.25f * density))
            drawCircle(accent.copy(alpha = 0.7f), r - 1.25f * density, style = Stroke(1.25f * density))
            val knob = r * 0.52f
            val at = center + Offset(x, y) * (r - knob)
            marks(r, at - center, accent)
            drawCircle(accent, knob, at)
            if (ring != 0) drawCircle(Color(ring), knob, at, style = Stroke(1f * density))
            // the grip
            drawCircle(Color.White.copy(alpha = 0.85f), knob * 0.2f, at)
        }
    }

    /** Small arrows at the edge, up and down, the pushed one brighter. */
    private fun DrawScope.marks(r: Float, push: Offset, accent: Color) {
        val w = r * 0.13f
        for (way in intArrayOf(-1, 1)) {
            val lit = abs(push.y) > r * 0.05f && (push.y < 0) == (way < 0)
            val tip = center + Offset(0f, way * r * 0.86f)
            // a light rim around the theme colour: seen on light and dark pages
            for ((color, wide) in listOf(Color.White.copy(alpha = if (lit) 1f else 0.6f) to 3.4f, accent.copy(alpha = if (lit) 1f else 0.85f) to 1.6f)) {
                drawLine(color, tip, tip + Offset(-w, -way * w), wide * density, StrokeCap.Round)
                drawLine(color, tip, tip + Offset(w, -way * w), wide * density, StrokeCap.Round)
            }
        }
    }

    companion object {
        /** The stick's side: 56 dp times the floating buttons' size setting. */
        fun sidePx(context: Context): Int =
            (56f * context.resources.displayMetrics.density * FloatSettings.fltSize.value.coerceIn(FloatSettings.SIZE_MIN, FloatSettings.SIZE_MAX) / 100f).roundToInt()
    }
}
