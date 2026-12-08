package ch.opumlabs.opumbrowser.view

import android.view.View
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.R as AppR
import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.pref.store.ZoneSettings
import android.animation.Animator
import android.animation.ValueAnimator
import android.animation.ValueAnimator.AnimatorUpdateListener
import android.content.Context
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.ScreenUtil.topBarHeight
import ch.opumlabs.opumbrowser.main.ScreenUtil.dpToPx
import ch.opumlabs.opumbrowser.main.ScreenUtil.isRtl
import ch.opumlabs.opumbrowser.web.WebViewActivity
import kotlin.math.max
import kotlin.math.min

class MyScrollBar : MyFadeView {
    var hRadius: Float = 0f
    var hTouchSlop: Float = 0f
    var vThumbHeight: Int = 0
    var vThumbHalf: Float = 0f
    var vBarHalf: Float = 0f
    var vTouchSlop: Float = 0f
    var vBarOffset: Float = 0f
    var haloHalf: Float = 0f
    var layoutRtl: Boolean = false
    var active: Boolean = false
    var leftSide: Boolean = false
    var topInset: Int = 0
    var bottomInset: Int = 0
    var horizontal: Boolean = false
    var useListenerRange: Boolean = false
    var compact: Boolean = false
    var barListener: ScrollBarListener? = null
    var rangeStart: Int = 0
    var rangeEnd: Int = 0
    var skipNextPos: Boolean = false
    var lastPos: Int = 0
    var thumbPos: Int = 0
    var lastFraction: Float = 0f
    var lastValue: Int = 0
    var iconDirty: Boolean = false
    var thumbColor: Int = 0
    var thumbAlphaFull: Int = 0
    var thumbPaint: Paint? = null
    var thumbRect: RectF? = null
    var haloColor: Int = 0
    var haloAlpha: Int = 0
    var haloPaint: Paint? = null
    var pressAnim: ValueAnimator? = null
    var releaseAnim: ValueAnimator? = null
    var haloScale: Float = 0f
    var haloRect: RectF? = null
    var dragging: Boolean = false
    var pressValue: Float = 0f
    var pressPosted: Boolean = false
    var pressRunnable: Runnable?
    var releaseValue: Float = 0f
    var releasePosted: Boolean = false
    var thumbCorner: Int = 0
    var releaseRunnable: Runnable?
    var thumbWidth: Int = 0
    var thumbHeight: Int = 0
    var hThumbSize: Int = 0
    var hThumbHalf: Float = 0f
    var hIconSize: Int = 0

    internal inner class PressAnimUpdate : AnimatorUpdateListener {
        override fun onAnimationUpdate(valueAnimator: ValueAnimator) {
            if (barListener != null) {
                val animatedValue = (valueAnimator.animatedValue as Float)
                if (pressAnim != null) {
                    pressValue = animatedValue
                    if (pressPosted) {
                        return
                    }
                    pressPosted = true
                    MainApp.postToMain(context, pressRunnable)
                }
            }
        }
    }

    private fun pressAnimListener(): Animator.AnimatorListener {
        return object : Animator.AnimatorListener {
            override fun onAnimationCancel(animator: Animator) {
                if (pressAnim == null) {
                    return
                }
                pressAnim = null
                invalidate()
            }

            override fun onAnimationEnd(animator: Animator) {
                if (pressAnim == null) {
                    return
                }
                MainApp.postToMain(context, Runnable { pressAnimEnd() })
            }

            override fun onAnimationRepeat(animator: Animator) {
            }

            override fun onAnimationStart(animator: Animator) {
            }
        }
    }

    private fun setValPreScaleUpTask(): Runnable {
        return Runnable {
            pressPosted = false
            if (pressAnim == null) {
                return@Runnable
            }
            setValPreScaleUp(pressValue)
        }
    }

    private fun pressAnimEnd() {
        if (pressAnim == null) {
            return
        }
        pressAnim = null
        setValPreScaleUp(1.0f)
    }

    internal inner class ReleaseAnimUpdate : AnimatorUpdateListener {
        override fun onAnimationUpdate(valueAnimator: ValueAnimator) {
            if (barListener != null) {
                val animatedValue = (valueAnimator.animatedValue as Float)
                if (releaseAnim != null) {
                    releaseValue = animatedValue
                    if (releasePosted) {
                        return
                    }
                    releasePosted = true
                    MainApp.postToMain(context, releaseRunnable)
                }
            }
        }
    }

    private fun releaseAnimListener(): Animator.AnimatorListener {
        return object : Animator.AnimatorListener {
            override fun onAnimationCancel(animator: Animator) {
                if (releaseAnim == null) {
                    return
                }
                releaseAnim = null
                invalidate()
            }

            override fun onAnimationEnd(animator: Animator) {
                if (releaseAnim == null) {
                    return
                }
                MainApp.postToMain(context, Runnable { releaseAnimEnd() })
            }

            override fun onAnimationRepeat(animator: Animator) {
            }

            override fun onAnimationStart(animator: Animator) {
            }
        }
    }

    private fun setValPreScaleDnTask(): Runnable {
        return Runnable {
            releasePosted = false
            if (releaseAnim == null) {
                return@Runnable
            }
            setValPreScaleDn(releaseValue)
        }
    }

    private fun releaseAnimEnd() {
        if (releaseAnim == null) {
            return
        }
        releaseAnim = null
        setValPreScaleDn(0.8f)
    }

    interface ScrollBarListener {
        fun scrollTo(position: Int)

        fun scrollPos(): Int

        fun onDragEnd()

        fun scrollRange(): Int

        fun scrollExtent(): Int
    }

    constructor(context: Context) : super(context) {
        pressRunnable = setValPreScaleUpTask()
        releaseRunnable = setValPreScaleDnTask()
        setupBar(context, false)
    }

    private fun setScrollPos(scrollPosState: Float) {
        val offset: Float
        val height: Int
        if (skipNextPos) {
            skipNextPos = false
            return
        }
        if (horizontal) {
            offset = hThumbHalf
            height = getWidth()
        } else {
            offset = vThumbHalf
            height = getHeight()
        }
        val thumbPos =
            min(max(Math.round(topInset + offset), Math.round(scrollPosState)), Math.round((height - bottomInset) - offset))
        this.thumbPos = thumbPos
        if (thumbPos == lastPos) {
            show(true)
            return
        }
        lastPos = thumbPos
        iconDirty = true
        invalidate()
        show(true)
    }

    fun setValPreScaleDn(haloScale: Float) {
        if (barListener == null) {
            return
        }
        this.haloScale = haloScale
        invalidate()
    }

    fun setValPreScaleUp(haloScale: Float) {
        if (barListener == null) {
            return
        }
        this.haloScale = haloScale
        invalidate()
    }

    fun setupBar(context: Context?, vertical: Boolean) {
        val found: Boolean
        active = true
        if (vertical) {
            setImmediate(true)
            topInset = topBarHeight()
            if (ZoneSettings.scrollPos.value == 1) {
                leftSide = true
            }
            found = true
        } else {
            found = false
        }
        setShowTime(1000)
        setTouchable(true)
        setAutoHide(true)
        setInvisible(true)
        lastPos = -1
        lastValue = -1
        if (!found) {
            layoutRtl = isRtl(context)
        } else {
            useListenerRange = true
            compact = true
        }
    }

    override fun invalidate() {
        if (active) {
            super.invalidate()
            drawTick++
        }
    }

    fun releaseAll() {
        active = false
        fadeRelease()
        this.pressAnim?.let { pressAnim ->
            pressAnim.cancel()
            this.pressAnim = null
        }
        this.releaseAnim?.let { releaseAnim ->
            releaseAnim.cancel()
            this.releaseAnim = null
        }
        barListener = null
        iconRes = 0
        thumbPaint = null
        haloPaint = null
        thumbRect = null
        haloRect = null
    }

    fun applyTheme() {
        val paint = thumbPaint
        if (paint == null || haloPaint == null) {
            return
        }
        val darkUi = AppState.darkUi
        val thumbColor = if (darkUi) MainConst.TEXT_LIGHT else ch.opumlabs.opumbrowser.pref.ButtonTint.soft()
        this.thumbColor = thumbColor
        haloColor = if (darkUi) 0xFF3F3F3F.toInt() else 0xFFDADADA.toInt()
        paint.setColor(thumbColor)
        haloPaint?.setColor(haloColor)
        haloPaint?.setAlpha(haloAlpha)
    }

    fun reportScroll(scrollPosState: Float, vertical: Boolean) {
        val thumbSize: Int
        val thumbPos: Float
        val height: Int
        val value: Int
        val scrollBarListener = barListener ?: return
        val scrollRange = if (useListenerRange) scrollBarListener.scrollRange() - scrollBarListener.scrollExtent() else (rangeEnd - rangeStart) + 1
        if (scrollRange > 0) {
            if (horizontal) {
                thumbSize = hThumbSize
                thumbPos = hThumbHalf
                height = getWidth()
            } else {
                thumbSize = vThumbHeight
                thumbPos = vThumbHalf
                height = getHeight()
            }
            val topInset = this.topInset
            val range = height - ((bottomInset + topInset) + thumbSize)
            if (range > 0) {
                val moved = scrollPosState - (topInset + thumbPos)
                var lastFraction = 0.0f
                if (moved > 0.0f) {
                    val rangeF = range.toFloat()
                    lastFraction = if (moved >= rangeF) 1.0f else moved / rangeF
                }
                if (useListenerRange) {
                    value = Math.round(scrollRange * lastFraction)
                } else {
                    val rangeFValue = scrollRange.toFloat()
                    value = min(max(0, Math.round(rangeFValue * lastFraction)), Math.round(rangeFValue))
                }
                val lastFractionNow = this.lastFraction
                if (lastFraction >= lastFractionNow || value <= lastValue) {
                    if (lastFraction <= lastFractionNow || value >= lastValue) {
                        this.lastFraction = lastFraction
                        if (value != lastValue) {
                            lastValue = value
                            if (vertical) {
                                barListener?.scrollTo(value)
                            }
                        }
                    }
                }
            }
        }
    }

    fun useCompact() {
        useListenerRange = true
        compact = true
        layoutRtl = false
    }

    fun updatePos(rangeStart: Int, rangeEnd: Int) {
        val thumbSize: Int
        val thumbPos: Float
        val height: Int
        val thumbPosValue: Float
        val listener = barListener
        if (listener != null) {
            if (!useListenerRange) {
                this.rangeStart = rangeStart
                this.rangeEnd = rangeEnd
                if (rangeEnd == 0) {
                    hide(false)
                    return
                }
            }
            if (horizontal) {
                thumbSize = hThumbSize
                thumbPos = hThumbHalf
                height = getWidth()
            } else {
                thumbSize = vThumbHeight
                thumbPos = vThumbHalf
                height = getHeight()
            }
            val index = height - ((topInset + bottomInset) + thumbSize)
            if (index <= 0) {
                hide(false)
                return
            }
            val range = listener.scrollRange() - listener.scrollExtent()
            if (range <= 0) {
                hide(false)
                return
            }
            if (dragging) {
                return
            }
            val pos = listener.scrollPos()
            if (pos <= 0) {
                thumbPosValue = 0.0f
            } else {
                // a float division: (pos / range) on two Ints was always 0 below the end, so the thumb jumped to the top whenever
                // the page scrolled by itself (2026-11-19)
                thumbPosValue = if (pos >= range) 1.0f else pos.toFloat() / range
            }
            setScrollPos((index * thumbPosValue) + topInset + thumbPos)
            restartTimer()
        }
    }

    override fun onDetachedFromWindow() {
        this.pressAnim?.let { pressAnim ->
            pressAnim.cancel()
            this.pressAnim = null
        }
        this.releaseAnim?.let { releaseAnim ->
            releaseAnim.cancel()
            this.releaseAnim = null
        }
        super.onDetachedFromWindow()
    }

    /** Redraw counter for the Compose face (bumped by [invalidate]). */
    private var drawTick by androidx.compose.runtime.mutableIntStateOf(0)
    /** Icon in the thumb (resource) and where it goes; computed as before when [iconDirty] is set. */
    /** State, so a new icon recomposes [Face]; scrolling only redraws (2026-11-21). */
    private var iconRes by androidx.compose.runtime.mutableIntStateOf(0)
    private var iconL = 0f
    private var iconT = 0f
    private var iconW = 0f
    private var iconH = 0f

    init {
        setPage({ AppState.darkUi }) { Face() }
    }

    /** The old onDraw, drawn with Compose: thumb (circle or rounded bar), press halo, and the icon. */
    @androidx.compose.runtime.Composable
    private fun Face() {
        // [drawTick] is read only in the draw block below: a scroll step redraws the bar without recomposing it
        val res = iconRes
        val painter = if (res != 0) androidx.compose.ui.res.painterResource(res) else null
        androidx.compose.foundation.Canvas(androidx.compose.ui.Modifier.fillMaxSize()) {
            @Suppress("UNUSED_VARIABLE") val drawTickNow = drawTick
            if (!active || barListener == null) return@Canvas
            if (iconDirty) {
                iconDirty = false
                if (iconRes != 0) {
                    val pos = thumbPos
                    if (horizontal) {
                        iconL = Math.round(pos - hThumbHalf).toFloat()
                        iconW = hThumbSize.toFloat()
                        iconH = hIconSize.toFloat()
                        iconT = ((height - hIconSize) / 2).toFloat()
                    } else {
                        iconL = 0f
                        iconT = Math.round(pos - vThumbHalf).toFloat()
                        iconW = width.toFloat()
                        iconH = vThumbHeight.toFloat()
                    }
                }
            }
            val pressing = pressAnim != null || releaseAnim != null
            val thumb = thumbPaint
            fun thumbAlpha(): Int {
                if (!pressing) return thumbAlphaFull
                val a = Math.round((1.0f - haloScale) * thumbAlphaFull * 5.0f)
                return if (a > thumbAlphaFull) thumbAlphaFull else a
            }
            if (horizontal) {
                if (thumb != null && (pressing || !dragging)) {
                    drawCircle(color(thumbColor, thumbAlpha()), hRadius, androidx.compose.ui.geometry.Offset(thumbPos.toFloat(), size.height / 2f))
                }
                if (haloPaint != null && (dragging || pressing)) {
                    val cx = thumbPos.toFloat()
                    val cy = size.height / 2f
                    scale(haloScale, haloScale, androidx.compose.ui.geometry.Offset(cx, cy)) {
                        drawCircle(color(haloColor, Math.round((haloScale - 0.8f) * haloAlpha * 5.0f)), MainApp.dp20.toFloat(), androidx.compose.ui.geometry.Offset(cx, cy))
                    }
                }
            } else {
                if (thumb != null && thumbRect != null && (pressing || !dragging)) {
                    val left = if (leftSide || layoutRtl) vBarOffset - thumbWidth else size.width - vBarOffset
                    val top = thumbPos - vBarHalf
                    drawRoundRect(
                        color(thumbColor, thumbAlpha()),
                        androidx.compose.ui.geometry.Offset(left, top),
                        androidx.compose.ui.geometry.Size(thumbWidth.toFloat(), thumbHeight.toFloat()),
                        androidx.compose.ui.geometry.CornerRadius(thumbCorner.toFloat()),
                    )
                }
                if (haloPaint != null && haloRect != null && (dragging || pressing)) {
                    val width = size.width
                    val px = if (leftSide || layoutRtl) 0f else width
                    val py = thumbPos.toFloat()
                    scale(haloScale, haloScale, androidx.compose.ui.geometry.Offset(px, py)) {
                        drawOval(
                            color(haloColor, Math.round((haloScale - 0.8f) * haloAlpha * 5.0f)),
                            androidx.compose.ui.geometry.Offset(px - width, py - haloHalf),
                            androidx.compose.ui.geometry.Size(width * 2f, haloHalf * 2f),
                        )
                    }
                }
            }
            if (painter != null && iconW > 0f && iconH > 0f) {
                translate(iconL, iconT) {
                    with(painter) { draw(androidx.compose.ui.geometry.Size(iconW, iconH)) }
                }
            }
        }
    }

    private fun color(argb: Int, alpha: Int): androidx.compose.ui.graphics.Color =
        androidx.compose.ui.graphics.Color((argb and 0xFFFFFF) or (alpha.coerceIn(0, 255) shl 24))

    public override fun onSizeChanged(width: Int, height: Int, oldWidth: Int, oldHeight: Int) {
        updatePos(rangeStart, rangeEnd)
        super.onSizeChanged(width, height, oldWidth, oldHeight)
    }

    override fun onTouchEvent(event: MotionEvent?): Boolean {
        if (this.barListener == null) {
            dragging = false
            return false
        } else {
            if (event == null) {
                return false
            }
            val actionMasked = event.actionMasked
            if (actionMasked != MotionEvent.ACTION_DOWN) {
                if (actionMasked != MotionEvent.ACTION_UP) {
                    if (actionMasked == MotionEvent.ACTION_MOVE) {
                        if (dragging) {
                            val scrollPosState: Float
                            if (horizontal) {
                                scrollPosState = event.x
                            } else {
                                scrollPosState = event.y
                            }

                            setScrollPos(scrollPosState)
                            reportScroll(scrollPosState, true)
                            return true
                        }

                        return false
                    }

                    if (actionMasked != MotionEvent.ACTION_CANCEL) {
                        return true
                    }
                }

                if (dragging) {
                    show(true)
                    if (this.barListener != null && this.releaseAnim == null) {
                        val haloScale = this.haloScale
                        if (!(haloScale <= 0.8f)) {
                            releaseValue = haloScale
                            releasePosted = false
                            val releaseAnim = ValueAnimator.ofFloat(*floatArrayOf(haloScale, 0.8f))
                            this.releaseAnim = releaseAnim
                            releaseAnim.duration = 200L
                            this.releaseAnim?.interpolator = android.view.animation.AccelerateInterpolator()
                            this.releaseAnim?.addUpdateListener(ReleaseAnimUpdate())
                            this.releaseAnim?.addListener(releaseAnimListener())
                            this.pressAnim?.cancel()

                            this.releaseAnim?.start()
                        }
                    }

                    dragging = false
                }

                this.barListener?.let { barListener ->
                    barListener.onDragEnd()
                    return true
                }
            } else {
                val scrollPosState: Float
                if (horizontal) {
                    val x = event.x
                    val thumbX = thumbPos.toFloat()
                    val hTouchSlop = this.hTouchSlop
                    if (x < thumbX - hTouchSlop) {
                        return false
                    }

                    scrollPosState = x
                    if (x > thumbX + hTouchSlop) {
                        return false
                    }
                } else {
                    if (if (leftSide) event.x > vThumbHeight else event.x < width - vThumbHeight) {
                        return false
                    }

                    val y = event.y
                    val thumbY = thumbPos.toFloat()
                    val vTouchSlop = this.vTouchSlop
                    if (y < thumbY - vTouchSlop) {
                        return false
                    }

                    scrollPosState = y
                    if (y > thumbY + vTouchSlop) {
                        return false
                    }
                }

                dragging = true
                show(true)
                setScrollPos(scrollPosState)
                reportScroll(scrollPosState, false)
                if (this.barListener != null && this.pressAnim == null) {
                    this.haloScale = 0.8f
                    pressValue = 0.8f
                    pressPosted = false
                    val pressAnim = ValueAnimator.ofFloat(*floatArrayOf(0.8f, 1.0f))
                    this.pressAnim = pressAnim
                    pressAnim.duration = 200L
                    this.pressAnim?.interpolator = android.view.animation.DecelerateInterpolator()
                    this.pressAnim?.addUpdateListener(PressAnimUpdate())
                    this.pressAnim?.addListener(pressAnimListener())
                    this.releaseAnim?.cancel()

                    this.pressAnim?.start()
                    return true
                }
            }

            return true
        }
    }

    fun setListener(scrollBarListener: ScrollBarListener?) {
        val context = getContext()
        barListener = scrollBarListener
        if (horizontal) {
            val hThumbSize = MainApp.dp48
            this.hThumbSize = hThumbSize
            val hThumbHalf = hThumbSize / 2.0f
            this.hThumbHalf = hThumbHalf
            val hIconSize = MainApp.dp16
            this.hIconSize = hIconSize shl 1
            hRadius = hIconSize.toFloat()
            hTouchSlop = hThumbHalf + MainApp.dp4
            iconRes = AppR.drawable.outline_integration_instructions_2_white_24
            thumbColor = 0xA1000000.toInt()
            haloColor = 0xA1757575.toInt()
            val paint = Paint()
            this.thumbPaint = paint
            paint.setAntiAlias(true)
            val thumbPaint = this.thumbPaint
            val style = Paint.Style.FILL
            thumbPaint?.style = style
            this.thumbPaint?.setColor(thumbColor)
            val haloPaint = Paint()
            this.haloPaint = haloPaint
            haloPaint.setAntiAlias(true)
            this.haloPaint?.style = style
            this.haloPaint?.setColor(haloColor)
            thumbAlphaFull = paint.alpha
            haloAlpha = haloPaint.alpha
            return
        }
        thumbCorner = MainApp.dp8
        this.thumbWidth = MainApp.dp4 * 3
        thumbHeight = MainApp.dp16 shl 1
        val barSize = if (compact) dpToPx(context, 32.0f).toInt() else MainApp.dp48
        val vThumbHeight = MainApp.dp40
        this.vThumbHeight = vThumbHeight
        val vThumbHalf = vThumbHeight / 2.0f
        this.vThumbHalf = vThumbHalf
        vBarHalf = thumbHeight / 2.0f
        val vTouchSlop = vThumbHalf + MainApp.dp4
        this.vTouchSlop = vTouchSlop
        val thumbWidth = this.thumbWidth
        vBarOffset = ((barSize - thumbWidth) / 2.0f) + thumbWidth
        haloHalf = vTouchSlop * 2.0f
        iconRes = AppR.drawable.outline_unfold_more_2_white_36
        if (compact) {
            thumbColor = 0xA1A5A5A5.toInt()
        } else {
            thumbColor = if (AppState.darkUi) MainConst.TEXT_LIGHT else ch.opumlabs.opumbrowser.pref.ButtonTint.soft()
        }
        haloColor = if (AppState.darkUi) 0xFF3F3F3F.toInt() else 0xFFDADADA.toInt()
        thumbAlphaFull = 161
        haloAlpha = 161
        val thumbPaint = Paint()
        this.thumbPaint = thumbPaint
        thumbPaint.setAntiAlias(true)
        val thumbPaintNow = this.thumbPaint
        val style = Paint.Style.FILL
        thumbPaintNow?.style = style
        this.thumbPaint?.setColor(thumbColor)
        val paint = Paint()
        this.haloPaint = paint
        paint.setAntiAlias(true)
        this.haloPaint?.style = style
        this.haloPaint?.setColor(haloColor)
        this.haloPaint?.setAlpha(haloAlpha)
        thumbRect = RectF()
        haloRect = RectF()
    }

    fun setPosLeft(leftSide: Boolean) {
        if (this.leftSide == leftSide) {
            return
        }
        this.leftSide = leftSide
        requestLayout()
    }

    fun setPreColor(haloColor: Int) {
        if (this.haloColor == haloColor) return
        val paint = haloPaint ?: return
        this.haloColor = haloColor
        paint.setColor(haloColor)
        haloPaint?.setAlpha(haloAlpha)
        invalidate()
    }

    override fun setVisibility(visibility: Int) {
        super.setVisibility(visibility)
        if (visibility != View.VISIBLE) {
            var visible = true
            var found = false
            if (dragging) {
                dragging = false
                found = true
            }
            this.pressAnim?.let { pressAnim ->
                pressAnim.cancel()
                this.pressAnim = null
                found = true
            }
            val releaseAnim = this.releaseAnim
            if (releaseAnim != null) {
                releaseAnim.cancel()
                this.releaseAnim = null
            } else {
                visible = found
            }
            if (visible) {
                invalidate()
            }
        }
    }

    constructor(webViewActivity: WebViewActivity) : super(webViewActivity) {
        this.pressRunnable = setValPreScaleUpTask()
        this.releaseRunnable = setValPreScaleDnTask()
        setupBar(webViewActivity, true)
    }

    companion object {
    }
}
