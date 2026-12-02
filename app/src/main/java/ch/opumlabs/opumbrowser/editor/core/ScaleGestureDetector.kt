package ch.opumlabs.opumbrowser.editor.core

import android.view.MotionEvent
import android.view.View

class ScaleGestureDetector(var listener: OnScaleGestureListener?) {
    var gestureInProgress: Boolean = false
    var prevEvent: MotionEvent? = null
    var currEvent: MotionEvent? = null
    val currSpanVector: Vector2D = Vector2D()
    var focusX: Float = 0f
    var focusY: Float = 0f
    var prevFingerDiffX: Float = 0f
    var prevFingerDiffY: Float = 0f
    var currFingerDiffX: Float = 0f
    var currFingerDiffY: Float = 0f
    var currLen: Float = 0f
    var prevLen: Float = 0f
    var scaleFactor: Float = 0f
    var currPressure: Float = 0f
    var prevPressure: Float = 0f
    var invalidGesture: Boolean = false
    var activeId0: Int = 0
    var activeId1: Int = 0
    var active0MostRecent: Boolean = false

    interface OnScaleGestureListener

    open class SimpleOnScaleGestureListener : OnScaleGestureListener

    fun reset() {
        prevEvent?.let { motionEvent ->
            motionEvent.recycle()
            prevEvent = null
        }
        this.currEvent?.let { currEvent ->
            currEvent.recycle()
            this.currEvent = null
        }
        gestureInProgress = false
        activeId0 = -1
        activeId1 = -1
        invalidGesture = false
    }

    fun setContext(view: View?, motionEvent: MotionEvent) {
        val currEvent = this.currEvent
        currEvent?.recycle()
        this.currEvent = MotionEvent.obtain(motionEvent)
        currLen = -1.0f
        prevLen = -1.0f
        scaleFactor = -1.0f
        val vector2D = currSpanVector
        vector2D.set(0.0f, 0.0f)
        val prevEvent = this.prevEvent
        if (prevEvent == null) {
            invalidGesture = true
            return
        }
        val prevIndex = prevEvent.findPointerIndex(activeId0)
        val findPointerIndex = prevEvent.findPointerIndex(activeId1)
        val currIndex = motionEvent.findPointerIndex(activeId0)
        val currIndex1 = motionEvent.findPointerIndex(activeId1)
        if (prevIndex < 0 || findPointerIndex < 0 || currIndex < 0 || currIndex1 < 0) {
            invalidGesture = true
            return
        }
        val x = prevEvent.getX(prevIndex)
        val y = prevEvent.getY(prevIndex)
        val prevFingerDiffX = prevEvent.getX(findPointerIndex)
        val prevFingerDiffY = prevEvent.getY(findPointerIndex)
        val x3 = motionEvent.getX(currIndex)
        val y3 = motionEvent.getY(currIndex)
        val currFingerDiffX = motionEvent.getX(currIndex1) - x3
        val currFingerDiffY = motionEvent.getY(currIndex1) - y3
        vector2D.set(currFingerDiffX, currFingerDiffY)
        this.prevFingerDiffX = prevFingerDiffX - x
        this.prevFingerDiffY = prevFingerDiffY - y
        this.currFingerDiffX = currFingerDiffX
        this.currFingerDiffY = currFingerDiffY
        focusX = (currFingerDiffX * 0.5f) + x3
        focusY = (currFingerDiffY * 0.5f) + y3
        motionEvent.eventTime
        prevEvent.eventTime
        currPressure =
            motionEvent.getPressure(currIndex1) + motionEvent.getPressure(currIndex)
        prevPressure = prevEvent.getPressure(findPointerIndex) + prevEvent.getPressure(
            prevIndex
        )
    }

    companion object {
        @JvmStatic
        fun findNewActiveIndex(activeId: Int, actionIndex: Int, motionEvent: MotionEvent): Int {
            val pointerCount = motionEvent.pointerCount
            val activeIndex = motionEvent.findPointerIndex(activeId)
            for (index in 0..<pointerCount) {
                if (index != actionIndex && index != activeIndex) {
                    return index
                }
            }
            return -1
        }
    }
}
