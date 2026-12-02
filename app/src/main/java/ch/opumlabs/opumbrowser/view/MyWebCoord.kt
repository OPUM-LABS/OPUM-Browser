package ch.opumlabs.opumbrowser.view

import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.MainConst
import android.view.View

import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.pref.store.ZoneSettings
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.R as AppR
import android.animation.Animator
import android.animation.ValueAnimator
import android.animation.ValueAnimator.AnimatorUpdateListener
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.view.MotionEvent

import ch.opumlabs.opumbrowser.dialog.DialogSeekAudio.DialogSeekListener
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.ScreenUtil.pointDistance
import ch.opumlabs.opumbrowser.main.ScreenUtil.maxTextureSize
import ch.opumlabs.opumbrowser.web.WebNestView
import ch.opumlabs.opumbrowser.web.WebViewActivity
import kotlin.Boolean
import kotlin.Exception
import kotlin.Int
import kotlin.Long
import kotlin.String
import kotlin.also
import kotlin.collections.minus
import kotlin.compareTo
import kotlin.math.abs
import kotlin.math.min
import kotlin.sequences.minus
import ch.opumlabs.opumbrowser.main.ScreenUtil

/**
 * The page container of the browser screen: since the bars and every overlay moved into the Compose
 * overlay stack it only holds the page (`WebNestLayout`) and the load view, so it is a plain FrameLayout (it was a
 * `CoordinatorLayout` laying the bars out by behaviours). Keeps its own touch handling (pull trigger, page move).
 */
class MyWebCoord(webViewActivity: WebViewActivity) : android.widget.FrameLayout(webViewActivity) {
    var captureHeight: Int = 0
    var captureStart: Boolean = false
    var captureMeasured: Boolean = false
    var captureDrawn: Boolean = false
    var pullActive: Boolean = false
    var pullArmed: Boolean = false
    var pullState: Int = 0
    var seekListener: DialogSeekListener? = null
    var iconHalf: Int = 0
    var iconRadius: Int = 0
    var iconFill: Paint? = null
    var iconStroke: Paint? = null
    var iconDrawable: Drawable? = null
    var touchX: Int = 0
    var touchY: Int = 0
    var dragOffsetX: Int = 0
    var dragOffsetY: Int = 0
    var iconWidth: Int = 0
    var iconHeight: Int = 0
    var areaWidth: Int = 0
    var areaHeight: Int = 0
    var animFromX: Int = 0
    var animFromY: Int = 0
    var animToX: Int = 0
    var animToY: Int = 0
    var iconShiftX: Int = 0
    var iconShiftY: Int = 0
    var iconX: Int = 0
    var iconY: Int = 0
    var circleX: Int = 0
    var circleY: Int = 0
    var snapSide: Int = 0
    var moveAnim: ValueAnimator? = null
    var closeFill: Paint? = null
    var closeRect: RectF? = null
    var closeWidth: Float = 0f
    var closeStroke: Paint? = null
    var closeStrokeRect: RectF? = null
    var closeText: String? = null
    var closeTextPaint: Paint? = null
    var closeTextBounds: Rect? = null
    var closeTextX: Float = 0f
    var closeTextY: Float = 0f
    var closeShift: Float = 0f
    var closeShiftLast: Float = 0f
    var animDistance: Float = 0f
    var animValue: Float = 0f
    var captureListener: MyCaptureListener? = null
    var animPosted: Boolean = false
    var pullListener: MyTouchListener? = null
    var animRunnable: Runnable?

    private fun capture() {
        val captureListener = this.captureListener ?: return
        captureListener.onCapture()
        this.captureListener = null
    }

    private fun requestLayoutTask() {
        requestLayout()
    }

    internal inner class MoveAnimUpdate : AnimatorUpdateListener {
        override fun onAnimationUpdate(valueAnimator: ValueAnimator) {
            if (moveAnim != null) {
                val animatedValue = (valueAnimator.animatedValue as Float)
                if (moveAnim != null) {
                    animValue = animatedValue
                    if (animPosted) {
                        return
                    }
                    animPosted = true
                    MainApp.postToMain(context, animRunnable)
                }
            }
        }
    }

    private fun clearIconAnimListener(): Animator.AnimatorListener {
        return object : Animator.AnimatorListener {
            override fun onAnimationCancel(animator: Animator) {
                if (moveAnim == null) {
                    return
                }
                moveAnim = null
                clearIcon()
            }

            override fun onAnimationEnd(animator: Animator) {
                if (moveAnim == null) {
                    return
                }
                MainApp.postToMain(context, Runnable { finishMove() })
            }

            override fun onAnimationRepeat(animator: Animator) {
            }

            override fun onAnimationStart(animator: Animator) {
            }
        }
    }

    private fun setValAnimMoveNow() {
        animPosted = false
        if (moveAnim == null) {
            return
        }
        setValAnimMove(animValue)
    }

    private fun finishMove() {
        if (moveAnim == null) {
            return
        }
        moveAnim = null
        clearIcon()
    }

    private fun notifyCapture() {
        val captureListener = this.captureListener ?: return
        captureListener.onCapture()
        this.captureListener = null
    }

    interface MyCaptureListener {
        fun onCapture()
    }

    interface MyTouchListener {
        fun onPull(x: Float, y: Float, action: Int): Boolean
    }

    init {
        animRunnable = Runnable { setValAnimMoveNow() }
    }

    fun setValAnimMove(animValue: Float) {
        val progress = animValue / animDistance
        val toX = animToX
        val x = Math.round(toX - ((toX - animFromX) * progress))
        val toY = animToY
        val y = Math.round(toY - ((toY - animFromY) * progress))
        if (x == iconX && y == iconY) {
            return
        }
        moveIcon(x, y)
    }

    fun clearCloseHint() {
        if (closeFill == null) {
            return
        }
        closeFill = null
        closeRect = null
        closeStroke = null
        closeStrokeRect = null
        closeText = null
        closeTextPaint = null
        closeTextBounds = null
        invalidate()
    }

    fun isPullActive(): Boolean {
        if (pullState == 1) {
            return false
        }
        return pullActive
    }

    fun startCapture(webNestView: WebNestView?, coverTime: Long, myCaptureListener: MyCaptureListener?) {
        var pageHeight: Int
        var coverHeight: Int = 0
        if (webNestView != null) {
            try {
                pageHeight = webNestView.computeVerticalScrollRange()
                try {
                    var width = webNestView.width
                    if (width == 0) {
                        width = getWidth()
                    }
                    if (coverTime > 0 && pageHeight > ((coverTime / ((width.toLong()) shl 5)).toInt()
                            .also { coverHeight = it })
                    ) {
                        pageHeight = coverHeight
                    }
                    val scrollArea = width * pageHeight
                    val maxTexture = ScreenUtil.maxTextureSize()
                    val area = maxTexture * maxTexture
                    if (scrollArea >= area) {
                        val maxHeight = area / width
                        pageHeight = maxHeight - (maxHeight / 10)
                    }
                    if (pageHeight <= getHeight()) {
                        captureListener = myCaptureListener
                        captureHeight = 0
                        captureStart = false
                        captureMeasured = false
                        captureDrawn = false
                        post(Runnable { capture() })
                        return
                    }
                } catch (e: Exception) {
                    AppLog.skipped("MyWebCoord.startCapture", e)
                }
            } catch (_: Exception) {
                pageHeight = 0
            }
        } else {
            pageHeight = 0
        }
        if (captureHeight == pageHeight) {
            return
        }
        captureHeight = pageHeight
        if (pageHeight > 0) {
            captureListener = myCaptureListener
            captureStart = true
            captureMeasured = false
            captureDrawn = false
        } else {
            captureListener = null
            captureStart = false
            captureMeasured = false
            captureDrawn = false
        }
        post { requestLayoutTask() }
    }

    fun moveIcon(x: Int, y: Int) {
        var x = x
        var y = y
        val drawable = iconDrawable ?: return
        val iconWidth = this.iconWidth
        val right = x + iconWidth
        val areaWidth = this.areaWidth
        if (right > areaWidth) {
            x = areaWidth - iconWidth
        }
        val iconHeight = this.iconHeight
        val bottom = y + iconHeight
        val areaHeight = this.areaHeight
        if (bottom > areaHeight) {
            y = areaHeight - iconHeight
        }
        if (x < 0) {
            x = 0
        }
        if (y < 0) {
            y = 0
        }
        iconX = x
        iconY = y
        val iconHalf = this.iconHalf
        val shiftX = iconShiftX
        circleX = x + iconHalf + shiftX
        val shiftY = iconShiftY
        circleY = iconHalf + y + shiftY
        val iconSize = iconRadius
        val inset = (MainApp.dp48 - iconSize) / 2
        val left = x + inset + shiftX
        val top = inset + y + shiftY
        drawable.setBounds(left, top, left + iconSize, iconSize + top)
        invalidate()
    }

    fun updateCloseHint(tabX: Float, layoutRtl: Boolean) {
        var tabX = tabX
        if (layoutRtl) {
            tabX = getWidth() - tabX
        }
        var closeShift = 0.0f
        if (tabX < 0.0f) {
            closeShift = -1.0f
        } else {
            val dp40Px = MainApp.dp40
            if (tabX < dp40Px) {
                closeShift = (tabX / dp40Px) - 1.0f
            }
        }
        if (closeFill != null) {
            var shift = closeWidth * closeShift
            this.closeShift = shift
            if (layoutRtl) {
                shift = -shift
                this.closeShift = shift
            }
            if ((closeShiftLast).compareTo(shift) != 0) {
                closeShiftLast = this.closeShift
                invalidate()
                return
            }
            return
        }
        val fillPaint = Paint()
        closeFill = fillPaint
        fillPaint.setAntiAlias(true)
        closeFill?.style = Paint.Style.FILL
        closeFill?.setColor(if (AppState.darkWeb) 0xFF212121.toInt() else 0xFF000000.toInt())
        val strokeWidth = MainApp.dp1.toFloat()
        val strokePaint = Paint()
        closeStroke = strokePaint
        strokePaint.setAntiAlias(true)
        closeStroke?.style = Paint.Style.STROKE
        closeStroke?.strokeWidth = strokeWidth
        closeStroke?.setColor(0xFFB0B0B0.toInt())
        val textPaint = Paint()
        closeTextPaint = textPaint
        textPaint.setAntiAlias(true)
        closeTextPaint?.setColor(if (AppState.darkWeb) MainConst.TEXT_LIGHT else -1)
        closeTextPaint?.setTextSize(MainApp.dp16.toFloat())
        val hintRect = RectF()
        closeRect = hintRect
        val strokeRect = RectF()
        closeStrokeRect = strokeRect
        val textBounds = Rect()
        closeTextBounds = textBounds
        val text = getContext().getString(AppR.string.delete_tab)
        closeText = text
        closeTextPaint?.getTextBounds(text, 0, text.length, textBounds)
        val halfTextWidth = textBounds.width() / 2.0f
        val halfTextHeight = textBounds.height() / 2.0f
        val hintHalfWidth = MainApp.dp16 + halfTextWidth
        val dp8Px = MainApp.dp8
        val hintHeight = dp8Px + halfTextHeight
        var width = hintHalfWidth - dp8Px
        val height = getHeight() / 2.0f
        if (layoutRtl) {
            width = getWidth() - width
            closeRect?.set(width - hintHalfWidth, height - hintHeight, width + hintHalfWidth + MainApp.dp8, hintHeight + height)
        } else {
            closeRect?.set((width - hintHalfWidth) - MainApp.dp8, height - hintHeight, width + hintHalfWidth, hintHeight + height)
        }
        val hintWidth = hintHalfWidth * 2.0f
        closeWidth = hintWidth
        strokeRect.left = hintRect.left + strokeWidth
        strokeRect.top = hintRect.top + strokeWidth
        strokeRect.right = hintRect.right + strokeWidth
        strokeRect.bottom = hintRect.bottom + strokeWidth
        closeTextX = (width - halfTextWidth) - textBounds.left
        closeTextY = (height - halfTextHeight) - textBounds.top
        var initialShift = hintWidth * closeShift
        this.closeShift = initialShift
        if (layoutRtl) {
            initialShift = -initialShift
            this.closeShift = initialShift
        }
        closeShiftLast = initialShift
        if (abs(initialShift) < closeWidth) {
            invalidate()
        }
    }

    public override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        if (captureStart && captureMeasured) {
            captureStart = false
            captureMeasured = false
            captureDrawn = true
            invalidate()
        } else if (captureDrawn) {
            captureStart = false
            captureMeasured = false
            captureDrawn = false
            post(Runnable { notifyCapture() })
        }
        if (iconDrawable != null) {
            this.iconFill?.let { iconFill ->
                canvas.drawCircle(circleX.toFloat(), circleY.toFloat(), iconRadius.toFloat(), iconFill)
            }
            this.iconStroke?.let { iconStroke ->
                canvas.drawCircle(
                    circleX.toFloat(),
                    circleY.toFloat(),
                    iconRadius - (MainApp.dp1 / 2.0f),
                    iconStroke
                )
            }
            iconDrawable?.draw(canvas)
        }
        val closeFill = this.closeFill
        val closeRect = this.closeRect
        val closeStroke = this.closeStroke
        val closeStrokeRect = this.closeStrokeRect
        val closeTextPaint = this.closeTextPaint
        val closeText = this.closeText
        if (closeFill == null || closeRect == null || closeStroke == null || closeStrokeRect == null || closeTextPaint == null || closeText == null || closeTextBounds == null || abs(
                closeShift
            ) >= closeWidth
        ) {
            return
        }
        canvas.translate(closeShift, 0.0f)
        val radius = MainApp.dp16.toFloat()
        canvas.drawRoundRect(closeRect, radius, radius, closeFill)
        val strokeRadius = MainApp.dp16.toFloat()
        canvas.drawRoundRect(closeStrokeRect, strokeRadius, strokeRadius, closeStroke)
        canvas.drawText(closeText, closeTextX, closeTextY, closeTextPaint)
    }

    override fun dispatchTouchEvent(event: MotionEvent?): Boolean {
        val snapZone: Int
        val iconCenter: Int
        val areaWidth: Int
        val toX: Int
        val distance: kotlin.Float
        if (event == null) {
            return false
        }
        val actionMasked = event.actionMasked
        if (actionMasked == MotionEvent.ACTION_DOWN) {
            val x = event.x
            val y = event.y
            touchX = Math.round(x)
            touchY = Math.round(y)
        } else if (actionMasked == MotionEvent.ACTION_UP) {
            if (iconDrawable != null && moveAnim == null) {
                snapZone = Math.round(this.areaWidth / 3.0f)
                val iconX = this.iconX
                animFromX = iconX
                animFromY = iconY
                iconCenter = iconX + iconHalf
                if (iconCenter < snapZone) {
                    snapSide = 1
                    toX = MainApp.dp4
                    animToX = toX
                } else {
                    areaWidth = this.areaWidth
                    if (iconCenter > areaWidth - snapZone) {
                        snapSide = 3
                        toX = (areaWidth - iconWidth) - MainApp.dp4
                        animToX = toX
                    } else {
                        snapSide = 2
                        toX = Math.round((areaWidth - iconWidth) / 2.0f)
                        animToX = toX
                    }
                }
                val toY = (areaHeight - iconHeight) - MainApp.dp8
                animToY = toY
                distance = pointDistance(animFromX.toFloat(), toX.toFloat(), animFromY.toFloat(), toY.toFloat())
                if (distance <= 0.0f) {
                    clearIcon()
                } else {
                    animDistance = distance
                    animValue = distance
                    animPosted = false
                    val anim = ValueAnimator.ofFloat(distance, 0.0f)
                    moveAnim = anim
                    anim.setDuration(
                        ((distance * 400.0f) / min(
                            this.areaWidth,
                            areaHeight
                        )).toLong()
                    )
                    moveAnim?.addUpdateListener(MoveAnimUpdate())
                    moveAnim?.addListener(clearIconAnimListener())
                    moveAnim?.start()
                }
            }
            if (pullActive && pullState != 2 && ZoneSettings.pullRefresh.value && pullListener != null) {
                pullListener?.onPull(event.x, event.y, actionMasked)
            }
            pullActive = false
            pullArmed = false
            pullState = 0
        } else if (actionMasked != MotionEvent.ACTION_MOVE) {
            if (actionMasked == MotionEvent.ACTION_CANCEL) {
                if (iconDrawable != null) {
                    snapZone = Math.round(this.areaWidth / 3.0f)
                    val iconX = this.iconX
                    animFromX = iconX
                    animFromY = iconY
                    iconCenter = iconX + iconHalf
                    if (iconCenter < snapZone) {
                        snapSide = 1
                        toX = MainApp.dp4
                        animToX = toX
                    } else {
                        areaWidth = this.areaWidth
                        if (iconCenter > areaWidth - snapZone) {
                            snapSide = 3
                            toX = (areaWidth - iconWidth) - MainApp.dp4
                            animToX = toX
                        } else {
                            snapSide = 2
                            toX = Math.round((areaWidth - iconWidth) / 2.0f)
                            animToX = toX
                        }
                    }
                    val toY = (areaHeight - iconHeight) - MainApp.dp8
                    animToY = toY
                    distance = pointDistance(animFromX.toFloat(), toX.toFloat(), animFromY.toFloat(), toY.toFloat())
                    if (distance <= 0.0f) {
                        clearIcon()
                    } else {
                        animDistance = distance
                        animValue = distance
                        animPosted = false
                        val anim = ValueAnimator.ofFloat(distance, 0.0f)
                        moveAnim = anim
                        anim.setDuration(
                            ((distance * 400.0f) / min(
                                this.areaWidth,
                                areaHeight
                            )).toLong()
                        )
                        moveAnim?.addUpdateListener(MoveAnimUpdate())
                        moveAnim?.addListener(clearIconAnimListener())
                        moveAnim?.start()
                    }
                }
                if (pullActive) {
                    pullListener?.onPull(event.x, event.y, actionMasked)
                }
                pullActive = false
                pullArmed = false
                pullState = 0
            } else if (actionMasked == MotionEvent.ACTION_POINTER_DOWN) {
                cancelPull()
            }
        } else if (iconDrawable != null) {
            val moveX = event.x
            val moveY = event.y
            if (pointDistance(touchX.toFloat(), moveX, touchY.toFloat(), moveY) >= MainApp.dp4 / 2.0f) {
                touchX = Math.round(moveX)
                val newTouchY = Math.round(moveY)
                touchY = newTouchY
                moveIcon(touchX + dragOffsetX, newTouchY + dragOffsetY)
                if (pullActive && pullState != 2 && ZoneSettings.pullRefresh.value && pullListener?.onPull(
                        event.x,
                        event.y,
                        actionMasked
                    ) == true
                ) {
                    pullState = 1
                }
            }
        } else if (pullActive) {
            pullState = 1
        }
        return super.dispatchTouchEvent(event)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val captureHeight = this.captureHeight
        if (captureHeight > 0) {
            captureMeasured = true
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(captureHeight, View.MeasureSpec.EXACTLY))
        } else {
            captureMeasured = false
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        }
    }

    override fun onTouchEvent(event: MotionEvent?): Boolean {
        val armed: Boolean
        if (event == null) {
            return false
        }
        val actionMasked = event.actionMasked
        if (actionMasked == MotionEvent.ACTION_DOWN) {
            if (BrowserSettings.showStatus.value) {
                pullArmed = true
                armed = true
            } else {
                armed = event.y > (MainApp.dp16.toFloat())
                pullArmed = armed
            }
            if (armed && !pullActive) {
                pullActive = true
                pullState = 0
                return true
            }
        } else if (actionMasked == MotionEvent.ACTION_MOVE && pullArmed && !pullActive) {
            pullActive = true
            pullState = 0
        }
        return true
    }

    fun setMoveListener(dialogSeekListener: DialogSeekListener?) {
        seekListener = dialogSeekListener
    }

    fun setTouchListener(myTouchListener: MyTouchListener?) {
        pullListener = myTouchListener
    }

    fun cancelPull() {
        if (pullActive) {
            val touchListener: MyTouchListener? = if (pullState == 1 && ZoneSettings.pullRefresh.value) pullListener else null
            if (pullState == 1 && ZoneSettings.pullRefresh.value && touchListener != null) {
                touchListener.onPull(0.0f, 0.0f, 3)
            }
            pullState = 2
        }
    }

    fun clearIcon() {
        if (iconDrawable != null) {
            iconDrawable = null
            iconFill = null
            iconStroke = null
            moveAnim = null
            invalidate()
            seekListener?.onValue(snapSide)
        }
    }

    companion object {
    }
}
