package ch.opumlabs.opumbrowser.web

import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.pref.BarSwipes
import ch.opumlabs.opumbrowser.pref.store.MainSettings
import ch.opumlabs.opumbrowser.ui.browser.MenuCatalog
import ch.opumlabs.opumbrowser.ui.browser.OverlayParams
import ch.opumlabs.opumbrowser.ui.browser.SwipeTrail
import ch.opumlabs.opumbrowser.ui.components.Haptics
import ch.opumlabs.opumbrowser.view.MyBarView

/**
 * Button swipes (2026-12-06): a swipe from a bar button toward the page runs the action chosen for that button
 * (`MainSettings.barSwipes`, set in Settings › Layout). Seen first by [WebTouchController]: it decides on the way down
 * whether the button has a swipe, takes the touch once the finger goes far enough toward the page (the rest of the
 * screen then gets a cancel), draws the [SwipeTrail] and runs the action if the finger lifts at least [DISTANCE_DP]
 * from the start. Sliding back cancels; a sideways move stays with the other gestures.
 */
class BarSwipe(private val host: Host) {
    enum class Result { PASS, TAKE, OWN }

    /** The screen the bars are on: the browser ([WebHost]) or the SSH screen (2026-12-06). */
    interface Host {
        val context: android.content.Context
        /** The bars that may hold buttons with a swipe. */
        fun bars(): List<MyBarView?>
        /** Swipes are off now (address being typed, video, menu open, …). */
        fun blocked(): Boolean = false
        /** The window's height (px), or null before it is laid out. */
        fun screenHeight(): Int?
        /** Puts [trail] over the screen (once; it stays for later swipes). */
        fun addTrail(trail: SwipeTrail)
        /** Runs [action] of a button on [bar] (after the touch has ended). */
        fun run(bar: MyBarView, action: Int)
        /** Whether swipe [action] does something here (the SSH screen leaves out the ones it dims). */
        fun allowed(action: Int): Boolean = true
        /** The view for the "ready" tick. */
        fun hapticView(): View?
    }

    /** The browser's bars. */
    class WebHost(private val wa: WebViewActivity) : Host {
        override val context: android.content.Context get() = wa
        override fun bars() = listOf(wa.barsState.topBarView, wa.barsState.bottomBarView)
        override fun blocked() = wa.quickState.editingAddress || wa.videoFrame != null || wa.dialogsState.menuListDialog != null
        override fun screenHeight(): Int? = wa.window?.decorView?.height
        override fun addTrail(trail: SwipeTrail) {
            val overlays = wa.floatingState.overlays ?: return
            if (trail.parent == null) overlays.addCoordView(trail, OverlayParams(MATCH_PARENT, MATCH_PARENT))
        }
        override fun run(bar: MyBarView, action: Int) { wa.webCoord?.post { if (!wa.isClosing) wa.runMenuItem(bar, action) } }
        override fun hapticView(): View? = wa.webCoord
    }

    private var bar: MyBarView? = null
    private var action = 0
    private var direction = 0
    private var startX = 0f
    private var startY = 0f
    private var claimed = false
    private var armed = false
    private var trail: SwipeTrail? = null

    /** What to do with [event]: pass it on, take the touch now (the caller cancels the rest), or keep it. */
    fun onEvent(event: MotionEvent): Result {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                reset()
                pick(event.rawX, event.rawY)
                return Result.PASS
            }
            MotionEvent.ACTION_MOVE -> {
                val barView = bar ?: return Result.PASS
                if (!claimed) {
                    if (event.pointerCount > 1) { reset(); return Result.PASS }
                    val slop = ViewConfiguration.get(host.context).scaledTouchSlop.toFloat()
                    if (BarSwipeMath.claims(direction, startX, startY, event.rawX, event.rawY, slop)) {
                        claimed = true
                        showTrail(barView)
                        follow(event)
                        return Result.TAKE
                    }
                    // gone sideways (or the other way) past the slop: not a button swipe
                    if (Math.hypot((event.rawX - startX).toDouble(), (event.rawY - startY).toDouble()) > slop * 2) reset()
                    return Result.PASS
                }
                follow(event)
                return Result.OWN
            }
            MotionEvent.ACTION_UP -> {
                if (!claimed) { reset(); return Result.PASS }
                follow(event)
                val barView = bar
                val run = action
                val runs = armed && barView != null
                trail?.end(now = runs)
                if (armed && barView != null) host.run(barView, run)
                reset()
                return Result.OWN
            }
            MotionEvent.ACTION_CANCEL -> {
                if (!claimed) { reset(); return Result.PASS }
                trail?.end()
                reset()
                return Result.OWN
            }
            else -> return if (claimed) Result.OWN else Result.PASS
        }
    }

    /** The bar button under the finger with a swipe action, if any. */
    private fun pick(x: Float, y: Float) {
        if (host.blocked()) return
        val text = MainSettings.barSwipes.value
        if (text.isNullOrEmpty()) return
        for (barView in host.bars()) {
            if (barView == null || !barView.isShown || barView.height == 0) continue
            val index = barView.itemAt(x.toInt(), y.toInt())
            if (index < 0) continue
            val id = barView.itemIds?.getOrNull(index) ?: continue
            val chosen = BarSwipes.actionFor(text, id)
            if (chosen <= 0 || chosen >= MainConst.mainMenuNames.size || !host.allowed(chosen)) return
            val where = IntArray(2)
            barView.getLocationOnScreen(where)
            val screen = host.screenHeight() ?: return
            bar = barView
            action = chosen
            direction = BarSwipeMath.directionFor(where[1] + barView.height / 2f, screen.toFloat())
            startX = x
            startY = y
            return
        }
    }

    private fun showTrail(barView: MyBarView) {
        val view = trail ?: SwipeTrail(host.context).also { trail = it }
        host.addTrail(view)
        val index = barView.itemAt(startX.toInt(), startY.toInt())
        val centre = barView.itemCenter(index)
        view.start(action, MenuCatalog.label(host.context, action), centre?.x ?: startX, centre?.y ?: startY, direction)
    }

    private fun follow(event: MotionEvent) {
        val distance = DISTANCE_DP * host.context.resources.displayMetrics.density
        val ready = BarSwipeMath.armed(direction, startY, event.rawY, distance)
        if (ready && !armed) Haptics.tick(trail ?: host.hapticView())
        armed = ready
        trail?.move(event.rawX, event.rawY, BarSwipeMath.progress(direction, startY, event.rawY, distance), ready)
    }

    private fun reset() {
        bar = null
        action = 0
        claimed = false
        armed = false
    }

    companion object {
        /** How far toward the page the finger must be when it lifts. */
        const val DISTANCE_DP = 48f
    }
}
