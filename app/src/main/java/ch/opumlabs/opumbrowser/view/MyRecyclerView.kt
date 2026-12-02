package ch.opumlabs.opumbrowser.view

import android.animation.Animator
import android.animation.ValueAnimator
import android.animation.ValueAnimator.AnimatorUpdateListener
import android.content.Context
import android.graphics.Canvas
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.view.MotionEvent
import android.view.View
import android.view.ViewOutlineProvider
import androidx.recyclerview.widget.RecyclerView
import ch.opumlabs.opumbrowser.image.ImageSizeListener
import ch.opumlabs.opumbrowser.main.MainApp

class MyRecyclerView(context: Context?) : RecyclerView(context!!) {
    var alive: Boolean
    var shadowDrawable: Drawable? = null
    var shadowHidden: Boolean = false
    var roundTop: Boolean = false
    var roundBottom: Boolean = false
    var clipOn: Boolean = false
    var cornerSize: Int
    var sizeCallback: ImageSizeListener? = null
    var fadeListener: MyFadeListener? = null
    var fadeAnim: ValueAnimator? = null
    var fadeOut: Boolean = false
    var borderRect: RectF? = null
    var borderWidth: Float = 0f
    var borderHalf: Float = 0f
    var borderPaint: Paint? = null
    var lineY: Float = 0f
    var linePaint: Paint? = null
    var pullDownOn: Boolean = false
    var animValue: Float = 0f
    var animPosted: Boolean = false
    var animRunnable: Runnable?

    internal inner class RoundOutline : ViewOutlineProvider() {
        override fun getOutline(view: View?, outline: Outline?) {
            if (outline != null) {
                val recyclerView = this@MyRecyclerView
                val roundTop = recyclerView.roundTop
                val roundBottom = recyclerView.roundBottom
                if (!roundTop) {
                    if (roundBottom) {
                        outline.setRoundRect(
                            0,
                            -recyclerView.cornerSize,
                            recyclerView.width,
                            recyclerView.height,
                            recyclerView.cornerSize.toFloat()
                        )
                    }
                } else {
                    if (roundBottom) {
                        outline.setRoundRect(
                            0,
                            0,
                            recyclerView.width,
                            recyclerView.height,
                            recyclerView.cornerSize.toFloat()
                        )
                        return
                    }
                    val width = recyclerView.width
                    val height = recyclerView.height
                    val cornerSize = recyclerView.cornerSize
                    outline.setRoundRect(0, 0, width, height + cornerSize, cornerSize.toFloat())
                }
            }
        }
    }

    internal inner class FadeAnimUpdate : AnimatorUpdateListener {
        override fun onAnimationUpdate(valueAnimator: ValueAnimator) {
            if (fadeAnim != null) {
                val animatedValue = (valueAnimator.animatedValue as Float)
                if (fadeAnim != null) {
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

    private fun fadeEndAnimListener(): Animator.AnimatorListener {
        return object : Animator.AnimatorListener {
            override fun onAnimationCancel(animator: Animator) {
                if (fadeAnim != null) {
                    fadeAnim = null
                    if (fadeOut) {
                        setVisibility(View.GONE)
                        val fadeListener = this@MyRecyclerView.fadeListener
                        fadeListener?.onFadeEnd(false)
                    }
                }
            }

            override fun onAnimationEnd(animator: Animator) {
                if (fadeAnim == null) {
                    return
                }
                MainApp.postToMain(context, Runnable { fadeAnimEnd() })
            }

            override fun onAnimationRepeat(animator: Animator) {
            }

            override fun onAnimationStart(animator: Animator) {
            }
        }
    }

    private fun setValAnimShowTask(): Runnable {
        return Runnable {
            animPosted = false
            if (fadeAnim == null) {
                return@Runnable
            }
            setValAnimShow(animValue)
        }
    }

    private fun fadeAnimEnd() {
        if (fadeAnim != null) {
            fadeAnim = null
            if (!fadeOut) {
                setValAnimShow(1.0f)
                return
            }
            setVisibility(View.GONE)
            fadeListener?.onFadeEnd(false)
        }
    }

    init {
        this.animRunnable = setValAnimShowTask()
        this.cornerSize = MainApp.dp16
        updateClip()
        this.alive = true
    }

    private fun setShadowRect(color: Int) {
        val drawable = shadowDrawable
        if (drawable == null || color == 0) {
            return
        }
        drawable.setBounds(0, 0, color, MainApp.dp16)
    }

    fun setValAnimShow(alpha: Float) {
        setAlpha(alpha)
        setScaleX(alpha)
        setScaleY(alpha)
        if (getVisibility() != View.VISIBLE) {
            setVisibility(View.VISIBLE)
        }
        invalidate()
    }

    public override fun dispatchDraw(canvas: Canvas) {
        val target: Canvas
        if (alive) {
            val linePaintNow = linePaint
            if (linePaintNow != null) {
                val width = getWidth()
                val height = getHeight()
                val lineY = this.lineY
                val right = width.toFloat()
                target = canvas
                target.drawLine(0.0f, lineY, right, lineY, linePaintNow)
                val bottom = height - this.lineY
                target.drawLine(0.0f, bottom, right, bottom, linePaintNow)
            } else {
                target = canvas
            }
            super.dispatchDraw(target)
            val rect = borderRect
            val paint: Paint? = if (rect != null) borderPaint else null
            if (rect != null && paint != null) {
                val radius = cornerSize.toFloat()
                target.drawRoundRect(rect, radius, radius, paint)
            }
            if (shadowHidden) return
            val drawable = shadowDrawable ?: return
            drawable.draw(target)
        }
    }

    override fun invalidate() {
        if (alive) {
            super.invalidate()
        }
    }

    override fun onSizeChanged(width: Int, height: Int, oldWidth: Int, oldHeight: Int) {
        super.onSizeChanged(width, height, oldWidth, oldHeight)
        borderRect?.let { rect ->
            val borderHalf = this.borderHalf
            rect.set(borderHalf, borderHalf, width - borderHalf, height - borderHalf)
        }
        setShadowRect(width)
        sizeCallback?.onSize(this, width, height)
    }

    override fun onTouchEvent(event: MotionEvent?): Boolean {
        if (pullDownOn) {
            pullDownOn = false
            event?.action = 3
        }
        return super.onTouchEvent(event)
    }

    fun release() {
        if (alive) {
            alive = false
            stopScroll()
            this.fadeAnim?.let { fadeAnim ->
                fadeAnim.cancel()
                this.fadeAnim = null
            }
            shadowDrawable = null
            sizeCallback = null
            fadeListener = null
            borderRect = null
            borderPaint = null
            linePaint = null
        }
    }

    fun setPullDown(pullDownOn: Boolean) {
        this.pullDownOn = pullDownOn
    }

    fun setRoundSize(cornerSize: Int) {
        this.cornerSize = cornerSize
    }

    fun setSizeListener(imageSizeListener: ImageSizeListener?) {
        sizeCallback = imageSizeListener
    }

    fun applyRound(roundTop: Boolean, roundBottom: Boolean) {
        if (this.roundTop == roundTop && this.roundBottom == roundBottom) {
            return
        }
        this.roundTop = roundTop
        this.roundBottom = roundBottom
        updateClip()
    }

    fun updateClip() {
        val roundTop = this.roundTop
        val clipOn = roundTop || roundBottom
        if (this.clipOn == clipOn) {
            return
        }
        this.clipOn = clipOn
        if (!roundTop && !roundBottom) {
            setClipToOutline(false)
        } else {
            setOutlineProvider(RoundOutline())
            setClipToOutline(true)
        }
    }

    fun startFade(originX: Int, originY: Int, fadeIn: Boolean, myFadeListener: MyFadeListener?) {
        if (this.fadeAnim != null) {
            return
        }
        fadeOut = !fadeIn
        fadeListener = myFadeListener
        setPivotX(originX.toFloat())
        setPivotY(originY.toFloat())
        if (fadeIn) {
            animValue = 0.0f
            animPosted = false
            val fadeAnim = ValueAnimator.ofFloat(0.0f, 1.0f)
            this.fadeAnim = fadeAnim
            fadeAnim?.interpolator = android.view.animation.DecelerateInterpolator()
        } else {
            animValue = 1.0f
            animPosted = false
            val fadeAnim = ValueAnimator.ofFloat(1.0f, 0.0f)
            this.fadeAnim = fadeAnim
            fadeAnim?.interpolator = android.view.animation.AccelerateInterpolator()
        }
        this.fadeAnim?.duration = 200L
        this.fadeAnim?.addUpdateListener(FadeAnimUpdate())
        this.fadeAnim?.addListener(fadeEndAnimListener())
        this.fadeAnim?.start()
    }

    companion object {
    }
}
