package ch.opumlabs.opumbrowser.pull

import ch.opumlabs.opumbrowser.main.MainConst
import android.graphics.PixelFormat

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.Animatable
import android.graphics.drawable.Drawable
import android.view.animation.Animation
import android.view.animation.LinearInterpolator
import android.view.animation.Transformation
import androidx.interpolator.view.animation.FastOutSlowInInterpolator
import ch.opumlabs.opumbrowser.web.WebViewActivity
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.min

class MyMaterialProgressDrawable(
    webViewActivity: WebViewActivity,
    myPullView: MyPullView,
    dark: Boolean
) : Drawable(), Animatable {
    val animators: ArrayList<Animation> = ArrayList()
    var mainRing: Ring
    var ringRotation: Float = 0f
    var parentView: MyPullView
    var spinAnim: Animation
    var rotationCount: Float = 0f
    var drawWidth: Double
    var drawHeight: Double
    var finishing: Boolean = false

    internal inner class StoreOriginalsStep(val outer: MyMaterialProgressDrawable,
                                            val ring: Ring
    ) : Animation() {
        public override fun applyTransformation(interpolatedTime: Float, transformation: Transformation?) {
            val materialProgressDrawable = outer
            val finishing = materialProgressDrawable.finishing
            val ring = this.ring
            if (finishing) {
                updateRingColor(interpolatedTime, ring)
                val rotationSteps = (floor((ring.startingRotation / 0.8f).toDouble()) + 1.0).toFloat()
                val radians =
                    Math.toRadians((ring.strokeWidth.toDouble()) / (ring.centerRadius * 6.283185307179586)).toFloat()
                val startingStartTrim = ring.startingStartTrim
                ring.startTrim = (((ring.startingEndTrim - radians) - startingStartTrim) * interpolatedTime) + startingStartTrim
                ring.storeOriginals()
                ring.endTrim = ring.startingEndTrim
                ring.storeOriginals()
                val startingRotation = ring.startingRotation
                ring.rotation = (((rotationSteps - startingRotation) * interpolatedTime) + startingRotation)
                ring.storeOriginals()
                return
            }
            val radians =
                Math.toRadians((ring.strokeWidth.toDouble()) / (ring.centerRadius * 6.283185307179586)).toFloat()
            val startingEndTrim = ring.startingEndTrim
            val startingStartTrim = ring.startingStartTrim
            val startingRotation = ring.startingRotation
            updateRingColor(interpolatedTime, ring)
            if (interpolatedTime <= 0.5f) {
                ring.startTrim = (FAST_OUT_SLOW_IN.getInterpolation(interpolatedTime / 0.5f) * (0.8f - radians)) + startingStartTrim
                ring.storeOriginals()
            }
            if (interpolatedTime > 0.5f) {
                ring.endTrim = (FAST_OUT_SLOW_IN.getInterpolation((interpolatedTime - 0.5f) / 0.5f) * (0.8f - radians)) + startingEndTrim
                ring.storeOriginals()
            }
            ring.rotation = (0.25f * interpolatedTime) + startingRotation
            ring.storeOriginals()
            materialProgressDrawable.ringRotation =
                ((materialProgressDrawable.rotationCount / 5.0f) * 1080.0f) + (interpolatedTime * 216.0f)
            materialProgressDrawable.invalidateSelf()
        }
    }

    private fun storeRingStep(ring: Ring): Animation.AnimationListener {
        return object : Animation.AnimationListener {
            override fun onAnimationEnd(animation: Animation?) {
            }

            override fun onAnimationRepeat(animation: Animation) {
                ring.startingStartTrim = ring.startTrim
                ring.startingEndTrim = ring.endTrim
                ring.startingRotation = ring.rotation
                ring.setColorIndex((ring.colorIndex + 1) % ring.colors.size)
                ring.startTrim = ring.endTrim
                ring.storeOriginals()
                if (!finishing) {
                    rotationCount = (rotationCount + 1.0f) % 5.0f
                    return
                }
                finishing = false
                animation.duration = 1332L
                if (ring.showArrow) {
                    ring.showArrow = false
                    ring.storeOriginals()
                }
            }

            override fun onAnimationStart(animation: Animation?) {
                rotationCount = 0.0f
            }
        }
    }

    internal inner class InvalidateSelfCallback : Callback {
        override fun invalidateDrawable(drawable: Drawable) {
            invalidateSelf()
        }

        fun invalidateSelfNow() {
            invalidateSelf()
        }

        override fun scheduleDrawable(drawable: Drawable, what: Runnable, time: Long) {
            scheduleSelf(what, time)
        }

        override fun unscheduleDrawable(drawable: Drawable, what: Runnable) {
            unscheduleSelf(what)
        }
    }

    class Ring(callback: Callback) {
        val tempBounds: RectF = RectF()
        var paint: Paint
        var arrowPaint: Paint
        var callback: Callback
        var startTrim: Float
        var endTrim: Float
        var rotation: Float
        var strokeWidth: Float
        var strokeInset: Float
        var colors: IntArray = IntArray(0)
        var colorIndex: Int = 0
            private set
        var startingStartTrim: Float = 0f
        var startingEndTrim: Float = 0f
        var startingRotation: Float = 0f
        var showArrow: Boolean = false
        var path: Path? = null
        var arrowScale: Float = 0f
        var centerRadius: Double = 0.0
        var arrowWidth: Int = 0
        var arrowHeight: Int = 0
        var alpha: Int = 0
        var circlePaint: Paint
        var backgroundColor: Int = 0
        var currentColor: Int = 0

        init {
            val paint = Paint()
            this.paint = paint
            val arrowPaint = Paint()
            this.arrowPaint = arrowPaint
            this.startTrim = 0.0f
            this.endTrim = 0.0f
            this.rotation = 0.0f
            this.strokeWidth = 5.0f
            this.strokeInset = 2.5f
            this.circlePaint = Paint(1)
            this.callback = callback
            paint.setAntiAlias(true)
            paint.strokeCap = Paint.Cap.SQUARE
            paint.style = Paint.Style.STROKE
            arrowPaint.setAntiAlias(true)
            arrowPaint.style = Paint.Style.FILL
        }

        fun storeOriginals() {
            (callback as InvalidateSelfCallback).invalidateSelfNow()
        }

        fun setColorIndex(colorIndex: Int) {
            this.colorIndex = colorIndex
            currentColor = colors[colorIndex]
        }
    }

    init {
        val invalidateCallback: InvalidateSelfCallback = InvalidateSelfCallback()
        this.parentView = myPullView
        val resources = webViewActivity.resources
        val ring = Ring(invalidateCallback)
        this.mainRing = ring
        if (dark) {
            ring.colors = intArrayOf(MainConst.TEXT_LIGHT)
            ring.setColorIndex(0)
        } else {
            ring.colors = intArrayOf(0xFF000000.toInt())
            ring.setColorIndex(0)
        }
        val f = resources.displayMetrics.density
        val d = f.toDouble()
        val size = 40.0 * d
        this.drawWidth = size
        this.drawHeight = size
        val stroke = 2.5f * f
        ring.strokeWidth = stroke
        ring.paint.strokeWidth = stroke
        ring.storeOriginals()
        ring.centerRadius = 8.75 * d
        ring.setColorIndex(0)
        ring.arrowWidth = (10.0f * f).toInt()
        ring.arrowHeight = (5.0f * f).toInt()
        val minSide = min(this.drawWidth.toInt(), this.drawHeight.toInt()).toFloat()
        val centerRadius = ring.centerRadius
        ring.strokeInset =
            if (centerRadius <= 0.0 || minSide < 0.0f) ceil((ring.strokeWidth / 2.0f).toDouble()).toFloat() else (((minSide / 2.0f).toDouble()) - centerRadius).toFloat()
        val animation: StoreOriginalsStep =
            StoreOriginalsStep(this, ring)
        animation.repeatCount = -1
        animation.repeatMode = 1
        animation.interpolator = LINEAR
        animation.setAnimationListener(storeRingStep(ring))
        this.spinAnim = animation
    }

    override fun draw(canvas: Canvas) {
        val bounds = getBounds()
        val saveCount = canvas.save()
        canvas.rotate(ringRotation, bounds.exactCenterX(), bounds.exactCenterY())
        val ring = mainRing
        val paint = ring.circlePaint
        val rect = ring.tempBounds
        rect.set(bounds)
        val strokeInset = ring.strokeInset
        rect.inset(strokeInset, strokeInset)
        val startTrim = ring.startTrim
        val rotation = ring.rotation
        val startAngle = (startTrim + rotation) * 360.0f
        val sweepAngle = ((ring.endTrim + rotation) * 360.0f) - startAngle
        val paintNow = ring.paint
        paintNow.setColor(ring.currentColor)
        canvas.drawArc(rect, startAngle, sweepAngle, false, paintNow)
        val arrowPaint = ring.arrowPaint
        if (ring.showArrow) {
            val path = ring.path
            if (path == null) {
                val newPath = Path()
                ring.path = newPath
                newPath.fillType = Path.FillType.EVEN_ODD
            } else {
                path.reset()
            }
            val arrowOffset = ((ring.strokeInset.toInt()) / 2) * ring.arrowScale
            val centerX = ((ring.centerRadius * 1.0) + (bounds.exactCenterX().toDouble())).toFloat()
            val centerY = ((ring.centerRadius * 0.0) + (bounds.exactCenterY().toDouble())).toFloat()
            ring.path?.moveTo(0.0f, 0.0f)
            ring.path?.lineTo(ring.arrowWidth * ring.arrowScale, 0.0f)
            val arrowPath = ring.path ?: return
            val arrowWidth = ring.arrowWidth.toFloat()
            val arrowScale = ring.arrowScale
            arrowPath.lineTo((arrowWidth * arrowScale) / 2.0f, ring.arrowHeight * arrowScale)
            ring.path?.offset(centerX - arrowOffset, centerY)
            ring.path?.close()
            arrowPaint.setColor(ring.currentColor)
            canvas.rotate((startAngle + sweepAngle) - 5.0f, bounds.exactCenterX(), bounds.exactCenterY())
            canvas.drawPath(arrowPath, arrowPaint)
        }
        if (ring.alpha < 255) {
            paint.setColor(ring.backgroundColor)
            paint.setAlpha(255 - ring.alpha)
            canvas.drawCircle(
                bounds.exactCenterX(),
                bounds.exactCenterY(),
                (bounds.width() / 2).toFloat(),
                paint
            )
        }
        canvas.restoreToCount(saveCount)
    }

    override fun getAlpha(): Int {
        return mainRing.alpha
    }

    override fun getIntrinsicHeight(): Int {
        return drawHeight.toInt()
    }

    override fun getIntrinsicWidth(): Int {
        return drawWidth.toInt()
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int {
        return PixelFormat.TRANSLUCENT
    }

    override fun isRunning(): Boolean {
        val animators = this.animators
        val size = animators.size
        for (index in 0..<size) {
            val animation = animators[index]
            if (animation.hasStarted() && !animation.hasEnded()) {
                return true
            }
        }
        return false
    }

    override fun setAlpha(alpha: Int) {
        mainRing.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        val ring = mainRing
        ring.paint.colorFilter = colorFilter
        ring.storeOriginals()
    }

    override fun start() {
        val animation = spinAnim
        animation.reset()
        val ring = mainRing
        val startTrim = ring.startTrim
        ring.startingStartTrim = startTrim
        val endTrim = ring.endTrim
        ring.startingEndTrim = endTrim
        ring.startingRotation = ring.rotation
        val parentView = this.parentView
        if (endTrim != startTrim) {
            finishing = true
            animation.duration = 666L
            parentView.startAnimation(animation)
            return
        }
        ring.setColorIndex(0)
        ring.startingStartTrim = 0.0f
        ring.startingEndTrim = 0.0f
        ring.startingRotation = 0.0f
        ring.startTrim = 0.0f
        ring.storeOriginals()
        ring.endTrim = 0.0f
        ring.storeOriginals()
        ring.rotation = 0.0f
        ring.storeOriginals()
        animation.duration = 1332L
        parentView.startAnimation(animation)
    }

    override fun stop() {
        parentView.clearAnimation()
        ringRotation = 0.0f
        invalidateSelf()
        val ring = mainRing
        if (ring.showArrow) {
            ring.showArrow = false
            ring.storeOriginals()
        }
        ring.setColorIndex(0)
        ring.startingStartTrim = 0.0f
        ring.startingEndTrim = 0.0f
        ring.startingRotation = 0.0f
        ring.startTrim = 0.0f
        ring.storeOriginals()
        ring.endTrim = 0.0f
        ring.storeOriginals()
        ring.rotation = 0.0f
        ring.storeOriginals()
    }

    companion object {
        val LINEAR: LinearInterpolator = LinearInterpolator()
        val FAST_OUT_SLOW_IN: FastOutSlowInInterpolator = FastOutSlowInInterpolator()
        @JvmStatic
        fun updateRingColor(fraction: Float, ring: Ring) {
            if (fraction > 0.75f) {
                val colorFraction = (fraction - 0.75f) / 0.25f
                val colors = ring.colors
                val colorIndex = ring.colorIndex
                val startColor = colors[colorIndex]
                val endColor = colors[(colorIndex + 1) % colors.size]
                val startA = (startColor shr 24) and 255
                val startR = (startColor shr 16) and 255
                val startG = (startColor shr 8) and 255
                val startB = startColor and 255
                ring.currentColor =
                    ((startA + (((((endColor shr 24) and 255) - startA) * colorFraction).toInt())) shl 24) or ((startR + (((((endColor shr 16) and 255) - startR) * colorFraction).toInt())) shl 16) or ((startG + (((((endColor shr 8) and 255) - startG) * colorFraction).toInt())) shl 8) or (startB + ((colorFraction * ((endColor and 255) - startB)).toInt()))
            }
        }
    }
}
