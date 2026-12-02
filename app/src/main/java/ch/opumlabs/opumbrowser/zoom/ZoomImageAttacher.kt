package ch.opumlabs.opumbrowser.zoom

import android.content.Context
import android.graphics.Matrix
import android.graphics.RectF
import android.view.GestureDetector
import android.view.GestureDetector.SimpleOnGestureListener
import android.view.MotionEvent
import android.view.View
import android.view.View.OnTouchListener
import android.view.ViewGroup
import android.view.ViewTreeObserver.OnGlobalLayoutListener
import android.widget.ImageView
import android.widget.ImageView.ScaleType
import android.widget.OverScroller
import ch.opumlabs.opumbrowser.view.MySizeFrame
import ch.opumlabs.opumbrowser.zoom.ZoomGestureDetector.FroyoDetector
import java.lang.ref.WeakReference
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

class ZoomImageAttacher : OnTouchListener, ZoomGestureDetector.OnGestureListener,
    GestureDetector.OnDoubleTapListener, OnGlobalLayoutListener {
    var lastTop: Int = 0
    var lastBottom: Int = 0
    var sizeFrame: MySizeFrame? = null
    var attachedView: ImageView? = null
    var viewRef: WeakReference<*>? = null
    var tapDetector: GestureDetector? = null
    var scaleDetector: ZoomGestureDetector? = null
    var zoomListener: AttacherListener? = null
    var doubleTapped: Boolean = false
    var blockParent: Boolean = false
    var settling: Boolean = false
    var isScaling: Boolean = false
    private var flingRunnable: FlingRunnable? = null
    var baseMatrix: Matrix
    var drawMatrixBuf: Matrix
    var suppMatrix: Matrix
    var displayRect: RectF
    var matrixValues: FloatArray
    var zoomScaleType: ScaleType?
    var allowParentIntercept: Boolean = false
    var isZoomEnabled: Boolean = false
    var scrollEdge: Int
    var lastLeft: Int = 0
    var lastRight: Int = 0

    internal inner class NoOpGestures : SimpleOnGestureListener() {
        override fun onLongPress(e: MotionEvent) {
        }
    }

    private inner class AnimatedZoomRunnable(startScale: Float, var targetScale: Float, var focalX: Float, var focalY: Float) :
        Runnable {
        var stepScale: Float = 0f

        init {
            if (startScale < targetScale) {
                this.stepScale = 1.07f
            } else {
                this.stepScale = 0.93f
            }
        }
        override fun run() {
            val imageView = viewOrRelease() ?: return
            val matrix = suppMatrix
            val stepScaleNow = this.stepScale
            val focalX = this.focalX
            val focalY = this.focalY
            matrix.postScale(stepScaleNow, stepScaleNow, focalX, focalY)
            refreshDisplay(true)
            val scale = currentScale()
            val targetScale = this.targetScale
            if ((stepScaleNow > 1.0f && scale < targetScale) || (stepScaleNow < 1.0f && targetScale < scale)) {
                imageView.postOnAnimation(this)
                return
            }
            settling = false
            val stepScale = targetScale / scale
            suppMatrix.postScale(stepScale, stepScale, focalX, focalY)
            refreshDisplay(true)
        }
    }

    interface AttacherListener {
        fun onMatrixChanged(rectF: RectF?, isZoomed: Boolean)

        fun onTouch(motionEvent: MotionEvent?, isDown: Boolean)

        fun onTap(): Boolean

        fun canScale(): Boolean

        fun onDoubleTap()
    }

    private inner class FlingRunnable(context: Context?) : Runnable {
        val overScroller = OverScroller(context)
        var currentX: Int = 0
        var currentY: Int = 0
        override fun run() {
            val imageView = viewOrRelease() ?: return
            val overScroller = this.overScroller
            if (overScroller.computeScrollOffset()) {
                val currX = overScroller.currX
                val currY = overScroller.currY
                suppMatrix.postTranslate(
                    (this.currentX - currX).toFloat(),
                    (this.currentY - currY).toFloat()
                )
                applyMatrix(currentMatrix(), true)
                this.currentX = currX
                this.currentY = currY
                imageView.postOnAnimation(this)
            }
        }
    }

    constructor(imageView: ImageView, attacherListener: AttacherListener?, i: Int) {
        this.baseMatrix = Matrix()
        this.drawMatrixBuf = Matrix()
        this.suppMatrix = Matrix()
        this.displayRect = RectF()
        this.matrixValues = FloatArray(9)
        val scaleType = ScaleType.FIT_CENTER
        this.zoomScaleType = scaleType
        this.scrollEdge = 0
        this.doubleTapped = true
        attach(imageView, scaleType, attacherListener)
    }
    override fun onScale(scale: Float, focusX: Float, focusY: Float) {
        if (viewOrRelease() == null) {
            return
        }
        val currentZoom = currentScale()
        val matrix = suppMatrix
        if (currentZoom > 100.0f) {
            matrix.postScale(0.99f, 0.99f, focusX, focusY)
            refreshDisplay(true)
        } else if (currentZoom > 0.01f) {
            matrix.postScale(scale, scale, focusX, focusY)
            refreshDisplay(true)
        }
    }
    override fun onDrag(dx: Float, dy: Float) {
        val imageView = viewOrRelease() ?: return
        suppMatrix.postTranslate(dx, dy)
        refreshDisplay(true)
        val scrollEdge = this.scrollEdge
        if (!allowParentIntercept || (scrollEdge != 0 && ((scrollEdge != 1 || dx < 1.0f) && (scrollEdge != 2 || dx > -1.0f)))) {
            return
        }
        imageView.parent?.requestDisallowInterceptTouchEvent(false)
    }
    override fun onFling(velocityX: Float, velocityY: Float) {
        val flingX: Int
        val startX: Int
        val startYPick: Int
        val flingY: Int
        val imageView = viewOrRelease() ?: return
        val flingRunnable = FlingRunnable(imageView.context)
        this.flingRunnable = flingRunnable
        val width = imageView.width
        val height = imageView.height
        val velX = Math.round(velocityX)
        val velY = Math.round(velocityY)
        checkMatrixBounds()
        (displayRectOf(currentMatrix()))?.let { rectFJ ->
            val flingStartX = Math.round(-rectFJ.left)
            val flingStartY = Math.round(-rectFJ.top)
            val viewWidth = width.toFloat()
            if (viewWidth < rectFJ.width()) {
                flingX = Math.round(rectFJ.width() - viewWidth)
                startX = 0
            } else {
                flingX = flingStartX
                startX = flingX
            }
            val viewHeight = height.toFloat()
            if (viewHeight < rectFJ.height()) {
                flingY = Math.round(rectFJ.height() - viewHeight)
                startYPick = 0
            } else {
                startYPick = flingStartY
                flingY = startYPick
            }
            flingRunnable.currentX = flingStartX
            flingRunnable.currentY = flingStartY
            if (flingStartX != flingX || flingStartY != flingY) {
                isScaling = true
                flingRunnable.overScroller.fling(
                    flingStartX,
                    flingStartY,
                    velX,
                    velY,
                    startX,
                    flingX,
                    startYPick,
                    flingY,
                    0,
                    0
                )
            }
        }
        imageView.post(this.flingRunnable)
    }

    fun cancelFling() {
        isScaling = false
        val flingRunnable = this.flingRunnable ?: return
        flingRunnable.overScroller.forceFinished(true)
        this.flingRunnable = null
    }

    fun fitBounds() {
        if (settling) return
        val imageView = viewOrRelease() ?: return
        val rect = displayRect
        run {
            val rectWidth = rect.right - rect.left
            val rectHeight = rect.bottom - rect.top
            if (rectWidth.compareTo(0.0f) == 0 || rectHeight.compareTo(0.0f) == 0) {
                return
            }
            val width = imageView.width.toFloat()
            val height = imageView.height.toFloat()
            val topValue =
                if (width / rectWidth > height / rectHeight) (rectHeight * width) / (rectWidth * height) else (rectWidth * height) / (rectHeight * width)
            val scale = currentScale()
            if (scale.compareTo(topValue) != 0) {
                cancelFling()
                settling = true
                imageView.post(
                    AnimatedZoomRunnable(
                        scale,
                        topValue,
                        width / 2.0f,
                        height / 2.0f
                    )
                )
            }
        }
    }

    fun resetIfZoomed() {
        if (settling) return
        val imageView = viewOrRelease() ?: return
        val scale = currentScale()
        if (scale > 1.0f || scale < 0.9f) {
            cancelFling()
            settling = true
            imageView.post(
                AnimatedZoomRunnable(
                    scale,
                    1.0f,
                    (imageView.width / 2).toFloat(),
                    (imageView.height / 2).toFloat()
                )
            )
        }
    }

    fun refreshDisplay(fromUser: Boolean) {
        checkMatrixBounds()
        applyMatrix(currentMatrix(), fromUser)
    }

    fun checkMatrixBounds() {
        val dx: Float
        val rectWidth: Float
        val imageView = viewOrRelease() ?: return
        val rectFJ = displayRectOf(currentMatrix()) ?: return
        val boundsWidth = rectFJ.width()
        val boundsHeight = rectFJ.height()
        val width = imageView.width
        val height = imageView.height
        val viewWidth = width.toFloat()
        var dy = 0.0f
        if (boundsWidth <= viewWidth) {
            val scaleType = this.zoomScaleType
            if (scaleType == ScaleType.FIT_START) {
                dx = -rectFJ.left
            } else {
                val fitScale = ScaleType.FIT_END
                val left = rectFJ.left
                var spaceX = viewWidth - boundsWidth
                if (scaleType != fitScale) {
                    spaceX /= 2.0f
                }
                dx = spaceX - left
            }
            scrollEdge = 0
        } else {
            val left = rectFJ.left
            if (left > 0.0f) {
                dx = -left
                scrollEdge = 1
            } else {
                val right = rectFJ.right
                if (right < viewWidth) {
                    dx = viewWidth - right
                    scrollEdge = 2
                } else {
                    scrollEdge = -1
                    dx = 0.0f
                }
            }
        }
        var viewHeight = height.toFloat()
        if (boundsHeight <= viewHeight) {
            val zoomScaleType = this.zoomScaleType
            if (zoomScaleType == ScaleType.FIT_START) {
                dy = -rectFJ.top
            } else {
                val scaleType = ScaleType.FIT_END
                rectWidth = rectFJ.top
                viewHeight -= boundsHeight
                if (zoomScaleType != scaleType) {
                    viewHeight /= 2.0f
                }
                dy = viewHeight - rectWidth
            }
        } else {
            val top = rectFJ.top
            if (top > 0.0f) {
                dy = -top
            } else {
                rectWidth = rectFJ.bottom
                if (rectWidth < viewHeight) {
                    dy = viewHeight - rectWidth
                }
            }
        }
        suppMatrix.postTranslate(dx, dy)
    }

    fun currentMatrix(): Matrix {
        val matrix = baseMatrix
        val drawMatrixBuf = this.drawMatrixBuf
        drawMatrixBuf.set(matrix)
        drawMatrixBuf.postConcat(suppMatrix)
        return drawMatrixBuf
    }

    fun displayRectOf(matrix: Matrix): RectF? {
        val width: Int
        val view = viewOrRelease() ?: return null
        val drawable = view.drawable ?: return null
        val intrinsicWidth = drawable.intrinsicWidth.toFloat()
        val intrinsicHeight = drawable.intrinsicHeight.toFloat()
        val rect = displayRect
        rect.set(0.0f, 0.0f, intrinsicWidth, intrinsicHeight)
        matrix.mapRect(rect)
        view.context
        if (view.height > frameHeight()) {
            val viewHeight = frameHeight().toFloat()
            val sizeFrame = this.sizeFrame
            if (sizeFrame != null) {
                width = sizeFrame.width
            } else {
                val imageView = attachedView
                width = (imageView?.parent as ViewGroup?)?.width ?: 0
            }
            val scaleX = viewHeight / width
            val rectWidth = rect.right - rect.left
            val rectHeight = rect.bottom - rect.top
            rect.bottom = rect.top + rectHeight + ((rectHeight - (rectWidth * scaleX)) / currentScale())
        }
        return rect
    }

    fun frameHeight(): Int {
        this.sizeFrame?.let { sizeFrame ->
            return sizeFrame.height
        }
        return (attachedView?.parent as ViewGroup?)?.height ?: 0
    }

    fun currentScale(): Float {
        val matrix = suppMatrix
        val values = matrixValues
        matrix.getValues(values)
        return values[0]
    }

    fun viewOrRelease(): ImageView? {
        val weakReference = viewRef
        val imageView = if (weakReference != null) weakReference.get() as ImageView? else null
        if (imageView == null) {
            detach()
        }
        return imageView
    }

    fun attach(imageView: ImageView, scaleType: ScaleType?, attacherListener: AttacherListener?) {
        attachedView = imageView
        zoomScaleType = scaleType
        viewRef = WeakReference<Any?>(imageView)
        imageView.setScaleType(ScaleType.MATRIX)
        imageView.setOnTouchListener(this)
        imageView.viewTreeObserver.addOnGlobalLayoutListener(this)
        val gestureDetector =
            GestureDetector(imageView.context, NoOpGestures())
        tapDetector = gestureDetector
        gestureDetector.setOnDoubleTapListener(this)
        val froyoDetector = FroyoDetector(imageView.context)
        froyoDetector.gestureListener = this
        scaleDetector = froyoDetector
        zoomListener = attacherListener
        updateBaseMatrix(imageView)
    }

    fun atBottom(): Boolean {
        if (isZoomed()) return false
        val view = viewOrRelease() ?: return false
        if (view.height <= frameHeight()) return false
        val rect = displayRect
        val rectHeight = rect.bottom - rect.top
        val viewHeight = frameHeight().toFloat()
        val bottom = rect.bottom
        if (rectHeight >= viewHeight) {
            return abs(bottom + rect.top) < viewHeight + 1.0f
        }
        return abs(((viewHeight - rectHeight) / 2.0f) + bottom) < viewHeight + 1.0f
    }
    override fun onDoubleTap(e: MotionEvent): Boolean {
        var targetScale: Float
        if (viewOrRelease() != null) {
            zoomListener?.onDoubleTap()
            if (doubleTapped) {
                val imageView = viewOrRelease()
                targetScale = -1.0f
                if (imageView != null) {
                    val rect = displayRect
                    run {
                        val rectWidth = rect.right - rect.left
                        val rectHeight = rect.bottom - rect.top
                        if (rectWidth.compareTo(0.0f) != 0 && rectHeight.compareTo(0.0f) != 0) {
                            val width = imageView.width.toFloat()
                            val height = imageView.height.toFloat()
                            targetScale =
                                if (width / rectWidth > height / rectHeight) (width * rectHeight) / (rectWidth * height) else (height * rectWidth) / (rectHeight * width)
                        }
                    }
                }
            } else {
                targetScale = 2.0f
            }
            if (targetScale - currentScale() <= 0.01f) {
                targetScale = 1.0f
            }
            val targetScaleValue = targetScale
            val x = e.x
            val y = e.y
            viewOrRelease()?.let { imageView ->
                settling = true
                imageView.post(AnimatedZoomRunnable(currentScale(), targetScaleValue, x, y))
            }
        }
        return true
    }
    override fun onDoubleTapEvent(e: MotionEvent): Boolean {
        return false
    }
    override fun onGlobalLayout() {
        val imageView = viewOrRelease() ?: return
        val left = imageView.left
        val right = imageView.right
        val top = imageView.top
        val bottom = imageView.bottom
        if (left == lastLeft && right == lastRight && top == lastTop && bottom == lastBottom) {
            return
        }
        if (!isZoomEnabled || currentScale() <= 1.0f) {
            isZoomEnabled = true
            updateBaseMatrix(imageView)
            lastLeft = left
            lastRight = right
            lastTop = top
            lastBottom = bottom
        }
    }
    override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
        val attacherListener = zoomListener
        return attacherListener != null && attacherListener.onTap()
    }
    override fun onTouch(view: View?, event: MotionEvent): Boolean {
        if (view == null) {
            return false
        }
        var handled = false
        val action = event.actionMasked
        if (action == MotionEvent.ACTION_DOWN) {
            blockParent = false
            if (allowParentIntercept && view.parent != null) {
                view.parent.requestDisallowInterceptTouchEvent(true)
            }
            cancelFling()
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            if (currentScale() < 1.0f) {
                // zoomed out below fit: animate back to scale 1
                checkMatrixBounds()
                (displayRectOf(currentMatrix()))?.let { rect ->
                    view.post(
                        AnimatedZoomRunnable(
                            currentScale(),
                            1.0f,
                            rect.centerX(),
                            rect.centerY()
                        )
                    )
                    handled = true
                }
            }
        } else if (action == MotionEvent.ACTION_POINTER_DOWN) {
            if (zoomListener?.canScale() != true) {
                blockParent = true
            }
        }
        val result: Boolean
        if (zoomListener?.canScale() != true) {
            if (tapDetector?.onTouchEvent(event) == true) {
                handled = true
            }
            if (scaleDetector != null) {
                scaleDetector?.onTouch(event)
                result = true
            } else {
                result = handled
            }
        } else {
            result = true
        }
        if (zoomListener != null && !blockParent && !settling && !isScaling) {
            zoomListener?.onTouch(event, false)
        }
        return result
    }

    fun atTop(): Boolean {
        if (isZoomed()) return false
        val imageView = viewOrRelease() ?: return false
        if (imageView.height <= frameHeight()) return false
        val rect = displayRect
        val rectHeight = rect.bottom - rect.top
        val viewHeight = frameHeight().toFloat()
        val top = rect.top
        if (rectHeight >= viewHeight) {
            return abs(top) < 1.0f
        }
        return abs(top - ((viewHeight - rectHeight) / 2.0f)) < 1.0f
    }

    fun isZoomed(): Boolean {
        val scale = currentScale()
        return scale > 1.0f || scale < 0.9f
    }

    fun detach() {
        sizeFrame = null
        attachedView = null
        viewRef?.let { weakReference ->
            val imageView = weakReference.get() as ImageView?
            if (imageView != null) {
                imageView.setOnTouchListener(null)
                imageView.viewTreeObserver.removeOnGlobalLayoutListener(this)
            }
            viewRef = null
        }
        tapDetector = null
        scaleDetector = null
        zoomListener = null
    }

    fun updateBaseMatrix(imageView: ImageView?) {
        if (imageView == null) return
        val drawable = imageView.drawable ?: return
        val intrinsicWidth = drawable.intrinsicWidth
        val intrinsicHeight = drawable.intrinsicHeight
        if (intrinsicWidth == 0 || intrinsicHeight == 0) {
            return
        }
        val width = imageView.width.toFloat()
        val height = imageView.height.toFloat()
        val imageWidth = intrinsicWidth.toFloat()
        val scaleX = width / imageWidth
        val imageHeight = intrinsicHeight.toFloat()
        val scaleY = height / imageHeight
        val matrix = baseMatrix
        matrix.reset()
        val scaleType = this.zoomScaleType
        if (scaleType == ScaleType.CENTER) {
            matrix.postTranslate((width - imageWidth) / 2.0f, (height - imageHeight) / 2.0f)
        } else if (scaleType == ScaleType.CENTER_CROP) {
            val fillScale = max(scaleX, scaleY)
            matrix.postScale(fillScale, fillScale)
            matrix.postTranslate((width - (imageWidth * fillScale)) / 2.0f, (height - (imageHeight * fillScale)) / 2.0f)
        } else if (scaleType == ScaleType.CENTER_INSIDE) {
            val fitScale = min(1.0f, min(scaleX, scaleY))
            matrix.postScale(fitScale, fitScale)
            matrix.postTranslate((width - (imageWidth * fitScale)) / 2.0f, (height - (imageHeight * fitScale)) / 2.0f)
        } else {
            val rect = RectF(0.0f, 0.0f, imageWidth, imageHeight)
            val viewRect = RectF(0.0f, 0.0f, width, height)
            val zoomScaleType = this.zoomScaleType
            if (zoomScaleType == ScaleType.FIT_CENTER) {
                matrix.setRectToRect(rect, viewRect, Matrix.ScaleToFit.CENTER)
            } else if (zoomScaleType == ScaleType.FIT_START) {
                matrix.setRectToRect(rect, viewRect, Matrix.ScaleToFit.START)
            } else if (zoomScaleType == ScaleType.FIT_END) {
                matrix.setRectToRect(rect, viewRect, Matrix.ScaleToFit.END)
            } else if (zoomScaleType == ScaleType.FIT_XY) {
                matrix.setRectToRect(rect, viewRect, Matrix.ScaleToFit.FILL)
            }
        }
        suppMatrix.reset()
        refreshDisplay(false)
    }

    fun applyMatrix(matrix: Matrix, fromUser: Boolean) {
        val imageView = viewOrRelease()
        if (imageView == null || imageView.scaleType != ScaleType.MATRIX) {
            return
        }
        imageView.imageMatrix = matrix
        zoomListener?.onMatrixChanged(displayRectOf(matrix), fromUser)
    }

    fun resetMatrix() {
        val imageView = viewOrRelease() ?: return
        imageView.setScaleType(ScaleType.MATRIX)
        updateBaseMatrix(imageView)
    }

    constructor(imageView: ImageView, attacherListener: AttacherListener?) {
        this.baseMatrix = Matrix()
        this.drawMatrixBuf = Matrix()
        this.suppMatrix = Matrix()
        this.displayRect = RectF()
        this.matrixValues = FloatArray(9)
        val scaleType = ScaleType.FIT_CENTER
        this.zoomScaleType = scaleType
        this.scrollEdge = 0
        attach(imageView, scaleType, attacherListener)
    }
}
