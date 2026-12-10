package ch.opumlabs.opumbrowser.ui.browser

import androidx.compose.runtime.remember
import android.animation.Animator
import android.animation.ValueAnimator
import android.content.Context
import android.os.SystemClock
import android.view.View
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.main.MainApp
import kotlin.math.abs

/**
 * The back / forward swipe at the page edge (was `view/MyScrollNavi`, 2026-11-17). The gesture logic is the old one
 * ([onScroll] follows the finger, [hide] lets it go, [isOut] says whether the swipe went far enough); since 2026-12-10
 * (owner: "more eye candy") it is drawn as a drop of thick liquid pulled out of the screen edge at the finger: a wide
 * soft bulge that follows the finger up and down with a springy lag, its tip swelling into a round drop with the arrow
 * that pops a little further out (with the tick) once letting go would go back / forward. In the theme's button colour.
 */
class ScrollNavi(context: Context) : ComposeOverlay(context) {
    var leftSide: Boolean = false
    var shownSlop: Int = 0
    var lastY: Float = 0f
    var hideOffset: Int = 0
    var hideAnim: ValueAnimator? = null
    private var icon by mutableIntStateOf(0)

    /** How far out the liquid is: -hideOffset (hidden) to 0 on the left side, hideOffset to 0 on the right. */
    private var pos by mutableFloatStateOf(0f)

    /** Where the finger is, in this view (y); -1 = not known (the middle then). */
    private var fingerY by mutableFloatStateOf(-1f)

    /** Counts the times the liquid came out: each time it starts at the finger instead of trailing from before. */
    private var shownAt by mutableIntStateOf(0)
    private var lastShown = -1

    init {
        setPage({ true }) {
            val res = icon
            if (res != 0) Liquid(res)
        }
    }

    @androidx.compose.runtime.Composable
    private fun Liquid(res: Int) {
        val hidden = hideOffset.toFloat().coerceAtLeast(1f)
        val reach = (1f - abs(pos) / hidden).coerceIn(0f, 1f)
        // the liquid follows a little behind the finger, like something thick
        val out by animateFloatAsState(reach, spring(dampingRatio = 0.55f, stiffness = 900f), label = "out")
        val armed = reach >= 1f - shownSlop / hidden
        val pop by animateFloatAsState(if (armed) 1f else 0f, spring(dampingRatio = 0.35f, stiffness = 500f), label = "pop")
        // starts where the finger is, then trails it
        val follow = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(fingerY) }
        androidx.compose.runtime.LaunchedEffect(fingerY, shownAt) {
            if (shownAt != lastShown) { lastShown = shownAt; follow.snapTo(fingerY) }
            else follow.animateTo(fingerY, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessLow))
        }
        val shownY = follow.value
        LiquidEdge(out, pop, shownY, leftSide, painterResource(res))
    }

    private fun hideAnimListener(): Animator.AnimatorListener {
        return object : Animator.AnimatorListener {
            override fun onAnimationCancel(animator: Animator) {
                if (hideAnim == null) return
                hideAnim = null
                invalidate()
            }

            override fun onAnimationEnd(animator: Animator) {
                if (hideAnim == null) return
                MainApp.postToMain(context, Runnable { hideAnimEnd() })
            }

            override fun onAnimationRepeat(animator: Animator) {}
            override fun onAnimationStart(animator: Animator) {}
        }
    }

    private fun hideAnimEnd() {
        if (hideAnim == null) return
        hideAnim = null
        setOnlyVisibility(4)
    }

    fun setOnlyVisibility(visibility: Int) {
        super.setVisibility(visibility)
    }

    fun hide() {
        if (this.hideAnim == null && getVisibility() == View.VISIBLE) {
            val target = (if (leftSide) -hideOffset else hideOffset).toFloat()
            val distance = abs(target - pos)
            if (distance == 0f) {
                setOnlyVisibility(4)
                return
            }
            val anim = ValueAnimator.ofFloat(pos, target)
            this.hideAnim = anim
            anim.duration = ((distance * 260f) / hideOffset).toLong()
            anim.interpolator = android.view.animation.DecelerateInterpolator()
            anim.addUpdateListener { if (hideAnim != null) pos = it.animatedValue as Float }
            anim.addListener(hideAnimListener())
            setOnlyVisibility(0)
            anim.start()
        }
    }

    fun setup(layoutRtl: Boolean, leftSide: Boolean) {
        this.leftSide = leftSide
        shownSlop = MainApp.dp4
        hideOffset = MainApp.dp64
        pos = (if (leftSide) -hideOffset else hideOffset).toFloat()
        icon = if (layoutRtl == leftSide) R.drawable.outline_chevron_right_white_24 else R.drawable.outline_chevron_left_white_24
    }

    /** The liquid was out at the last move (the tick has been given). */
    private var wasOut = false

    fun isOut(): Boolean {
        if (!isIdle()) return false
        return abs(pos) < shownSlop.toFloat()
    }

    fun isIdle(): Boolean {
        return hideAnim == null && getVisibility() == View.VISIBLE
    }

    fun release() {
        val hideAnim = this.hideAnim ?: return
        hideAnim.cancel()
        this.hideAnim = null
    }

    fun onScroll(lastY: Float, newY: Float) {
        val visibility = getVisibility() == View.VISIBLE
        if (!visibility) this.lastY = lastY
        followFinger()
        val hideOffsetNow = this.hideOffset.toFloat()
        var translation = 0.0f
        if (leftSide) {
            val offset = newY - this.lastY - hideOffsetNow
            if (offset > 0.0f) {
                this.lastY = newY - hideOffsetNow
            } else {
                translation = -hideOffsetNow
                if (offset < translation) this.lastY = newY else translation = offset
            }
        } else {
            val offset = (newY - this.lastY) + hideOffsetNow
            if (offset < 0.0f) {
                this.lastY = newY + hideOffsetNow
            } else if (offset > hideOffsetNow) {
                this.lastY = newY
                translation = hideOffsetNow
            } else {
                translation = offset
            }
        }
        pos = translation
        if (visibility) {
            // a tick when the liquid is fully out: letting go now goes back / forward
            val out = isOut()
            if (out && !wasOut) ch.opumlabs.opumbrowser.ui.components.Haptics.tick(this)
            wasOut = out
            return
        }
        wasOut = false
        shownAt++
        setVisibility(View.VISIBLE)
    }

    /** The finger's height from the last touch the browser saw ([fingerRawY]), in this view. */
    private fun followFinger() {
        if (SystemClock.uptimeMillis() - fingerAt > 500L || height <= 0) return
        val at = IntArray(2)
        getLocationOnScreen(at)
        fingerY = (fingerRawY - at[1]).coerceIn(0f, height.toFloat())
    }

    override fun onDetachedFromWindow() {
        this.hideAnim?.cancel()
        this.hideAnim = null
        super.onDetachedFromWindow()
    }

    override fun setVisibility(visibility: Int) {
        this.hideAnim?.cancel()
        this.hideAnim = null
        setAlpha(1.0f)
        super.setVisibility(visibility)
    }

    companion object {
        /** The finger's last height on the screen, set by the page's touch handling. */
        @Volatile private var fingerRawY = 0f
        @Volatile private var fingerAt = 0L

        /** The page's touch handling tells where the finger is (any touch event). */
        @JvmStatic
        fun finger(rawY: Float) {
            fingerRawY = rawY
            fingerAt = SystemClock.uptimeMillis()
        }
    }
}

/**
 * A drop of thick liquid pulled out of a screen edge (2026-12-10): a wide soft bulge at height [y] (in this view; < 0 =
 * the middle), [out] 0..1 how far it is pulled, [pop] 0..1 the tip swelling into a drop once letting go would act.
 * [left]: the left edge (else the right, mirrored). [arrow]: drawn white in the drop. [drop]: false leaves the drop out
 * (Android's own arrow is the bead at the tip then). In the theme's button colour.
 * Used by the page's back / forward swipe ([ScrollNavi]) and the system back gesture ([BackLiquid]).
 */
@androidx.compose.runtime.Composable
fun LiquidEdge(out: Float, pop: Float, y: Float, left: Boolean, arrow: androidx.compose.ui.graphics.painter.Painter?, drop: Boolean = true) {
    val density = LocalDensity.current
    val tint = Color(ch.opumlabs.opumbrowser.pref.ButtonTint.soft())
    val bulge = remember { Path() }
    Canvas(Modifier.fillMaxSize()) {
        if (out <= 0.001f) return@Canvas
        val px = density.density
        val w = size.width
        val head = (12f + 6f * out + 3f * pop) * px
        val depth = (out * 44f + pop * 10f) * px
        val spread = (52f + 70f * out) * px
        val cy = (if (y >= 0f) y else size.height / 2f).coerceIn(spread * 0.6f, size.height - spread * 0.6f)
        val tipX = depth - head * 0.55f + pop * 6f * px
        // drawn for the left edge; the right edge is the mirror image
        scale(if (left) 1f else -1f, 1f, pivot = Offset(w / 2f, cy)) {
            bulge.apply {
                rewind()
                moveTo(0f, cy - spread)
                cubicTo(0f, cy - spread * 0.45f, depth * 0.9f, cy - spread * 0.35f, depth, cy)
                cubicTo(depth * 0.9f, cy + spread * 0.35f, 0f, cy + spread * 0.45f, 0f, cy + spread)
                close()
            }
            drawPath(bulge, tint.copy(alpha = 0.8f + 0.15f * out))
            if (drop) {
                // the drop at the tip, sitting in the bulge (the two read as one liquid)
                val centre = Offset(tipX, cy)
                drawCircle(tint, head, centre)
                // a soft sheen on the drop
                drawCircle(
                    Brush.radialGradient(listOf(Color.White.copy(alpha = 0.45f), Color.Transparent), centre - Offset(head * 0.35f, head * 0.4f), head * 0.9f),
                    head, centre,
                )
            }
        }
        if (arrow != null) {
            // the arrow in the drop, not mirrored
            val arrowX = if (left) tipX else w - tipX
            val iconSize = (14f + 6f * out) * px
            translate(arrowX - iconSize / 2f, cy - iconSize / 2f) {
                with(arrow) { draw(Size(iconSize, iconSize), alpha = out, colorFilter = ColorFilter.tint(Color.White)) }
            }
        }
    }
}
