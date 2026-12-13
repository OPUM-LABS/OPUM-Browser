package ch.opumlabs.opumbrowser.web

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.GestureDetector
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.ScreenUtil.detachFromParent

/**
 * The page area: the tab frames, one shown at a time — or two, side by side or one above the other, when the current
 * tab is a split (2026-12-07, [split]). In a split this layout also draws the divider between the halves and lets it be
 * dragged (resize, snap at ⅓ ½ ⅔, to an edge moves that half out), tapped (a small menu: separate, swap, close) and
 * double-tapped (swap the halves); what that does to the tab is up to [splitListener].
 */
class WebNestLayout(context: Context) : FrameLayout(context) {

    /** The two frames of a split tab: [head] has the focus (the tab list's item), [side] is the other half. */
    class Split(val head: WebNestFrame, val side: WebNestFrame, var ratio: Float, var headFirst: Boolean)

    interface SplitListener {
        /** The divider was let go at [ratio] (snapped). */
        fun onSplitRatio(ratio: Float)
        /** [first] true closes the first half (left / top), else the second (the divider's TalkBack actions). */
        fun onSplitClose(first: Boolean)
        /**
         * The divider was dragged to an edge: the half pushed off ([first] true: the first, left / top) becomes a tab
         * of its own, so nothing is lost by a drag that went too far (2026-12-08).
         */
        fun onSplitOut(first: Boolean)
        /** Double tap on the divider. */
        fun onSplitSwap()
        /** One tap on the divider: a menu at its grip, [grip] in this layout's pixels (owner, 2026-12-13). */
        fun onSplitMenu(grip: android.graphics.Rect)
        /** Both halves become tabs again (the divider's TalkBack action). */
        fun onSplitSeparate()
        /** A touch starts on the other half: it gets the focus before the touch goes on to its page. */
        fun onSplitFocusSide()
    }

    var split: Split? = null
        set(value) {
            field = value
            dragRatio = null
            dividerHandle.visibility = if (value != null) View.VISIBLE else View.GONE
            requestLayout()
            invalidate()
        }
    var splitListener: SplitListener? = null

    private val density = resources.displayMetrics.density
    /** Space between the halves (the divider's bar). */
    private val gap = (6 * density).toInt()
    /** The divider takes touches this far around its centre line. */
    private val hitHalf = 14 * density
    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val gripPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shadePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val box = RectF()

    /** The ratio while the divider is dragged (not clamped: past the edges it closes a half), else null. */
    private var dragRatio: Float? = null
    private var dragging = false
    private var lastSnap = -1

    /**
     * TalkBack's view of the divider (this layout draws it and takes its touches): it names it and offers what a drag
     * or a double tap does — even halves, ⅓, ⅔, swap, close either page. Not clickable, so touches pass on.
     */
    private val dividerHandle = View(context).apply {
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
        contentDescription = context.getString(R.string.split_divider)
        visibility = View.GONE
    }

    init {
        setWillNotDraw(false)
        setSplitColors(0xFFE6E6E6.toInt(), 0xFF3D6FD8.toInt())
        addView(dividerHandle, LayoutParams(0, 0))
        fun action(label: Int, run: () -> Unit) {
            ViewCompat.addAccessibilityAction(dividerHandle, context.getString(label)) { _, _ ->
                if (split == null) false else { run(); true }
            }
        }
        fun ratio(value: Float) {
            animateRatio(value)
            splitListener?.onSplitRatio(value)
        }
        action(R.string.split_even) { ratio(0.5f) }
        action(R.string.split_first_smaller) { ratio(1f / 3f) }
        action(R.string.split_first_larger) { ratio(2f / 3f) }
        action(R.string.split_swap) { splitListener?.onSplitSwap() }
        action(R.string.split_separate) { splitListener?.onSplitSeparate() }
        action(R.string.split_close_first) { splitListener?.onSplitClose(true) }
        action(R.string.split_close_second) { splitListener?.onSplitClose(false) }
    }

    /** The divider's touch area in this layout, for [dividerHandle]: left, top, right, bottom. */
    private fun dividerRect(s: Split, w: Int, h: Int): IntArray {
        val centre = (SplitMath.dividerAt(w, h, shownRatio(s), gap, rtl, coveredBottom()) + gap / 2f).toInt()
        val half = hitHalf.toInt()
        return if (SplitMath.sideBySide(w, h)) intArrayOf(centre - half, 0, centre + half, h)
        else intArrayOf(0, centre - half, w, centre + half)
    }

    /** The divider's bar colour (the page area's background) and the accent that marks the focused half. */
    fun setSplitColors(theme: Int, accent: Int) {
        // the bars' colour, a little darker (or lighter on a dark theme), so the divider shows on a page of that colour
        val light = ColorUtils.calculateLuminance(theme) > 0.5
        val bar = ColorUtils.blendARGB(theme or 0xFF000000.toInt(), if (light) 0xFF000000.toInt() else 0xFFFFFFFF.toInt(), 0.14f)
        barPaint.color = bar
        gripPaint.color = if (light) 0x66000000 else 0x88FFFFFF.toInt()
        accentPaint.color = accent
        shadePaint.color = if (light) 0x66FFFFFF else 0x66000000
        invalidate()
    }

    fun moveFrameTo(webNestFrame: WebNestFrame?, position: Int) {
        var position = position
        if (webNestFrame != null) {
            try {
                detachFromParent(webNestFrame)
                if (position < 0) {
                    position = 0
                } else if (position > getChildCount()) {
                    position = getChildCount()
                }
                addViewInLayout(webNestFrame, position, LayoutParams(MATCH_PARENT, MATCH_PARENT), true)
            } catch (e: Exception) {
                AppLog.skipped("WebNestLayout.moveFrameTo", e)
            }
        }
    }

    private val rtl: Boolean get() = layoutDirection == View.LAYOUT_DIRECTION_RTL

    private fun shownRatio(s: Split): Float = (dragRatio ?: s.ratio).coerceIn(SplitMath.MIN_RATIO, SplitMath.MAX_RATIO)

    /** The halves' bounds: first and second on screen, then which of them is the head's. */
    private fun bounds(s: Split, w: Int, h: Int): Pair<SplitMath.Box, SplitMath.Box> {
        val (first, second) = SplitMath.halves(w, h, shownRatio(s), gap, rtl, coveredBottom())
        return if (s.headFirst) Pair(first, second) else Pair(second, first)
    }

    /** Px at the bottom covered by the bottom bar (one above the other, the divider is measured above it). */
    var splitCovered: (() -> Int)? = null

    private fun coveredBottom(): Int = splitCovered?.invoke() ?: 0

    private fun live(s: Split): Boolean = s.head.parent === this && s.side.parent === this

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        val s = split ?: return
        if (!live(s)) return
        val (headBox, sideBox) = bounds(s, measuredWidth, measuredHeight)
        s.head.measure(MeasureSpec.makeMeasureSpec(headBox.width, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(headBox.height, MeasureSpec.EXACTLY))
        s.side.measure(MeasureSpec.makeMeasureSpec(sideBox.width, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(sideBox.height, MeasureSpec.EXACTLY))
        val d = dividerRect(s, measuredWidth, measuredHeight)
        dividerHandle.measure(MeasureSpec.makeMeasureSpec(d[2] - d[0], MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(d[3] - d[1], MeasureSpec.EXACTLY))
    }

    /** Told after every layout (the halves moved, the split began or ended): the scroll slider follows the focused half. */
    var laidOut: (() -> Unit)? = null

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        laidOut?.let { post(it) }
        val s = split ?: return
        if (!live(s)) return
        val (headBox, sideBox) = bounds(s, width, height)
        s.head.layout(headBox.left, headBox.top, headBox.right, headBox.bottom)
        s.side.layout(sideBox.left, sideBox.top, sideBox.right, sideBox.bottom)
        val d = dividerRect(s, width, height)
        dividerHandle.layout(d[0], d[1], d[2], d[3])
    }

    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        val s = split ?: return
        if (!live(s)) return
        val w = width
        val h = height
        val side = SplitMath.sideBySide(w, h)
        val at = SplitMath.dividerAt(w, h, shownRatio(s), gap, rtl, coveredBottom()).toFloat()
        if (side) box.set(at, 0f, at + gap, h.toFloat()) else box.set(0f, at, w.toFloat(), at + gap)
        canvas.drawRect(box, barPaint)
        // the focused half: a thin accent line along the divider, on its side
        val (headBox, _) = bounds(s, w, h)
        val line = 2 * density
        if (side) {
            val x = if (headBox.right <= at + 1) at else at + gap - line
            canvas.drawRect(x, 0f, x + line, h.toFloat(), accentPaint)
        } else {
            val y = if (headBox.bottom <= at + 1) at else at + gap - line
            canvas.drawRect(0f, y, w.toFloat(), y + line, accentPaint)
        }
        // the grip in the middle
        val gripLong = 36 * density
        val gripShort = 4 * density
        val cx = if (side) at + gap / 2f else w / 2f
        val cy = if (side) h / 2f else at + gap / 2f
        if (side) box.set(cx - gripShort / 2, cy - gripLong / 2, cx + gripShort / 2, cy + gripLong / 2)
        else box.set(cx - gripLong / 2, cy - gripShort / 2, cx + gripLong / 2, cy + gripShort / 2)
        canvas.drawRoundRect(box, gripShort, gripShort, gripPaint)
        // dragged past an edge: the half that would close is shaded
        val raw = dragRatio
        if (raw != null) {
            val closing = SplitMath.closes(raw)
            if (closing != 0) {
                val (first, second) = SplitMath.halves(w, h, shownRatio(s), gap, rtl, coveredBottom())
                val b = if (closing == 1) first else second
                canvas.drawRect(b.left.toFloat(), b.top.toFloat(), b.right.toFloat(), b.bottom.toFloat(), shadePaint)
            }
        }
    }

    /** The divider has the current touch (the browser's own gestures stay out of it until it ends). */
    var dividerActive = false
        private set

    /**
     * What a touch at ([x], [y]) in this layout hits in a split: [HIT_DIVIDER], [HIT_HEAD], [HIT_SIDE], or [HIT_NONE]
     * (no split, or outside). Only touches the bars did not take get here, so a bar over the divider keeps its own.
     */
    fun splitHit(x: Float, y: Float): Int {
        val s = split ?: return HIT_NONE
        if (!live(s) || width == 0 || height == 0) return HIT_NONE
        if (x < 0 || y < 0 || x >= width || y >= height) return HIT_NONE
        val side = SplitMath.sideBySide(width, height)
        val centre = SplitMath.dividerAt(width, height, shownRatio(s), gap, rtl, coveredBottom()) + gap / 2f
        val along = if (side) x else y
        if (kotlin.math.abs(along - centre) <= hitHalf) return HIT_DIVIDER
        val (headBox, sideBox) = bounds(s, width, height)
        return when {
            headBox.contains(x, y) -> HIT_HEAD
            sideBox.contains(x, y) -> HIT_SIDE
            else -> HIT_NONE
        }
    }

    private val doubleTap = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent): Boolean = true
        override fun onDoubleTap(e: MotionEvent): Boolean {
            performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            splitListener?.onSplitSwap()
            return true
        }
        // after the wait for a second tap, so swapping by double tap stays as it was
        override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
            val grip = gripRect() ?: return false
            splitListener?.onSplitMenu(grip)
            return true
        }
    })

    /** The divider's grip with a little room around it; null without a split on screen. */
    private fun gripRect(): android.graphics.Rect? {
        val s = split?.takeIf { live(it) } ?: return null
        val d = dividerRect(s, width, height)
        val x = (d[0] + d[2]) / 2
        val y = (d[1] + d[3]) / 2
        val long = (18 * density).toInt()
        val short = gap
        return if (SplitMath.sideBySide(width, height)) android.graphics.Rect(x - short, y - long, x + short, y + long)
        else android.graphics.Rect(x - long, y - short, x + long, y + short)
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (split != null && ev.actionMasked == MotionEvent.ACTION_DOWN) {
            when (splitHit(ev.x, ev.y)) {
                HIT_DIVIDER -> {
                    dividerActive = true
                    // the bars' scrolling and the page swipes stay out of a divider drag
                    parent?.requestDisallowInterceptTouchEvent(true)
                    // the same touch comes to onTouchEvent next; handled here too, the tap detector saw each finger twice
                    // and took the second tap of a double tap for a single one as well
                    return true
                }
                HIT_SIDE -> splitListener?.onSplitFocusSide()
            }
        }
        return super.onInterceptTouchEvent(ev)
    }

    @android.annotation.SuppressLint("ClickableViewAccessibility") // gestures only (drag, swipe, area pick): there is no click to perform
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (dividerActive) {
            onDividerTouch(event)
            if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) dividerActive = false
            return true
        }
        return super.onTouchEvent(event)
    }

    /** The touches that start on the divider: drag, snap, move out by an edge, tap, double tap. */
    private fun onDividerTouch(event: MotionEvent): Boolean {
        val s = split ?: return false
        doubleTap.onTouchEvent(event)
        val loc = IntArray(2)
        getLocationOnScreen(loc)
        val side = SplitMath.sideBySide(width, height)
        val pos = if (side) event.rawX - loc[0] else event.rawY - loc[1]
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                dragging = false
                lastSnap = SplitMath.snapIndex(s.ratio)
            }
            MotionEvent.ACTION_MOVE -> {
                val raw = SplitMath.ratioAt(width, height, pos, gap, rtl, coveredBottom())
                if (!dragging && kotlin.math.abs(raw - s.ratio) * (if (side) width else height) < 8 * density) return true
                dragging = true
                val snapped = if (SplitMath.closes(raw) != 0) raw else SplitMath.snapped(raw)
                val snap = SplitMath.snapIndex(snapped)
                if (snap >= 0 && snap != lastSnap) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                lastSnap = snap
                dragRatio = snapped
                requestLayout()
                invalidate()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val raw = dragRatio
                dragRatio = null
                if (dragging && raw != null && event.actionMasked == MotionEvent.ACTION_UP) {
                    when (SplitMath.closes(raw)) {
                        1 -> splitListener?.onSplitOut(true)
                        2 -> splitListener?.onSplitOut(false)
                        else -> {
                            s.ratio = SplitMath.snapped(raw)
                            splitListener?.onSplitRatio(s.ratio)
                        }
                    }
                }
                dragging = false
                requestLayout()
                invalidate()
            }
        }
        return true
    }

    /** Moves the divider to [ratio] with a short animation (TalkBack actions, swap). */
    fun animateRatio(ratio: Float) {
        val s = split ?: return
        val from = s.ratio
        ValueAnimator.ofFloat(from, ratio).apply {
            duration = 180
            addUpdateListener { s.ratio = it.animatedValue as Float; requestLayout(); invalidate() }
            start()
        }
    }

    companion object {
        const val HIT_NONE = 0
        const val HIT_DIVIDER = 1
        const val HIT_HEAD = 2
        const val HIT_SIDE = 3
    }
}
