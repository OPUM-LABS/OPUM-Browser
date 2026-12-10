package ch.opumlabs.opumbrowser.ui.browser

import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.pref.store.SyncSettings
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import ch.opumlabs.opumbrowser.pref.store.PdfSettings
import ch.opumlabs.opumbrowser.R as AppR
import android.animation.Animator
import android.animation.ValueAnimator
import android.animation.ValueAnimator.AnimatorUpdateListener
import android.content.Context
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.view.MotionEvent
import android.view.View
import android.view.View.OnClickListener
import android.view.View.OnLongClickListener
import android.widget.ImageView
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.ScreenUtil.dpToPx
import ch.opumlabs.opumbrowser.main.ImageUtil.loadDrawable
import ch.opumlabs.opumbrowser.main.ScreenUtil.isInRect
import ch.opumlabs.opumbrowser.web.WebViewActivity
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.drawText
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.clipPath
import kotlin.Boolean
import kotlin.Exception
import kotlin.Int
import kotlin.String
import kotlin.collections.minus
import kotlin.math.max
import kotlin.math.min
import kotlin.sequences.minus
import kotlin.times
import ch.opumlabs.opumbrowser.main.ScreenUtil
import ch.opumlabs.opumbrowser.main.ColorUtil

/**
 * State, tap zones and press animations of the browser bar's URL pill (kind 1) and tab-count button (kind 2), plus the
 * bar colour helpers in the companion (was `view/BarFace`, an ImageView, until 2026-11-17). It is no longer a View:
 * [MyBarView] draws the face with [drawComposeFace], gives it its size ([onSizeChanged]) and its touches
 * ([onTouchEvent], same MotionEvents as before), and puts the plain [anchor] view in the slot so popups opened from
 * the pill or the tab count keep their place. Redraw requests go to [onRedraw].
 */
class BarFace(context: Context) {
    // shapes the face draws every frame, made once (2026-12-10: they were made new on each frame, the loading fill too)
    private val frontClip = androidx.compose.ui.graphics.Path()
    private val loadClip = androidx.compose.ui.graphics.Path()
    private val chevronPath = androidx.compose.ui.graphics.Path()
    private val layerPaint = androidx.compose.ui.graphics.Paint()

    private val ctx: Context = context
    fun getContext(): Context = ctx
    fun getResources(): android.content.res.Resources = ctx.resources

    /** A plain, empty view the bar places in the slot: the anchor handed to the listeners (popups use its place). */
    val anchor: View = View(ctx)

    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
    fun post(runnable: Runnable?): Boolean {
        if (runnable != null) mainHandler.post(runnable)
        return true
    }

    private var faceW = 0
    private var faceH = 0
    fun getWidth(): Int = faceW
    fun getHeight(): Int = faceH

    /** Drawn alpha (the old view alpha: dimmed when disabled, capped by [maxAlpha]). */
    var faceAlpha: Float = 1f
        private set
    fun getAlpha(): Float = faceAlpha

    private var enabledNow = true
    fun isEnabled(): Boolean = enabledNow
    private var clickableNow = true
    fun isClickable(): Boolean = clickableNow

    private var shownState: Int = 0
    fun getVisibility(): Int = shownState
    fun isShown(): Boolean = shownState == 0

    fun setTag(newTagValue: Any?) {
        anchor.tag = newTagValue
    }

    private var longWrapper: OnLongClickListener? = null
    private val longPress = Runnable {
        if (pressed) longWrapper?.onLongClick(anchor)
    }

    var endIconX: Int = 0
    var trnsPreUpAnim: ValueAnimator? = null
    var hostMinX: Int = 0
    var trnsPreScale: Float = 0f
    var hostText: String? = null
    var hostColor: Int = 0
    var hostSecure: Boolean = false
    var hostTextColor: Int = 0
    var hostTextPaint: Paint? = null
    private var maxAlpha: Float
    var hostTextSize: Int = 0
    private var clickEnabled: Boolean
    var hostBounds: Rect? = null
    var pressed: Boolean = false
    var secondSource: String? = null
    var longPressed: Boolean = false
    var secondShown: Boolean = false
    var longPressDone: Boolean = false
    var secondText: String? = null
    var clickListener: OnClickListener? = null
    var secondTextColor: Int = 0
    var longClickListener: OnLongClickListener? = null
    var secondTextPaint: Paint? = null
    var iconListener: AddrIconListener? = null
    var secondBounds: Rect? = null
    var bgUpValue: Float = 0f
    var skipDraw: Boolean = false
    var bgUpRunning: Boolean = false
    var tabStroke: Float = 0f
    var bgUpEnd: Runnable?
    var tabOutlinePaint: Paint? = null
    var bgDownValue: Float = 0f
    var tabBox: RectF? = null
    var bgDownRunning: Boolean = false
    var tabText: String? = null
    var bgDownEnd: Runnable?
    var tabColor: Int = 0
    var hostUpValue: Float = 0f
    var tabTextPaint: Paint? = null
    var hostUpRunning: Boolean = false
    var tabTextSize: Int = 0
    var hostUpEnd: Runnable?
    var hostDownValue: Float = 0f
    var hostDownRunning: Boolean = false
    var hostDownEnd: Runnable?
    var alive: Boolean = true
    var tabTextBounds: Rect? = null
    var trnsUpValue: Float = 0f
    var faceKind: Int = 0
    var pressScaled: Boolean = false
    var trnsUpRunning: Boolean = false
    var hasSetting: Boolean = false
    var circleShown: Boolean = false
    var trnsUpEnd: Runnable?
    var circleFilled: Boolean = false
    var trnsDownValue: Float = 0f
    var circleRadius: Float = 0f
    var trnsDownRunning: Boolean = false
    var centerX: Float = 0f
    var circleRect: RectF?
    var trnsDownEnd: Runnable?
    var centerY: Float = 0f
    private var bgPreColor: Int = 0
    var bgPreAlpha: Int = 0
    var bgPrePaint: Paint? = null
    var bgPreDownAnim: ValueAnimator? = null
    var bgPreUpAnim: ValueAnimator? = null
    var pillColor: Int = 0
    var bgPreScale: Float = 0f
    var pillPaint: Paint? = null
    var hostPreOffset: Int = 0
    var pillRect: RectF? = null
    /**
     * The page loading in the address pill itself (2026-12-10, owner: a line under the bar took too much room): the pill
     * fills from its start in a light tint of [loadColor] as the page loads, and the tint fades out once it has loaded.
     */
    private var loadFraction: Float = 0f
    private var loadColor: Int = 0
    private var loadFade: Float = 1f
    private var loadFadeAnim: ValueAnimator? = null
    private val loadRtl: Boolean = ch.opumlabs.opumbrowser.main.ScreenUtil.isRtl(context)

    /** [fraction] of the page loaded (0: not loading), drawn in [color]; going back to 0 fills the pill and fades out. */
    fun setLoad(fraction: Float, color: Int) {
        if (fraction > 0f) {
            loadFadeAnim?.cancel()
            loadFadeAnim = null
            loadFade = 1f
            loadColor = color
            if (fraction != loadFraction) {
                loadFraction = fraction
                invalidate()
            }
            return
        }
        if (loadFraction <= 0f || loadFadeAnim != null) return
        loadFraction = 1f
        loadFadeAnim = ValueAnimator.ofFloat(1f, 0f).apply {
            duration = 400
            addUpdateListener { loadFade = it.animatedValue as Float; invalidate() }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (loadFadeAnim !== animation) return
                    loadFadeAnim = null
                    loadFraction = 0f
                    invalidate()
                }
            })
            start()
        }
    }
    var hostPreRect: RectF? = null
    private var hostPreColor: Int = 0
    var leftIconRes: Int = 0
    var hostPreAlpha: Int = 0
    var leftIcon: Drawable? = null
    var hostPrePaint: Paint? = null
    var leftIconX: Int = 0
    var hostPreDownAnim: ValueAnimator? = null
    var midIconRes: Int = 0
    var hostPreUpAnim: ValueAnimator? = null
    var midIcon: Drawable? = null
    var hostPreScale: Float = 0f
    var midIconX: Int = 0
    var trnsPreOffset: Int = 0
    var rightIconRes: Int = 0
    var trnsPreRect: RectF? = null
    var rightIcon: Drawable? = null
    private var trnsPreColor: Int = 0
    var rightIconX: Int = 0
    var trnsPreAlpha: Int = 0
    var endIconRes: Int = 0
    var trnsPrePaint: Paint? = null
    var endIcon: Drawable? = null
    var trnsPreDownAnim: ValueAnimator? = null

    internal inner class HostPressUpdate : AnimatorUpdateListener {
        override fun onAnimationUpdate(valueAnimator: ValueAnimator) {
            if (hostPrePaint != null) {
                val animatedValue = (valueAnimator.animatedValue as Float)
                if (hostPreDownAnim != null) {
                    hostUpValue = animatedValue
                    if (hostUpRunning) {
                        return
                    }
                    hostUpRunning = true
                    MainApp.postToMain(getContext(), hostUpEnd)
                }
            }
        }
    }

    private fun hostPressListener(): Animator.AnimatorListener {
        return object : Animator.AnimatorListener {
            override fun onAnimationCancel(animator: Animator) {
                if (hostPreDownAnim == null) {
                    return
                }
                hostPreDownAnim = null
                invalidate()
            }

            override fun onAnimationEnd(animator: Animator) {
                if (hostPreDownAnim == null) {
                    return
                }
                MainApp.postToMain(getContext(), Runnable { hostPressEnd() })
            }

            override fun onAnimationRepeat(animator: Animator) {
            }

            override fun onAnimationStart(animator: Animator) {
            }
        }
    }

    private fun setValHostScaleUpNow() {
        hostUpRunning = false
        if (hostPreDownAnim == null) {
            return
        }
        setValHostScaleUp(hostUpValue)
    }

    private fun hostPressEnd() {
        if (hostPreDownAnim == null) {
            return
        }
        hostPreDownAnim = null
        setValHostScaleUp(1.0f)
    }

    internal inner class HostReleaseUpdate : AnimatorUpdateListener {
        override fun onAnimationUpdate(valueAnimator: ValueAnimator) {
            if (hostPrePaint != null) {
                val animatedValue = (valueAnimator.animatedValue as Float)
                if (hostPreUpAnim != null) {
                    hostDownValue = animatedValue
                    if (hostDownRunning) {
                        return
                    }
                    hostDownRunning = true
                    MainApp.postToMain(getContext(), hostDownEnd)
                }
            }
        }
    }

    private fun hostReleaseListener(): Animator.AnimatorListener {
        return object : Animator.AnimatorListener {
            override fun onAnimationCancel(animator: Animator) {
                if (hostPreUpAnim == null) {
                    return
                }
                hostPreUpAnim = null
                invalidate()
            }

            override fun onAnimationEnd(animator: Animator) {
                if (hostPreUpAnim == null) {
                    return
                }
                MainApp.postToMain(getContext(), Runnable { hostReleaseEnd() })
            }

            override fun onAnimationRepeat(animator: Animator) {
            }

            override fun onAnimationStart(animator: Animator) {
            }
        }
    }

    private fun setValHostScaleDnNow() {
        hostDownRunning = false
        if (hostPreUpAnim == null) {
            return
        }
        setValHostScaleDn(hostDownValue)
    }

    private fun hostReleaseEnd() {
        if (hostPreUpAnim == null) {
            return
        }
        hostPreUpAnim = null
        setValHostScaleDn(0.8f)
    }

    internal inner class TransPressUpdate : AnimatorUpdateListener {
        override fun onAnimationUpdate(valueAnimator: ValueAnimator) {
            if (trnsPrePaint != null) {
                val animatedValue = (valueAnimator.animatedValue as Float)
                if (trnsPreDownAnim != null) {
                    trnsUpValue = animatedValue
                    if (trnsUpRunning) {
                        return
                    }
                    trnsUpRunning = true
                    MainApp.postToMain(getContext(), trnsUpEnd)
                }
            }
        }
    }

    private fun transPressListener(): Animator.AnimatorListener {
        return object : Animator.AnimatorListener {
            override fun onAnimationCancel(animator: Animator) {
                if (trnsPreDownAnim == null) {
                    return
                }
                trnsPreDownAnim = null
                invalidate()
            }

            override fun onAnimationEnd(animator: Animator) {
                if (trnsPreDownAnim == null) {
                    return
                }
                MainApp.postToMain(getContext(), Runnable { transPressEnd() })
            }

            override fun onAnimationRepeat(animator: Animator) {
            }

            override fun onAnimationStart(animator: Animator) {
            }
        }
    }

    internal inner class BgPressUpdate : AnimatorUpdateListener {
        override fun onAnimationUpdate(valueAnimator: ValueAnimator) {
            if (bgPrePaint != null) {
                val animatedValue = (valueAnimator.animatedValue as Float)
                if (bgPreDownAnim != null) {
                    bgUpValue = animatedValue
                    if (bgUpRunning) {
                        return
                    }
                    bgUpRunning = true
                    MainApp.postToMain(getContext(), bgUpEnd)
                }
            }
        }
    }

    private fun setValTrnsScaleUpNow() {
        trnsUpRunning = false
        if (trnsPreDownAnim == null) {
            return
        }
        setValTrnsScaleUp(trnsUpValue)
    }

    private fun transPressEnd() {
        if (trnsPreDownAnim == null) {
            return
        }
        trnsPreDownAnim = null
        setValTrnsScaleUp(1.0f)
    }

    internal inner class TransReleaseUpdate : AnimatorUpdateListener {
        override fun onAnimationUpdate(valueAnimator: ValueAnimator) {
            if (trnsPrePaint != null) {
                val animatedValue = (valueAnimator.animatedValue as Float)
                if (trnsPreUpAnim != null) {
                    trnsDownValue = animatedValue
                    if (trnsDownRunning) {
                        return
                    }
                    trnsDownRunning = true
                    MainApp.postToMain(getContext(), trnsDownEnd)
                }
            }
        }
    }

    private fun transReleaseListener(): Animator.AnimatorListener {
        return object : Animator.AnimatorListener {
            override fun onAnimationCancel(animator: Animator) {
                if (trnsPreUpAnim == null) {
                    return
                }
                trnsPreUpAnim = null
                invalidate()
            }

            override fun onAnimationEnd(animator: Animator) {
                if (trnsPreUpAnim == null) {
                    return
                }
                MainApp.postToMain(getContext(), Runnable { transReleaseEnd() })
            }

            override fun onAnimationRepeat(animator: Animator) {
            }

            override fun onAnimationStart(animator: Animator) {
            }
        }
    }

    private fun setValTrnsScaleDnNow() {
        trnsDownRunning = false
        if (trnsPreUpAnim == null) {
            return
        }
        setValTrnsScaleDn(trnsDownValue)
    }

    private fun transReleaseEnd() {
        if (trnsPreUpAnim == null) {
            return
        }
        trnsPreUpAnim = null
        setValTrnsScaleDn(0.8f)
    }

    internal inner class LongClickForwarder : OnLongClickListener {
        override fun onLongClick(view: View?): Boolean {
            if (longPressed || longPressDone || !pressed) return false
            val onLongClickListener = longClickListener ?: return false
            onLongClickListener.onLongClick(anchor)
            pressed = false
            releaseBgPress()
            return true
        }
    }

    private fun performClick() {
        clickListener?.onClick(anchor)
    }

    private fun bgPressListener(): Animator.AnimatorListener {
        return object : Animator.AnimatorListener {
            override fun onAnimationCancel(animator: Animator) {
                if (bgPreDownAnim == null) {
                    return
                }
                bgPreDownAnim = null
                invalidate()
            }

            override fun onAnimationEnd(animator: Animator) {
                if (bgPreDownAnim == null) {
                    return
                }
                MainApp.postToMain(getContext(), Runnable { bgPressEnd() })
            }

            override fun onAnimationRepeat(animator: Animator) {
            }

            override fun onAnimationStart(animator: Animator) {
            }
        }
    }

    private fun setValPreScaleUpTask(): Runnable {
        return Runnable {
            bgUpRunning = false
            if (bgPreDownAnim == null) {
                return@Runnable
            }
            setValPreScaleUp(bgUpValue)
        }
    }

    private fun bgPressEnd() {
        if (bgPreDownAnim == null) {
            return
        }
        bgPreDownAnim = null
        setValPreScaleUp(1.0f)
    }

    internal inner class BgReleaseUpdate : AnimatorUpdateListener {
        override fun onAnimationUpdate(valueAnimator: ValueAnimator) {
            if (bgPrePaint != null) {
                val animatedValue = (valueAnimator.animatedValue as Float)
                if (bgPreUpAnim != null) {
                    bgDownValue = animatedValue
                    if (bgDownRunning) {
                        return
                    }
                    bgDownRunning = true
                    MainApp.postToMain(getContext(), bgDownEnd)
                }
            }
        }
    }

    private fun bgReleaseListener(): Animator.AnimatorListener {
        return object : Animator.AnimatorListener {
            override fun onAnimationCancel(animator: Animator) {
                if (bgPreUpAnim == null) {
                    return
                }
                bgPreUpAnim = null
                invalidate()
            }

            override fun onAnimationEnd(animator: Animator) {
                if (bgPreUpAnim == null) {
                    return
                }
                MainApp.postToMain(getContext(), Runnable { bgReleaseEnd() })
            }

            override fun onAnimationRepeat(animator: Animator) {
            }

            override fun onAnimationStart(animator: Animator) {
            }
        }
    }

    private fun setValPreScaleDnTask(): Runnable {
        return Runnable {
            bgDownRunning = false
            if (bgPreUpAnim == null) {
                return@Runnable
            }
            setValPreScaleDn(bgDownValue)
        }
    }

    private fun bgReleaseEnd() {
        if (bgPreUpAnim == null) {
            return
        }
        bgPreUpAnim = null
        setValPreScaleDn(0.8f)
    }

    interface AddrIconListener {
        fun onClick(face: View?)

        fun onLongClick(face: View?)
    }

    init {
        this.bgUpEnd = setValPreScaleUpTask()
        this.bgDownEnd = setValPreScaleDnTask()
        this.hostUpEnd = Runnable { setValHostScaleUpNow() }
        this.hostDownEnd = Runnable { setValHostScaleDnNow() }
        this.trnsUpEnd = Runnable { setValTrnsScaleUpNow() }
        this.trnsDownEnd = Runnable { setValTrnsScaleDnNow() }
        this.circleRect = RectF()
        this.maxAlpha = 1.0f
        this.clickEnabled = true
    }

    private fun setHostPreRect(faceH: Int) {
        val rect = hostPreRect
        val offset = if (rect == null) 0 else hostPreOffset
        if (rect == null || offset == 0 || faceH == 0) {
            return
        }
        val halfSize = MainApp.dp48 / 2
        rect.set((offset - halfSize).toFloat(), 0.0f, (offset + halfSize).toFloat(), faceH.toFloat())
    }

    private fun setTrnsPreRect(faceH: Int) {
        val rect = trnsPreRect
        val offset = if (rect == null) 0 else trnsPreOffset
        if (rect == null || offset == 0 || faceH == 0) {
            return
        }
        val halfSize = MainApp.dp48 / 2
        rect.set((offset - halfSize).toFloat(), 0.0f, (offset + halfSize).toFloat(), faceH.toFloat())
    }

    fun setValHostScaleDn(hostPreScale: Float) {
        if (hostPrePaint == null) {
            return
        }
        this.hostPreScale = hostPreScale
        invalidate()
    }

    fun setValHostScaleUp(hostPreScale: Float) {
        if (hostPrePaint == null) {
            return
        }
        this.hostPreScale = hostPreScale
        invalidate()
    }

    fun setValPreScaleDn(bgPreScale: Float) {
        if (bgPrePaint == null) {
            return
        }
        this.bgPreScale = bgPreScale
        invalidate()
    }

    fun setValPreScaleUp(bgPreScale: Float) {
        if (bgPrePaint == null) {
            return
        }
        this.bgPreScale = bgPreScale
        invalidate()
    }

    fun setValTrnsScaleDn(trnsPreScale: Float) {
        if (trnsPrePaint == null) {
            return
        }
        this.trnsPreScale = trnsPreScale
        invalidate()
    }

    fun setValTrnsScaleUp(trnsPreScale: Float) {
        if (trnsPrePaint == null) {
            return
        }
        this.trnsPreScale = trnsPreScale
        invalidate()
    }

    fun iconOffset(drawable: Drawable?, x: Int, height: Int): Int {
        if (drawable == null || height == 0) {
            return 0
        }
        val intrinsicWidth = drawable.intrinsicWidth
        val intrinsicHeight = drawable.intrinsicHeight
        val top = (height - intrinsicHeight) / 2
        trnsPreOffset = (intrinsicWidth / 2) + x
        drawable.setBounds(x, top, x + intrinsicWidth, intrinsicHeight + top)
        return intrinsicWidth
    }

    fun releaseBgPress() {
        if (clickEnabled && bgPrePaint != null && this.bgPreUpAnim == null) {
            val bgPreScale = this.bgPreScale
            if (bgPreScale <= 0.8f) {
                return
            }
            if (pressScaled) {
                this.bgPreScale = 0.8f
                invalidate()
                return
            }
            bgDownValue = bgPreScale
            bgDownRunning = false
            val bgPreUpAnim = ValueAnimator.ofFloat(bgPreScale, 0.8f)
            this.bgPreUpAnim = bgPreUpAnim
            bgPreUpAnim.duration = 200L
            this.bgPreUpAnim?.addUpdateListener(BgReleaseUpdate())
            this.bgPreUpAnim?.addListener(bgReleaseListener())
            bgPreDownAnim?.cancel()
            this.bgPreUpAnim?.start()
        }
    }

    fun releaseHostPress() {
        if (hostPrePaint == null || this.hostPreUpAnim != null) {
            return
        }
        val hostPreScale = this.hostPreScale
        if (hostPreScale <= 0.8f) {
            return
        }
        if (pressScaled) {
            this.hostPreScale = 0.8f
            invalidate()
            return
        }
        hostDownValue = hostPreScale
        hostDownRunning = false
        val hostPreUpAnim = ValueAnimator.ofFloat(hostPreScale, 0.8f)
        this.hostPreUpAnim = hostPreUpAnim
        hostPreUpAnim.duration = 200L
        this.hostPreUpAnim?.addUpdateListener(HostReleaseUpdate())
        this.hostPreUpAnim?.addListener(hostReleaseListener())
        hostPreDownAnim?.cancel()
        this.hostPreUpAnim?.start()
    }

    fun releaseTrnsPress() {
        if (trnsPrePaint == null || this.trnsPreUpAnim != null) {
            return
        }
        val trnsPreScale = this.trnsPreScale
        if (trnsPreScale <= 0.8f) {
            return
        }
        if (pressScaled) {
            this.trnsPreScale = 0.8f
            invalidate()
            return
        }
        trnsDownValue = trnsPreScale
        trnsDownRunning = false
        val trnsPreUpAnim = ValueAnimator.ofFloat(trnsPreScale, 0.8f)
        this.trnsPreUpAnim = trnsPreUpAnim
        trnsPreUpAnim.duration = 200L
        this.trnsPreUpAnim?.addUpdateListener(TransReleaseUpdate())
        this.trnsPreUpAnim?.addListener(transReleaseListener())
        trnsPreDownAnim?.cancel()
        this.trnsPreUpAnim?.start()
    }

    fun cancelAnims() {
        this.bgPreDownAnim?.let { bgPreDownAnim ->
            bgPreDownAnim.cancel()
            this.bgPreDownAnim = null
        }
        this.bgPreUpAnim?.let { bgPreUpAnim ->
            bgPreUpAnim.cancel()
            this.bgPreUpAnim = null
        }
        this.hostPreDownAnim?.let { hostPreDownAnim ->
            hostPreDownAnim.cancel()
            this.hostPreDownAnim = null
        }
        this.hostPreUpAnim?.let { hostPreUpAnim ->
            hostPreUpAnim.cancel()
            this.hostPreUpAnim = null
        }
        this.trnsPreDownAnim?.let { trnsPreDownAnim ->
            trnsPreDownAnim.cancel()
            this.trnsPreDownAnim = null
        }
        val trnsPreUpAnim = this.trnsPreUpAnim ?: return
        trnsPreUpAnim.cancel()
        this.trnsPreUpAnim = null
    }

    fun cancelPress() {
        var changed = true
        var found = false
        if (pressed) {
            pressed = false
            found = true
        }
        this.bgPreDownAnim?.let { bgPreDownAnim ->
            bgPreDownAnim.cancel()
            this.bgPreDownAnim = null
            found = true
        }
        this.bgPreUpAnim?.let { bgPreUpAnim ->
            bgPreUpAnim.cancel()
            this.bgPreUpAnim = null
            found = true
        }
        this.hostPreDownAnim?.let { hostPreDownAnim ->
            hostPreDownAnim.cancel()
            this.hostPreDownAnim = null
            found = true
        }
        this.hostPreUpAnim?.let { hostPreUpAnim ->
            hostPreUpAnim.cancel()
            this.hostPreUpAnim = null
            found = true
        }
        this.trnsPreDownAnim?.let { trnsPreDownAnim ->
            trnsPreDownAnim.cancel()
            this.trnsPreDownAnim = null
            found = true
        }
        val trnsPreUpAnim = this.trnsPreUpAnim
        if (trnsPreUpAnim != null) {
            trnsPreUpAnim.cancel()
            this.trnsPreUpAnim = null
        } else {
            changed = found
        }
        if (changed) {
            invalidate()
        }
    }

    fun invalidate() {
        if (alive) {
            onRedraw?.run()
        }
    }

    /**
     * Set by the Compose bar ([MyBarView]) for the URL pill (kind 1) and the tab count (kind 2): the view keeps its state,
     * tap zones and press animations but no longer draws them; the bar draws [drawComposeFace] behind it and is told
     * about every redraw through [onRedraw].
     */
    var onRedraw: Runnable? = null

    /**
     * SSH mode (2026-12-06): the tab-count button's corner shows a small terminal sign (`>_`) where a workspace shows its
     * colour dot, so the corner always says where you are (nothing in Main, the colour in a workspace, `>_` in SSH).
     */
    var sshMode = false
        set(value) {
            if (field == value) return
            field = value
            onRedraw?.run()
        }
    /** Set by the Compose bar: told when the visibility changes (a GONE icon leaves the bar's row). */
    var onVisibility: Runnable? = null

    /** The old onDraw for kinds 1 and 2, drawn with Compose (shapes and text) into [ds]. */
    fun drawComposeFace(ds: androidx.compose.ui.graphics.drawscope.DrawScope, measurer: androidx.compose.ui.text.TextMeasurer) {
        if (!alive) return
        val faceKind = this.faceKind
        if (faceKind != 1 && faceKind != 2) return
        with(ds) {
            val offset = androidx.compose.ui.geometry.Offset(this@BarFace.centerX, this@BarFace.centerY)
            val press = this@BarFace.bgPrePaint
            if (press != null && (this@BarFace.pressed || this@BarFace.bgPreDownAnim != null || this@BarFace.bgPreUpAnim != null)) {
                val col = faceColor(press.color, Math.round((this@BarFace.bgPreScale - 0.8f) * this@BarFace.bgPreAlpha * 5.0f))
                val rr = this@BarFace.circleRect
                // the address pill: the press shows on the pill itself, in its shape
                val pill = if (faceKind == 1 && !this@BarFace.skipDraw && this@BarFace.pillPaint != null) this@BarFace.pillRect else null
                if (pill != null && pill.height() > 0f) {
                    scale(this@BarFace.bgPreScale, offset) {
                        val radius = pill.height() / 2f
                        drawRoundRect(col, androidx.compose.ui.geometry.Offset(pill.left, pill.top), androidx.compose.ui.geometry.Size(pill.width(), pill.height()), androidx.compose.ui.geometry.CornerRadius(radius, radius))
                    }
                } else if (!this@BarFace.circleShown || rr == null) {
                    drawCircle(col, this@BarFace.circleRadius * this@BarFace.bgPreScale, offset)
                } else {
                    scale(this@BarFace.bgPreScale, offset) {
                        val radius = MainApp.dp8.toFloat()
                        drawRoundRect(col, androidx.compose.ui.geometry.Offset(rr.left, rr.top), androidx.compose.ui.geometry.Size(rr.width(), rr.height()), androidx.compose.ui.geometry.CornerRadius(radius, radius))
                    }
                }
            }
            if (faceKind == 2) {
                val outline = this@BarFace.tabOutlinePaint
                val box = this@BarFace.tabBox ?: return
                val label = this@BarFace.tabText
                val textPaint = this@BarFace.tabTextPaint
                if (!label.isNullOrEmpty() && textPaint != null) {
                    val layout = measurer.measure(label, faceText(textPaint))
                    drawText(layout, topLeft = androidx.compose.ui.geometry.Offset(this@BarFace.centerX - layout.size.width / 2f, this@BarFace.centerY - layout.size.height / 2f))
                }
                if (outline != null) {
                    val radius = MainApp.dp4.toFloat()
                    val colour = androidx.compose.ui.graphics.Color(outline.color)
                    // a second card behind, up and to the right: only its top and right edges show (a stack of tabs)
                    val shift = MainApp.dp1 * 3f
                    val front = frontClip.apply {
                        rewind()
                        addRoundRect(androidx.compose.ui.geometry.RoundRect(box.left - outline.strokeWidth, box.top - outline.strokeWidth, box.right + outline.strokeWidth, box.bottom + outline.strokeWidth, radius + outline.strokeWidth, radius + outline.strokeWidth))
                    }
                    clipPath(front, androidx.compose.ui.graphics.ClipOp.Difference) {
                        drawRoundRect(
                            colour.copy(alpha = colour.alpha * 0.6f), androidx.compose.ui.geometry.Offset(box.left + shift, box.top - shift),
                            androidx.compose.ui.geometry.Size(box.width(), box.height()), androidx.compose.ui.geometry.CornerRadius(radius, radius),
                            style = androidx.compose.ui.graphics.drawscope.Stroke(outline.strokeWidth * 0.85f),
                        )
                    }
                    drawRoundRect(colour, androidx.compose.ui.geometry.Offset(box.left, box.top), androidx.compose.ui.geometry.Size(box.width(), box.height()), androidx.compose.ui.geometry.CornerRadius(radius, radius), style = androidx.compose.ui.graphics.drawscope.Stroke(outline.strokeWidth))
                    if (this@BarFace.sshMode) {
                        drawSshMark(colour, androidx.compose.ui.geometry.Offset(box.left, box.bottom), outline.strokeWidth)
                        return
                    }
                    // in a workspace: its colour as a dot on the lower left corner (nothing in Main and incognito)
                    ch.opumlabs.opumbrowser.pref.store.Workspaces.currentColor()?.let { space ->
                        val dot = androidx.compose.ui.geometry.Offset(box.left, box.bottom)
                        val r = MainApp.dp4 * 1.1f
                        // a ring in the icon colour keeps a dark or light dot visible on any bar
                        drawCircle(colour, r + outline.strokeWidth * 0.8f, dot)
                        drawCircle(if (space != 0) androidx.compose.ui.graphics.Color(space) else colour, r, dot)
                    }
                }
                return
            }
            val bg = this@BarFace.pillPaint
            val rect = this@BarFace.pillRect
            if (this@BarFace.skipDraw || bg == null || rect == null) return
            // a full pill (2026-11-25): fully rounded ends
            val radius = rect.height() / 2f
            drawRoundRect(androidx.compose.ui.graphics.Color(bg.color), androidx.compose.ui.geometry.Offset(rect.left, rect.top), androidx.compose.ui.geometry.Size(rect.width(), rect.height()), androidx.compose.ui.geometry.CornerRadius(radius, radius))
            val load = this@BarFace.loadFraction
            if (load > 0f && this@BarFace.loadFade > 0f && this@BarFace.loadColor != 0) {
                val pillPath = loadClip.apply {
                    rewind()
                    addRoundRect(androidx.compose.ui.geometry.RoundRect(rect.left, rect.top, rect.right, rect.bottom, radius, radius))
                }
                val filled = rect.width() * load.coerceIn(0f, 1f)
                clipPath(pillPath) {
                    drawRect(
                        androidx.compose.ui.graphics.Color(this@BarFace.loadColor).copy(alpha = 0.3f * this@BarFace.loadFade),
                        androidx.compose.ui.geometry.Offset(if (this@BarFace.loadRtl) rect.right - filled else rect.left, rect.top),
                        androidx.compose.ui.geometry.Size(filled, rect.height()),
                    )
                }
            }
            if (bg.color == -1) {
                // a white pill on the light bar gets a faint edge
                val edge = MainApp.dp1.toFloat()
                drawRoundRect(
                    androidx.compose.ui.graphics.Color(0x1A000000), androidx.compose.ui.geometry.Offset(rect.left + edge / 2, rect.top + edge / 2),
                    androidx.compose.ui.geometry.Size(rect.width() - edge, rect.height() - edge), androidx.compose.ui.geometry.CornerRadius(radius, radius),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(edge),
                )
            }
            val left = this@BarFace.hostPrePaint
            val right = this@BarFace.trnsPrePaint
            if (left != null && (this@BarFace.longPressed || this@BarFace.hostPreDownAnim != null || this@BarFace.hostPreUpAnim != null)) {
                drawCircle(faceColor(left.color, Math.round((this@BarFace.hostPreScale - 0.8f) * this@BarFace.hostPreAlpha * 5.0f)), this@BarFace.circleRadius * this@BarFace.hostPreScale, androidx.compose.ui.geometry.Offset(this@BarFace.hostPreOffset.toFloat(), this@BarFace.centerY))
            } else if (right != null && (this@BarFace.longPressDone || this@BarFace.trnsPreDownAnim != null || this@BarFace.trnsPreUpAnim != null)) {
                drawCircle(faceColor(right.color, Math.round((this@BarFace.trnsPreScale - 0.8f) * this@BarFace.trnsPreAlpha * 5.0f)), this@BarFace.circleRadius * this@BarFace.trnsPreScale, androidx.compose.ui.geometry.Offset(this@BarFace.trnsPreOffset.toFloat(), this@BarFace.centerY))
            }
            val host = this@BarFace.hostText
            val hostPaint = this@BarFace.hostTextPaint
            if (host.isNullOrEmpty() || hostPaint == null || this@BarFace.hostBounds == null) return
            // tighter inner padding (2026-11-19): text and icons start 4 dp inside the pill, and with the reload button at the
            // end the text runs up to it
            val dp16Px = MainApp.dp8 + MainApp.dp4
            val rightInset = (if (this@BarFace.endIconX != 0) MainApp.dp40 else if (this@BarFace.endReserve > 0) MainApp.dp4 else MainApp.dp4 + MainApp.dp16) + this@BarFace.endReserve
            clipRect(dp16Px.toFloat(), 0f, size.width - rightInset, size.height) {
                drawIntoCanvas { canvas ->
                    if (this@BarFace.leftIconRes != 0) this@BarFace.leftIcon?.draw(canvas.nativeCanvas)
                    if (this@BarFace.midIconRes != 0) this@BarFace.midIcon?.draw(canvas.nativeCanvas)
                    else if (this@BarFace.rightIconRes != 0) this@BarFace.rightIcon?.draw(canvas.nativeCanvas)
                }
                // while the reader is open the pill says so in front of the site (2026-11-26)
                val shownHost = emphasiseHost(host, hostPaint.color, this@BarFace.secondShown)
                val readerLabel = ch.opumlabs.opumbrowser.ui.state.ReaderState.label
                val hostText = if (ch.opumlabs.opumbrowser.ui.state.ReaderState.on && readerLabel.isNotEmpty()) {
                    androidx.compose.ui.text.buildAnnotatedString {
                        pushStyle(androidx.compose.ui.text.SpanStyle(color = androidx.compose.ui.graphics.Color(hostPaint.color), fontWeight = androidx.compose.ui.text.font.FontWeight.Bold))
                        append(readerLabel)
                        pop()
                        append(" · ")
                        append(shownHost)
                    }
                } else shownHost
                val hostLayout = measurer.measure(hostText, faceText(hostPaint), maxLines = 1, softWrap = false)
                val second = this@BarFace.secondText
                val secondPaint = this@BarFace.secondTextPaint
                val withSecond = PdfSettings.addrType.value == 1 && !second.isNullOrEmpty() && secondPaint != null
                val secondLayout = if (withSecond) measurer.measure(second, faceText(secondPaint), maxLines = 1, softWrap = false) else null
                var total = hostLayout.size.width.toFloat()
                if (secondLayout != null) total += MainApp.dp4 / 2f + secondLayout.size.width
                val x = max(this@BarFace.centerX - total / 2f, this@BarFace.hostMinX.toFloat())
                val y = this@BarFace.centerY - hostLayout.size.height / 2f
                drawText(hostLayout, topLeft = androidx.compose.ui.geometry.Offset(x, y))
                if (secondLayout != null) {
                    drawText(secondLayout, topLeft = androidx.compose.ui.geometry.Offset(x + hostLayout.size.width + MainApp.dp4 / 2f, this@BarFace.centerY - secondLayout.size.height / 2f))
                }
            }
            if (this@BarFace.endIconX != 0 && this@BarFace.endIconRes != 0) {
                val icon = this@BarFace.endIcon ?: return
                drawIntoCanvas { icon.draw(it.nativeCanvas) }
            }
        }
    }

    /**
     * A full address in the pill: the site (host) at full strength, scheme and path dimmed, so where you are reads at a
     * glance. A plain host, a title or the placeholder hint stay as they are.
     */
    /**
     * The SSH mode's corner mark: a small card in the icon colour with `>_` cut out of it (the bar shows through, so it
     * reads on any bar colour, Glass too), centred on [at] like the workspace dot.
     */
    private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawSshMark(
        colour: androidx.compose.ui.graphics.Color,
        at: androidx.compose.ui.geometry.Offset,
        stroke: Float,
    ) {
        val w = MainApp.dp4 * 3.6f
        val h = MainApp.dp4 * 2.8f
        val topLeft = androidx.compose.ui.geometry.Offset(at.x - w / 2f, at.y - h / 2f)
        val size = androidx.compose.ui.geometry.Size(w, h)
        val line = (stroke * 0.9f).coerceAtLeast(1f)
        val canvas = drawContext.canvas
        canvas.saveLayer(androidx.compose.ui.geometry.Rect(topLeft, size).inflate(line), layerPaint)
        drawRoundRect(colour, topLeft, size, androidx.compose.ui.geometry.CornerRadius(MainApp.dp4 * 0.8f, MainApp.dp4 * 0.8f))
        val clear = androidx.compose.ui.graphics.BlendMode.Clear
        val x0 = topLeft.x + w * 0.2f
        val dy = h * 0.2f
        val chevron = chevronPath.apply {
            rewind()
            moveTo(x0, at.y - dy)
            lineTo(x0 + w * 0.2f, at.y)
            lineTo(x0, at.y + dy)
        }
        drawPath(
            chevron, androidx.compose.ui.graphics.Color.Black,
            style = androidx.compose.ui.graphics.drawscope.Stroke(
                line, cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round,
            ),
            blendMode = clear,
        )
        drawLine(
            androidx.compose.ui.graphics.Color.Black,
            androidx.compose.ui.geometry.Offset(topLeft.x + w * 0.52f, at.y + dy),
            androidx.compose.ui.geometry.Offset(topLeft.x + w * 0.8f, at.y + dy),
            line, androidx.compose.ui.graphics.StrokeCap.Round, blendMode = clear,
        )
        canvas.restore()
    }

    private fun emphasiseHost(text: String, color: Int, hint: Boolean): androidx.compose.ui.text.AnnotatedString {
        val plain = androidx.compose.ui.text.AnnotatedString(text)
        if (hint || text.contains(' ')) return plain
        val schemeEnd = text.indexOf("://")
        val start = if (schemeEnd >= 0) schemeEnd + 3 else 0
        val slash = text.indexOf('/', start)
        val end = if (slash >= 0) slash else text.length
        if (start == 0 && end == text.length) return plain
        val dim = androidx.compose.ui.text.SpanStyle(color = androidx.compose.ui.graphics.Color(color).copy(alpha = 0.55f))
        return androidx.compose.ui.text.buildAnnotatedString {
            append(text)
            if (start > 0) addStyle(dim, 0, start)
            if (end < text.length) addStyle(dim, end, text.length)
        }
    }

    private fun faceColor(color: Int, alpha: Int): androidx.compose.ui.graphics.Color =
        androidx.compose.ui.graphics.Color((color and 0x00FFFFFF) or (alpha.coerceIn(0, 255) shl 24))

    private fun androidx.compose.ui.graphics.drawscope.DrawScope.faceText(paint: Paint): androidx.compose.ui.text.TextStyle =
        androidx.compose.ui.text.TextStyle(
            color = androidx.compose.ui.graphics.Color(paint.color),
            fontSize = paint.textSize.toSp(),
            // The exact typeface the old Paint used (Typeface.DEFAULT when none was set), so the text looks the same.
            fontFamily = androidx.compose.ui.text.font.FontFamily(paint.typeface ?: android.graphics.Typeface.DEFAULT),
            fontWeight = if (paint.isFakeBoldText) androidx.compose.ui.text.font.FontWeight.Bold else null,
            platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
        )

    fun isPressed(): Boolean {
        return pressed
    }

    fun clearHost() {
        pillColor = 0
        pillPaint = null
        pillRect = null
        leftIconRes = 0
        leftIcon = null
        leftIconX = 0
        midIconRes = 0
        midIcon = null
        midIconX = 0
        rightIconRes = 0
        rightIcon = null
        rightIconX = 0
        endIconRes = 0
        endIcon = null
        endIconX = 0
        hostMinX = 0
        hostText = null
        hostColor = 0
        hostSecure = false
        hostTextColor = 0
        hostTextPaint = null
        hostTextSize = 0
        hostBounds = null
        secondSource = null
        secondShown = false
        secondText = null
        secondTextColor = 0
        secondTextPaint = null
        secondBounds = null
        skipDraw = false
        hostPreRect = null
        hostPrePaint = null
        trnsPreRect = null
        trnsPrePaint = null
        iconListener = null
    }

    fun clearTab() {
        tabOutlinePaint = null
        tabBox = null
        tabText = null
        tabColor = 0
        tabTextPaint = null
        tabTextSize = 12
        tabTextBounds = null
    }

    /** The slot left the bar: stops the press animations. */
    fun onDetachedFromWindow() {
        cancelAnims()
        mainHandler.removeCallbacks(longPress)
    }


    fun onSizeChanged(width: Int, height: Int, oldw: Int, oldh: Int) {
        faceW = width
        faceH = height
        centerX = width / 2.0f
        centerY = height / 2.0f
        layoutCircle(width, height)
        setHostPreRect(height)
        setTrnsPreRect(height)
        val faceKind = this.faceKind
        if (faceKind != 1) {
            if (faceKind == 2) {
                layoutTabBox(centerX, centerY)
            }
        } else if (pillRect != null) {
            leftIconX = 0
            midIconX = 0
            rightIconX = 0
            endIconX = 0
            layoutBackground(centerY, width)
            layoutIcons(height)
        }
    }

    fun onTouchEvent(motionEvent: MotionEvent?): Boolean {
        if (clickListener == null || !isEnabled() || !isClickable() || bgPrePaint == null) {
            pressed = false
            longPressed = false
            longPressDone = false
            return false
        }
        if (motionEvent == null) {
            return false
        }
        val actionMasked = motionEvent.actionMasked
        if (actionMasked != MotionEvent.ACTION_DOWN) {
            if (actionMasked != MotionEvent.ACTION_UP) {
                if (actionMasked != MotionEvent.ACTION_MOVE) {
                    if (actionMasked == MotionEvent.ACTION_CANCEL) {
                    }
                } else if (pressed) {
                    val x = motionEvent.x.toInt()
                    val y = motionEvent.y.toInt()
                    if (longPressed && !ScreenUtil.isInRect(hostPreRect, x, y)) {
                        pressed = false
                        longPressed = false
                        releaseHostPress()
                    } else if (longPressDone && !ScreenUtil.isInRect(this.trnsPreRect, x, y)) {
                        pressed = false
                        longPressDone = false
                        releaseTrnsPress()
                    } else if (!ScreenUtil.isInRect(circleRect, x, y)) {
                        pressed = false
                        releaseBgPress()
                    }
                }
            } else if (longPressed) {
                iconListener?.onLongClick(anchor)
            } else if (longPressDone) {
                iconListener?.onClick(anchor)
            } else if (pressed && clickEnabled && clickListener != null) {
                post(Runnable { performClick() })
            }
            if (actionMasked == MotionEvent.ACTION_UP || actionMasked == MotionEvent.ACTION_CANCEL) {
                if (pressed) {
                    pressed = false
                    if (longPressed) {
                        longPressed = false
                        releaseHostPress()
                    } else if (longPressDone) {
                        longPressDone = false
                        releaseTrnsPress()
                    } else {
                        releaseBgPress()
                    }
                }
            }
        } else {
            val x2 = motionEvent.x.toInt()
            val y2 = motionEvent.y.toInt()
            if (ScreenUtil.isInRect(circleRect, x2, y2)) {
                pressed = true
                val rect = hostPreRect
                if (rect == null || !ScreenUtil.isInRect(rect, x2, y2)) {
                    val trnsPreRect = this.trnsPreRect
                    if (trnsPreRect != null && ScreenUtil.isInRect(trnsPreRect, x2, y2)) {
                        longPressDone = true
                        if (trnsPrePaint != null && this.trnsPreDownAnim == null) {
                            if (pressScaled) {
                                trnsPreScale = 1.0f
                                invalidate()
                            } else {
                                trnsPreScale = 0.8f
                                trnsUpValue = 0.8f
                                trnsUpRunning = false
                                val trnsPreDownAnim = ValueAnimator.ofFloat(0.8f, 1.0f)
                                this.trnsPreDownAnim = trnsPreDownAnim
                                trnsPreDownAnim.duration = 200L
                                this.trnsPreDownAnim?.addUpdateListener(TransPressUpdate())
                                this.trnsPreDownAnim?.addListener(transPressListener())
                                trnsPreUpAnim?.cancel()
                                this.trnsPreDownAnim?.start()
                            }
                        }
                    } else if (clickEnabled && bgPrePaint != null && bgPreDownAnim == null) {
                        if (pressScaled) {
                            bgPreScale = 1.0f
                            invalidate()
                        } else {
                            bgPreScale = 0.8f
                            bgUpValue = 0.8f
                            bgUpRunning = false
                            val releaseAnim = ValueAnimator.ofFloat(0.8f, 1.0f)
                            bgPreDownAnim = releaseAnim
                            releaseAnim.duration = 200L
                            bgPreDownAnim?.addUpdateListener(BgPressUpdate())
                            bgPreDownAnim?.addListener(bgPressListener())
                            bgPreUpAnim?.cancel()
                            bgPreDownAnim?.start()
                        }
                    }
                } else {
                    longPressed = true
                    if (hostPrePaint != null && hostPreDownAnim == null) {
                        if (pressScaled) {
                            hostPreScale = 1.0f
                            invalidate()
                        } else {
                            hostPreScale = 0.8f
                            hostUpValue = 0.8f
                            hostUpRunning = false
                            val releaseAnim = ValueAnimator.ofFloat(0.8f, 1.0f)
                            hostPreDownAnim = releaseAnim
                            releaseAnim.duration = 200L
                            hostPreDownAnim?.addUpdateListener(HostPressUpdate())
                            hostPreDownAnim?.addListener(hostPressListener())
                            hostPreUpAnim?.cancel()
                            hostPreDownAnim?.start()
                        }
                    }
                }
            }
        }
        // long press (the View's own detection before): armed on down, dropped on up / cancel / leaving the zones
        when (motionEvent.actionMasked) {
            0 -> {
                mainHandler.removeCallbacks(longPress)
                if (pressed && longWrapper != null) {
                    mainHandler.postDelayed(longPress, android.view.ViewConfiguration.getLongPressTimeout().toLong())
                }
            }
            1, 3 -> mainHandler.removeCallbacks(longPress)
            2 -> if (!pressed) mainHandler.removeCallbacks(longPress)
        }
        return true
    }

    fun setupBackground(barColor: Int, iconColor: Int) {
        var found: Boolean
        var changed = true
        faceKind = 1
        clearTab()
        if (pillPaint == null) {
            val paint = Paint()
            pillPaint = paint
            paint.setAntiAlias(true)
            pillPaint?.style = Paint.Style.FILL
            found = true
        } else {
            found = false
        }
        if (pillRect == null) {
            pillRect = RectF()
            val width = getWidth()
            val height = getHeight()
            if (width != 0 && height != 0) {
                layoutBackground(height / 2.0f, width)
            }
            found = true
        }
        val wantedPillColor: Int = pillColorFor(barColor, iconColor, hasSetting)
        if (pillColor != wantedPillColor) {
            pillColor = wantedPillColor
            pillPaint?.setColor(wantedPillColor)
        } else {
            changed = found
        }
        if (changed) {
            invalidate()
        }
    }

    fun layoutBackground(centerY: Float, width: Int) {
        val rect = pillRect ?: return
        val halfHeight = (MainApp.dp48 / 2) - MainApp.dp8
        val dp8Px = MainApp.dp8
        val halfHeightF = halfHeight.toFloat()
        rect.set(dp8Px.toFloat(), centerY - halfHeightF, (width - dp8Px).toFloat(), centerY + halfHeightF)
    }

    fun layoutIcons(faceH: Int): Boolean {
        var found: Boolean
        var midX: Int
        var dp16Px = MainApp.dp8 + MainApp.dp4
        if (leftIconRes != 0) {
            var leftIconX = this.leftIconX
            if (leftIconX != 0) {
                found = false
            } else {
                val drawable = leftIcon
                if (drawable == null || faceH == 0) {
                    leftIconX = 0
                } else {
                    val intrinsicWidth = drawable.intrinsicWidth
                    val intrinsicHeight = drawable.intrinsicHeight
                    val top = (faceH - intrinsicHeight) / 2
                    drawable.setBounds(dp16Px, top, dp16Px + intrinsicWidth, intrinsicHeight + top)
                    leftIconX = intrinsicWidth
                }
                this.leftIconX = leftIconX
                if (leftIconX != 0) {
                    leftIconX += MainApp.dp4
                    this.leftIconX = leftIconX
                    found = true
                } else {
                    found = false
                }
            }
            dp16Px += leftIconX
        } else {
            found = false
        }
        if (midIconRes != 0) {
            midX = this.midIconX
            if (midX == 0) {
                val midIcon = this.midIcon
                if (midIcon == null || faceH == 0) {
                    midX = 0
                } else {
                    val midWidth = midIcon.intrinsicWidth
                    val midHeight = midIcon.intrinsicHeight
                    val midTop = (faceH - midHeight) / 2
                    hostPreOffset = (midWidth / 2) + dp16Px
                    midIcon.setBounds(dp16Px, midTop, dp16Px + midWidth, midHeight + midTop)
                    midX = midWidth
                }
                this.midIconX = midX
                if (midX != 0) {
                    midX += MainApp.dp4
                    this.midIconX = midX
                    found = true
                }
            }
            dp16Px += midX
        } else if (rightIconRes != 0) {
            midX = rightIconX
            if (midX == 0) {
                val rightIcon = this.rightIcon
                if (rightIcon == null || faceH == 0) {
                    midX = 0
                } else {
                    val rightWidth = rightIcon.intrinsicWidth
                    val rightHeight = rightIcon.intrinsicHeight
                    val rightTop = (faceH - rightHeight) / 2
                    rightIcon.setBounds(dp16Px, rightTop, dp16Px + rightWidth, rightHeight + rightTop)
                    midX = rightWidth
                }
                rightIconX = midX
                if (midX != 0) {
                    midX += MainApp.dp4
                    rightIconX = midX
                    found = true
                }
            }
            dp16Px += midX
        }
        if (endIconRes != 0 && this.endIconX == 0) {
            val offset = iconOffset(
                endIcon,
                (getWidth() - MainApp.dp48 - endReserve) + ((MainApp.dp48 - Math.round(dpToPx(getContext(), 18.0f))) / 2),
                faceH
            )
            this.endIconX = offset
            if (offset != 0) {
                found = true
            }
        }
        val midIconX = this.midIconX
        val rect = hostPreRect
        if (midIconX != 0) {
            if (rect == null) {
                hostPreRect = RectF()
                found = true
            }
            setHostPreRect(getHeight())
        } else if (rect != null) {
            hostPreRect = null
            found = true
        }
        val endIconX = this.endIconX
        val trnsPreRect = this.trnsPreRect
        if (endIconX != 0) {
            if (trnsPreRect == null) {
                this.trnsPreRect = RectF()
                found = true
            }
            setTrnsPreRect(getHeight())
        } else if (trnsPreRect != null) {
            this.trnsPreRect = null
            found = true
        }
        val hostMinX = if (dp16Px == MainApp.dp8 + MainApp.dp4) dp16Px + MainApp.dp4 else dp16Px + (MainApp.dp4 / 2)
        if (this.hostMinX == hostMinX) {
            return found
        }
        this.hostMinX = hostMinX
        return true
    }

    fun setupHost(color: Int, rawColorType: Int, context: Context?, host: String?, second: String?, secure: Boolean) {
        // a light custom colour gets the light bar's dark icons and text
        val colorType = ColorUtil.barInk(rawColorType)
        var resources: String? = null
        var host = host
        var found: Boolean
        val textColor: Int
        var textChanged: Boolean
        val leftRes: Int
        val midRes: Int
        val rightRes: Int
        val offlineRes: Int
        val endRes: Int
        var iconsChanged: Boolean
        if (context != null) {
            faceKind = 1
            clearTab()
            if (host.isNullOrEmpty()) {
                secondShown = true
                if (secondSource.isNullOrEmpty()) {
                    val webEditHint = AppR.string.web_edit_hint
                    try {
                        resources = context.getResources().getString(webEditHint)
                    } catch (_: Exception) {
                        resources = null
                    }
                    secondSource = resources
                }
                host = secondSource
                if (host.isNullOrEmpty()) {
                    if (hostText.isNullOrEmpty()) {
                        return
                    }
                    hostText = null
                    this.hostColor = 0
                    hostSecure = false
                    invalidate()
                    return
                }
            } else {
                secondShown = false
            }
            if (hostTextPaint == null) {
                val paint = Paint()
                hostTextPaint = paint
                paint.setAntiAlias(true)
                hostText = null
                hostTextSize = 0
                found = true
            } else {
                found = false
            }
            val textSize = if (secondShown) MainApp.dp16 - (MainApp.dp4 / 2) else MainApp.dp16
            if (hostTextSize != textSize) {
                hostTextSize = textSize
                hostTextPaint?.setTextSize(textSize.toFloat())
                found = true
            }
            if (hostBounds == null) {
                hostBounds = Rect()
                hostText = null
                found = true
            }
            if (host != hostText) {
                hostText = host
                hostTextPaint?.getTextBounds(host, 0, host.length, hostBounds)
                found = true
            }
            if (this.hostColor != color) {
                this.hostColor = color
                found = true
            }
            if (hostSecure != secure) {
                hostSecure = secure
                found = true
            }
            var wantedSecondColor = 0xA1FFFFFF.toInt()
            if (secondShown) {
                if (colorType == 0) {
                    textColor = 0xA1000000.toInt()
                } else if (colorType == 1) {
                    textColor = 0xA1FFFFFF.toInt()
                } else {
                    textColor = -1
                }
            } else if (colorType == 0) {
                textColor = 0xFF000000.toInt()
            } else if (colorType == 1) {
                textColor = MainConst.TEXT_LIGHT
            } else {
                textColor = -1
            }
            if (hostTextColor != textColor) {
                hostTextColor = textColor
                hostTextPaint?.setColor(textColor)
                found = true
            }
            if (faceKind != 1) {
                textChanged = false
            } else {
                if (!second.isNullOrEmpty()) {
                    if (secondTextPaint == null) {
                        val secondPaint = Paint()
                        secondTextPaint = secondPaint
                        secondPaint.setAntiAlias(true)
                        secondTextPaint?.setTextSize(MainApp.dp16.toFloat())
                        secondText = null
                        textChanged = true
                    } else {
                        textChanged = false
                    }
                    if (secondBounds == null) {
                        secondBounds = Rect()
                        secondText = null
                        textChanged = true
                    }
                    if (second != secondText) {
                        secondText = second
                        secondTextPaint?.getTextBounds(second, 0, second.length, secondBounds)
                        textChanged = true
                    }
                    if (colorType == 0) {
                        wantedSecondColor = 0xA1000000.toInt()
                    } else if (colorType != 1) {
                        wantedSecondColor = -1
                    }
                    if (secondTextColor != wantedSecondColor) {
                        secondTextColor = wantedSecondColor
                        secondTextPaint?.setColor(wantedSecondColor)
                    }
                } else if (secondText.isNullOrEmpty()) {
                    textChanged = false
                } else {
                    secondText = null
                }
                textChanged = true
            }
            if (textChanged) {
                found = true
            }
            if (!SyncSettings.secretMode.value) {
                leftIconX = 0
                leftRes = 0
            } else if (colorType == 0) {
                leftRes = AppR.drawable.outline_secret_mode_black_18
            } else {
                leftRes =
                    if (colorType == 1) AppR.drawable.outline_secret_mode_dark_18 else AppR.drawable.outline_secret_mode_white_18
            }
            val hostColor = this.hostColor
            if (hostColor == 1) {
                if (colorType == 0) {
                    midRes = AppR.drawable.outline_lock_black_18
                } else {
                    midRes =
                        if (colorType == 1) AppR.drawable.outline_lock_dark_18 else AppR.drawable.outline_lock_white_18
                }
                rightIconX = 0
                rightRes = 0
            } else if (hostColor == 3) {
                // https with a certificate problem (WebNestView.certProblem): a warning where the lock goes
                midRes = if (colorType == 0) AppR.drawable.outline_warning_red_18 else AppR.drawable.outline_warning_red_dark_18
                rightIconX = 0
                rightRes = 0
            } else if (hostColor == 2) {
                if (colorType == 0) {
                    offlineRes = AppR.drawable.outline_offline_pin_black_18
                } else {
                    offlineRes =
                        if (colorType == 1) AppR.drawable.outline_offline_pin_dark_18 else AppR.drawable.outline_offline_pin_white_18
                }
                midIconX = 0
                rightRes = offlineRes
                midRes = 0
            } else {
                midIconX = 0
                rightIconX = 0
                midRes = 0
                rightRes = 0
            }
            if (!hostSecure) {
                endIconX = 0
                endRes = 0
            } else if (colorType == 0) {
                endRes = AppR.drawable.outline_g_translate_black_18
            } else {
                endRes =
                    if (colorType == 1) AppR.drawable.outline_g_translate_dark_18 else AppR.drawable.outline_g_translate_white_18
            }
            if (leftIconRes != leftRes) {
                leftIconRes = leftRes
                leftIconX = 0
                midIconX = 0
                rightIconX = 0
                if (leftRes != 0) {
                    leftIcon = loadDrawable(context, leftRes)
                } else {
                    leftIcon = null
                }
                iconsChanged = true
            } else {
                iconsChanged = false
            }
            if (midIconRes != midRes) {
                midIconRes = midRes
                midIconX = 0
                if (midRes != 0) {
                    midIcon = loadDrawable(context, midRes)
                }
                iconsChanged = true
            }
            if (rightIconRes != rightRes) {
                rightIconRes = rightRes
                rightIconX = 0
                if (rightRes != 0) {
                    rightIcon = loadDrawable(context, rightRes)
                } else {
                    rightIcon = null
                }
                iconsChanged = true
            }
            if (endIconRes != endRes) {
                endIconRes = endRes
                endIconX = 0
                if (endRes != 0) {
                    endIcon = loadDrawable(context, endRes)
                } else {
                    endIcon = null
                }
                iconsChanged = true
            }
            if (layoutIcons(getHeight())) {
                iconsChanged = true
            }
            if (iconsChanged || found) {
                invalidate()
            }
        }
    }

    fun setAddrIconListener(addrIconListener: AddrIconListener?) {
        iconListener = addrIconListener
    }

    fun setAlpha(haloAlpha: Float) {
        faceAlpha = if (haloAlpha > maxAlpha) maxAlpha else haloAlpha
        onRedraw?.run()
    }




    fun setBgPreColor(bgPreColor: Int) {
        if (this.bgPreColor != bgPreColor) {
            this.bgPreColor = bgPreColor
            if (bgPreColor != 0) {
                val paint = Paint()
                bgPrePaint = paint
                paint.setAntiAlias(true)
                bgPrePaint?.style = Paint.Style.FILL
                bgPrePaint?.setColor(this.bgPreColor)
                bgPreAlpha = paint.getAlpha()
            } else {
                bgPrePaint = null
            }
            invalidate()
        }
    }

    fun setClickEnabled(clickEnabled: Boolean) {
        this.clickEnabled = clickEnabled
        setAlpha(if (clickEnabled) maxAlpha else 0.4f)
        if (clickEnabled) {
            return
        }
        cancelPress()
    }

    fun setEnabled(newEnabledNow: Boolean) {
        enabledNow = newEnabledNow
        setAlpha(if (newEnabledNow) maxAlpha else 0.4f)
        if (newEnabledNow) {
            return
        }
        cancelPress()
    }

    fun setHostPreColor(hostPreColor: Int) {
        if (this.hostPreColor != hostPreColor) {
            this.hostPreColor = hostPreColor
            if (hostPreColor != 0) {
                val paint = Paint()
                hostPrePaint = paint
                paint.setAntiAlias(true)
                hostPrePaint?.style = Paint.Style.FILL
                hostPrePaint?.setColor(this.hostPreColor)
                hostPreAlpha = paint.getAlpha()
            } else {
                hostPrePaint = null
            }
            invalidate()
        }
    }



    fun setMaxAlpha(alpha: Float) {
        if ((maxAlpha).compareTo(alpha) == 0) {
            return
        }
        maxAlpha = alpha
        setAlpha(alpha)
    }

    fun setNoAnim(pressScaled: Boolean) {
        this.pressScaled = pressScaled
    }

    fun setOnClickListener(onClickListener: OnClickListener?) {
        clickListener = onClickListener
    }

    fun setOnLongClickListener(onLongClickListener: OnLongClickListener?) {
        longClickListener = onLongClickListener
        longWrapper = if (onLongClickListener != null) LongClickForwarder() else null
    }

    fun setSetting(hasSetting: Boolean) {
        this.hasSetting = hasSetting
    }

    fun setTrnsPreColor(trnsPreColor: Int) {
        if (this.trnsPreColor != trnsPreColor) {
            this.trnsPreColor = trnsPreColor
            if (trnsPreColor != 0) {
                val paint = Paint()
                trnsPrePaint = paint
                paint.setAntiAlias(true)
                trnsPrePaint?.style = Paint.Style.FILL
                trnsPrePaint?.setColor(this.trnsPreColor)
                trnsPreAlpha = paint.getAlpha()
            } else {
                trnsPrePaint = null
            }
            invalidate()
        }
    }

    fun setVisibility(visibility: Int) {
        setAlpha(if (clickEnabled && isEnabled()) maxAlpha else 0.4f)
        shownState = visibility
        onVisibility?.run()
        if (visibility != View.VISIBLE) {
            cancelPress()
        }
    }

    fun setupIcons(webViewActivity: WebViewActivity?, secure: Boolean, rawColorType: Int) {
        // a light custom colour gets the light bar's dark icons and text
        val colorType = ColorUtil.barInk(rawColorType)
        var secure = secure
        var found: Boolean
        val endRes: Int
        var changed = false
        if (faceKind == 1) {
            if (hostText.isNullOrEmpty()) {
                secure = false
            }
            val hostSecure = this.hostSecure
            if (hostSecure != secure) {
                this.hostSecure = secure
                found = true
            } else {
                secure = hostSecure
                found = false
            }
            if (!secure) {
                this.endIconX = 0
                endRes = 0
            } else if (colorType == 0) {
                endRes = AppR.drawable.outline_g_translate_black_18
            } else {
                endRes =
                    if (colorType == 1) AppR.drawable.outline_g_translate_dark_18 else AppR.drawable.outline_g_translate_white_18
            }
            if (endIconRes != endRes) {
                endIconRes = endRes
                this.endIconX = 0
                if (endRes != 0) {
                    endIcon = loadDrawable(webViewActivity, endRes)
                } else {
                    endIcon = null
                }
                found = true
            }
            if (endIconRes != 0 && this.endIconX == 0) {
                val offset = iconOffset(
                    endIcon,
                    (getWidth() - MainApp.dp48) + ((MainApp.dp48 - Math.round(
                        dpToPx(
                            webViewActivity,
                            18.0f
                        )
                    )) / 2),
                    getHeight()
                )
                this.endIconX = offset
                if (offset != 0) {
                    found = true
                }
            }
            val endIconX = this.endIconX
            val rect = trnsPreRect
            if (endIconX != 0) {
                if (rect == null) {
                    trnsPreRect = RectF()
                    found = true
                }
                setTrnsPreRect(getHeight())
            } else if (rect != null) {
                trnsPreRect = null
                found = true
            }
            if (!hasSetting) {
                changed = found
            }
            if (changed) {
                invalidate()
            }
        }
    }

    fun layoutCircle(width: Int, height: Int) {
        val radius = min(this.centerX, centerY)
        circleRadius = radius
        val cappedRadius = min(radius, MainApp.dp48.toFloat())
        circleRadius = cappedRadius
        val rect = circleRect ?: return
        if (!circleFilled) {
            rect.set(0.0f, 0.0f, width.toFloat(), height.toFloat())
        } else {
            val centerX = this.centerX
            rect.set(centerX - cappedRadius, 0.0f, centerX + cappedRadius, height.toFloat())
        }
    }

    fun setCircle(circleShown: Boolean, circleFilled: Boolean) {
        this.circleShown = circleShown
        this.circleFilled = circleFilled
        val width = getWidth()
        val height = getHeight()
        if (width == 0 || height == 0) {
            return
        }
        centerX = width / 2.0f
        centerY = height / 2.0f
        layoutCircle(width, height)
    }

    fun setupTab(currentTabIndex: Int, size: Int, rawColorType: Int) {
        // a light custom colour gets the light bar's dark icons and text
        val colorType = ColorUtil.barInk(rawColorType)
        var found: Boolean
        val textSize: Int
        var color: Int
        var paint: Paint?
        var width: Int
        var height: Int
        faceKind = 2
        clearHost()
        var changed = true
        if (tabStroke == 0.0f) {
            tabStroke = dpToPx(getContext(), 1.5f)
            found = true
        } else {
            found = false
        }
        if (tabOutlinePaint == null) {
            val outlinePaint = Paint()
            tabOutlinePaint = outlinePaint
            outlinePaint.setAntiAlias(true)
            tabOutlinePaint?.style = Paint.Style.STROKE
            tabOutlinePaint?.strokeWidth = tabStroke
            found = true
        }
        if (tabBox == null) {
            tabBox = RectF()
            found = true
        }
        var label = " "
        if (size != 0) {
            if (size == 1) {
                label = "1"
            } else if (ZtwoSettings.tabIndi.value) {
                label = (currentTabIndex + 1).toString() + "/" + size
            } else {
                // more than 99 tabs: "99+", so the number never crowds the icon
                val countText = if (size > 99) "99+" else size.toString()
                if (!countText.isNullOrEmpty()) {
                    label = countText
                }
            }
        }
        val length = label.length
        if (length > 7) {
            textSize = 9
        } else {
            textSize = if (length > 3) 11 else 12
        }
        val tabTextPaint = this.tabTextPaint
        if (tabTextPaint != null) {
            if (tabTextSize != textSize) {
                tabTextSize = textSize
                tabTextPaint.setTextSize(Math.round(dpToPx(getContext(), textSize.toFloat())).toFloat())
                tabText = null
            }
            if (tabTextBounds == null) {
                tabTextBounds = Rect()
                tabText = null
                found = true
            }
            if (label != tabText) {
                tabText = label
                this.tabTextPaint?.getTextBounds(label, 0, label.length, tabTextBounds)
                width = getWidth()
                height = getHeight()
                if (width != 0 && height != 0) {
                    layoutTabBox(width / 2.0f, height / 2.0f)
                }
                found = true
            }
            if (colorType == 0) {
                color = 0xFF000000.toInt()
            } else if (colorType == 1) {
                color = MainConst.TEXT_LIGHT
            } else {
                color = -1
            }
            if (tabColor != color) {
                tabColor = color
                tabOutlinePaint?.setColor(color)
                paint = this.tabTextPaint
                paint?.setColor(color)
            } else {
                changed = found
            }
            if (changed) {
                invalidate()
            }
        }
        val textPaint = Paint()
        this.tabTextPaint = textPaint
        textPaint.setAntiAlias(true)
        this.tabTextPaint?.setColor(tabColor)
        tabTextSize = textSize
        this.tabTextPaint?.setTextSize(Math.round(dpToPx(getContext(), textSize.toFloat())).toFloat())
        tabText = null
        found = true
        if (tabTextBounds == null) {
            tabTextBounds = Rect()
            tabText = null
            found = true
        }
        if (label != tabText) {
            tabText = label
            this.tabTextPaint?.getTextBounds(label, 0, label.length, tabTextBounds)
            width = getWidth()
            height = getHeight()
            if (width != 0) {
                layoutTabBox(width / 2.0f, height / 2.0f)
            }
            found = true
        }
        if (colorType == 0) {
            color = 0xFF000000.toInt()
        } else if (colorType == 1) {
            color = MainConst.TEXT_LIGHT
        } else {
            color = -1
        }
        if (tabColor != color) {
            tabColor = color
            tabOutlinePaint?.setColor(color)
            paint = this.tabTextPaint
            paint?.setColor(color)
        } else {
            changed = found
        }
        if (changed) {
            invalidate()
        }
    }

    /**
     * Room kept free at the pill's right end (px) for a button the bar draws there (the reload button, 2026-11-19); the
     * translate icon and the text move left by it.
     */
    var endReserve: Int = 0
        set(value) {
            if (field == value) return
            field = value
            this.endIconX = 0
            if (getHeight() != 0) layoutIcons(getHeight())
            invalidate()
        }

    fun layoutTabBox(centerX: kotlin.Float, centerY: kotlin.Float) {
        val rect = tabTextBounds
        if (rect == null || tabBox == null) {
            return
        }
        var halfWidth = (rect.width() / 2.0f) + MainApp.dp4
        val halfHeight = dpToPx(getContext(), 7.8f)
        if (halfWidth < halfHeight) {
            halfWidth = halfHeight
        } else {
            val maxHalfWidth = centerX - tabStroke
            if (halfWidth > maxHalfWidth) {
                halfWidth = maxHalfWidth
            }
        }
        tabBox?.set(centerX - halfWidth, centerY - halfHeight, centerX + halfWidth, centerY + halfHeight)
    }

    companion object {
        @JvmStatic
        fun pressScale(barColor: Int): kotlin.Float {
            return if (barColor == 0 || barColor == 1) 0.7f else 0.8f
        }

        @JvmStatic
        fun bgColorFor(barColor: Int, defaultColor: Int, hasSetting: Boolean): Int {
            if (barColor == 0) {
                return 0xFFEEEEEE.toInt()
            }
            if (barColor == 1) {
                return if (hasSetting) 0xFF3F3F3F.toInt() else 0xFF212121.toInt()
            }
            return defaultColor
        }

        @JvmStatic
        fun pressColorFor(rawBarColor: Int, pressed: Boolean): Int {
            val barColor = ColorUtil.barInk(rawBarColor)
            if (pressed) {
                return if (barColor == 0) 1895825408 else 1912602623
            }
            return if (barColor == 0) 0xB2000000.toInt() else 0xB2FAFAFA.toInt()
        }

        @JvmStatic
        fun pillColorFor(barColor: Int, naviColor: Int, hasSetting: Boolean): Int {
            if (hasSetting) {
                return bgColorFor(barColor, naviColor, hasSetting)
            }
            // the address pill: white on the light bar; on the dark bar and on a coloured bar a light wash of the bar's
            // own colour (2026-11-25), so it matches the theme instead of sitting in it as a grey box
            if (barColor == 0) {
                return -1
            }
            return PILL_WASH
        }

        /** The address pill on a dark or coloured bar: white at 14 %, drawn over the bar. */
        const val PILL_WASH: Int = 0x24FFFFFF
    }
}
