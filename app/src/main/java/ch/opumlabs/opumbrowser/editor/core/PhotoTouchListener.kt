package ch.opumlabs.opumbrowser.editor.core

import android.graphics.PointF
import android.view.GestureDetector
import android.view.GestureDetector.SimpleOnGestureListener
import android.view.MotionEvent
import android.view.View
import android.view.View.OnTouchListener
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.appcompat.widget.AppCompatTextView
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.R
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import ch.opumlabs.opumbrowser.main.ScreenUtil

class PhotoTouchListener : OnTouchListener {
    var touchSlop: Float = 0f
    var scaleDetector: ScaleGestureDetector? = null
    var tapDetector: GestureDetector? = null
    var objectListener: PhotoObjectListener? = null
    var deleteView: ImageView? = null
    var heldObject: ObjHolder? = null
    var touching: Boolean = false
    var longPressed: Boolean = false
    var activePointerId: Int = 0
    var multiTouch: Boolean = false
    var startTransX: Float = 0f
    var startTransY: Float = 0f
    var prevX: Float = 0f
    var prevY: Float = 0f

    internal inner class ScaleListener : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        var floatValue: Float = 0f
        var floatValue2: Float = 0f
        val spanVector: Vector2D = Vector2D()

        fun onScale(scaleGestureDetector: ScaleGestureDetector) {
            floatValue = scaleGestureDetector.focusX
            floatValue2 = scaleGestureDetector.focusY
            spanVector.set(scaleGestureDetector.currSpanVector)
        }
    }

    internal inner class AddTextViewGestures : SimpleOnGestureListener() {
        override fun onLongPress(e: MotionEvent) {
            val photoTouchListener = this@PhotoTouchListener
            val photoObjectListener: PhotoObjectListener? = photoTouchListener.objectListener
            if (!photoTouchListener.touching || photoTouchListener.longPressed || photoTouchListener.multiTouch || photoObjectListener == null) {
                return
            }
            val held = photoTouchListener.heldObject
            if (held == null || photoObjectListener.holding) {
                return
            }
            photoObjectListener.onEditText(held)
        }

        override fun onSingleTapUp(e: MotionEvent): Boolean {
            val photoTouchListener = this@PhotoTouchListener
            val held: ObjHolder? = photoTouchListener.heldObject
            if (photoTouchListener.touching && photoTouchListener.objectListener != null && held != null) {
                val imageView = held.imageView ?: return true
                val visibility = imageView.visibility
                val frameLayout = held.borderFrame ?: return true
                if (visibility == View.VISIBLE) {
                    frameLayout.setBackgroundResource(0)
                    held.imageView?.setVisibility(View.GONE)
                    return true
                }
                frameLayout.setBackgroundResource(R.drawable.text_border)
                held.imageView?.setVisibility(View.VISIBLE)
            }
            return true
        }
    }

    private fun objectTouched() {
        objectListener?.onObjectHeld(heldObject, false)
    }

    class ObjHolder {
        var frame: FrameLayout? = null
        var borderFrame: FrameLayout? = null
        var appCompatTextView: AppCompatTextView? = null
        var imageView: ImageView? = null
    }

    /** What the touch handling needs from the editor for the text object it moves. */
    interface PhotoObjectListener {
        /** The object is a held (non-editable) text. */
        val holding: Boolean

        /** The editor is busy with another object. */
        val editorBusy: Boolean

        fun onObjectHeld(objHolder: ObjHolder?, held: Boolean)

        /** A tap on a text: reopen it in the text editor. */
        fun onEditText(holder: ObjHolder)
    }

    private class TransformInfo {
        var deltaX: Float = 0f
        var deltaY: Float = 0f
        var pivotX: Float = 0f
        var pivotY: Float = 0f
        var deltaScale: Float = 0f
        var deltaAngle: Float = 0f
    }

    override fun onTouch(view: View?, event: MotionEvent): Boolean {
        var touching: Boolean
        var found: Boolean
        val imageView = deleteView
        val photoObjectListener = objectListener
        val scaleGestureDetector = scaleDetector ?: return false
        val onScaleGestureListener = scaleGestureDetector.listener
        val actionMasked = event.actionMasked
        if (actionMasked == MotionEvent.ACTION_DOWN) {
            scaleGestureDetector.reset()
        }
        if (scaleGestureDetector.invalidGesture) {
            touching = false
        } else {
            if (scaleGestureDetector.gestureInProgress) {
                if (actionMasked == MotionEvent.ACTION_UP) {
                    touching = false
                    scaleGestureDetector.reset()
                } else if (actionMasked == MotionEvent.ACTION_MOVE) {
                    scaleGestureDetector.setContext(view, event)
                    if (scaleGestureDetector.currPressure / scaleGestureDetector.prevPressure > 0.67f) {
                        val scaleListener = onScaleGestureListener as ScaleListener
                        if (this.touching) {
                            val transformInfo = TransformInfo()
                            val floatValue = scaleListener.floatValue
                            transformInfo.deltaX = floatValue
                            val newDeltaY = scaleListener.floatValue2
                            transformInfo.deltaY = newDeltaY
                            transformInfo.pivotX = scaleGestureDetector.focusX - floatValue
                            transformInfo.pivotY = scaleGestureDetector.focusY - newDeltaY
                            var scaleFactor = scaleGestureDetector.scaleFactor
                            if (scaleFactor == -1.0f) {
                                var currLen = scaleGestureDetector.currLen
                                if (currLen == -1.0f) {
                                    val currFingerDiffX = scaleGestureDetector.currFingerDiffX
                                    val currFingerDiffY = scaleGestureDetector.currFingerDiffY
                                    currLen = sqrt(((currFingerDiffY * currFingerDiffY) + (currFingerDiffX * currFingerDiffX)).toDouble()).toFloat()
                                    scaleGestureDetector.currLen = currLen
                                }
                                var prevLen = scaleGestureDetector.prevLen
                                if (prevLen == -1.0f) {
                                    val prevFingerDiffX = scaleGestureDetector.prevFingerDiffX
                                    val prevFingerDiffY = scaleGestureDetector.prevFingerDiffY
                                    prevLen = sqrt(((prevFingerDiffY * prevFingerDiffY) + (prevFingerDiffX * prevFingerDiffX)).toDouble()).toFloat()
                                    scaleGestureDetector.prevLen = prevLen
                                }
                                scaleFactor = currLen / prevLen
                                scaleGestureDetector.scaleFactor = scaleFactor
                            }
                            transformInfo.deltaScale = scaleFactor
                            val vector2D = scaleListener.spanVector
                            val currSpanVector = scaleGestureDetector.currSpanVector
                            val x1 = (vector2D as PointF).x
                            val y1 = (vector2D as PointF).y
                            val length1 = sqrt(((y1 * y1) + (x1 * x1)).toDouble()).toFloat()
                            (vector2D as PointF).x /= length1
                            (vector2D as PointF).y /= length1
                            val x2 = (currSpanVector as PointF).x
                            val y2 = (currSpanVector as PointF).y
                            val length = sqrt(((y2 * y2) + (x2 * x2)).toDouble()).toFloat()
                            val unitX = (currSpanVector as PointF).x / length
                            (currSpanVector as PointF).x = unitX
                            val unitY = (currSpanVector as PointF).y / length
                            (currSpanVector as PointF).y = unitY
                            touching = false
                            transformInfo.deltaAngle = ((atan2(
                                unitY.toDouble(),
                                unitX.toDouble()
                            ) - atan2(
                                (vector2D as PointF).y.toDouble(),
                                (vector2D as PointF).x.toDouble()
                            )) * 57.29577951308232).toFloat()
                            if (view != null) {
                                val deltaX = transformInfo.deltaX
                                val deltaY = transformInfo.deltaY
                                if (view.pivotX != deltaX || view.pivotY != deltaY) {
                                    val originBefore = floatArrayOf(0.0f, 0.0f)
                                    view.matrix.mapPoints(originBefore)
                                    view.pivotX = deltaX
                                    view.pivotY = deltaY
                                    val originAfter = floatArrayOf(0.0f, 0.0f)
                                    view.matrix.mapPoints(originAfter)
                                    val dx = originAfter[0] - originBefore[0]
                                    val dy = originAfter[1] - originBefore[1]
                                    view.translationX = view.translationX - dx
                                    view.translationY = view.translationY - dy
                                }
                                adjustTranslation(view, transformInfo.pivotX, transformInfo.pivotY)
                                val newScale = max(0.5f, min(10.0f, view.scaleX * transformInfo.deltaScale))
                                view.scaleX = newScale
                                view.scaleY = newScale
                                var rotation = view.rotation + transformInfo.deltaAngle
                                if (rotation > 180.0f) {
                                    rotation -= 360.0f
                                } else if (rotation < -180.0f) {
                                    rotation += 360.0f
                                }
                                view.rotation = rotation
                            }
                        }
                    }
                } else if (actionMasked == MotionEvent.ACTION_CANCEL) {
                    scaleGestureDetector.reset()
                } else if (actionMasked == MotionEvent.ACTION_POINTER_DOWN) {
                    var firstPointerId = scaleGestureDetector.activeId0
                    val activeId = scaleGestureDetector.activeId1
                    scaleGestureDetector.reset()
                    scaleGestureDetector.prevEvent = MotionEvent.obtain(event)
                    if (!scaleGestureDetector.active0MostRecent) {
                        firstPointerId = activeId
                    }
                    scaleGestureDetector.activeId0 = firstPointerId
                    scaleGestureDetector.activeId1 = event.getPointerId(event.actionIndex)
                    scaleGestureDetector.active0MostRecent = false
                    if (event.findPointerIndex(scaleGestureDetector.activeId0) < 0 || scaleGestureDetector.activeId0 == scaleGestureDetector.activeId1) {
                        scaleGestureDetector.activeId0 = event.getPointerId(
                            ScaleGestureDetector.findNewActiveIndex(
                                scaleGestureDetector.activeId1,
                                -1,
                                event
                            )
                        )
                    }
                    scaleGestureDetector.setContext(view, event)
                    (onScaleGestureListener as ScaleListener).onScale(scaleGestureDetector)
                    scaleGestureDetector.gestureInProgress = true
                } else if (actionMasked == MotionEvent.ACTION_POINTER_UP) {
                    val pointerCount = event.pointerCount
                    val actionIndex = event.actionIndex
                    val pointerId = event.getPointerId(actionIndex)
                    if (pointerCount > 2) {
                        val firstPointer = scaleGestureDetector.activeId0
                        val activeId = scaleGestureDetector.activeId1
                        if (pointerId == firstPointer) {
                            val newIndex: Int =
                                ScaleGestureDetector.findNewActiveIndex(activeId, actionIndex, event)
                            if (newIndex >= 0) {
                                scaleGestureDetector.activeId0 = event.getPointerId(newIndex)
                                scaleGestureDetector.active0MostRecent = true
                                scaleGestureDetector.prevEvent = MotionEvent.obtain(event)
                                scaleGestureDetector.setContext(view, event)
                                (onScaleGestureListener as ScaleListener).onScale(scaleGestureDetector)
                                scaleGestureDetector.gestureInProgress = true
                                found = false
                            } else {
                                found = true
                            }
                        } else {
                            if (pointerId == activeId) {
                                val newIndex: Int =
                                    ScaleGestureDetector.findNewActiveIndex(firstPointer, actionIndex, event)
                                if (newIndex >= 0) {
                                    scaleGestureDetector.activeId1 = event.getPointerId(newIndex)
                                    scaleGestureDetector.active0MostRecent = false
                                    scaleGestureDetector.prevEvent = MotionEvent.obtain(event)
                                    scaleGestureDetector.setContext(view, event)
                                    (onScaleGestureListener as ScaleListener).onScale(
                                        scaleGestureDetector
                                    )
                                    scaleGestureDetector.gestureInProgress = true
                                } else {
                                    found = true
                                }
                            }
                            found = false
                        }
                        scaleGestureDetector.prevEvent?.recycle()
                        scaleGestureDetector.prevEvent = MotionEvent.obtain(event)
                        scaleGestureDetector.setContext(view, event)
                    } else {
                        found = true
                    }
                    if (found) {
                        scaleGestureDetector.setContext(view, event)
                        var activeId = scaleGestureDetector.activeId0
                        if (pointerId == activeId) {
                            activeId = scaleGestureDetector.activeId1
                        }
                        val focusIndex = event.findPointerIndex(activeId)
                        scaleGestureDetector.focusX = event.getX(focusIndex)
                        scaleGestureDetector.focusY = event.getY(focusIndex)
                        scaleGestureDetector.reset()
                        scaleGestureDetector.activeId0 = activeId
                        scaleGestureDetector.active0MostRecent = true
                    }
                }
            } else if (actionMasked == MotionEvent.ACTION_DOWN) {
                scaleGestureDetector.activeId0 = event.getPointerId(0)
                scaleGestureDetector.active0MostRecent = true
            } else if (actionMasked == MotionEvent.ACTION_UP) {
                scaleGestureDetector.reset()
            } else if (actionMasked == MotionEvent.ACTION_POINTER_DOWN) {
                scaleGestureDetector.prevEvent?.recycle()
                scaleGestureDetector.prevEvent = MotionEvent.obtain(event)
                val actionIndex = event.actionIndex
                val index = event.findPointerIndex(scaleGestureDetector.activeId0)
                val pointerId = event.getPointerId(actionIndex)
                scaleGestureDetector.activeId1 = pointerId
                if (index < 0 || index == actionIndex) {
                    scaleGestureDetector.activeId0 = event.getPointerId(
                        ScaleGestureDetector.findNewActiveIndex(
                            pointerId,
                            -1,
                            event
                        )
                    )
                }
                scaleGestureDetector.active0MostRecent = false
                scaleGestureDetector.setContext(view, event)
                (onScaleGestureListener as ScaleListener).onScale(scaleGestureDetector)
                scaleGestureDetector.gestureInProgress = true
            }
            touching = false
        }
        tapDetector?.onTouchEvent(event)
        val action = event.action
        val rawX = event.rawX.toInt()
        val rawY = event.rawY.toInt()
        val maskedAction = event.actionMasked and action
        if (maskedAction == 0) {
            if (photoObjectListener == null) {
                return false
            }
            if (photoObjectListener.editorBusy) {
                return false
            }
            this.touching = true
            longPressed = false
            val pointerId = event.getPointerId(0)
            activePointerId = pointerId
            multiTouch = pointerId > 0
            if (view != null) {
                startTransX = view.translationX
                startTransY = view.translationY
            }
            prevX = event.x
            prevY = event.y
            view?.bringToFront()
            photoObjectListener.onObjectHeld(heldObject, true)
            return true
        }
        if (maskedAction == 1) {
            this.touching = false
            longPressed = false
            activePointerId = -1
            multiTouch = false
            if (!ScreenUtil.isInsideView(rawX, rawY, 0, imageView)) {
                view?.animate()?.translationX(startTransX)?.translationY(startTransY)
            }
            if (photoObjectListener != null && imageView != null) {
                imageView.post { objectTouched() }
            }
        } else if (maskedAction != 2) {
            if (maskedAction == 3) {
                this.touching = false
                longPressed = false
                activePointerId = -1
                multiTouch = false
                if (!ScreenUtil.isInsideView(rawX, rawY, 0, imageView)) {
                    view?.animate()?.translationX(startTransX)?.translationY(startTransY)
                }
                if (photoObjectListener != null) {
                    imageView?.post { objectTouched() }
                }
            } else {
                if (maskedAction == 5) {
                    multiTouch = true
                    return true
                }
                if (maskedAction == 6) {
                    val pointerIndex = (action and 65280) shr 8
                    if (pointerIndex == 0) {
                        this.touching = touching
                        return true
                    }
                    if (event.getPointerId(pointerIndex) == activePointerId) {
                        val newIndex = if (pointerIndex == 0) 1 else 0
                        prevX = event.getX(newIndex)
                        prevY = event.getY(newIndex)
                        activePointerId = event.getPointerId(newIndex)
                        return true
                    }
                }
            }
        } else if (this.touching) {
            if (!longPressed) {
                longPressed =
                    ScreenUtil.pointDistance(prevX, event.x, prevY, event.y) > touchSlop
            }
            val activeIndex = event.findPointerIndex(activePointerId)
            if (!scaleGestureDetector.gestureInProgress && activeIndex != -1) {
                adjustTranslation(
                    view,
                    event.getX(activeIndex) - prevX,
                    event.getY(activeIndex) - prevY
                )
                return true
            }
        }
        return true
    }

    companion object {
        @JvmStatic
        fun adjustTranslation(view: View?, pivotX: Float, pivotY: Float) {
            if (view == null) {
                return
            }
            val pivot = floatArrayOf(pivotX, pivotY)
            view.matrix.mapVectors(pivot)
            view.translationX = view.translationX + pivot[0]
            view.translationY = view.translationY + pivot[1]
        }
    }
}
