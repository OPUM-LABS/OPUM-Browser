package ch.opumlabs.opumbrowser.web

import android.graphics.Rect
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.ViewConfiguration
import ch.opumlabs.opumbrowser.dialog.DialogViewRead
import ch.opumlabs.opumbrowser.dialog.barsOnScroll
import ch.opumlabs.opumbrowser.dialog.setTextSize
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.ScreenUtil
import ch.opumlabs.opumbrowser.pref.store.FloatSettings
import ch.opumlabs.opumbrowser.pref.store.ReadSettings
import ch.opumlabs.opumbrowser.ui.browser.OverlayParams
import ch.opumlabs.opumbrowser.ui.browser.StickView
import ch.opumlabs.opumbrowser.ui.state.ReaderState
import kotlin.math.roundToInt

/**
 * The scroll stick on the page ([StickView], 2026-12-12). The bars slide along with a push, as with a finger; it
 * scrolls the page in front (in a split the half in use). A page that can't scroll itself, because its content
 * sits in a scrolling box, gets mouse wheel steps in its middle instead: the web engine then scrolls the box there. Only
 * then, so a map in the middle of an article is not zoomed by the stick. While reader mode is open in full, the stick
 * moves the article instead, and zooming is its text size.
 */
class PageStick(private val wa: WebViewActivity) : StickView.Target {
    private val page: WebNestView? get() = wa.currentPage

    /** The reader, while it is open in full. */
    private val reader: DialogViewRead? get() = openReader(wa)
    private var readDown = 0
    private var exactSize = 0f
    private var barsMoved = 0L
    private var laidOut = 0L
    private var lastRange = 0

    override fun wanted(): Boolean {
        if (wa.videoFrame != null || reader?.videoImage != null || wa.quickState.editingAddress) return false
        // nothing to do on the start page (owner, 2026-12-12) or an error page; the news page scrolls
        if (reader == null && page?.let { it.coversPage() && !newsShown(it) } == true) return false
        return wa.window?.decorView?.rootWindowInsets?.isVisible(android.view.WindowInsets.Type.ime()) != true
    }

    override fun ways(): StickView.Ways {
        reader?.page?.let { article ->
            return if (article.canScrollHorizontally(1) || article.canScrollHorizontally(-1)) StickView.Ways.ALL else StickView.Ways.UP_DOWN
        }
        val page = page ?: return StickView.Ways.UP_DOWN
        val sideways = !page.coversPage() && (page.canScrollHorizontally(1) || page.canScrollHorizontally(-1) || !page.scrollsItself())
        return if (sideways) StickView.Ways.ALL else StickView.Ways.UP_DOWN
    }

    override fun scroll(dx: Int, dy: Int) {
        reader?.let { reader ->
            reader.page?.stickScroll(dx, dy)
            // the reader's bars go as with a finger, also when a slow push takes small steps
            readDown = if (dy > 0) readDown + dy else 0
            reader.barsOnScroll(0, readDown)
            return
        }
        val page = page ?: return
        val native = page.coversPage()
        // down, a news page that fits the screen keeps its bars, as with a finger
        if (native && dy > 0 && page.startHost?.model?.atEnd != false) return
        val before = topOf(page)
        val used = wa.barsState.barScroll?.preScroll(dy) ?: 0
        // Where the page moves with the top bar, that is part of the way; the rest is scrolled at once, as with a finger.
        // Leaving all the bars took to them held the page still until they were done: a delay at each turn (2026-12-12).
        val rest = dy + topOf(page) - before
        if (used != 0) barsMoved = SystemClock.uptimeMillis()
        if (dx == 0 && rest == 0) return
        when {
            native -> page.startHost?.model?.stickScrolls?.tryEmit(rest)
            page.scrollsItself() -> page.stickScroll(dx, rest)
            else -> {
                // wider than the screen, but its content scrolls down in a box: each gets its part
                val own = dx != 0 && page.canScrollHorizontally(if (dx < 0) -1 else 1)
                if (own) page.stickScroll(dx, 0)
                val across = if (own) 0 else dx
                if ((across != 0 || rest != 0) && engineReady(page)) wheel(page, across, rest)
            }
        }
    }

    private val spot = IntArray(2)

    /** The top of [page] in the window, with the slide of its container. */
    private fun topOf(page: WebNestView): Int {
        page.getLocationInWindow(spot)
        return spot[1]
    }

    /**
     * The engine keeps a run of wheel steps with the box its first one found, and drops the run when the page is laid out
     * again. That happens a moment after the bars went (the page loses the room it kept for them): wait for it.
     */
    private fun engineReady(page: WebNestView): Boolean {
        val now = SystemClock.uptimeMillis()
        val range = page.computeVerticalScrollRange()
        if (range != lastRange) { lastRange = range; laidOut = now }
        val since = now - maxOf(barsMoved, laidOut)
        return since > if (range > page.computeVerticalScrollExtent()) LAYOUT_WAIT_MS else WHEEL_WAIT_MS
    }

    override fun settle() {
        readDown = 0
        if (reader != null) return
        wa.barsState.barScroll?.stop()
    }

    /** The start page shows the news instead of the favourites. */
    private fun newsShown(page: WebNestView): Boolean = page.startPage && page.startHost?.model?.newsOpen == true

    /** The news page has nothing to zoom. */
    override fun zooms(): Boolean = reader != null || page?.coversPage() == false

    override fun zoom(factor: Float) {
        reader?.let { reader ->
            // the size goes in whole percent, the push in smaller steps
            if (exactSize.roundToInt() != ReadSettings.textSize.value) exactSize = ReadSettings.textSize.value.toFloat()
            exactSize = (exactSize * factor).coerceIn(50f, 500f)
            reader.setTextSize(exactSize.roundToInt())
            return
        }
        page?.let { PageZoom.by(it, factor) }
    }

    override fun zoomBack() {
        reader?.let { it.setTextSize(100); return }
        page?.let { PageZoom.reset(it) }
    }

    override fun tap() {
        wa.runMenuItem(wa.floatingState.stick, FloatSettings.stickAction.value)
    }

    override fun page(): Int = ((reader?.page ?: page)?.height ?: super.page()) * 3 / 4

    private fun wheel(page: WebNestView, dx: Int, dy: Int) {
        val config = ViewConfiguration.get(page.context)
        val now = SystemClock.uptimeMillis()
        val props = arrayOf(MotionEvent.PointerProperties().apply { id = 0; toolType = MotionEvent.TOOL_TYPE_MOUSE })
        val coords = arrayOf(MotionEvent.PointerCoords().apply {
            x = page.width / 2f
            y = page.height / 2f
            setAxisValue(MotionEvent.AXIS_VSCROLL, -dy / config.scaledVerticalScrollFactor)
            setAxisValue(MotionEvent.AXIS_HSCROLL, dx / config.scaledHorizontalScrollFactor)
        })
        val event = MotionEvent.obtain(now, now, MotionEvent.ACTION_SCROLL, 1, props, coords, 0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_MOUSE, 0)
        try { page.dispatchGenericMotionEvent(event) } finally { event.recycle() }
    }

    companion object {
        private const val WHEEL_WAIT_MS = 50L
        private const val LAYOUT_WAIT_MS = 400L

        /** The reader of [wa] while it is open in full (not as the mini window). */
        fun openReader(wa: WebViewActivity): DialogViewRead? =
            wa.dialogsState.viewReadDialog?.takeIf { ReaderState.on && it.alive }

        /**
         * Pictures of the page are copied from the screen, the stick with it. This draws the page as it is under the
         * stick and returns what puts it into the copied picture of [src] (window pixels); null without a stick there.
         * Call it when the copy is asked for, so both show the same moment.
         */
        fun eraser(activity: android.app.Activity?, src: Rect): ((android.graphics.Bitmap) -> Unit)? {
            val wa = activity as? WebViewActivity ?: return null
            val stick = wa.floatingState.stick ?: return null
            val layout = openReader(wa) ?: wa.pageLayout ?: return null
            if (!stick.isShown || stick.alpha == 0f || stick.width <= 0) return null
            val spot = IntArray(2).also { stick.getLocationInWindow(it) }
            val at = IntArray(2).also { layout.getLocationInWindow(it) }
            val side = stick.width
            if (!src.intersects(spot[0], spot[1], spot[0] + side, spot[1] + side)) return null
            val under = try {
                androidx.core.graphics.createBitmap(side, side).also { bitmap ->
                    val canvas = android.graphics.Canvas(bitmap)
                    canvas.translate((at[0] - spot[0]).toFloat(), (at[1] - spot[1]).toFloat())
                    layout.draw(canvas)
                }
            } catch (e: Exception) {
                ch.opumlabs.opumbrowser.main.AppLog.skipped("PageStick.eraser", e)
                return null
            } catch (_: OutOfMemoryError) { return null }
            return { picture ->
                val scale = picture.width.toFloat() / src.width()
                val box = android.graphics.RectF(
                    (spot[0] - src.left) * scale, (spot[1] - src.top) * scale,
                    (spot[0] - src.left + side) * scale, (spot[1] - src.top + side) * scale,
                )
                val canvas = android.graphics.Canvas(picture)
                canvas.clipPath(android.graphics.Path().apply { addOval(box, android.graphics.Path.Direction.CW) })
                canvas.drawBitmap(under, null, box, android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
            }
        }

        /** Adds, updates or removes the stick as the settings say. */
        fun sync(wa: WebViewActivity) {
            val overlays = wa.floatingState.overlays ?: return
            val old = wa.floatingState.stick
            if (!FloatSettings.stickOn.value) {
                if (old != null) overlays.removeView(old)
                wa.floatingState.stick = null
                return
            }
            if (old != null) { old.refresh(); return }
            val stick = StickView(wa, PageStick(wa))
            val params = OverlayParams(stick.side, stick.side)
            // between the bars, so it is never on top of one
            params.place = { w, h ->
                val gap = MainApp.dp4
                // in the reader: off its top bar and the row of buttons at its bottom
                stick.keep = if (!ReaderState.on) null
                    else Rect(gap, openReader(wa)?.barInset?.coerceAtLeast(MainApp.dp56) ?: MainApp.dp56, w - gap, h - MainApp.dp8 * 10 - gap)
                stick.placeIn(gap, ScreenUtil.topBarHeight() + gap, w - gap, h - ScreenUtil.bottomInsetTotal() - gap)
            }
            stick.onMoved = {
                params.width = stick.side
                params.height = stick.side
                overlays.relayout(stick)
            }
            wa.floatingState.stick = stick
            overlays.addCoordView(stick, params)
        }
    }
}
