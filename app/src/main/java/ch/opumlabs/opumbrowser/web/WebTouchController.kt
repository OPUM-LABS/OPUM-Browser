
package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.pref.store.TtsSettings
import ch.opumlabs.opumbrowser.pref.store.ReadSettings
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import ch.opumlabs.opumbrowser.pref.store.ZoneSettings
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.pref.store.PdfSettings
import android.view.MotionEvent
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.view.MyBarView
import ch.opumlabs.opumbrowser.ui.browser.IconButton
import ch.opumlabs.opumbrowser.ui.browser.ScrollNavi
import ch.opumlabs.opumbrowser.view.MyWebCoord
import kotlin.math.abs
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.main.ScreenUtil

/**
 * The browser screen's touch handling, moved out of `WebViewActivity.dispatchTouchEvent`: the bar and page-zone swipes,
 * tab switching by swipe, the edge gestures and two-finger gestures. Each handler below covers one gesture; inside a
 * handler the steps are `when` branches.
 */
class WebTouchController(val wa: WebViewActivity) {
    /** The event being handled and what the handlers share about it. */
    private lateinit var ev: MotionEvent
    private var action = 0
    private var touchX = 0f
    private var touchY = 0f
    /** Result of the default dispatch (`super.dispatchTouchEvent`), returned by most paths. */
    private var handled = false
    private var superDispatch: (MotionEvent?) -> Boolean = { false }
    // temporaries the handlers hand to each other
    private var middleTabSwipeOnStart: Boolean = false
    private var middleSwipeOnStart: Boolean = false
    private var swipeSlop: Int = 0
    private var dyFromLast: Float = 0f
    private var halfSlop: Int = 0
    private var dxFromLast: Float = 0f
    private var directionSlop: Float = 0f
    private var fullSlop: Int = 0
    private var landscape: Boolean = false

    /** True while a touch is being handled; a nested call (none known) gets its own instance, like the original's locals. */
    private var busy = false
    /** Swipes from bar buttons toward the page (2026-12-06): they see each touch first. */
    private val barSwipe = BarSwipe(BarSwipe.WebHost(wa))

    fun dispatch(event: MotionEvent?, superDispatch: (MotionEvent?) -> Boolean): Boolean {
        if (busy) return WebTouchController(wa).dispatch(event, superDispatch)
        if (event == null) {
            return superDispatch(null)
        }
        // the edge swipe's liquid follows the finger's height
        ch.opumlabs.opumbrowser.ui.browser.ScrollNavi.finger(event.rawY)
        // a split's divider is being dragged: the touch is its own (no tab swipe, no bar gestures)
        if (wa.pageLayout?.dividerActive == true) return superDispatch(event)
        when (barSwipe.onEvent(event)) {
            BarSwipe.Result.PASS -> {}
            BarSwipe.Result.OWN -> return true
            BarSwipe.Result.TAKE -> {
                // the swipe takes the touch: the button's tap and hold, the page and the other gestures get a cancel
                val cancel = MotionEvent.obtain(event)
                cancel.action = MotionEvent.ACTION_CANCEL
                try { dispatchOwn(cancel, superDispatch) } finally { cancel.recycle() }
                return true
            }
        }
        return dispatchOwn(event, superDispatch)
    }

    private fun dispatchOwn(event: MotionEvent, superDispatch: (MotionEvent?) -> Boolean): Boolean {
        busy = true
        try {
            ev = event
            this.superDispatch = superDispatch
            return dispatch()
        } finally {
            busy = false
        }
    }

    /** Entry: early exits, the gesture-blocked mode, per-touch resets, overlays that take all touches, the gesture detector, then the default dispatch and the handler for the action. */
    private fun dispatch(): Boolean {
        fun endTouch(): Boolean {
            wa.pageBars.postBarUpdate()
            // a two-finger swipe with an action: run it now the fingers are up (not on a cancelled touch)
            val pinchAction = wa.gestureState.pinchAction
            wa.gestureState.pinchAction = 0
            if (pinchAction != 0 && action == MotionEvent.ACTION_UP) wa.webCoord?.post { wa.runMenuItem(null, pinchAction) }
            wa.pageState.pinchActive = false
            wa.gestureState.pinchStartX = null
            wa.gestureState.pinchStartY = null
            wa.gestureState.touchInProgress = false
            wa.miscState.hintsDismissed = false
            wa.resetGestureState(false, false)
            return handled
        }
        fun dispatchByAction(): Boolean {
            handled = superDispatch(ev)
            if (action == MotionEvent.ACTION_DOWN) { return onDown() ?: handled }
            if (action == MotionEvent.ACTION_UP) { return endTouch() }
            if (action == MotionEvent.ACTION_MOVE) { return onMove() ?: handled }
            if (action == MotionEvent.ACTION_CANCEL) { return endTouch() }
            if (action == MotionEvent.ACTION_POINTER_DOWN) { return onSecondFingerDown() }
            return handled
        }
        fun routeToOverlays(): Boolean {
            // a full-screen video, an open panel or sub-view, or dismissed hints: the touch goes to it as usual
            if (wa.videoFrame != null || wa.dialogsState.menuListDialog != null || wa.quickState.favourites != null ||
                wa.tabsState.tabBarSubView != null || wa.translateBar.isOpen || wa.miscState.hintsDismissed
            ) {
                return superDispatch(ev)
            }
            wa.tabsState.gestureDetector?.onTouchEvent(ev)
            return dispatchByAction()
        }
        fun noteEdgeSwipe(): Boolean {
            wa.gestureState.edgeTouchSide = wa.edgeSwipeDirection(touchX, touchY)
            return routeToOverlays()
        }
        fun startEdgeTracking(): Boolean {
            wa.pageBars.resetBarTouch()
            val edgeAtDown: Int = wa.edgeAt(touchX)
            wa.gestureState.touchDownEdge = edgeAtDown
            wa.gestureState.edgeTouchSide = 0
            wa.gestureState.edgeTouchActive = false
            if (edgeAtDown == 0) { return routeToOverlays() }
            wa.barsState.touchStartX = ev.x
            wa.barsState.touchStartY = ev.y
            return routeToOverlays()
        }
        middleTabSwipeOnStart = false
        middleSwipeOnStart = false
        if (wa.tabsState.restarting == false) {
            if (wa.isClosing == true) {
                wa.resetEdgeTouch()
                return false
            }
            action = ev.actionMasked
            if (action == MotionEvent.ACTION_DOWN) wa.pageBars.finishBarUpdate()
            if (wa.pageBars.isBarUpdatePending() == false) {
                wa.gestureState.blockedTouchDownTime = 0
                touchX = ev.x
                touchY = ev.y
                if (action != MotionEvent.ACTION_DOWN) {
                    if (action == MotionEvent.ACTION_UP) { return noteEdgeSwipe() }
                    if (action != MotionEvent.ACTION_CANCEL) { return routeToOverlays() }
                    return noteEdgeSwipe()
                }
                wa.longPressState.longPressLinkUrl = null
                wa.longPressState.longPressSrcUrl = null
                wa.longPressState.longPressTitle = null
                wa.longPressState.longPressMessageSeen = false
                wa.longPressState.longPressImage = null
                wa.longPressState.longPressInspected = false
                wa.longPressState.longPressIsVideo = false
                wa.bridgeState.longParseDone = false
                wa.longPressState.longPressPending = false
                wa.longPressState.longPressHandled = false
                if (wa.miscState.hintsDismissed == false) { return startEdgeTracking() }
                wa.miscState.hintsDismissed = false
                wa.pageButtons.resetHintTouch()
                return startEdgeTracking()
            }
            wa.resetEdgeTouch()
            wa.pageState.pinchActive = false
            wa.gestureState.pinchStartX = null
            wa.gestureState.pinchStartY = null
            wa.gestureState.touchInProgress = false
            wa.miscState.hintsDismissed = false
            wa.resetGestureState(true, false)
            if (action != MotionEvent.ACTION_DOWN) { return finishBlockedTouch() ?: handled }
            wa.gestureState.backSwipeState = 0
            wa.gestureState.forwardSwipeState = 0
            wa.pageState.canGoBackCache = 0
            wa.pageState.canGoForwardCache = 0
            if ((wa.gestureState.blockedTouchDownTime) != 0L) {
                return true
            }
            wa.gestureState.blockedTouchDownTime = System.currentTimeMillis()
            return true
        }
        wa.resetEdgeTouch()
        return false
    }

    /** Finger up / cancel while page gestures are blocked (`isBarUpdatePending()`): end the scroll-navigation arrows, gesture hint, scrollbar and pull disc. */
    private fun finishBlockedTouch(): Boolean? {
        fun finishPull(): Boolean? {
            if (ZoneSettings.pullRefresh.value == false) {
                return superDispatch(ev)
            }
            wa.pageState.pullView?.cancelTouch()
            return superDispatch(ev)
        }
        fun restartScrollBarTimer(): Boolean? {
            if (ZoneSettings.scrollPos.value == 0) { return finishPull() }
            wa.floatingState.scrollBar?.restartTimer()
            return finishPull()
        }
        fun releaseSideButton(): Boolean? {
            val sideButton: IconButton? = wa.floatingState.sideButton
            if (sideButton == null) { return restartScrollBarTimer() }
            if (sideButton.isPressed() == false) { return restartScrollBarTimer() }
            sideButton.cancelPress()
            return restartScrollBarTimer()
        }
        fun fadeGestureHint(): Boolean? {
            wa.floatingState.gestureHint?.fadeOutNow()
            return releaseSideButton()
        }
        fun hideRightScrollNavi(): Boolean? {
            wa.floatingState.rightScrollNavi?.hide()
            return fadeGestureHint()
        }
        fun hideScrollNavis(): Boolean? {
            if (wa.isZoneGestureOff() == false) { return fadeGestureHint() }
            wa.floatingState.leftScrollNavi?.hide()
            return hideRightScrollNavi()
        }
        fun resetIfBlockedLong(): Boolean? {
            if ((System.currentTimeMillis() - wa.gestureState.blockedTouchDownTime) <= 500) { return hideScrollNavis() }
            wa.releaseStuckWaits()
            return hideScrollNavis()
        }
        if (action == MotionEvent.ACTION_UP) { return resetIfBlockedLong() }
        if (action != MotionEvent.ACTION_CANCEL) { return true }
        return resetIfBlockedLong()
    }

    /** A second finger touches down: start the two-finger tab gesture (pinch) when the settings and the tab list allow it. */
    private fun onSecondFingerDown(): Boolean {
        if (wa.isZoneGestureOff() && !wa.pageTabs.isSwipeMoving()) wa.pageButtons.resetScrollNavis(false, false)
        if (ZoneSettings.pullRefresh.value) wa.pageState.pullView?.cancelTouch()
        if (!BrowserSettings.tabMulti.value) return handled
        wa.gestureState.pinchAction = 0
        if (wa.gestureState.gestureDirection != 0) return handled
        if (wa.quickState.editingAddress) return handled
        val page: WebNestView = wa.currentPage ?: return handled
        if (page.startEditing()) return handled
        if (wa.quickState.favourites != null) return handled
        val tabs: ArrayList<WebTabItem?> = wa.tabsState.tabItems ?: return handled
        if (tabs.isEmpty()) return handled
        val event: MotionEvent = ev
        if (event.pointerCount <= 1) return handled
        wa.pageState.pinchActive = true
        val startX = FloatArray(2)
        val startY = FloatArray(2)
        wa.gestureState.pinchStartX = startX
        wa.gestureState.pinchStartY = startY
        for (pointer in 0 until 2) {
            startX[pointer] = event.getX(pointer)
            startY[pointer] = event.getY(pointer)
        }
        return handled
    }

    /** Finger move: two-finger tab gesture, or the single-finger gestures. */
    private fun onMove(): Boolean? {
        var pinchDirection: Int = 0
        fun trackPinch(): Boolean? {
            wa.gestureState.gestureDirection = pinchDirection
            val startX = wa.gestureState.pinchStartX
            if (startX == null) {
                if (wa.gestureState.gestureDirection == 0) { return handled }
                return movePinch()
            }
            startX[0] = ev.getX(0)
            startX[1] = ev.getX(1)
            if (wa.gestureState.gestureDirection == 0) { return handled }
            return movePinch()
        }
        // a two-finger action is waiting for the fingers to lift: the rest of the move does nothing
        if (wa.gestureState.pinchAction != 0) return handled
        val pinchActive: Boolean = wa.pageState.pinchActive
        swipeSlop = WebViewActivity.Xn
        if (pinchActive == false) { return onSingleFingerMove() }
        if (wa.gestureState.gestureDirection != 0) { return movePinch() }
        val pinchDx: Float = wa.twoFingerDx(ev)
        val pinchDy: Float = wa.twoFingerDy(ev)
        val pinchDxAbs: Float = abs(pinchDx)
        val pinchDyAbs: Float = abs(pinchDy)
        /** A two-finger swipe set to an action ([ZoneSettings.twoLeft] …): noted, run when the fingers lift. */
        fun pinchToAction(id: Int): Boolean {
            wa.gestureState.pinchAction = id
            wa.currentPage?.swipeTouch = true
            return handled
        }
        if (pinchDxAbs <= pinchDyAbs) {
            if (pinchDy <= 0.0f) {
                // up: only an action (there is no tab gesture upwards)
                val up = ZoneSettings.twoUp.value
                if (up > 0 && pinchDyAbs > (swipeSlop shl 1)) return pinchToAction(up)
                if (wa.gestureState.gestureDirection == 0) { return handled }
                return movePinch()
            }
            if (pinchDyAbs <= (swipeSlop shl 1)) {
                if (wa.gestureState.gestureDirection == 0) { return handled }
                return movePinch()
            }
            val down = ZoneSettings.twoDown.value
            if (down > 0) return pinchToAction(down)
            if (down != ZoneSettings.TWO_TAB) return handled
            wa.gestureState.gestureMode = 1
            wa.gestureState.gestureZone = 5
            wa.gestureState.gestureDirection = 3
            val pinchStartY: FloatArray? = wa.gestureState.pinchStartY
            if (pinchStartY == null) {
                if (wa.gestureState.gestureDirection == 0) { return handled }
                return movePinch()
            }
            pinchStartY[0] = ev.getY(0)
            pinchStartY[1] = ev.getY(1)
            if (wa.gestureState.gestureDirection == 0) { return handled }
            return movePinch()
        }
        if (pinchDxAbs > (swipeSlop shl 1)) {
            val side = if (pinchDx <= 0.0f) ZoneSettings.twoLeft.value else ZoneSettings.twoRight.value
            if (side > 0) return pinchToAction(side)
            if (side != ZoneSettings.TWO_TAB) return handled
        }
        wa.tabsState.tabItems?.let { tabs ->
            if (tabs.size < 2) {
                wa.pageState.pinchActive = false
                return handled
            }
            if (pinchDxAbs <= (swipeSlop shl 1)) {
                if (wa.gestureState.gestureDirection == 0) { return handled }
                return movePinch()
            }
            wa.pageState.pinchActive = false
            wa.gestureState.gestureMode = 1
            wa.gestureState.gestureZone = 5
            if (pinchDx <= 0.0f) {
                pinchDirection = 2
                return trackPinch()
            }
            pinchDirection = 1
            return trackPinch()
        }
        wa.pageState.pinchActive = false
        return handled
    }

    /** Two-finger gesture under way (`da` 1 / 2 horizontal, 3 vertical): move the tabs with the fingers. */
    private fun movePinch(): Boolean? {
        val webCoord: MyWebCoord? = wa.webCoord
        if (webCoord == null) { return handled }
        val page: WebNestView? = wa.currentPage
        if (page == null) { return handled }
        page.swipeTouch = true
        webCoord.cancelPull()
        val direction: Int = wa.gestureState.gestureDirection
        if (direction != 1) {
            if (direction != 2) {
                if (direction != 3) {
                    wa.dialogsState.touchWasGesture = true
                    return handled
                }
                var pinchY: Float = wa.twoFingerDy(ev)
                if (wa.tabsState.swipeTabFrame != null) {
                    if (pinchY.compareTo(0.0f) != 0) {
                        wa.pageTabs.revealPrevTab(pinchY, false)
                        wa.dialogsState.touchWasGesture = true
                        return handled
                    }
                    pinchY = (wa.tabsState.swipeTabFrame ?: return handled).tabY
                    wa.pageTabs.revealPrevTab(pinchY, false)
                    wa.dialogsState.touchWasGesture = true
                    return handled
                }
                wa.pageTabs.revealPrevTab(pinchY, false)
                wa.dialogsState.touchWasGesture = true
                return handled
            }
            wa.pageTabs.dragNextTab(wa.twoFingerDx(ev) + wa.pageAreaWidth(), false)
            wa.dialogsState.touchWasGesture = true
            return handled
        }
        wa.pageTabs.dragPrevTab(wa.twoFingerDx(ev), 4)
        wa.dialogsState.touchWasGesture = true
        return handled
    }

    /** Single-finger move: hide floating buttons once the finger travels, track the direction for edge gestures, auto-hide on vertical scroll, then the zone gesture. */
    private fun onSingleFingerMove(): Boolean? {
        fun checkScrollMove(): Boolean? {
            val lastScrollY: Float = wa.gestureState.lastScrollY
            val dyFromLastScroll: Float = touchY - lastScrollY
            val scrollSlop: Float = (MainApp.dp10).toFloat()
            if (dyFromLastScroll <= scrollSlop) {
                if ((lastScrollY - touchY) <= scrollSlop) { return continueZoneGesture() }
                wa.gestureState.lastScrollY = touchY
                if (wa.pageButtons.hasFloatingButtons() == false) { return continueZoneGesture() }
                val webCoord: MyWebCoord? = wa.webCoord
                if (webCoord == null) { return handled }
                wa.floatingState.floatingShown = true
                val floatingOnDragUp: Runnable? = wa.floatingRefreshTask
                webCoord.removeCallbacks(floatingOnDragUp)
                wa.webCoord?.post(floatingOnDragUp)
                return continueZoneGesture()
            }
            wa.gestureState.lastScrollY = touchY
            if (wa.pageButtons.hasFloatingButtons() == false) { return continueZoneGesture() }
            val webCoord: MyWebCoord? = wa.webCoord
            if (webCoord == null) { return handled }
            wa.floatingState.floatingShown = true
            val floatingOnDragDown: Runnable? = wa.touchTask
            webCoord.removeCallbacks(floatingOnDragDown)
            wa.webCoord?.post(floatingOnDragDown)
            return continueZoneGesture()
        }
        fun trackMoveDirection(): Boolean? {
            if (wa.gestureState.gestureDirection != 0) { return checkScrollMove() }
            dxFromLast = abs(touchX - wa.gestureState.lastMoveX)
            dyFromLast = abs(touchY - wa.gestureState.lastMoveY)
            directionSlop = (MainApp.dp80).toFloat()
            if (dxFromLast > directionSlop) { trackEdgeSwipeDirection()?.let { return it }; return checkScrollMove() }
            if (dyFromLast <= directionSlop) { return checkScrollMove() }
            trackEdgeSwipeDirection()?.let { return it }; return checkScrollMove()
        }
        fun closeMenusAndTrack(): Boolean? {
            wa.pageButtons.closeFloatingPopupMenu()
            wa.closeTabBarItemMenu()
            return trackMoveDirection()
        }
        fun checkMovedFromDown(): Boolean? {
            if (abs(touchX - wa.tabsState.touchDownX) <= MainApp.dp10) {
                if (abs(touchY - wa.gestureState.touchDownY) > MainApp.dp10) { return closeMenusAndTrack() }
                return trackMoveDirection()
            }
            return closeMenusAndTrack()
        }
        if (wa.tabsState.tabDragMoved == false) { return trackMoveDirection() }
        if (wa.floatingState.popupMenu != null) { return checkMovedFromDown() }
        if (wa.dialogsState.tabBarItemMenu == null) { return trackMoveDirection() }
        return checkMovedFromDown()
    }

    /** Direction of the current drag (`ga`: 1 up, 2 down, 3 left, 4 right) and the edge-gesture hint (`ha`) when the direction turns. Continues with the rest of the move. */
    private fun trackEdgeSwipeDirection(): Boolean? {
        fun resetEdgeDirection(): Boolean? {
            wa.gestureState.edgeDirection = 0
            wa.gestureState.edgeHint = 0
            wa.floatingState.gestureHint?.fadeOutNow()
            wa.gestureState.lastMoveX = touchX
            wa.gestureState.lastMoveY = touchY
            return null
        }
        fun edgeMovedRight(): Boolean? {
            wa.gestureState.edgeDirection = 4
            wa.gestureState.lastMoveX = touchX
            wa.gestureState.lastMoveY = touchY
            return null
        }
        fun edgeMovedLeft(): Boolean? {
            wa.gestureState.edgeDirection = 3
            wa.gestureState.lastMoveX = touchX
            wa.gestureState.lastMoveY = touchY
            return null
        }
        fun trackHorizontalEdge(): Boolean? {
            if (dxFromLast > directionSlop) {
                if (dyFromLast >= directionSlop) { return resetEdgeDirection() }
                val lastX: Float = wa.gestureState.lastMoveX
                val lastDirection: Int = wa.gestureState.edgeDirection
                if (touchX >= lastX) {
                    if (lastDirection == 1) {
                        if (ZoneSettings.gesUpRight.value == 0) { return edgeMovedRight() }
                        wa.gestureState.edgeHint = 2
                        wa.gestureState.gestureMode = 2
                        wa.gestureState.gestureZone = 0
                        wa.floatingState.gestureHint?.showDirection(2)
                        return edgeMovedRight()
                    }
                    if (lastDirection == 2) {
                        if (ZoneSettings.gesDownRight.value == 0) { return edgeMovedRight() }
                        wa.gestureState.edgeHint = 4
                        wa.gestureState.gestureMode = 2
                        wa.gestureState.gestureZone = 0
                        wa.floatingState.gestureHint?.showDirection(4)
                        return edgeMovedRight()
                    }
                    if (lastDirection != 3) { return edgeMovedRight() }
                    wa.gestureState.edgeHint = 0
                    wa.floatingState.gestureHint?.fadeOutNow()
                    return edgeMovedRight()
                }
                if (lastDirection == 1) {
                    if (ZoneSettings.gesUpLeft.value == 0) { return edgeMovedLeft() }
                    wa.gestureState.edgeHint = 1
                    wa.gestureState.gestureMode = 2
                    wa.gestureState.gestureZone = 0
                    wa.floatingState.gestureHint?.showDirection(1)
                    return edgeMovedLeft()
                }
                if (lastDirection == 2) {
                    if (ZoneSettings.gesDownLeft.value == 0) { return edgeMovedLeft() }
                    wa.gestureState.edgeHint = 3
                    wa.gestureState.gestureMode = 2
                    wa.gestureState.gestureZone = 0
                    wa.floatingState.gestureHint?.showDirection(3)
                    return edgeMovedLeft()
                }
                if (lastDirection != 4) { return edgeMovedLeft() }
                wa.gestureState.edgeHint = 0
                wa.floatingState.gestureHint?.fadeOutNow()
                return edgeMovedLeft()
            }
            return resetEdgeDirection()
        }
        if (dxFromLast < directionSlop) {
            if (dyFromLast <= directionSlop) { return trackHorizontalEdge() }
            if (touchY >= wa.gestureState.lastMoveY) {
                wa.gestureState.edgeDirection = 2
                wa.gestureState.edgeHint = 0
                wa.gestureState.gestureMode = 2
                wa.gestureState.gestureZone = 0
                wa.floatingState.gestureHint?.fadeOutNow()
                wa.gestureState.lastMoveX = touchX
                wa.gestureState.lastMoveY = touchY
                return null
            }
            wa.gestureState.edgeDirection = 1
            wa.gestureState.edgeHint = 0
            wa.gestureState.gestureMode = 2
            wa.gestureState.gestureZone = 0
            wa.floatingState.gestureHint?.fadeOutNow()
            wa.gestureState.lastMoveX = touchX
            wa.gestureState.lastMoveY = touchY
            return null
        }
        return trackHorizontalEdge()
    }

    /** The zone gesture started at touch-down (`ca`): bar swipes (1 top, 2 bottom) or page zone swipes (3 / 4 / 5). */
    private fun continueZoneGesture(): Boolean? {
        var dyFromDown: Float = 0f
        var zone: Int = 0
        var dxFromDown: Float = 0f
        var swipeDirection: Int = 0
        fun decideSwipeDirection(): Boolean? {
            if (dxFromDown <= dyFromDown) { return moveBarSwipe() }
            if (dxFromDown <= swipeSlop) { return moveBarSwipe() }
            if (touchX <= wa.tabsState.touchDownX) {
                swipeDirection = 2
                wa.gestureState.gestureDirection = swipeDirection
                wa.tabsState.touchDownX = touchX
                return moveBarSwipe()
            }
            swipeDirection = 1
            wa.gestureState.gestureDirection = swipeDirection
            wa.tabsState.touchDownX = touchX
            return moveBarSwipe()
        }
        zone = wa.gestureState.gestureZone
        if (zone == 0) { return handled }
        halfSlop = WebViewActivity.Yn
        fullSlop = WebViewActivity.Wn
        if (zone == 3) { return movePageZoneSwipe() }
        if (zone == 4) { return movePageZoneSwipe() }
        if (zone == 5) { return movePageZoneSwipe() }
        if (wa.gestureState.gestureDirection != 0) { return moveBarSwipe() }
        dxFromDown = abs(touchX - wa.tabsState.touchDownX)
        dyFromDown = abs(touchY - wa.gestureState.touchDownY)
        if (wa.gestureState.edgeTouchActive == false) {
            if (wa.gestureState.gestureMode != 0) { return decideSwipeDirection() }
            swipeSlop = fullSlop
            return decideSwipeDirection()
        }
        swipeSlop = halfSlop
        return decideSwipeDirection()
    }

    /** Swipe that started on a bar: pick a direction or cancel when the finger leaves the bar; then switch tabs with the swipe. */
    private fun moveBarSwipe(): Boolean? = moveBarSwipeInner().also { tickAtHalfway() }

    /**
     * Which side of the halfway line the dragged page or tab was on at the last move (0 = not known yet): a page or
     * tab swipe switches when let go past half the page width, so crossing that line flips what letting go does.
     */
    private var halfSide = 0

    /** A tick each time the dragged page / tab crosses the halfway line (2026-11-27). */
    private fun tickAtHalfway() {
        val x = when {
            wa.dialogsState.swipePage != null || wa.tabsState.swipeFrame != null -> wa.pageTabs.pageSwipeX()
            wa.tabsState.swipeTabFrame != null || wa.tabsState.swipeNextTabFrame != null -> wa.pageTabs.tabSwipeX()
            else -> { halfSide = 0; return }
        }
        val width = wa.pageAreaWidth().toFloat()
        if (width <= 0f) return
        val side = if (x > width / 2f) 2 else 1
        if (halfSide != 0 && side != halfSide) ch.opumlabs.opumbrowser.ui.components.Haptics.tick(wa.window?.decorView)
        halfSide = side
    }

    private fun moveBarSwipeInner(): Boolean? {
        var topInset: Int = 0
        var topBarZoneHeight: Int = 0
        var topBar: MyBarView? = null
        var xInt: Int = 0
        var yInt: Int = 0
        var bottomZoneHeight: Int = 0
        var bottomBarHeight: Int = 0
        var bottomZone: Int = 0
        var bottomEdge: Int = 0
        var bottomBar: MyBarView? = null
        var landscape: Boolean = false
        var topBarInset: Int = 0
        var onTopBarButton: Boolean = false
        var bottomLandscape: Boolean = false
        var bottomBarInset: Int = 0
        var onBottomBarButton: Boolean = false
        fun cancelBottomBarSwipe(): Boolean? {
            onBottomBarButton = false
            if (onBottomBarButton == true) { return handled }
            wa.gestureState.gestureMode = 2
            wa.gestureState.gestureZone = 0
            return handled
        }
        fun checkBottomBarHit(): Boolean? {
            bottomBar = wa.barsState.bottomBarView
            val bottomX: Int = touchX.toInt()
            val bottomY: Int = touchY.toInt()
            if (bottomBar != null) {
                if (bottomBar?.barTouched == false) { return cancelBottomBarSwipe() }
                onBottomBarButton = ScreenUtil.isInsideView(bottomX, bottomY, bottomBarInset, bottomBar)
                if (onBottomBarButton == true) { return handled }
                wa.gestureState.gestureMode = 2
                wa.gestureState.gestureZone = 0
                return handled
            }
            return cancelBottomBarSwipe()
        }
        fun checkBottomZone(): Boolean? {
            if (touchY >= (bottomEdge - bottomZone)) { return handled }
            if (bottomLandscape == false) {
                bottomBarInset = bottomZone - PdfSettings.botHeight.value
                return checkBottomBarHit()
            }
            bottomBarInset = MainApp.dp4
            return checkBottomBarHit()
        }
        fun findBottomEdge(): Boolean? {
            bottomZone = bottomZoneHeight + bottomBarHeight
            wa.pageState.webBody?.let { body ->
                if (MainConst.isApi30 == false) {
                    bottomEdge = body.rectBottom + wa.barsState.contentTop
                    return checkBottomZone()
                }
                bottomEdge = body.rectBottom
                return checkBottomZone()
            }
            bottomEdge = 0
            return checkBottomZone()
        }
        fun cancelTopBarSwipe(): Boolean? {
            onTopBarButton = false
            if (onTopBarButton == true) { return handled }
            wa.gestureState.gestureMode = 2
            wa.gestureState.gestureZone = 0
            return handled
        }
        fun checkTopBarHit(): Boolean? {
            if (topBar != null) {
                if (topBar?.barTouched == false) { return cancelTopBarSwipe() }
                onTopBarButton = ScreenUtil.isInsideView(xInt, yInt, topBarInset, topBar)
                if (onTopBarButton == true) { return handled }
                wa.gestureState.gestureMode = 2
                wa.gestureState.gestureZone = 0
                return handled
            }
            return cancelTopBarSwipe()
        }
        fun checkTopZone(): Boolean? {
            if (touchY <= (topInset + topBarZoneHeight)) { return handled }
            topBar = wa.barsState.topBarView
            xInt = touchX.toInt()
            yInt = touchY.toInt()
            if (landscape == false) {
                topBarInset = ZoneSettings.portAreaTop.value - PdfSettings.topHeight.value
                return checkTopBarHit()
            }
            topBarInset = 0
            return checkTopBarHit()
        }
        if (wa.gestureState.gestureDirection != 0) {
            val webCoord: MyWebCoord? = wa.webCoord
            if (webCoord == null) { return handled }
            val page: WebNestView? = wa.currentPage
            if (page == null) { return handled }
            page.swipeTouch = true
            webCoord.cancelPull()
            val direction: Int = wa.gestureState.gestureDirection
            val mode: Int = wa.gestureState.gestureMode
            if (direction != 1) {
                if (mode == 0) {
                    if (wa.swipeForwardOpensTab() == true) {
                        if (wa.tabsState.layoutRtl == false) {
                            wa.pageTabs.dragNextPage((wa.pageAreaWidth() + touchX) - wa.tabsState.touchDownX)
                            wa.dialogsState.touchWasGesture = true
                            return handled
                        }
                        wa.dragPrevPage((wa.pageAreaWidth() + touchX) - wa.tabsState.touchDownX)
                        wa.dialogsState.touchWasGesture = true
                        return handled
                    }
                    val rightScrollNavi: ScrollNavi? = wa.floatingState.rightScrollNavi
                    if (rightScrollNavi == null) {
                        wa.dialogsState.touchWasGesture = true
                        return handled
                    }
                    if (rightScrollNavi.isIdle() == false) {
                        if (touchX >= wa.tabsState.touchDownX) {
                            wa.dialogsState.touchWasGesture = true
                            return handled
                        }
                        if (abs(touchY - wa.gestureState.touchDownY) >= fullSlop) {
                            wa.dialogsState.touchWasGesture = true
                            return handled
                        }
                        wa.floatingState.rightScrollNavi?.onScroll(wa.tabsState.touchDownX, touchX)
                        wa.dialogsState.touchWasGesture = true
                        return handled
                    }
                    wa.floatingState.rightScrollNavi?.onScroll(wa.tabsState.touchDownX, touchX)
                    wa.dialogsState.touchWasGesture = true
                    return handled
                }
                if (mode != 1) {
                    wa.dialogsState.touchWasGesture = true
                    return handled
                }
                if (wa.tabsState.layoutRtl == false) {
                    wa.pageTabs.dragNextTab((wa.pageAreaWidth() + touchX) - wa.tabsState.touchDownX, false)
                    wa.dialogsState.touchWasGesture = true
                    return handled
                }
                wa.pageTabs.dragPrevTab((wa.pageAreaWidth() + touchX) - wa.tabsState.touchDownX, 4)
                wa.dialogsState.touchWasGesture = true
                return handled
            }
            if (mode == 0) {
                if (wa.swipeBackOpensTab() == false) {
                    val leftScrollNavi: ScrollNavi? = wa.floatingState.leftScrollNavi
                    if (leftScrollNavi == null) {
                        wa.dialogsState.touchWasGesture = true
                        return handled
                    }
                    if (leftScrollNavi.isIdle() == false) {
                        if (touchX <= wa.tabsState.touchDownX) {
                            wa.dialogsState.touchWasGesture = true
                            return handled
                        }
                        if (abs(touchY - wa.gestureState.touchDownY) >= fullSlop) {
                            wa.dialogsState.touchWasGesture = true
                            return handled
                        }
                        wa.floatingState.leftScrollNavi?.onScroll(wa.tabsState.touchDownX, touchX)
                        wa.dialogsState.touchWasGesture = true
                        return handled
                    }
                    wa.floatingState.leftScrollNavi?.onScroll(wa.tabsState.touchDownX, touchX)
                    wa.dialogsState.touchWasGesture = true
                    return handled
                }
                val rtl: Boolean = wa.tabsState.layoutRtl
                val dxFromDown: Float = touchX - wa.tabsState.touchDownX
                if (rtl == false) {
                    wa.dragPrevPage(dxFromDown)
                    wa.dialogsState.touchWasGesture = true
                    return handled
                }
                wa.pageTabs.dragNextPage(dxFromDown)
                wa.dialogsState.touchWasGesture = true
                return handled
            }
            if (mode != 1) {
                wa.dialogsState.touchWasGesture = true
                return handled
            }
            val rtl: Boolean = wa.tabsState.layoutRtl
            val dxFromDown: Float = touchX - wa.tabsState.touchDownX
            if (rtl == false) {
                wa.pageTabs.dragPrevTab(dxFromDown, 4)
                wa.dialogsState.touchWasGesture = true
                return handled
            }
            wa.pageTabs.dragNextTab(dxFromDown, false)
            wa.dialogsState.touchWasGesture = true
            return handled
        }
        val zone: Int = wa.gestureState.gestureZone
        if (zone != 1) {
            if (zone != 2) { return handled }
            if (wa.webCoord == null) { return handled }
            bottomLandscape = wa.isLandscapeScreen()
            if (bottomLandscape == false) {
                bottomZoneHeight = ZoneSettings.portAreaBot.value
                bottomBarHeight = MainApp.dp4
                return findBottomEdge()
            }
            bottomZoneHeight = ZoneSettings.landAreaBot.value
            bottomBarHeight = MainApp.dp4
            return findBottomEdge()
        }
        landscape = wa.isLandscapeScreen()
        topInset = wa.barsState.contentTop
        if (landscape == false) {
            topBarZoneHeight = ZoneSettings.portAreaTop.value
            return checkTopZone()
        }
        topBarZoneHeight = ZoneSettings.landAreaTop.value
        return checkTopZone()
    }

    /** Swipe that started in a page zone (left / right edge, middle): pick the direction, then back / forward or the scroll-navigation arrows. */
    private fun movePageZoneSwipe(): Boolean? {
        if (wa.gestureState.gestureDirection != 0) { return applyPageZoneSwipe() }
        if (wa.webCoord == null) { return handled }
        val page: WebNestView? = wa.currentPage
        if (page == null) { return handled }
        if (page.startEditing() == false) { startPageZoneSwipe()?.let { return it }; return applyPageZoneSwipe() }
        wa.gestureState.gestureMode = 2
        wa.gestureState.gestureZone = 0
        return handled
    }

    /**
     * Page zone swipe without a direction yet: decide from the travel whether it has started (or cancel it), then pick
     * the direction. Continues with applying it (`null`). Zones: 3 left edge, 4 right edge, 5 middle.
     */
    private fun startPageZoneSwipe(): Boolean? {
        val barsFixed = wa.barsState.barTouchDown
        if (!barsFixed) {
            // the page scrolled during this touch: a few more moves are allowed before the swipe is given up
            if ((wa.currentPage?.hasScrolled == true)) {
                if (wa.gestureState.gestureZone == 5) return cancelZoneGesture()
                val scrolledMoves: Int = wa.barsState.scrolledMoves + 1
                wa.barsState.scrolledMoves = scrolledMoves
                if (scrolledMoves > 2) return cancelZoneGesture()
            } else if (wa.barsState.resetIcons && wa.gestureState.gestureZone == 5) {
                return cancelZoneGesture()
            }
        } else if (wa.floatingState.scrollBar?.dragging == true) {
            return cancelZoneGesture()
        }
        if (!wa.barsState.barTouchDecided) {
            if (barsFixed || wa.webCoord?.isPullActive() == true) {
                measureSwipeTravel()
            } else {
                // 0 / 1: the page can still scroll this way; otherwise it is at its end
                val pageScrollState: Int = wa.currentPage?.pageState ?: 0
                if (pageScrollState == 0 || pageScrollState == 1) measureSwipeTravel() else countOverScroll()
            }
            if (!wa.barsState.barTouchDecided || !wa.gestureState.edgeTouchActive) return null
        }
        // direction 2 = towards the left, 1 = towards the right
        val zone: Int = wa.gestureState.gestureZone
        if (touchX <= wa.tabsState.touchDownX) {
            if (zone == 4 || zone == 5) return decideZoneSwipe(2)
            return beginSwipe(2)
        }
        if (zone == 3 || zone == 5) return decideZoneSwipe(1)
        return beginSwipe(1)
    }

    /** The finger has moved far enough from the touch-down point in the zone's direction: the swipe has started. */
    private fun measureSwipeTravel() {
        if (wa.gestureState.edgeTouchActive) {
            swipeSlop = halfSlop
        } else if (wa.gestureState.gestureMode == 0) {
            swipeSlop = fullSlop
        }
        val zone: Int = wa.gestureState.gestureZone
        val downX: Float = wa.tabsState.touchDownX
        val travel: Float = when {
            zone == 3 -> touchX - downX
            zone == 4 -> downX - touchX
            else -> abs(touchX - downX)
        }
        if (travel > swipeSlop) {
            wa.barsState.barTouchDecided = true
            wa.barsState.scrolledMoves = 0
        }
    }

    /** The page cannot scroll further: count the moves against its end; enough of them start the swipe. */
    private fun countOverScroll() {
        val moveCount: Int
        if ((wa.currentPage?.isOverScrolled() == true) ||
            (wa.barsState.resetIcons && !(wa.currentPage?.hasScrolled == true) && wa.gestureState.gestureZone != 5)
        ) {
            moveCount = wa.barsState.overScrollMoves + 1
            wa.barsState.overScrollMoves = moveCount
            wa.barsState.scrolledMoves = 0
        } else {
            wa.barsState.overScrollMoves = 0
            moveCount = 0
        }
        wa.barsState.barTouchDecided =
            if (wa.gestureState.gestureZone != 5) moveCount > 0 else moveCount > 2
    }

    /**
     * A started swipe in a zone that may mean page back / forward or a tab switch ([direction] 1 right, 2 left). With no
     * mode yet, an edge swipe (or the direction of "back" for the layout) goes back, falling back to the previous tab;
     * the other direction goes forward. In tab mode it needs a tab in that direction (or tab looping).
     */
    private fun decideZoneSwipe(direction: Int): Boolean? {
        val mode: Int = wa.gestureState.gestureMode
        if (mode == 0) {
            val towardsBack = wa.tabsState.layoutRtl == (direction == 2) || wa.gestureState.edgeTouchActive
            if (towardsBack) {
                if (canSwipeBack()) return beginSwipe(direction)
                if (!wa.hasPrevTab()) return cancelZoneGesture()
                wa.tabsState.tabSwipeActive = true
                wa.gestureState.gestureMode = 1
                return beginSwipe(direction)
            }
            return if (canSwipeForward()) beginSwipe(direction) else cancelZoneGesture()
        }
        if (mode != 1) return beginSwipe(direction)
        val tabs: ArrayList<WebTabItem?> = wa.tabsState.tabItems ?: return cancelZoneGesture()
        if (tabs.size < 2) return cancelZoneGesture()
        if (ZtwoSettings.tabLoop.value) return beginSwipe(direction)
        val tabThere = if (direction == 1) wa.currentTabIndex > 0
            else wa.currentTabIndex < (tabs.size - 1)
        return if (tabThere) beginSwipe(direction) else cancelZoneGesture()
    }

    /**
     * Whether the page can go back. With "add page" on it checks the tab's own page list; the answer is kept for the
     * rest of the touch in `backSwipeState` (1 yes, 2 no), except when there is no frame.
     */
    private fun canSwipeBack(): Boolean {
        if (!ZtwoSettings.addPage.value) return wa.pageCanGoBack()
        val known: Int = wa.gestureState.backSwipeState
        if (known != 0) return known == 1
        val frame: WebNestFrame = wa.tabsState.currentFrame ?: return false
        val page: WebNestView? = frame.pageValid
        val canGo = if (page != null && page.canGoBack()) true else {
            val pages = frame.pageItems
            pages != null && pages.size >= 2 && frame.currentPageIndex > 0
        }
        wa.gestureState.backSwipeState = if (canGo) 1 else 2
        return canGo
    }

    /** Whether the page can go forward; like [canSwipeBack], kept in `forwardSwipeState`. */
    private fun canSwipeForward(): Boolean {
        if (!ZtwoSettings.addPage.value) return wa.pageCanGoForward()
        val known: Int = wa.gestureState.forwardSwipeState
        if (known != 0) return known == 1
        val frame: WebNestFrame = wa.tabsState.currentFrame ?: return false
        val page: WebNestView? = frame.pageValid
        val canGo = if (page != null && page.canGoForward()) true else {
            val pages = frame.pageItems
            pages != null && pages.size >= 2 && frame.currentPageIndex < pages.size - 1
        }
        wa.gestureState.forwardSwipeState = if (canGo) 1 else 2
        return canGo
    }

    /** The swipe has a direction: remember it and restart the travel from here. */
    private fun beginSwipe(direction: Int): Boolean? {
        wa.gestureState.gestureDirection = direction
        wa.tabsState.touchDownX = touchX
        wa.gestureState.touchDownY = touchY
        return null
    }

    /** Give up the zone gesture for the rest of this touch. */
    private fun cancelZoneGesture(): Boolean {
        wa.gestureState.gestureMode = 2
        wa.gestureState.gestureZone = 0
        return handled
    }

    /** Page zone swipe with a direction: move the page / tab and the scroll-navigation arrows with the finger. */
    private fun applyPageZoneSwipe(): Boolean? = applyPageZoneSwipeInner().also { tickAtHalfway() }

    private fun applyPageZoneSwipeInner(): Boolean? {
        if (wa.gestureState.gestureDirection == 0) { return handled }
        val webCoord: MyWebCoord? = wa.webCoord
        if (webCoord == null) { return handled }
        val page: WebNestView? = wa.currentPage
        if (page == null) { return handled }
        page.swipeTouch = true
        webCoord.cancelPull()
        val direction: Int = wa.gestureState.gestureDirection
        val mode: Int = wa.gestureState.gestureMode
        if (direction != 1) {
            if (mode == 0) {
                if (wa.swipeForwardOpensTab() == true) {
                    if (wa.tabsState.layoutRtl == false) {
                        wa.pageTabs.dragNextPage((wa.pageAreaWidth() + touchX) - wa.tabsState.touchDownX)
                        return handled
                    }
                    wa.dragPrevPage((wa.pageAreaWidth() + touchX) - wa.tabsState.touchDownX)
                    return handled
                }
                val rightScrollNavi: ScrollNavi? = wa.floatingState.rightScrollNavi
                if (rightScrollNavi == null) { return handled }
                if (rightScrollNavi.isIdle() == false) {
                    if (touchX >= wa.tabsState.touchDownX) { return handled }
                    if (abs(touchY - wa.gestureState.touchDownY) >= fullSlop) { return handled }
                    wa.floatingState.rightScrollNavi?.onScroll(wa.tabsState.touchDownX, touchX)
                    return handled
                }
                wa.floatingState.rightScrollNavi?.onScroll(wa.tabsState.touchDownX, touchX)
                return handled
            }
            if (mode != 1) { return handled }
            if (wa.tabsState.layoutRtl == false) {
                if (wa.gestureState.edgeTouchActive == true) {
                    if (wa.tabsState.tabSwipeActive == false) {
                        wa.pageTabs.dragNextTab((wa.pageAreaWidth() + touchX) - wa.tabsState.touchDownX, false)
                        return handled
                    }
                    val rightScrollNavi: ScrollNavi? = wa.floatingState.rightScrollNavi
                    if (rightScrollNavi == null) { return handled }
                    if (rightScrollNavi.isIdle() == false) {
                        if (touchX >= wa.tabsState.touchDownX) { return handled }
                        if (abs(touchY - wa.gestureState.touchDownY) >= fullSlop) { return handled }
                        wa.floatingState.rightScrollNavi?.onScroll(wa.tabsState.touchDownX, touchX)
                        return handled
                    }
                    wa.floatingState.rightScrollNavi?.onScroll(wa.tabsState.touchDownX, touchX)
                    return handled
                }
                wa.pageTabs.dragNextTab((wa.pageAreaWidth() + touchX) - wa.tabsState.touchDownX, false)
                return handled
            }
            wa.pageTabs.dragPrevTab((wa.pageAreaWidth() + touchX) - wa.tabsState.touchDownX, 4)
            return handled
        }
        if (mode == 0) {
            if (wa.swipeBackOpensTab() == false) {
                val leftScrollNavi: ScrollNavi? = wa.floatingState.leftScrollNavi
                if (leftScrollNavi == null) { return handled }
                if (leftScrollNavi.isIdle() == false) {
                    if (touchX <= wa.tabsState.touchDownX) { return handled }
                    if (abs(touchY - wa.gestureState.touchDownY) >= fullSlop) { return handled }
                    wa.floatingState.leftScrollNavi?.onScroll(wa.tabsState.touchDownX, touchX)
                    return handled
                }
                wa.floatingState.leftScrollNavi?.onScroll(wa.tabsState.touchDownX, touchX)
                return handled
            }
            val rtl: Boolean = wa.tabsState.layoutRtl
            val dxFromDown: Float = touchX - wa.tabsState.touchDownX
            if (rtl == false) {
                wa.dragPrevPage(dxFromDown)
                return handled
            }
            wa.pageTabs.dragNextPage(dxFromDown)
            return handled
        }
        if (mode != 1) { return handled }
        if (wa.tabsState.layoutRtl == true) {
            if (wa.gestureState.edgeTouchActive == true) {
                if (wa.tabsState.tabSwipeActive == false) {
                    wa.pageTabs.dragNextTab(touchX - wa.tabsState.touchDownX, false)
                    return handled
                }
                val leftScrollNavi: ScrollNavi? = wa.floatingState.leftScrollNavi
                if (leftScrollNavi == null) { return handled }
                if (leftScrollNavi.isIdle() == false) {
                    if (touchX <= wa.tabsState.touchDownX) { return handled }
                    if (abs(touchY - wa.gestureState.touchDownY) >= fullSlop) { return handled }
                    wa.floatingState.leftScrollNavi?.onScroll(wa.tabsState.touchDownX, touchX)
                    return handled
                }
                wa.floatingState.leftScrollNavi?.onScroll(wa.tabsState.touchDownX, touchX)
                return handled
            }
            wa.pageTabs.dragNextTab(touchX - wa.tabsState.touchDownX, false)
            return handled
        }
        wa.pageTabs.dragPrevTab(touchX - wa.tabsState.touchDownX, 4)
        return handled
    }

    /** First finger down: reset the gesture state, remember the start point, then find the zone the touch started in. */
    private fun onDown(): Boolean? {
        halfSide = 0
        fun applyTabSwipeDown(): Boolean? {
            val longTapAction: Int = BrowserSettings.tabSwipeDown.value
            if (longTapAction < 0) {
                wa.tabsState.touchOnTabBar = false
                return handled
            }
            if (longTapAction >= 74) {
                wa.tabsState.touchOnTabBar = false
                return handled
            }
            if (longTapAction != 0) {
                wa.tabsState.touchOnTabBar = true
                wa.tabsState.touchTabIndex = wa.pageTabs.tabBarItemAtTouch()
                return handled
            }
            wa.tabsState.touchOnTabBar = false
            return handled
        }
        wa.pageState.pinchActive = false
        wa.gestureState.pinchStartX = null
        wa.gestureState.pinchStartY = null
        wa.gestureState.touchInProgress = true
        wa.resetGestureState(true, wa.isPortalHome())
        wa.gestureState.backSwipeState = 0
        wa.gestureState.forwardSwipeState = 0
        wa.pageState.canGoBackCache = 0
        wa.pageState.canGoForwardCache = 0
        wa.dialogsState.touchWasGesture = false
        wa.tabsState.tabDragging = false
        wa.tabsState.dragTabIndex = -1
        wa.tabsState.touchOnTabBar = false
        wa.tabsState.touchTabIndex = -1
        if (wa.pageButtons.dismissHints() == false) {
            wa.tabsState.touchDownX = touchX
            wa.gestureState.touchDownY = touchY
            wa.gestureState.lastScrollY = touchY
            wa.gestureState.lastMoveX = touchX
            wa.gestureState.lastMoveY = touchY
            wa.barsState.contentTop = wa.statusBarInset()
            if (BrowserSettings.tabBar.value == 0) { return classifyDownZone() }
            if (WebViewActivity.isTouchFrameActive(wa.barsState.touchFrame) == false) { return classifyDownZone() }
            val tapAction: Int = BrowserSettings.tabSwipeUp.value
            if (tapAction < 0) { return applyTabSwipeDown() }
            if (tapAction >= 74) { return applyTabSwipeDown() }
            if (tapAction == 0) { return applyTabSwipeDown() }
            wa.tabsState.touchOnTabBar = true
            wa.tabsState.touchTabIndex = wa.pageTabs.tabBarItemAtTouch()
            return handled
        }
        wa.miscState.hintsDismissed = true
        return handled
    }

    /** Which gesture zone the touch-down is in (sets `ca` / `ba` / `na`). */
    private fun classifyDownZone(): Boolean? {
        if (wa.webCoord == null) { return handled }
        landscape = wa.isLandscapeScreen()
        if (wa.barsState.keyboardOpen == false) { checkBottomBarZone()?.let { return it }; return checkTopBarAndPageZones() }
        return checkTopBarAndPageZones()
    }

    /** Touch-down on or near the bottom bar: bottom-bar swipe (`ca` 2) when enabled. Continues with the top bar / page zones. */
    private fun checkBottomBarZone(): Boolean? {
        var bottomBarEnabled: Boolean = false
        var bottomBar: MyBarView? = null
        var onBottomBarButton: Boolean = false
        var onBottomBar: Boolean = false
        var downY: Float = 0f
        var bottomEdge: Int = 0
        var bottomZone: Int = 0
        var bottomBarHit: Boolean = false
        var bottomBarAction: Int = 0
        var portraitBarTouched: Boolean = false
        fun startBottomBarSwipe(): Boolean? {
            bottomBarAction = ZoneSettings.gesBot.value
            if (bottomBarAction != 0) {
                if (bottomBarAction != 1) { return handled }
                val tabs: ArrayList<WebTabItem?>? = wa.tabsState.tabItems
                if (tabs == null) { return handled }
                if (tabs.size < 2) { return handled }
                wa.gestureState.gestureMode = 1
                wa.gestureState.gestureZone = 2
                wa.barsState.barTouchDown = true
                return handled
            }
            wa.gestureState.gestureMode = 0
            wa.gestureState.gestureZone = 2
            wa.barsState.barTouchDown = true
            return handled
        }
        fun checkBelowBottomZone(): Boolean? {
            if (downY <= (bottomEdge - bottomZone)) { return null }
            return startBottomBarSwipe()
        }
        fun checkBottomZoneHit(): Boolean? {
            if (bottomBarEnabled == false) { return null }
            if (bottomBarHit == true) { return startBottomBarSwipe() }
            downY = wa.gestureState.touchDownY
            val webBody = wa.pageState.webBody
            if (webBody != null) {
                if (MainConst.isApi30 == false) {
                    bottomEdge = webBody.rectBottom + wa.barsState.contentTop
                    return checkBelowBottomZone()
                }
                bottomEdge = webBody.rectBottom
                return checkBelowBottomZone()
            }
            bottomEdge = 0
            return checkBelowBottomZone()
        }
        fun pickBottomBarItem(): Boolean? {
            if (onBottomBar == false) { return checkBottomZoneHit() }
            return checkBottomZoneHit()
        }
        fun noBottomBarHit(): Boolean? {
            bottomBarHit = false
            return pickBottomBarItem()
        }
        fun checkBottomBarButton(): Boolean? {
            if (portraitBarTouched == false) { return noBottomBarHit() }
            bottomBarHit = true
            return pickBottomBarItem()
        }
        fun measureBottomZone(): Boolean? {
            if (landscape == false) {
                bottomZone = ZoneSettings.portAreaBot.value + MainApp.dp4
                if (bottomBarEnabled == false) { return noBottomBarHit() }
                wa.barsState.bottomBarView?.let { bottomBarView ->
                    portraitBarTouched = bottomBarView.barTouched
                    return checkBottomBarButton()
                }
                portraitBarTouched = false
                return checkBottomBarButton()
            }
            bottomZone = ZoneSettings.landAreaBot.value + MainApp.dp4
            bottomBarHit = onBottomBar
            return pickBottomBarItem()
        }
        fun notOnBottomBar(): Boolean? {
            onBottomBar = false
            return measureBottomZone()
        }
        fun checkOnBottomBar(): Boolean? {
            if (onBottomBarButton == false) { return notOnBottomBar() }
            onBottomBar = true
            return measureBottomZone()
        }
        fun checkBottomBarTouched(): Boolean? {
            if (bottomBarEnabled == false) { return notOnBottomBar() }
            val bar = wa.barsState.bottomBarView
            bottomBar = bar
            if (bar != null) {
                onBottomBarButton = bar.barTouched
                return checkOnBottomBar()
            }
            onBottomBarButton = false
            return checkOnBottomBar()
        }
        fun enableBottomBar(): Boolean? {
            bottomBarEnabled = true
            return checkBottomBarTouched()
        }
        if (wa.videoState.isVideoHost == true) {
            if (wa.pageState.barOffset == 0) { return enableBottomBar() }
            bottomBarEnabled = false
            return checkBottomBarTouched()
        }
        return enableBottomBar()
    }

    /** Touch-down on the top bar (`ca` 1) or in a page zone: left / right edge (3 / 4) or the middle (5). */
    private fun checkTopBarAndPageZones(): Boolean? {
        var downY: Float = 0f
        var topInset: Int = 0
        var topZoneHeight: Int = 0
        var topBar: MyBarView? = null
        var onTopBarButton: Boolean = false
        var cutoutInset: Int = 0
        var leftZoneWidth: Int = 0
        var leftZoneEnd: Int = 0
        var rightZoneWidth: Int = 0
        var downX2: Float = 0f
        fun startTopBarSwipe(): Boolean? {
            val topBarAction: Int = ZoneSettings.gesTop.value
            if (topBarAction != 0) {
                if (topBarAction != 1) { return handled }
                val tabs: ArrayList<WebTabItem?>? = wa.tabsState.tabItems
                if (tabs == null) { return handled }
                if (tabs.size < 2) { return handled }
                wa.gestureState.gestureMode = 1
                wa.gestureState.gestureZone = 1
                wa.barsState.barTouchDown = true
                return handled
            }
            wa.gestureState.gestureMode = 0
            wa.gestureState.gestureZone = 1
            wa.barsState.barTouchDown = true
            return handled
        }
        fun startLeftZoneSwipe(): Boolean? {
            if (ZoneSettings.gesLeft.value != 0) {
                if (wa.topBarModeHidden() == false) {
                    if (ZoneSettings.gesLeft.value != 1) { return handled }
                    val tabs: ArrayList<WebTabItem?>? = wa.tabsState.tabItems
                    if (tabs == null) { return handled }
                    if (tabs.size < 2) { return handled }
                    if (ZtwoSettings.tabLoop.value == false) {
                        if (wa.currentTabIndex <= 0) { return handled }
                        wa.gestureState.gestureMode = 1
                        wa.gestureState.gestureZone = 3
                        wa.barsState.barTouchDown = true
                        return handled
                    }
                    wa.gestureState.gestureMode = 1
                    wa.gestureState.gestureZone = 3
                    wa.barsState.barTouchDown = true
                    return handled
                }
                wa.gestureState.gestureMode = 0
                wa.gestureState.gestureZone = 3
                wa.barsState.barTouchDown = true
                wa.gestureState.edgeTouchActive = true
                return handled
            }
            wa.gestureState.gestureMode = 0
            wa.gestureState.gestureZone = 3
            wa.barsState.barTouchDown = true
            return handled
        }
        fun startRightZoneSwipe(): Boolean? {
            if (ZoneSettings.gesRight.value != 0) {
                if (wa.bottomBarModeHidden() == false) {
                    if (ZoneSettings.gesRight.value != 1) { return handled }
                    val tabs: ArrayList<WebTabItem?>? = wa.tabsState.tabItems
                    if (tabs == null) { return handled }
                    if (tabs.size < 2) { return handled }
                    if (ZtwoSettings.tabLoop.value == false) {
                        if (wa.currentTabIndex >= (tabs.size - 1)) { return handled }
                        wa.gestureState.gestureMode = 1
                        wa.gestureState.gestureZone = 4
                        wa.barsState.barTouchDown = true
                        return handled
                    }
                    wa.gestureState.gestureMode = 1
                    wa.gestureState.gestureZone = 4
                    wa.barsState.barTouchDown = true
                    return handled
                }
                wa.gestureState.gestureMode = 0
                wa.gestureState.gestureZone = 4
                wa.barsState.barTouchDown = true
                wa.gestureState.edgeTouchActive = true
                return handled
            }
            wa.gestureState.gestureMode = 0
            wa.gestureState.gestureZone = 4
            wa.barsState.barTouchDown = true
            return handled
        }
        fun checkRightAndMiddleZones(): Boolean? {
            val rightZoneStart: Int = (wa.pageState.webBody ?: return handled).rectEnd - rightZoneWidth
            downX2 = wa.tabsState.touchDownX
            if (downX2 > (rightZoneStart - MainApp.dp10)) {
                if (downX2 <= rightZoneStart) { return handled }
                if (ReadSettings.guideGesture.value == false) { return startRightZoneSwipe() }
                wa.showGestureGuide()
                return startRightZoneSwipe()
            }
            val middleZoneAction: Int = ZoneSettings.gesCenter.value
            if (middleZoneAction != 0) {
                if (middleZoneAction != 1) { return handled }
                val tabs: ArrayList<WebTabItem?>? = wa.tabsState.tabItems
                if (tabs == null) { return handled }
                if (tabs.size < 2) { return handled }
                wa.gestureState.gestureMode = 1
                wa.gestureState.gestureZone = 5
                if (wa.onStartPage == false) {
                    if (wa.pageState.pageUrl.isNullOrEmpty() == false) {
                        wa.barsState.barTouchDown = middleTabSwipeOnStart
                        return handled
                    }
                    middleTabSwipeOnStart = true
                    wa.barsState.barTouchDown = middleTabSwipeOnStart
                    return handled
                }
                middleTabSwipeOnStart = true
                wa.barsState.barTouchDown = middleTabSwipeOnStart
                return handled
            }
            wa.gestureState.gestureMode = 0
            wa.gestureState.gestureZone = 5
            if (wa.onStartPage == false) {
                if (wa.pageState.pageUrl.isNullOrEmpty() == false) {
                    wa.barsState.barTouchDown = middleSwipeOnStart
                    return handled
                }
                middleSwipeOnStart = true
                wa.barsState.barTouchDown = middleSwipeOnStart
                return handled
            }
            middleSwipeOnStart = true
            wa.barsState.barTouchDown = middleSwipeOnStart
            return handled
        }
        fun checkLeftZone(): Boolean? {
            leftZoneEnd = (wa.pageState.webBody ?: return handled).rectStart + leftZoneWidth
            val downX: Float = wa.tabsState.touchDownX
            if (downX < (MainApp.dp10 + leftZoneEnd)) {
                if (downX >= leftZoneEnd) { return handled }
                if (ReadSettings.guideGesture.value == false) { return startLeftZoneSwipe() }
                wa.showGestureGuide()
                return startLeftZoneSwipe()
            }
            if (landscape == false) {
                rightZoneWidth = ZoneSettings.portAreaRight.value
                return checkRightAndMiddleZones()
            }
            rightZoneWidth = maxOf(ZoneSettings.landAreaRight.value, TtsSettings.webLand2.value) - cutoutInset
            return checkRightAndMiddleZones()
        }
        fun measureSideZones(): Boolean? {
            if (onTopBarButton == true) { return startTopBarSwipe() }
            if (wa.currentPage == null) { return handled }
            if (landscape == false) {
                leftZoneWidth = ZoneSettings.portAreaLeft.value
                cutoutInset = 0
                return checkLeftZone()
            }
            cutoutInset = ScreenUtil.viewScreenX(wa.pageState.webBody)
            leftZoneWidth = maxOf(ZoneSettings.landAreaLeft.value, TtsSettings.webLand.value) + cutoutInset
            return checkLeftZone()
        }
        fun checkTopBarTouch(): Boolean? {
            if (downY < (topInset + topZoneHeight)) { return startTopBarSwipe() }
            val bar = wa.barsState.topBarView
            topBar = bar
            if (bar != null) {
                onTopBarButton = bar.barTouched
                return measureSideZones()
            }
            onTopBarButton = false
            return measureSideZones()
        }
        downY = wa.gestureState.touchDownY
        topInset = wa.barsState.contentTop
        if (landscape == false) {
            topZoneHeight = ZoneSettings.portAreaTop.value
            return checkTopBarTouch()
        }
        topZoneHeight = ZoneSettings.landAreaTop.value
        return checkTopBarTouch()
    }
}
