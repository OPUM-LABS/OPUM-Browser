package ch.opumlabs.opumbrowser.zoom

import android.content.Context
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.VelocityTracker
import android.view.ViewConfiguration
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

abstract class ZoomGestureDetector {
    var gestureListener: OnGestureListener? = null

    internal class FroyoDetector(context: Context) : ZoomGestureDetector() {
        var activePointerId: Int = -1
        var activePointerIndex: Int = 0
        var scaleDetector: ScaleGestureDetector
        var lastTouchX: Float = 0f
        var lastTouchY: Float = 0f
        var touchSlop: Float
        var minFlingVelocity: Float
        var velocityTracker: VelocityTracker? = null
        var isDragging: Boolean = false

        private fun scaleListener(): ScaleGestureDetector.OnScaleGestureListener {
            return object : ScaleGestureDetector.OnScaleGestureListener {
                override fun onScale(scaleGestureDetector: ScaleGestureDetector): Boolean {
                    gestureListener?.onScale(
                        scaleGestureDetector.scaleFactor,
                        scaleGestureDetector.focusX,
                        scaleGestureDetector.focusY
                    )
                    return true
                }

                override fun onScaleBegin(scaleGestureDetector: ScaleGestureDetector): Boolean {
                    return true
                }

                override fun onScaleEnd(scaleGestureDetector: ScaleGestureDetector) {
                }
            }
        }

        init {
            val scaleListener = scaleListener()
            val viewConfiguration = ViewConfiguration.get(context)
            this.minFlingVelocity = viewConfiguration.scaledMinimumFlingVelocity.toFloat()
            this.touchSlop = viewConfiguration.scaledTouchSlop.toFloat()
            this.scaleDetector = ScaleGestureDetector(context, scaleListener)
        }
        override fun onTouch(motionEvent: MotionEvent) {
            var lastTouchX: Float
            var lastTouchY: Float
            var newLastTouchX: Float
            var newLastTouchY: Float
            var touchX: Float
            var touchY: Float
            scaleDetector.onTouchEvent(motionEvent)
            val action = motionEvent.actionMasked
            if (action != MotionEvent.ACTION_DOWN) {
                if (action == MotionEvent.ACTION_UP) {
                    this.activePointerId = -1
                    if (this.isDragging && this.velocityTracker != null) {
                        try {
                            newLastTouchX = motionEvent.getX(activePointerIndex)
                        } catch (_: Exception) {
                            newLastTouchX = motionEvent.x
                        }
                        this.lastTouchX = newLastTouchX
                        try {
                            newLastTouchY = motionEvent.getY(activePointerIndex)
                        } catch (_: Exception) {
                            newLastTouchY = motionEvent.y
                        }
                        this.lastTouchY = newLastTouchY
                        this.velocityTracker?.addMovement(motionEvent)
                        this.velocityTracker?.computeCurrentVelocity(1000)
                        val xVelocity = this.velocityTracker?.getXVelocity() ?: 0.0f
                        val yVelocity = this.velocityTracker?.getYVelocity() ?: 0.0f
                        if (max(abs(xVelocity), abs(yVelocity)) >= minFlingVelocity) {
                            gestureListener?.onFling(-xVelocity, -yVelocity)
                        }
                    }
                    this.velocityTracker?.let { velocityTracker ->
                        velocityTracker.recycle()
                        this.velocityTracker = null
                    }
                } else if (action == MotionEvent.ACTION_MOVE) {
                    try {
                        touchX = motionEvent.getX(activePointerIndex)
                    } catch (_: Exception) {
                        touchX = motionEvent.x
                    }
                    try {
                        touchY = motionEvent.getY(activePointerIndex)
                    } catch (_: Exception) {
                        touchY = motionEvent.y
                    }
                    val dx = touchX - this.lastTouchX
                    val dy = touchY - this.lastTouchY
                    var isDragging = this.isDragging
                    if (!isDragging) {
                        val newIsDragging = sqrt(((dy * dy) + (dx * dx)).toDouble()) >= (touchSlop.toDouble())
                        this.isDragging = newIsDragging
                        isDragging = newIsDragging
                    }
                    if (isDragging) {
                        gestureListener?.onDrag(dx, dy)
                        this.lastTouchX = touchX
                        this.lastTouchY = touchY
                        this.velocityTracker?.addMovement(motionEvent)
                    }
                } else if (action == MotionEvent.ACTION_CANCEL) {
                    this.activePointerId = -1
                    this.velocityTracker?.let { velocityTracker ->
                        velocityTracker.recycle()
                        this.velocityTracker = null
                    }
                } else if (action == MotionEvent.ACTION_POINTER_UP) {
                    val upIndex = (motionEvent.action and 65280) shr 8
                    if (motionEvent.getPointerId(upIndex) == this.activePointerId) {
                        val pointerIndex = if (upIndex != 0) 0 else 1
                        this.activePointerId = motionEvent.getPointerId(pointerIndex)
                        this.lastTouchX = motionEvent.getX(pointerIndex)
                        this.lastTouchY = motionEvent.getY(pointerIndex)
                    }
                }
            } else {
                this.activePointerId = motionEvent.getPointerId(0)
                val velocityTrackerObtain = VelocityTracker.obtain()
                this.velocityTracker = velocityTrackerObtain
                velocityTrackerObtain.addMovement(motionEvent)
                try {
                    lastTouchX = motionEvent.getX(activePointerIndex)
                } catch (_: Exception) {
                    lastTouchX = motionEvent.x
                }
                this.lastTouchX = lastTouchX
                try {
                    lastTouchY = motionEvent.getY(activePointerIndex)
                } catch (_: Exception) {
                    lastTouchY = motionEvent.y
                }
                this.lastTouchY = lastTouchY
                this.isDragging = false
            }
            val activePointerId = this.activePointerId
            activePointerIndex = motionEvent.findPointerIndex(if (activePointerId != -1) activePointerId else 0)
        }
    }

    interface OnGestureListener {
        fun onScale(scale: Float, focusX: Float, focusY: Float)

        fun onDrag(dx: Float, dy: Float)

        fun onFling(velocityX: Float, velocityY: Float)
    }

    abstract fun onTouch(motionEvent: MotionEvent)
}
