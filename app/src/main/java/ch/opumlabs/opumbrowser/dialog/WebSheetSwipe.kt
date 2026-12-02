package ch.opumlabs.opumbrowser.dialog

import ch.opumlabs.opumbrowser.pref.store.ZoneSettings
import android.view.MotionEvent
import ch.opumlabs.opumbrowser.main.MainApp
import kotlin.math.abs
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

/**
 * Edge-swipe navigation in the web sheet: where the touch started, which way it is going, and whether it already moved far enough to drag the back / forward arrow. Held by [DialogWebView.swipe].
 */
class WebSheetSwipe(private val sheet: DialogWebView) {
    var swipeState: Int = 0
    var swipeDir: Int = 0
    var swipeEdge: Int = 0
    var swipeMoved: Boolean = false
    var moveCountX: Int = 0
    var moveCountY: Int = 0
    var swipeStarted: Boolean = false
    var touchX: Float = 0f
    var touchY: Float = 0f
    var lastY: Float = 0f

    private fun swipeReset() {
        swipeState = 2
        swipeDir = 0
        swipeEdge = 0
        swipeMoved = false
        moveCountX = 0
        moveCountY = 0
        swipeStarted = false
    }

    fun swipeDown(ev: MotionEvent) {
        swipeReset()
        if (sheet.page == null) {
            return
        }
        touchX = ev.x
        touchY = ev.y
        lastY = touchY
        val left = ZoneSettings.portAreaLeft.value
        if (touchX < MainApp.dp10 + left) {
            if (touchX < left && ZoneSettings.gesLeft.value == 0) {
                swipeState = 0
                swipeDir = 1
                swipeMoved = true
            }
            return
        }
        val right = ZoneSettings.portAreaRight.value
        val frame = sheet.dialogFrame ?: return
        if (touchX > frame.width - (MainApp.dp10 + right)) {
            if (touchX > frame.width - right && ZoneSettings.gesRight.value == 0) {
                swipeState = 0
                swipeDir = 2
                swipeMoved = true
            }
            return
        }
        if (ZoneSettings.gesCenter.value == 0) {
            swipeState = 0
            swipeDir = 3
            swipeMoved = sheet.pageUrl.isNullOrEmpty()
        }
    }

    private fun swipeCancel() {
        swipeState = 2
        swipeDir = 0
    }

    fun swipeMove(ev: MotionEvent, rtl: Boolean) {
        val touchX = ev.x
        val lastY = ev.y
        val slop = MainApp.dp10.toFloat()
        if (lastY - this.lastY > slop) {
            this.lastY = lastY
            sheet.upViewShown = !(sheet.scrollBarView?.dragging == true)
        } else if (this.lastY - lastY > slop) {
            this.lastY = lastY
            sheet.upViewShown = sheet.scrollBarView?.dragging == true
        }
        if (swipeDir == 0) {
            return
        }
        val touch = sheet.touchSlop
        if (swipeEdge == 0) {
            val web = sheet.page ?: return
            if (!swipeMoved) {
                if (web.hasScrolled) {
                    if (swipeDir == 3) {
                        swipeCancel()
                        return
                    }
                    moveCountY++
                    if (moveCountY > 2) {
                        swipeCancel()
                        return
                    }
                }
            } else if (sheet.scrollBarView?.dragging == true) {
                swipeCancel()
                return
            }
            if (!swipeStarted) {
                if (swipeMoved) {
                    if (abs(touchX - this.touchX) > touch) {
                        swipeStarted = true
                        moveCountY = 0
                    }
                } else {
                    val moves: Int
                    if (web.isOverScrolled()) {
                        moveCountX++
                        moveCountY = 0
                        moves = moveCountX
                    } else {
                        moveCountX = 0
                        moves = 0
                    }
                    swipeStarted = if (swipeDir == 3) moves > 2 else moves > 0
                }
            } else {
                if (touchX > this.touchX) {
                    if ((swipeDir == 1 || swipeDir == 3) && swipeState == 0 && !(if (rtl) web.canGoForward() else web.canGoBack())) {
                        swipeCancel()
                        return
                    }
                } else if ((swipeDir == 2 || swipeDir == 3) && swipeState == 0 && !(if (rtl) web.canGoBack() else web.canGoForward())) {
                    swipeCancel()
                    return
                }
                swipeEdge = (if (touchX > this.touchX) 1 else 2)
                this.touchX = touchX
                touchY = lastY
            }
        }
        if (swipeEdge == 0 || sheet.page == null) {
            return
        }
        sheet.page?.swipeTouch = true
        if (swipeState != 0) {
            return
        }
        if (swipeEdge == 1) {
            val left = sheet.naviLeft
            if (left != null && (left.isIdle() || (touchX > this.touchX && abs(lastY - touchY) < touch))) {
                left.onScroll(this.touchX, touchX)
            }
        } else {
            val navRight = sheet.naviRight
            if (navRight != null && (navRight.isIdle() || (touchX < this.touchX && abs(lastY - touchY) < touch))) {
                navRight.onScroll(this.touchX, touchX)
            }
        }
    }

    fun swipeUp(rtl: Boolean) {
        if (sheet.page == null) {
            return
        }
        if (swipeState == 0) {
            if (swipeEdge == 1 && sheet.naviLeft?.isOut() == true) {
                if (rtl) {
                    sheet.navForward()
                } else {
                    sheet.navBack()
                }
            } else if (swipeEdge == 2 && sheet.naviRight?.isOut() == true) {
                if (rtl) {
                    sheet.navBack()
                } else {
                    sheet.navForward()
                }
            } else {
                sheet.startNavi(false, false)
            }
        }
        swipeReset()
        if (sheet.naviLeft != null) {
            sheet.naviLeft?.hide()
        }
        if (sheet.naviRight != null) {
            sheet.naviRight?.hide()
        }
        if (sheet.scrollBarView != null) {
            sheet.scrollBarView?.restartTimer()
        }
    }
}
