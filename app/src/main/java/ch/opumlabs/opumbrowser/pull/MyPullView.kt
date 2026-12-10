package ch.opumlabs.opumbrowser.pull

import ch.opumlabs.opumbrowser.main.MainConst
import android.view.View

import android.view.ViewConfiguration
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.pref.store.PdfSettings
import android.view.animation.Animation
import android.view.animation.DecelerateInterpolator
import android.view.animation.Transformation
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.web.WebViewActivity
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import ch.opumlabs.opumbrowser.main.ScreenUtil
import ch.opumlabs.opumbrowser.main.ColorUtil

class MyPullView(webViewActivity: WebViewActivity, darkParam: Boolean) :
    MyCircleImageView(webViewActivity) {
    var refreshListener: OnRefreshListener? = null
    var refreshing: Boolean = false
    var touchSlop: Int
    var totalDrag: Float
    var currentTarget: Int = 0
    var touchDown: Boolean = false
    var initialMotionY: Float = 0f
    var downX: Float = 0f
    var downY: Float = 0f
    var beingDragged: Boolean = false
    var animFrom: Int = 0
    var spinner: MyMaterialProgressDrawable?
    var decelerate: DecelerateInterpolator?
    var scaleDownAnim: Animation? = null
    var alphaStartAnim: Animation? = null
    var alphaMaxAnim: Animation? = null
    var spinnerOffset: Float
    var ringBgColor: Int
    var spinnerShown: Boolean
    var toStartAnim: Animation
    var refreshAnimListener: Animation.AnimationListener?
    var toCorrectAnim: Animation
    var overscroll: Float = 0f
    var moveRunnable: Runnable?

    private fun spinnerAnimListener(): Animation.AnimationListener {
        return object : Animation.AnimationListener {
            override fun onAnimationEnd(animation: Animation?) {
                if (spinner == null) {
                    return
                }
                val shrink = ShrinkAnim()
                scaleDownAnim = shrink
                shrink.duration = 150L
                setAnimationListener(null)
                clearAnimation()
                startAnimation(scaleDownAnim)
            }

            override fun onAnimationRepeat(animation: Animation?) {
            }

            override fun onAnimationStart(animation: Animation?) {
            }
        }
    }

    internal inner class MoveToStartAnim : Animation() {
        public override fun applyTransformation(interpolatedTime: Float, transformation: Transformation?) {
            val pullView = this@MyPullView
            if (pullView.spinner == null) {
                return
            }
            val animFrom = pullView.animFrom
            val currentTarget = animFrom - ((animFrom * interpolatedTime).toInt())
            pullView.currentTarget = currentTarget
            pullView.translationY = (pullView.topOffset + currentTarget).toFloat()
        }
    }

    private fun resetSpinnerStep(): Animation.AnimationListener {
        fun stopRefreshing() {
            if (refreshing) {
                refreshing = false
                val animationListener = refreshAnimListener
                if (this.spinner == null) {
                    return
                }
                val shrink = ShrinkAnim()
                scaleDownAnim = shrink
                shrink.duration = 150L
                setAnimationListener(animationListener)
                clearAnimation()
                startAnimation(scaleDownAnim)
            }
        }
        return object : Animation.AnimationListener {
            override fun onAnimationEnd(animation: Animation?) {
                if (!refreshing) {
                    resetSpinner()
                    return
                }
                val spinner = this@MyPullView.spinner ?: return
                spinner.mainRing.alpha = 255
                spinner.start()
                refreshListener?.onRefresh()
                postDelayed(Runnable { stopRefreshing() }, 600L)
            }

            override fun onAnimationRepeat(animation: Animation?) {
            }

            override fun onAnimationStart(animation: Animation?) {
            }
        }
    }

    internal inner class StoreOriginalsStep : Animation() {
        public override fun applyTransformation(interpolatedTime: Float, transformation: Transformation?) {
            val pullView = this@MyPullView
            val spinner = pullView.spinner ?: return
            val arrowScale = 1.0f - interpolatedTime
            val ring = spinner.mainRing
            if (arrowScale != ring.arrowScale) {
                ring.arrowScale = arrowScale
                ring.storeOriginals()
            }
            val animFrom = pullView.animFrom
            val currentTarget = animFrom + (((pullView.spinnerOffset - animFrom) * interpolatedTime).toInt())
            pullView.currentTarget = currentTarget
            pullView.translationY = (pullView.topOffset + currentTarget).toFloat()
        }
    }

    internal inner class ShrinkAnim : Animation() {
        public override fun applyTransformation(interpolatedTime: Float, transformation: Transformation?) {
            val pullView = this@MyPullView
            if (pullView.spinner == null) {
                return
            }
            val remaining = 1.0f - interpolatedTime
            pullView.scaleX = remaining
            pullView.scaleY = remaining
        }
    }

    internal inner class AlphaAnim(val outer: MyPullView,
                                   val startAlpha: Int, targetAlphaParam: Int
    ) : Animation() {
        val targetAlpha: Short

        init {
            this.targetAlpha = (targetAlphaParam).toShort()
        }

        public override fun applyTransformation(interpolatedTime: Float, transformation: Transformation?) {
            val spinner = outer.spinner ?: return
            val startAlpha = this.startAlpha
            spinner.mainRing.alpha = (((targetAlpha - startAlpha) * interpolatedTime) + startAlpha).toInt()
        }
    }

    private fun moveSpinnerNow() {
        moveSpinner(overscroll)
    }

    private fun finishSpinnerTask(floatValue: Float) {
        finishSpinner(floatValue)
    }

    private fun cancelSpinner() {
        finishSpinner(0.0f)
    }

    interface OnRefreshListener {
        fun onRefresh()
    }

    init {
        this.toStartAnim = MoveToStartAnim()
        this.refreshAnimListener = resetSpinnerStep()
        this.toCorrectAnim = StoreOriginalsStep()
        this.moveRunnable = Runnable { moveSpinnerNow() }
        val dark = ColorUtil.isDarkPage(darkParam)
        val color = if (dark) 0xFF505050.toInt() else MainConst.TEXT_LIGHT
        this.ringBgColor = color
        setDiscColor(color)
        this.touchSlop = ViewConfiguration.get(webViewActivity).scaledTouchSlop
        this.decelerate = DecelerateInterpolator(2.0f)
        val distance = ScreenUtil.dpToPx(webViewActivity, 64.0f)
        this.spinnerOffset = distance
        this.totalDrag = distance
        val drawable = MyMaterialProgressDrawable(webViewActivity, this, dark)
        this.spinner = drawable
        drawable.mainRing.backgroundColor = color
        setImageDrawable(drawable)
        this.spinnerShown = false
        setVisibility(View.GONE)
    }

    val topOffset: Int

        get() {
            val i = BrowserSettings.tabBar.value
            val tabBar = if (i == 1 || i == 2) PdfSettings.tabHeight.value else 0
            return if (!ScreenUtil.hasBottomTitle()) tabBar - MainApp.dp48 else tabBar
        }

    fun finishSpinner(floatValue: Float) {
        armed = false
        val spinner = this.spinner ?: return
        if (floatValue > totalDrag) {
            if (refreshing) {
                return
            }
            refreshing = true
            reloading = true
            animFrom = currentTarget
            val animation = toCorrectAnim
            animation.reset()
            animation.duration = 200L
            animation.interpolator = decelerate
            refreshAnimListener?.let { animationListener ->
                setAnimationListener(animationListener)
            }
            clearAnimation()
            startAnimation(animation)
            return
        }
        refreshing = false
        reloading = false
        val ring = spinner.mainRing
        ring.startTrim = 0.0f
        ring.storeOriginals()
        ring.endTrim = 0.0f
        ring.storeOriginals()
        animFrom = currentTarget
        val animation = toStartAnim
        animation.reset()
        animation.duration = 200L
        animation.interpolator = decelerate
        setAnimationListener(spinnerAnimListener())
        clearAnimation()
        startAnimation(animation)
        val mainRing = this.spinner?.mainRing ?: return
        if (mainRing.showArrow) {
            mainRing.showArrow = false
            mainRing.storeOriginals()
        }
    }

    fun resetSpinner() {
        armed = false
        if (spinner != null) {
            if (touchDown) {
                touchDown = false
                removeCallbacks(moveRunnable)
            }
            beingDragged = false
            refreshing = false
            reloading = false
            currentTarget = 0
            if (spinnerShown) {
                spinnerShown = false
                setVisibility(View.GONE)
                spinner?.stop()
                spinner?.mainRing?.alpha = 255
                clearAnimation()
                getBackground()?.setAlpha(255)
                setTranslationY((currentTarget + topOffset).toFloat())
            }
        }
    }

    /** Pulled past the reload point in this pull (the tick has been given). */
    private var armed = false

    fun moveSpinner(overscroll: Float) {
        val spinner = this.spinner
        if (spinner == null || !touchDown || !beingDragged || overscroll <= 0.0f) {
            return
        }
        val totalDrag = this.totalDrag
        val dragPercent = min(1.0f, abs(overscroll / totalDrag))
        val adjustedPercent = ((max((dragPercent.toDouble()) - 0.4, 0.0).toFloat()) * 5.0f) / 3.0f
        val extraDrag = abs(overscroll) - totalDrag
        val spinnerOffset = this.spinnerOffset
        val dragRatio = (max(0.0f, min(extraDrag, spinnerOffset * 2.0f) / spinnerOffset) / 4.0f).toDouble()
        val tension = ((dragRatio - dragRatio.pow(2.0)).toFloat()) * 2.0f
        val currentTarget = ((spinnerOffset * dragPercent) + (spinnerOffset * tension * 2.0f)).toInt()
        val ring = spinner.mainRing
        if (!ring.showArrow) {
            ring.showArrow = true
            ring.storeOriginals()
        }
        if (!spinnerShown) {
            spinnerShown = true
            setVisibility(View.VISIBLE)
        }
        setScaleX(1.0f)
        setScaleY(1.0f)
        if (overscroll < totalDrag) {
            if (spinner.mainRing.alpha > 76 && alphaStartAnim.let { it == null || !it.hasStarted() || it.hasEnded() }) {
                val fadeOut: AlphaAnim =
                    AlphaAnim(this, spinner.mainRing.alpha, 76)
                fadeOut.duration = 300L
                setAnimationListener(null)
                clearAnimation()
                startAnimation(fadeOut)
                alphaStartAnim = fadeOut
            }
        } else if (spinner.mainRing.alpha < 255 && alphaMaxAnim.let { it == null || !it.hasStarted() || it.hasEnded() }) {
            val fadeIn: AlphaAnim =
                AlphaAnim(this, spinner.mainRing.alpha, 255)
            fadeIn.duration = 300L
            setAnimationListener(null)
            clearAnimation()
            startAnimation(fadeIn)
            alphaMaxAnim = fadeIn
        }
        val trimEnd = min(0.8f, adjustedPercent * 0.8f)
        val mainRing = spinner.mainRing
        mainRing.startTrim = 0.0f
        mainRing.storeOriginals()
        mainRing.endTrim = trimEnd
        mainRing.storeOriginals()
        val arrowScale = min(1.0f, adjustedPercent)
        val mainRingNow = spinner.mainRing
        if (arrowScale != mainRingNow.arrowScale) {
            mainRingNow.arrowScale = arrowScale
            mainRingNow.storeOriginals()
        }
        val spinnerRing = spinner.mainRing
        spinnerRing.rotation = ((tension * 2.0f) + ((adjustedPercent * 0.4f) - 0.25f)) * 0.5f
        spinnerRing.storeOriginals()
        this.currentTarget = currentTarget
        setTranslationY((currentTarget + topOffset).toFloat())
        // a tick when the pull passes the point where letting go reloads (again if it goes back and over once more)
        val nowArmed = overscroll >= totalDrag
        if (nowArmed && !armed) ch.opumlabs.opumbrowser.ui.components.Haptics.tick(this)
        armed = nowArmed
    }

    fun onTouchStep(downX: Float, downY: Float, action: Int): Boolean {
        val refreshing = this.refreshing
        val runnable = moveRunnable
        if (refreshing || spinner == null) {
            if (touchDown) {
                touchDown = false
                removeCallbacks(runnable)
            }
            beingDragged = false
            return false
        }
        if (action == 0) {
            touchDown = true
            beingDragged = false
            this.downX = downX
            this.downY = downY
        } else if (action == 1) {
            setTouchUp(downY)
        } else if (action == 2) {
            if (!touchDown) {
                touchDown = true
                beingDragged = false
                this.downX = downX
                this.downY = downY
            }
            if (beingDragged) {
                overscroll = (downY - this.initialMotionY) * 0.5f
                if (overscroll < 0f) {
                    // pushed back up past where the pull started: the circle goes and the page scrolls again
                    cancelTouch()
                    return false
                }
                removeCallbacks(runnable)
                post(runnable)
            } else {
                if (abs(downY - this.downY) > abs(downX - this.downX)) {
                    val initialMotionY = this.downY
                    val dragDistance = downY - initialMotionY
                    val slop = touchSlop.toFloat()
                    if (dragDistance > slop) {
                        beingDragged = true
                        this.initialMotionY = initialMotionY + slop
                        spinner?.mainRing?.alpha = 76
                    }
                }
                if (beingDragged) {
                    overscroll = (downY - this.initialMotionY) * 0.5f
                    removeCallbacks(runnable)
                    post(runnable)
                }
            }
        } else if (action == 3) {
            cancelTouch()
        }
        return beingDragged
    }

    fun cancelTouch() {
        armed = false
        if (touchDown) {
            touchDown = false
            removeCallbacks(moveRunnable)
        }
        if (beingDragged) {
            beingDragged = false
            post(Runnable { cancelSpinner() })
        }
    }

    fun applyColors(onStartPage: Boolean) {
        val spinner = this.spinner
        if (spinner != null) {
            val darkPage = ColorUtil.isDarkPage(onStartPage)
            val ringBgColor = if (darkPage) 0xFF505050.toInt() else MainConst.TEXT_LIGHT
            if (this.ringBgColor != ringBgColor) {
                this.ringBgColor = ringBgColor
                getContext()
                setDiscColor(ringBgColor)
                val ring = spinner.mainRing
                if (darkPage) {
                    ring.colors = intArrayOf(MainConst.TEXT_LIGHT)
                    ring.setColorIndex(0)
                } else {
                    ring.colors = intArrayOf(0xFF000000.toInt())
                    ring.setColorIndex(0)
                }
                ring.setColorIndex(0)
                ring.backgroundColor = ringBgColor
            }
        }
    }

    public override fun onDetachedFromWindow() {
        resetSpinner()
        super.onDetachedFromWindow()
    }

    fun setAnimationListener(animationListener: Animation.AnimationListener?) {
        animListener = animationListener
    }

    override fun setBackgroundColor(color: Int) {
        super.setBackgroundColor(color)
    }

    fun setListener(onRefreshListener: OnRefreshListener?) {
        refreshListener = onRefreshListener
    }

    fun setTouchUp(downY: Float) {
        if (touchDown) {
            touchDown = false
            removeCallbacks(moveRunnable)
        }
        if (beingDragged) {
            beingDragged = false
            val pulled = (downY - initialMotionY) * 0.5f
            post { finishSpinnerTask(pulled) }
        }
    }

    companion object {
    }
}
