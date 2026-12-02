package ch.opumlabs.opumbrowser.zoom

import android.content.Context
import android.graphics.Matrix
import android.graphics.RectF
import android.view.GestureDetector
import android.view.GestureDetector.SimpleOnGestureListener
import android.view.MotionEvent
import android.view.TextureView
import android.view.View
import android.view.View.OnTouchListener
import android.widget.OverScroller
import ch.opumlabs.opumbrowser.zoom.ZoomGestureDetector.FroyoDetector
import java.lang.ref.WeakReference

class ZoomVideoAttacher(textureView: TextureView, videoAttacherListener: VideoAttacherListener?) :
    OnTouchListener, ZoomGestureDetector.OnGestureListener, GestureDetector.OnDoubleTapListener {
    var viewRef: WeakReference<*>?
    var tapDetector: GestureDetector?
    var scaleDetector: ZoomGestureDetector?
    var zoomListener: VideoAttacherListener?
    var videoWidth: Int = 0
    var videoHeight: Int = 0
    var lastWidth: Int = 0
    var lastHeight: Int = 0
    var doubleTapOff: Boolean = false
    var handledTouch: Boolean = false
    private var isScaling: Boolean = false
    var doubleTapped: Boolean = false
    private var scaling: Boolean = false
    private var flingRunnable: FlingRunnable? = null
    val baseMatrix: Matrix = Matrix()
    val drawMatrixBuf: Matrix = Matrix()
    val suppMatrix: Matrix = Matrix()
    val displayRect: RectF = RectF()
    val matrixValues: FloatArray = FloatArray(9)

    internal inner class NoOpGestures : SimpleOnGestureListener()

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
            val matrix = suppMatrix
            val textureView = viewOrRelease() ?: return
            val stepScaleNow = this.stepScale
            val focalX = this.focalX
            val focalY = this.focalY
            matrix.postScale(stepScaleNow, stepScaleNow, focalX, focalY)
            applyMatrix()
            val scale = currentScale()
            val targetScale = this.targetScale
            if ((stepScaleNow > 1.0f && scale < targetScale) || (stepScaleNow < 1.0f && targetScale < scale)) {
                textureView.postOnAnimation(this)
                return
            }
            doubleTapped = false
            val stepScale = targetScale / scale
            matrix.postScale(stepScale, stepScale, focalX, focalY)
            applyMatrix()
        }
    }

    private inner class FlingRunnable(context: Context?) : Runnable {
        val overScroller = OverScroller(context)
        var currentX: Int = 0
        var currentY: Int = 0
        override fun run() {
            val textureView = this@ZoomVideoAttacher.viewOrRelease() ?: return
            val overScroller = this.overScroller
            if (overScroller.computeScrollOffset()) {
                val currX = overScroller.currX
                val currY = overScroller.currY
                suppMatrix.postTranslate(
                    (currentX - currX).toFloat(),
                    (currentY - currY).toFloat()
                )
                val matrix = currentMatrix()
                (this@ZoomVideoAttacher.viewOrRelease())?.let { viewOrRelease ->
                    viewOrRelease.setTransform(matrix)
                    viewOrRelease.invalidate()
                    zoomListener?.onMatrixChanged(displayRectOf(matrix))
                }
                currentX = currX
                currentY = currY
                textureView.postOnAnimation(this)
            }
        }
    }

    interface VideoAttacherListener {
        fun onMatrixChanged(rectF: RectF?)

        fun onTap(): Boolean

        fun canScale(): Boolean

        fun onDoubleTap()

        fun onTouch(motionEvent: MotionEvent?)
    }

    init {
        viewRef = WeakReference<Any?>(textureView)
        textureView.setOnTouchListener(this)
        val gestureDetector =
            GestureDetector(textureView.context, NoOpGestures())
        tapDetector = gestureDetector
        gestureDetector.setOnDoubleTapListener(this)
        val froyoDetector = FroyoDetector(textureView.context)
        froyoDetector.gestureListener = this
        scaleDetector = froyoDetector
        zoomListener = videoAttacherListener
    }
    override fun onScale(scale: Float, focusX: Float, focusY: Float) {
        if (videoWidth == 0 || videoHeight == 0 || viewOrRelease() == null) {
            return
        }
        val currentZoom = currentScale()
        val matrix = suppMatrix
        if (currentZoom > 100.0f) {
            matrix.postScale(0.9f, 0.9f, focusX, focusY)
            applyMatrix()
        } else if (currentZoom > 0.01f) {
            matrix.postScale(scale, scale, focusX, focusY)
            applyMatrix()
        }
    }
    override fun onDrag(dx: Float, dy: Float) {
        if (viewOrRelease() == null) {
            return
        }
        suppMatrix.postTranslate(dx, dy)
        applyMatrix()
    }
    override fun onFling(velocityX: Float, velocityY: Float) {
        val flingX: Int
        val startX: Int
        val startYPick: Int
        val flingY: Int
        val textureView = viewOrRelease() ?: return
        val flingRunnable: FlingRunnable =
            FlingRunnable(textureView.context)
        this.flingRunnable = flingRunnable
        val width = textureView.width
        val height = textureView.height
        val velX = Math.round(velocityX)
        val velY = Math.round(velocityY)
        checkMatrixBounds()
        (displayRectOf(currentMatrix()))?.let { rectFG ->
            val flingStartX = Math.round(-rectFG.left)
            val flingStartY = Math.round(-rectFG.top)
            val viewWidth = width.toFloat()
            if (viewWidth < rectFG.width()) {
                flingX = Math.round(rectFG.width() - viewWidth)
                startX = 0
            } else {
                flingX = flingStartX
                startX = flingX
            }
            val viewHeight = height.toFloat()
            if (viewHeight < rectFG.height()) {
                flingY = Math.round(rectFG.height() - viewHeight)
                startYPick = 0
            } else {
                startYPick = flingStartY
                flingY = startYPick
            }
            flingRunnable.currentX = flingStartX
            flingRunnable.currentY = flingStartY
            if (flingStartX != flingX || flingStartY != flingY) {
                scaling = true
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
        textureView.post(this.flingRunnable)
    }

    fun applyMatrix() {
        checkMatrixBounds()
        val matrix = currentMatrix()
        val textureView = viewOrRelease() ?: return
        textureView.setTransform(matrix)
        textureView.invalidate()
        zoomListener?.onMatrixChanged(displayRectOf(matrix))
    }

    fun checkMatrixBounds() {
        val dx: Float
        val textureView = viewOrRelease() ?: return
        val rectFG = displayRectOf(currentMatrix()) ?: return
        val boundsWidth = rectFG.width()
        val boundsHeight = rectFG.height()
        val width = textureView.width
        val height = textureView.height
        val viewWidth = width.toFloat()
        val left = rectFG.left
        var dy = 0.0f
        if (boundsWidth <= viewWidth) {
            dx = ((viewWidth - boundsWidth) / 2.0f) - left
        } else if (left > 0.0f) {
            dx = -left
        } else {
            val right = rectFG.right
            dx = if (right < viewWidth) viewWidth - right else 0.0f
        }
        val viewHeight = height.toFloat()
        val top = rectFG.top
        if (boundsHeight <= viewHeight) {
            dy = ((viewHeight - boundsHeight) / 2.0f) - top
        } else if (top > 0.0f) {
            dy = -top
        } else {
            val bottom = rectFG.bottom
            if (bottom < viewHeight) {
                dy = viewHeight - bottom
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
        if (videoWidth == 0 || videoHeight == 0) return null
        val textureView = viewOrRelease() ?: return null
        val width = textureView.width.toFloat()
        val height = textureView.height.toFloat()
        val rect = displayRect
        rect.set(0.0f, 0.0f, width, height)
        matrix.mapRect(rect)
        return rect
    }

    fun currentScale(): Float {
        val matrix = suppMatrix
        val values = matrixValues
        matrix.getValues(values)
        return values[0]
    }

    fun viewOrRelease(): TextureView? {
        val weakReference = viewRef
        val textureView = if (weakReference != null) weakReference.get() as TextureView? else null
        if (textureView == null) {
            detach()
        }
        return textureView
    }

    fun detach() {
        viewRef?.let { weakReference ->
            val textureView = weakReference.get() as TextureView?
            textureView?.setOnTouchListener(null)
            viewRef = null
        }
        tapDetector = null
        scaleDetector = null
        zoomListener = null
    }

    fun updateBaseMatrix(videoWidth: Int, newSwap: Int, rotation: Int, force: Boolean) {
        var videoWidth = videoWidth
        var newSwap = newSwap
        if (rotation % 180 != 0) {
            // Rotated 90/270 degrees: the content's width and height swap.
            val swap = newSwap
            newSwap = videoWidth
            videoWidth = swap
        }
        if (videoWidth == 0 || newSwap == 0) {
            lastHeight = 0
            lastWidth = 0
            videoHeight = 0
            this.videoWidth = 0
            applyMatrix()
            return
        }
        val view = viewOrRelease()
        if (view == null) {
            lastHeight = 0
            lastWidth = 0
            videoHeight = 0
            this.videoWidth = 0
            applyMatrix()
            return
        }
        val width = view.width
        val height = view.height
        if (width == 0 || height == 0) {
            lastHeight = 0
            lastWidth = 0
            videoHeight = 0
            this.videoWidth = 0
            applyMatrix()
            return
        }
        if (!force && videoWidth == this.videoWidth && newSwap == videoHeight && width == lastWidth && height == lastHeight) {
            return
        }
        this.videoWidth = videoWidth
        videoHeight = newSwap
        lastWidth = width
        lastHeight = height
        val matrix = baseMatrix
        matrix.reset()
        matrix.postScale(videoWidth / width.toFloat(), newSwap / height.toFloat())
        matrix.postTranslate((width - videoWidth) / 2.0f, (height - newSwap) / 2.0f)
        matrix.postRotate(rotation.toFloat())
        suppMatrix.reset()
        applyMatrix()
    }
    override fun onDoubleTap(e: MotionEvent): Boolean {
        if (viewOrRelease() != null && !doubleTapOff) {
            val targetScale = if (currentScale() >= 2.0f) 1.0f else 2.0f
            val x = e.x
            val y = e.y
            (if (videoWidth != 0 && videoHeight != 0) viewOrRelease() else null)?.let { textureView ->
                doubleTapped = true
                textureView.post(AnimatedZoomRunnable(currentScale(), targetScale, x, y))
            }
        }
        return true
    }
    override fun onDoubleTapEvent(e: MotionEvent): Boolean {
        return false
    }
    override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
        val videoAttacherListener = zoomListener
        return videoAttacherListener != null && videoAttacherListener.onTap()
    }
    override fun onTouch(view: View?, event: MotionEvent): Boolean {
        var zoomVideoAttacher: ZoomVideoAttacher
        var found = false
        if (view == null) {
            return false
        }
        val actionMasked = event.actionMasked
        if (actionMasked != MotionEvent.ACTION_DOWN) {
            if (actionMasked == MotionEvent.ACTION_UP || actionMasked == MotionEvent.ACTION_CANCEL) {
                handledTouch = false
                if (currentScale() < 1.0f) {
                    checkMatrixBounds()
                    (displayRectOf(currentMatrix()))?.let { rectFG ->
                        zoomVideoAttacher = this
                        view.post(
                            zoomVideoAttacher.AnimatedZoomRunnable(
                                currentScale(),
                                1.0f,
                                rectFG.centerX(),
                                rectFG.centerY()
                            )
                        )
                        found = true
                    }
                }
            } else if (actionMasked == MotionEvent.ACTION_POINTER_DOWN && this.zoomListener?.canScale() != true) {
                isScaling = true
            }
            zoomVideoAttacher = this
        } else {
            zoomVideoAttacher = this
            val videoAttacherListener = zoomVideoAttacher.zoomListener
            if (videoAttacherListener == null || !videoAttacherListener.canScale()) {
                zoomVideoAttacher.handledTouch = true
            }
            zoomVideoAttacher.isScaling = false
            zoomVideoAttacher.scaling = false
            zoomVideoAttacher.flingRunnable?.let { flingRunnable ->
                flingRunnable.overScroller.forceFinished(true)
                zoomVideoAttacher.flingRunnable = null
            }
        }
        val zoomListener = zoomVideoAttacher.zoomListener
        if (zoomListener == null || !zoomListener.canScale()) {
            val gestureDetector = zoomVideoAttacher.tapDetector
            if (gestureDetector != null && gestureDetector.onTouchEvent(event)) {
                found = true
            }
            zoomVideoAttacher.scaleDetector?.let { zoomGestureDetector ->
                zoomGestureDetector.onTouch(event)
                found = true
            }
        } else {
            found = true
        }
        zoomVideoAttacher.zoomListener?.let { videoAttacherListener ->
            if (!zoomVideoAttacher.isScaling && !zoomVideoAttacher.doubleTapped && !zoomVideoAttacher.scaling) {
                videoAttacherListener.onTouch(event)
                return found
            }
            if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
                zoomVideoAttacher.zoomListener?.onDoubleTap()
            }
        }
        return found
    }
}
